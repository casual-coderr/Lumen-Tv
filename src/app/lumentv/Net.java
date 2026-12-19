package app.lumentv;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class Net {
    static final String UA = "Lumen/1.0 (Android TV)";

    /** Opens a URL, following redirects across http/https (HttpURLConnection won't do that itself). */
    static HttpURLConnection open(String url) throws IOException {
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", UA);
            c.setInstanceFollowRedirects(false);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                url = new URL(new URL(url), c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new IOException("HTTP " + code);
            }
            return c;
        }
        throw new IOException("Too many redirects");
    }

    static void download(String url, File dest) throws IOException {
        File tmp = new File(dest.getPath() + ".tmp");
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            int n;
            long got = 0, expected = c.getContentLengthLong();
            while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); got += n; }
            if (expected > 0 && got < expected) throw new IOException("Download was cut off");
        } finally {
            c.disconnect();
        }
        if (dest.exists()) dest.delete();
        if (!tmp.renameTo(dest)) throw new IOException("Could not save " + dest.getName());
    }
}
