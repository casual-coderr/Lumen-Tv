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

/** tvOS-style home: a tab bar of categories on top, a grid of channel cards below. Drawn by hand, D-pad driven. */
final class BrowseView extends View {
    static final String SEARCH = "Search", FAV = "Favorites", REC = "Recent", ALL = "All Channels", SET = "Setup";
    private static final int COLS = 4;

    final MainActivity a;
    final List<String> cats = new ArrayList<>();
    final List<Channel> shown = new ArrayList<>();
    int catIdx, chIdx, zone;           // zone 0 = tab bar, 1 = grid
    private float scroll, tabScroll;

    private final Cards cards;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint tabOn = Ui.text(19, 0xFF000000, true), tabSel = Ui.text(19, 0xFFFFFFFF, true), tabOff = Ui.text(19, 0xC0FFFFFF, false);
    private final TextPaint empty = Ui.text(19, 0xB3FFFFFF, false), hint = Ui.text(14, 0x99FFFFFF, false), count = Ui.text(14, 0x99FFFFFF, false);

    BrowseView(Context c, MainActivity a) {
        super(c);
        this.a = a;
        cards = new Cards(a);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Ui.dp(2));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        setFocusable(false);
    }

    /** Rebuilds categories after the playlist changes, keeping the selected one where possible. */
    void reload() {
        String keep = cats.isEmpty() ? null : cats.get(catIdx);
        cats.clear();
        cats.add(SEARCH);
        cats.add(FAV);
        cats.add(REC);
        cats.add(ALL);
        cats.addAll(a.lib.groups);
        cats.add(SET);
        int i = keep == null ? -1 : cats.indexOf(keep);
        catIdx = i >= 0 ? i : (a.store.recents().isEmpty() ? cats.indexOf(ALL) : cats.indexOf(REC));
        rebuildShown();
        if (shown.isEmpty() && cats.get(catIdx).equals(REC)) { catIdx = cats.indexOf(ALL); rebuildShown(); }
        invalidate();
    }

    /** Called each time the overlay opens: jump to the playing channel. */
    void onShow() {
        rebuildShown();
        zone = shown.isEmpty() ? 0 : 1;
        int i = MainActivity.indexOf(shown, a.current);
        if (i < 0 && a.current != null) {   // current channel isn't in this category: fall back to All
            catIdx = Math.max(0, cats.indexOf(ALL));
            rebuildShown();
            zone = shown.isEmpty() ? 0 : 1;
            i = MainActivity.indexOf(shown, a.current);
        }
        chIdx = Math.max(0, i);
        scroll = targetScroll();
        invalidate();
    }

    private void rebuildShown() {
        shown.clear();
        chIdx = 0;
        scroll = 0;
        if (cats.isEmpty()) return;
        String cat = cats.get(catIdx);
        List<Channel> all = a.lib.channels;
        if (cat.equals(ALL)) shown.addAll(all);
        else if (cat.equals(FAV)) {
            for (Channel c : all) if (a.store.isFavorite(c.url)) shown.add(c);
        } else if (cat.equals(REC)) {
            for (String u : a.store.recents()) for (Channel c : all) if (c.url.equals(u)) { shown.add(c); break; }
        } else if (!cat.equals(SET) && !cat.equals(SEARCH)) {
            for (Channel c : all) if ((c.groups != null && c.groups.contains(cat)) || c.group.equals(cat) || (c.tags != null && c.tags.contains(cat))) shown.add(c);
        }
    }

    boolean onKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (zone == 0) { if (catIdx > 0) { catIdx--; rebuildShown(); } }
                else if (chIdx % COLS > 0) chIdx--;
                else zone = 0;   // off the left edge: jump to the category bar from anywhere in a long list
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (zone == 0) { if (catIdx < cats.size() - 1) { catIdx++; rebuildShown(); } }
                else if (chIdx % COLS < COLS - 1 && chIdx < shown.size() - 1) chIdx++;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (zone == 1) { if (chIdx >= COLS) chIdx -= COLS; else zone = 0; }
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (zone == 0) { if (!shown.isEmpty()) zone = 1; }
                else if ((chIdx / COLS + 1) * COLS < shown.size()) chIdx = Math.min(shown.size() - 1, chIdx + COLS);
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (zone == 0) {
                    String cat = cats.get(catIdx);
                    if (cat.equals(SEARCH)) a.openSearch();
                    else if (cat.equals(SET)) a.openSettings();
                    else if (!shown.isEmpty()) zone = 1;
                } else if (!shown.isEmpty()) {
                    a.playName = cats.get(catIdx);
                    a.tune(shown.get(chIdx), shown);
                    a.closeOverlay();
                }
                break;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN:   // page through a long list, 3 rows at a time
                if (zone == 1 && !shown.isEmpty()) chIdx = Math.min(shown.size() - 1, chIdx + 3 * COLS);
                break;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_PAGE_UP:
                if (zone == 1) chIdx = Math.max(0, chIdx - 3 * COLS);
                break;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO:
                toggleFavorite();
                break;
            case KeyEvent.KEYCODE_GUIDE:
                a.openGuide(shown.isEmpty() ? a.lib.channels : shown);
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
        if (zone != 1 || shown.isEmpty()) return;
        boolean on = a.store.toggleFavorite(shown.get(chIdx).url);
        a.toast(on ? "Added to Favorites" : "Removed from Favorites");
        if (cats.get(catIdx).equals(FAV) && !on) {
            int k = chIdx;
            rebuildShown();
            chIdx = Math.min(k, Math.max(0, shown.size() - 1));
            scroll = targetScroll();
            if (shown.isEmpty()) zone = 0;
        }
    }

    private static float dp(float v) { return Ui.dp(v); }

    private float cardW() { return (getWidth() - dp(56) * 2 - dp(22) * (COLS - 1)) / COLS; }
    private float rowH() { return cardW() * 9 / 16 + dp(Cards.TEXT_H + 22); }
    private float targetScroll() { return Math.max(0, chIdx / COLS - 1) * rowH(); }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(0xF7000000);
        drawTabs(c, w);

        String cat = cats.isEmpty() ? "" : cats.get(catIdx);
        float top = dp(112);
        if (shown.isEmpty()) {
            String msg = cat.equals(FAV) ? "Hold OK on any channel to add it to Favorites"
                    : cat.equals(REC) ? "Channels you watch will show up here"
                    : cat.equals(SEARCH) ? "Press OK to search channels by name"
                    : cat.equals(SET) ? "Press OK to set up your playlist"
                    : a.lib.channels.isEmpty() ? "No channels yet. Open Setup." : "Nothing here";
            c.drawText(msg, (w - empty.measureText(msg)) / 2, h / 2f, empty);
            return;
        }

        float cw = cardW(), ih = cw * 9 / 16, rh = rowH(), left = dp(56);
        float target = targetScroll();
        scroll += (target - scroll) * 0.3f;
        long now = System.currentTimeMillis();
        c.save();
        c.clipRect(0, top - dp(14), w, h);
        int focused = zone == 1 ? chIdx : -1;
        for (int i = 0; i < shown.size(); i++) {
            float y = top + (i / COLS) * rh - scroll;
            if (y < top - rh || y > h) continue;
            if (i == focused) continue;   // drawn last so its glow sits on top
            cards.draw(c, this, shown.get(i), left + (i % COLS) * (cw + dp(22)), y, cw, ih, false, now);
        }
        if (focused >= 0) {
            float y = top + (focused / COLS) * rh - scroll;
            cards.draw(c, this, shown.get(focused), left + (focused % COLS) * (cw + dp(22)), y, cw, ih, true, now);
        }
        c.restore();

        if (zone == 1) {
            fill.setShader(new android.graphics.LinearGradient(0, h - dp(60), 0, h, 0x00000000, 0xFF000000, android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(0, h - dp(60), w, h, fill);
            fill.setShader(null);
            String hnt = "OK  Play     Hold OK  Favorite     Left or Back  Categories";
            c.drawText(hnt, (w - hint.measureText(hnt)) / 2, h - dp(14), hint);
        }
        if (Math.abs(target - scroll) > 0.5f) postInvalidateOnAnimation();
    }

    private void drawTabs(Canvas c, int w) {
        float cy = dp(54), padX = dp(20), gap = dp(8), ph = dp(38);
        int n = cats.size();
        float[] tw = new float[n];
        float total = 0;
        for (int i = 0; i < n; i++) {
            tw[i] = (i == 0 ? dp(26) : 0) + tabSel.measureText(cats.get(i)) + padX * 2;
            total += tw[i] + (i > 0 ? gap : 0);
        }
        float avail = w - dp(80);
        float start = total <= avail ? (w - total) / 2 : dp(40);
        float selX = start;
        for (int i = 0; i < catIdx; i++) selX += tw[i] + gap;
        float tgt = total <= avail ? 0 : Math.max(0, Math.min(total - avail, selX - dp(40) + tw[catIdx] / 2 - avail / 2));
        tabScroll += (tgt - tabScroll) * 0.3f;

        float x = start - tabScroll;
        for (int i = 0; i < n; i++) {
            boolean sel = i == catIdx;
            if (sel) {
                fill.setColor(zone == 0 ? 0xFFFFFFFF : 0x33FFFFFF);
                rf.set(x, cy - ph / 2, x + tw[i], cy + ph / 2);
                c.drawRoundRect(rf, ph / 2, ph / 2, fill);
            }
            TextPaint p = sel ? (zone == 0 ? tabOn : tabSel) : tabOff;
            float tx = x + padX;
            if (i == 0) {   // magnifier icon
                stroke.setColor(p.getColor());
                float ix = x + padX + dp(7), iy = cy - dp(2);
                c.drawCircle(ix, iy, dp(6), stroke);
                c.drawLine(ix + dp(4.5f), iy + dp(4.5f), ix + dp(9), iy + dp(9), stroke);
                tx += dp(26);
            }
            c.drawText(cats.get(i), tx, cy + dp(7), p);
            x += tw[i] + gap;
        }
        if (!shown.isEmpty() && zone == 1) {
            String n2 = cats.get(catIdx) + "  ·  " + shown.size();
            c.drawText(n2, dp(56), dp(96), count);
        }
        if (Math.abs(tgt - tabScroll) > 0.5f) postInvalidateOnAnimation();
    }
}
