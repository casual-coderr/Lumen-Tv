package app.lumentv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.view.View;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tiny logo loader: memory LRU plus a disk cache, 3 worker threads, no retries for failures. */
final class ImageLoader {
    private static final LruCache<String, Bitmap> MEM = new LruCache<>(80);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Set<String> BUSY = Collections.synchronizedSet(new HashSet<String>());
    private static final Set<String> FAILED = Collections.synchronizedSet(new HashSet<String>());
    static File dir;

    /** Returns the bitmap if cached, otherwise starts a load and invalidates {@code target} when done. */
    static Bitmap get(final String url, final View target) {
        if (url == null || url.isEmpty() || FAILED.contains(url)) return null;
        Bitmap b = MEM.get(url);
        if (b != null) return b;
        if (BUSY.add(url)) {
            POOL.execute(new Runnable() { @Override public void run() {
                try {
                    Bitmap bm = load(url);
                    if (bm != null) { MEM.put(url, bm); target.postInvalidate(); }
                    else FAILED.add(url);
                } catch (Exception e) {
                    FAILED.add(url);
                } finally {
                    BUSY.remove(url);
                }
            }});
        }
        return null;
    }

    private static Bitmap load(String url) throws Exception {
        File f = new File(dir, Integer.toHexString(url.hashCode()) + ".img");
        if (!f.exists()) Net.download(url, f);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int max = Math.max(o.outWidth, o.outHeight);
        if (max <= 0) { f.delete(); return null; }
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, max / 256);
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
}
