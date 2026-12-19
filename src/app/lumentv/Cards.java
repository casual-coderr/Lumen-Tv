package app.lumentv;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.View;

/** Draws one channel as a rounded 16:9 card with the name and now-playing underneath (tvOS style). */
final class Cards {
    static final float TEXT_H = 46;   // dp reserved under the image

    private final MainActivity a;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint name = Ui.text(15, 0xCCFFFFFF, false), nameOn = Ui.text(15, 0xFFFFFFFF, true);
    private final TextPaint sub = Ui.text(13, 0xB3FFFFFF, false);
    private final TextPaint initial = Ui.text(40, 0xB3FFFFFF, true), heart = Ui.text(15, 0xFFFFFFFF, false);

    Cards(MainActivity a) { this.a = a; }

    /** x, y, w, imgH are in px. */
    void draw(Canvas c, View host, Channel ch, float x, float y, float w, float imgH, boolean focused, long now) {
        draw(c, host, ch, x, y, w, imgH, focused, now, 1f);
    }

    void draw(Canvas c, View host, Channel ch, float x, float y, float w, float imgH, boolean focused, long now, float alpha) {
        if (alpha < 1f) c.saveLayerAlpha(x - Ui.dp(60), y - Ui.dp(60), x + w + Ui.dp(60), y + imgH + Ui.dp(120), (int) (alpha * 255));
        drawCard(c, host, ch, x, y, w, imgH, focused, now);
        if (alpha < 1f) c.restore();
    }

    private void drawCard(Canvas c, View host, Channel ch, float x, float y, float w, float imgH, boolean focused, long now) {
        float r = Ui.dp(18);
        float cx = x + w / 2, cy = y + imgH / 2;
        c.save();
        if (focused) {
            c.scale(1.09f, 1.09f, cx, cy);
            for (int i = 3; i >= 1; i--) {   // soft glow
                fill.setColor((0x0C + (3 - i) * 0x05) << 24 | 0xFFFFFF);
                float g = Ui.dp(5) * i;
                rf.set(x - g, y - g, x + w + g, y + imgH + g);
                c.drawRoundRect(rf, r + g, r + g, fill);
            }
        }
        fill.setColor(focused ? 0xFF2A2A2C : 0xFF161618);
        rf.set(x, y, x + w, y + imgH);
        c.drawRoundRect(rf, r, r, fill);

        Bitmap bm = ImageLoader.get(ch.logo, host);
        if (bm != null) {
            float pad = Ui.dp(26), s = Math.min((w - 2 * pad) / bm.getWidth(), (imgH - 2 * pad) / bm.getHeight());
            float bw = bm.getWidth() * s, bh = bm.getHeight() * s;
            rf.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
            c.drawBitmap(bm, null, rf, null);
        } else {
            String ini = ch.name.isEmpty() ? "?" : ch.name.substring(0, 1).toUpperCase();
            c.drawText(ini, cx - initial.measureText(ini) / 2, cy + Ui.dp(14), initial);
        }

        Program p = a.lib.epg.now(ch, now);
        if (p != null) {
            float f = Math.max(0, Math.min(1, (now - p.start) / (float) (p.end - p.start)));
            float m = Ui.dp(14), by = y + imgH - Ui.dp(12);
            fill.setColor(0x33FFFFFF);
            rf.set(x + m, by, x + w - m, by + Ui.dp(3));
            c.drawRoundRect(rf, 3, 3, fill);
            fill.setColor(0xFFFFFFFF);
            rf.right = x + m + (w - 2 * m) * f;
            c.drawRoundRect(rf, 3, 3, fill);
        }
        if (a.store.isFavorite(ch.url)) {
            float d = Ui.dp(26);
            fill.setColor(0x99000000);
            c.drawCircle(x + w - Ui.dp(10) - d / 2, y + Ui.dp(10) + d / 2, d / 2, fill);
            c.drawText("♥", x + w - Ui.dp(10) - d / 2 - heart.measureText("♥") / 2, y + Ui.dp(10) + d / 2 + Ui.dp(5), heart);
        }
        c.restore();

        float ty = y + imgH + Ui.dp(focused ? 24 : 20);
        TextPaint np = focused ? nameOn : name;
        c.drawText(Ui.fit(ch.name, np, w), x, ty, np);
        c.drawText(Ui.fit(p != null ? p.title : ch.group, sub, w), x, ty + Ui.dp(18), sub);
    }
}
