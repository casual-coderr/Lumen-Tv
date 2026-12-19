package app.lumentv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Channel search: on-screen keyboard on the left, live results as cards on the right. */
final class SearchView extends View {
    private static final int KB_COLS = 6, RES_COLS = 3;
    private static final String KEYS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final String[] SPECIAL = {"Space", "Delete", "Clear"};

    final MainActivity a;
    private final Cards cards;
    private final StringBuilder query = new StringBuilder();
    private final List<Channel> results = new ArrayList<>();
    private int zone, kbIdx, resIdx;   // zone 0 = keyboard, 1 = results; kbIdx 0..35 letters/digits, 36..38 specials
    private float scroll;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint q = Ui.text(24, 0xFFFFFFFF, false), ph = Ui.text(24, 0x99FFFFFF, false);
    private final TextPaint keyOff = Ui.text(19, 0xFFFFFFFF, false), keyOn = Ui.text(19, 0xFF000000, true);
    private final TextPaint spOff = Ui.text(16, 0xCCFFFFFF, false), spOn = Ui.text(16, 0xFF000000, true);
    private final TextPaint info = Ui.text(17, 0xB3FFFFFF, false);

    SearchView(Context c, MainActivity a) {
        super(c);
        this.a = a;
        cards = new Cards(a);
        setFocusable(false);
    }

    void open() {
        query.setLength(0);
        zone = 0;
        kbIdx = 0;
        resIdx = 0;
        scroll = 0;
        refilter();
        invalidate();
    }

    private void refilter() {
        results.clear();
        String[] tok = query.toString().toLowerCase(Locale.ROOT).trim().split("\\s+");
        if (query.toString().trim().isEmpty()) { resIdx = 0; return; }
        for (Channel ch : a.lib.channels) {
            String n = ch.name.toLowerCase(Locale.ROOT);
            boolean ok = true;
            for (String t : tok) if (!n.contains(t)) { ok = false; break; }
            if (ok) results.add(ch);
            if (results.size() >= 90) break;
        }
        resIdx = 0;
        scroll = 0;
    }

    private void press(int idx) {
        if (idx < KEYS.length()) query.append(KEYS.charAt(idx));
        else if (idx == 36) { if (query.length() > 0 && query.charAt(query.length() - 1) != ' ') query.append(' '); }
        else if (idx == 37) { if (query.length() > 0) query.setLength(query.length() - 1); }
        else query.setLength(0);
        refilter();
    }

    private static int kbCol(int idx) { return idx >= 36 ? (idx - 36) * 2 : idx % KB_COLS; }
    private static int kbRow(int idx) { return idx >= 36 ? 6 : idx / KB_COLS; }
    private static int kbAt(int row, int col) { return row == 6 ? 36 + Math.min(2, col / 2) : row * KB_COLS + col; }

