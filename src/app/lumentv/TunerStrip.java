package app.lumentv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Cable-box style tuner along the bottom while watching: the previous and next channels are visible,
 * Left/Right rests on one, and after a short countdown the highlighted channel loads.
 */
final class TunerStrip extends View {
    static final long REST_MS = 1250;     // quiet wait after the last key press, no countdown shown
    static final long COUNT_MS = 1000;    // then a visible countdown, then the channel loads
    static final long TOTAL_MS = REST_MS + COUNT_MS;

    private final MainActivity a;
    private final Cards cards;
    private List<Channel> list = new ArrayList<>();
    private int idx;
    private float pos;                 // animated position, chases idx
    private long countStart, deadline;
    private String label;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint head = Ui.text(15, 0xB3FFFFFF, false);

    TunerStrip(Context c, MainActivity a) {
        super(c);
        this.a = a;
        cards = new Cards(a);
    }

    void open(List<Channel> channels, int current, String label) {
        list = channels;
        idx = Math.max(0, Math.min(list.size() - 1, current));
        pos = idx;
        this.label = label;
        invalidate();
    }

    void move(int d) {
        idx = Math.max(0, Math.min(list.size() - 1, idx + d));
        invalidate();
    }

    Channel selected() { return list.isEmpty() ? null : list.get(idx); }
    List<Channel> list() { return list; }

    /** Any key press goes back to resting: the countdown only starts once the remote has been idle. */
    void restartTimer() {
        long now = System.currentTimeMillis();
        countStart = now + REST_MS;
        deadline = countStart + COUNT_MS;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (list.isEmpty()) return;
        int w = getWidth(), h = getHeight();
        fill.setShader(new LinearGradient(0, 0, 0, h, 0x00000000, 0xF2000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        pos += (idx - pos) * 0.3f;
        long now = System.currentTimeMillis();
        float small = Ui.dp(138), big = Ui.dp(212), gap = Ui.dp(176);
        float imgBottom = h - Ui.dp(78);

        int lo = Math.max(0, (int) Math.floor(pos) - 3), hi = Math.min(list.size() - 1, (int) Math.ceil(pos) + 3);
        for (int pass = 0; pass < 2; pass++) {          // neighbours first, the centre tile last so its glow overlaps
            for (int i = lo; i <= hi; i++) {
                float d = i - pos, t = Math.max(0f, 1f - Math.abs(d));
                if ((pass == 1) != (Math.abs(d) < 0.5f)) continue;
                float tw = small + (big - small) * t, ih = tw * 9 / 16;
                float cx = w / 2f + d * gap;
                if (cx + tw / 2 < 0 || cx - tw / 2 > w) continue;
                cards.draw(c, this, list.get(i), cx - tw / 2, imgBottom - ih, tw, ih, t > 0.6f, now, 0.45f + 0.55f * t);
            }
        }

        // where you are in the list, above the centre tile
        String top = (label == null ? "" : label + "  ·  ") + (idx + 1) + " of " + list.size();
        c.drawText(top, (w - head.measureText(top)) / 2, imgBottom - big * 9 / 16 * 1.09f - Ui.dp(14), head);

        String hint = "Hold OK  Favorite     ↓ Guide";
        c.drawText(hint, w - Ui.dp(56) - head.measureText(hint), h - Ui.dp(14), head);

        // countdown: a thin line that fades in once the remote has rested, then fills until the channel loads
        if (now >= countStart) {
            float f = Math.max(0, Math.min(1, (now - countStart) / (float) COUNT_MS));
            int fade = (int) (255 * Math.max(0, Math.min(1, (now - countStart) / 300f)));
            float bw = Ui.dp(120), bx = (w - bw) / 2, by = h - Ui.dp(18);
            fill.setColor((fade * 0x33 / 255) << 24 | 0xFFFFFF);
            rf.set(bx, by, bx + bw, by + Ui.dp(3));
            c.drawRoundRect(rf, Ui.dp(2), Ui.dp(2), fill);
            fill.setColor(fade << 24 | 0xFFFFFF);
            rf.right = bx + bw * f;
            c.drawRoundRect(rf, Ui.dp(2), Ui.dp(2), fill);
        }

        if (Math.abs(idx - pos) > 0.01f || now < deadline) postInvalidateOnAnimation();
    }
}
