package app.lumentv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.view.View;

/** Bottom-of-screen channel banner: logo, name, what's on now with progress, and what's next. */
final class InfoBanner extends View {
    private final MainActivity a;
    private Channel ch;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint num = Ui.text(17, 0xC0FFFFFF, false), name = Ui.text(30, 0xFFFFFFFF, true);
    private final TextPaint now = Ui.text(20, 0xFFFFFFFF, false), next = Ui.text(16, 0xC0FFFFFF, false);
    private final TextPaint ini = Ui.text(28, 0xB3FFFFFF, true);

    InfoBanner(Context c, MainActivity a) {
        super(c);
        this.a = a;
    }

    void set(Channel c) { ch = c; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        if (ch == null) return;
        int w = getWidth(), h = getHeight();
        fill.setShader(new LinearGradient(0, 0, 0, h, 0x00000000, 0xE6000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        float left = Ui.dp(56), box = Ui.dp(84), by = h - Ui.dp(40) - box;
        fill.setColor(0x26FFFFFF);
        rf.set(left, by, left + box, by + box);
        c.drawRoundRect(rf, Ui.dp(18), Ui.dp(18), fill);
        Bitmap bm = ImageLoader.get(ch.logo, this);
        if (bm != null) {
            float pad = Ui.dp(10), s = Math.min((box - 2 * pad) / bm.getWidth(), (box - 2 * pad) / bm.getHeight());
            float bw = bm.getWidth() * s, bh = bm.getHeight() * s;
            rf.set(left + (box - bw) / 2, by + (box - bh) / 2, left + (box + bw) / 2, by + (box + bh) / 2);
            c.drawBitmap(bm, null, rf, null);
        } else {
            String i = ch.name.isEmpty() ? "?" : ch.name.substring(0, 1).toUpperCase();
            c.drawText(i, left + (box - ini.measureText(i)) / 2, by + box / 2 + Ui.dp(10), ini);
        }

        float tx = left + box + Ui.dp(24), tw = w - tx - Ui.dp(56);
        c.drawText((a.store.isFavorite(ch.url) ? "♥  " : "") + ch.num, tx, by + Ui.dp(16), num);
        c.drawText(Ui.fit(ch.name, name, tw), tx, by + Ui.dp(48), name);
        long t = System.currentTimeMillis();
        Program p = a.lib.epg.now(ch, t);
        if (p != null) {
            String line = Ui.time(p.start) + " – " + Ui.time(p.end) + "   " + p.title;
            c.drawText(Ui.fit(line, now, tw), tx, by + Ui.dp(76), now);
            float f = Math.max(0, Math.min(1, (t - p.start) / (float) (p.end - p.start)));
            float bw = Math.min(tw, Ui.dp(360));
            fill.setColor(0x33FFFFFF);
            rf.set(tx, by + Ui.dp(88), tx + bw, by + Ui.dp(91));
            c.drawRoundRect(rf, 3, 3, fill);
            fill.setColor(0xFFFFFFFF);
            rf.right = tx + bw * f;
            c.drawRoundRect(rf, 3, 3, fill);
            Program n = a.lib.epg.next(ch, t);
            if (n != null) c.drawText(Ui.fit("Next  " + n.title, next, tw), tx + bw + Ui.dp(20), by + Ui.dp(92), next);
        }
    }
}