    boolean onKey(int code) {
        if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) { query.append((char) ('a' + code - KeyEvent.KEYCODE_A)); refilter(); invalidate(); return true; }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { query.append((char) ('0' + code - KeyEvent.KEYCODE_0)); refilter(); invalidate(); return true; }
        if (code == KeyEvent.KEYCODE_SPACE) { press(36); invalidate(); return true; }
        if (code == KeyEvent.KEYCODE_DEL) { press(37); invalidate(); return true; }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (zone == 1) { if (resIdx % RES_COLS > 0) resIdx--; else zone = 0; }
                else if (kbCol(kbIdx) > 0) kbIdx = kbAt(kbRow(kbIdx), kbCol(kbIdx) - (kbIdx >= 36 ? 2 : 1));
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (zone == 1) { if (resIdx % RES_COLS < RES_COLS - 1 && resIdx < results.size() - 1) resIdx++; }
                else if (kbCol(kbIdx) < KB_COLS - 1 && !(kbIdx >= 36 && kbIdx == 38)) kbIdx = kbAt(kbRow(kbIdx), kbCol(kbIdx) + (kbIdx >= 36 ? 2 : 1));
                else if (!results.isEmpty()) zone = 1;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (zone == 1) { if (resIdx >= RES_COLS) resIdx -= RES_COLS; }
                else if (kbRow(kbIdx) > 0) kbIdx = kbAt(kbRow(kbIdx) - 1, kbCol(kbIdx));
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (zone == 1) { if ((resIdx / RES_COLS + 1) * RES_COLS < results.size()) resIdx = Math.min(results.size() - 1, resIdx + RES_COLS); }
                else if (kbRow(kbIdx) < 6) kbIdx = kbAt(kbRow(kbIdx) + 1, kbCol(kbIdx));
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (zone == 0) press(kbIdx);
                else if (!results.isEmpty()) { a.playName = "Search"; a.tune(results.get(resIdx), new ArrayList<>(results)); a.closeOverlay(); }
                break;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO:
                toggleFavorite();
                break;
            default:
                return false;
        }
        invalidate();
        return true;
    }

    boolean onLongOk() {
        if (zone != 1) return false;
        toggleFavorite();
        invalidate();
        return true;
    }

    private void toggleFavorite() {
        if (zone != 1 || results.isEmpty()) return;
        boolean on = a.store.toggleFavorite(results.get(resIdx).url);
        a.toast(on ? "Added to Favorites" : "Removed from Favorites");
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(0xF7000000);
        float left = Ui.dp(56), tile = Ui.dp(44), gap = Ui.dp(6), kbW = KB_COLS * tile + (KB_COLS - 1) * gap;

        // query field
        fill.setColor(0xFF1C1C1E);
        rf.set(left, Ui.dp(40), left + kbW, Ui.dp(94));
        c.drawRoundRect(rf, Ui.dp(16), Ui.dp(16), fill);
        if (query.length() == 0) c.drawText("Search channels", left + Ui.dp(18), Ui.dp(76), ph);
        else c.drawText(Ui.fit(query.toString(), q, kbW - Ui.dp(36)), left + Ui.dp(18), Ui.dp(76), q);

        // keyboard
        float ky = Ui.dp(114);
        for (int i = 0; i < 39; i++) {
            boolean sp = i >= 36;
            int row = kbRow(i), col = kbCol(i);
            float x = left + col * (tile + gap), y = ky + row * (tile + gap), tw = sp ? tile * 2 + gap : tile;
            boolean sel = zone == 0 && i == kbIdx;
            fill.setColor(sel ? 0xFFFFFFFF : 0xFF1C1C1E);
            rf.set(x, y, x + tw, y + tile);
            c.drawRoundRect(rf, Ui.dp(12), Ui.dp(12), fill);
            String t = sp ? SPECIAL[i - 36] : String.valueOf(KEYS.charAt(i)).toUpperCase();
            TextPaint p = sp ? (sel ? spOn : spOff) : (sel ? keyOn : keyOff);
            c.drawText(t, x + (tw - p.measureText(t)) / 2, y + tile / 2 + Ui.dp(7), p);
        }

        // results
        float rx = left + kbW + Ui.dp(40), rw = w - rx - Ui.dp(56);
        float cw = (rw - (RES_COLS - 1) * Ui.dp(18)) / RES_COLS, ih = cw * 9 / 16, rh = ih + Ui.dp(Cards.TEXT_H + 22);
        if (results.isEmpty()) {
            String m = query.length() == 0 ? "Type to find a channel" : "No channels match";
            c.drawText(m, rx, Ui.dp(76), info);
            return;
        }
        c.drawText(results.size() + (results.size() == 1 ? " channel" : " channels"), rx, Ui.dp(76), info);
        float top = Ui.dp(112), target = Math.max(0, resIdx / RES_COLS - 1) * rh;
        scroll += (target - scroll) * 0.3f;
        long now = System.currentTimeMillis();
        c.save();
        c.clipRect(rx - Ui.dp(32), top - Ui.dp(24), w, h);
        for (int i = 0; i < results.size(); i++) {
            float y = top + (i / RES_COLS) * rh - scroll;
            if (y < top - rh || y > h) continue;
            if (zone == 1 && i == resIdx) continue;
            cards.draw(c, this, results.get(i), rx + (i % RES_COLS) * (cw + Ui.dp(18)), y, cw, ih, false, now);
        }
        if (zone == 1) {
            float y = top + (resIdx / RES_COLS) * rh - scroll;
            cards.draw(c, this, results.get(resIdx), rx + (resIdx % RES_COLS) * (cw + Ui.dp(18)), y, cw, ih, true, now);
        }
        c.restore();
        if (Math.abs(target - scroll) > 0.5f) postInvalidateOnAnimation();
    }
}
