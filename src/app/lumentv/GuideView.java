package app.lumentv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Minimal timeline guide: rounded program blocks over the next few hours, details for the selected one. */
final class GuideView extends View {
    private static final long HALF_HOUR = 30 * 60_000L;
    private static final long SPAN = 210 * 60_000L;   // 3.5 hours on screen

    final MainActivity a;
    private List<Channel> list = new ArrayList<>();
    private int row;
    private long selT, winStart, baseStart;
    private float scroll;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint head = Ui.text(34, 0xFFFFFFFF, true), tick = Ui.text(15, 0xB3FFFFFF, false);
    private final TextPaint chName = Ui.text(17, 0xFFFFFFFF, false), chNameOn = Ui.text(17, 0xFFFFFFFF, true);
    private final TextPaint pOff = Ui.text(16, 0xFFFFFFFF, false), pOn = Ui.text(16, 0xFF000000, true);
    private final TextPaint none = Ui.text(15, 0x80FFFFFF, false);
    private final TextPaint dTitle = Ui.text(24, 0xFFFFFFFF, true), dTime = Ui.text(16, 0xC0FFFFFF, false);
    private final TextPaint dDesc = Ui.text(16, 0xCCFFFFFF, false);

    GuideView(Context c, MainActivity a) {
        super(c);
        this.a = a;
        setFocusable(false);
    }

    void open(List<Channel> channels, Channel current) {
        list = new ArrayList<>(channels);
        row = Math.max(0, MainActivity.indexOf(list, current));
        long now = System.currentTimeMillis();
        baseStart = now / HALF_HOUR * HALF_HOUR - HALF_HOUR;
        winStart = baseStart;
        selT = now;
        scroll = Math.max(0, row - 1) * rowH();
        invalidate();
    }

    private float rowH() { return Ui.dp(58); }

    boolean onKey(int code) {
        if (list.isEmpty()) return false;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: if (row > 0) row--; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (row < list.size() - 1) row++; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: step(1); break;
            case KeyEvent.KEYCODE_DPAD_LEFT: step(-1); break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                a.tune(list.get(row), list);
                a.closeOverlay();
                return true;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO: {
                boolean on = a.store.toggleFavorite(list.get(row).url);
                a.toast(on ? "Added to Favorites" : "Removed from Favorites");
                break;
            }
            default: return false;
        }
        invalidate();
        return true;
    }

    boolean onLongOk() {
        if (list.isEmpty()) return false;
        boolean on = a.store.toggleFavorite(list.get(row).url);
        a.toast(on ? "Added to Favorites" : "Removed from Favorites");
        return true;
    }

    private List<Program> blocks(Channel c) { return a.lib.epg.blocks(c, winStart, winStart + SPAN); }

    private void step(int dir) {
        List<Program> bl = blocks(list.get(row));
        int cur = 0;
        for (int i = 0; i < bl.size(); i++) if (bl.get(i).start <= selT && selT < bl.get(i).end) cur = i;
        int next = cur + dir;
        if (next < 0) {   // walked off the left edge: slide the window back
            if (winStart > baseStart - 6 * 3600_000L) { winStart -= HALF_HOUR; selT = Math.max(winStart, bl.get(0).start - 1); }
            return;
        }
        if (next >= bl.size()) {
            if (winStart < baseStart + 30 * 3600_000L) { winStart += HALF_HOUR; selT = bl.get(cur).end; }
            return;
        }
        selT = Math.max(bl.get(next).start, winStart);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(0xF5000000);
        float left = Ui.dp(56), nameW = Ui.dp(190), tlX = left + nameW + Ui.dp(14), tlW = w - tlX - Ui.dp(56);
        float top = Ui.dp(122), rh = rowH();
        float pxPerMs = tlW / (float) SPAN;
        long now = System.currentTimeMillis();

        c.drawText("Guide", left, Ui.dp(66), head);
        for (long t = winStart; t < winStart + SPAN; t += HALF_HOUR) {
            c.drawText(Ui.time(t), tlX + (t - winStart) * pxPerMs, top - Ui.dp(14), tick);
        }

        float target = Math.max(0, row - 1) * rh;
        scroll += (target - scroll) * 0.3f;
        c.save();
        c.clipRect(0, top - Ui.dp(4), w, top + 5 * rh);
        for (int i = 0; i < list.size(); i++) {
            float y = top + i * rh - scroll;
            if (y < top - rh || y > top + 5 * rh) continue;
            Channel ch = list.get(i);
            boolean selRow = i == row;
            TextPaint np = selRow ? chNameOn : chName;
            c.drawText(Ui.fit(ch.name, np, nameW), left, y + rh / 2 + Ui.dp(2), np);
            List<Program> bl = blocks(ch);
            for (Program p : bl) {
                float x0 = tlX + (Math.max(p.start, winStart) - winStart) * pxPerMs;
                float x1 = tlX + (Math.min(p.end, winStart + SPAN) - winStart) * pxPerMs;
                if (x1 - x0 < 2) continue;
                boolean sel = selRow && p.start <= selT && selT < p.end;
                rf.set(x0 + 2, y + 4, x1 - 2, y + rh - 6);
                fill.setColor(sel ? 0xF2FFFFFF : p.title == null ? 0x0DFFFFFF : 0x1FFFFFFF);
                c.drawRoundRect(rf, Ui.dp(12), Ui.dp(12), fill);
                float avail = x1 - x0 - Ui.dp(28);
                if (avail > Ui.dp(30)) {
                    TextPaint tp = p.title == null ? none : sel ? pOn : pOff;
                    String s = p.title == null ? "No information" : p.title;
                    c.drawText(Ui.fit(s, tp, avail), x0 + Ui.dp(14), y + rh / 2 + Ui.dp(3), tp);
                }
            }
        }
        c.restore();

        if (now >= winStart && now < winStart + SPAN) {   // "now" marker
            float nx = tlX + (now - winStart) * pxPerMs;
            fill.setColor(0xCCFF453A);
            c.drawRect(nx - 1, top - Ui.dp(4), nx + 1, top + 5 * rh, fill);
        }

        // details of the selected programme
        Channel ch = list.get(row);
        Program sel = null;
        for (Program p : blocks(ch)) if (p.start <= selT && selT < p.end) sel = p;
        float dy = top + 5 * rh + Ui.dp(34);
        if (sel != null && sel.title != null) {
            c.drawText(Ui.fit(sel.title, dTitle, w - left * 2), left, dy, dTitle);
            c.drawText(ch.name + "  ·  " + Ui.time(sel.start) + " – " + Ui.time(sel.end), left, dy + Ui.dp(26), dTime);
            if (sel.desc != null && !sel.desc.isEmpty() && dy + Ui.dp(40) < h) {
                StaticLayout sl = StaticLayout.Builder.obtain(sel.desc, 0, sel.desc.length(), dDesc, (int) (w - left * 2))
                        .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
                c.save();
                c.translate(left, dy + Ui.dp(38));
                sl.draw(c);
                c.restore();
            }
        } else {
            c.drawText(ch.name, left, dy, dTitle);
            c.drawText(a.lib.epg.programmes == 0 ? "No guide loaded. Add a guide URL in Setup." : "No information for this time", left, dy + Ui.dp(26), dTime);
        }
        if (Math.abs(target - scroll) > 0.5f) postInvalidateOnAnimation();
    }
}
