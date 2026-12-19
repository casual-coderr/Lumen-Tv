package app.lumentv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.View;

/** Setup screen: shows the address to open on a phone, the current status, and a couple of actions. */
final class SetupView extends View {
    private static final String[] ACTIONS = {"Refresh now", "Remove playlist"};
    final MainActivity a;
    private int sel;
    private boolean confirmRemove;
    private String qrFor = "";
    private boolean[][] qr;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final TextPaint head = Ui.text(34, 0xFFFFFFFF, true), body = Ui.text(19, 0xCCFFFFFF, false);
    private final TextPaint url = Ui.text(40, 0xFFFFFFFF, true), stat = Ui.text(17, 0xB3FFFFFF, false);
    private final TextPaint on = Ui.text(20, 0xFF000000, true), off = Ui.text(20, 0xFFFFFFFF, false);

    SetupView(Context c, MainActivity a) {
        super(c);
        this.a = a;
        setFocusable(false);
    }

    /** Called each time the screen opens. */
    void open() {
        sel = 0;
        confirmRemove = false;
        invalidate();
    }

    boolean onKey(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: if (sel > 0) sel--; confirmRemove = false; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (sel < ACTIONS.length - 1) sel++; confirmRemove = false; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (sel == 0) { a.lib.refresh(); a.toast("Refreshing…"); }
                else if (!confirmRemove) confirmRemove = true;
                else {
                    confirmRemove = false;
                    a.store.setSources("", "");
                    a.lib.clear();
                    a.toast("Playlist removed");
                }
                break;
            default: return false;
        }
        invalidate();
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth();
        c.drawColor(0xF5000000);
        float left = Ui.dp(56);
        c.drawText("Setup", left, Ui.dp(66), head);
        c.drawText("On your phone, open this address and send your playlist.", left, Ui.dp(130), body);
        String addr = a.web.address();
        c.drawText(addr == null ? "Connect the TV to your network" : addr, left, Ui.dp(190), url);
        if (addr != null) {
            c.drawText("Code  " + a.web.code(), left, Ui.dp(232), head);
            drawQr(c, addr + "/?k=" + a.web.code(), w - Ui.dp(56 + 200), Ui.dp(290), Ui.dp(200));
        }
        c.drawText("Playlist URLs (.m3u), an optional guide URL (XMLTV), or a pasted playlist.", left, Ui.dp(268), body);

        String s = a.lib.status.isEmpty() ? a.lib.summary() : a.lib.status;
        c.drawText(Ui.fit(s, stat, Ui.dp(580)), left, Ui.dp(300), stat);

        for (int i = 0; i < ACTIONS.length; i++) {
            float y = Ui.dp(326) + i * Ui.dp(58);
            boolean f = i == sel;
            fill.setColor(f ? 0xF2FFFFFF : 0x1FFFFFFF);
            rf.set(left, y, left + Ui.dp(300), y + Ui.dp(48));
            c.drawRoundRect(rf, Ui.dp(14), Ui.dp(14), fill);
            TextPaint p = f ? on : off;
            c.drawText(i == 1 && confirmRemove ? "Press OK again to remove" : ACTIONS[i], left + Ui.dp(22), y + Ui.dp(31), p);
        }
        c.drawText("Back to close", left, getHeight() - Ui.dp(36), stat);
    }

    /** A scannable code (dark on white, with its quiet zone) that opens the setup page with the code filled in. */
    private void drawQr(Canvas c, String text, float x, float y, float size) {
        if (!text.equals(qrFor)) { qrFor = text; qr = QrCode.encode(text); }
        if (qr == null) return;
        fill.setColor(0xFFFFFFFF);
        c.drawRect(x, y, x + size, y + size, fill);
        float m = size / (qr.length + 8);
        fill.setColor(0xFF000000);
        for (int r = 0; r < qr.length; r++)
            for (int k = 0; k < qr.length; k++)
                if (qr[r][k]) c.drawRect(x + (k + 4) * m, y + (r + 4) * m, x + (k + 5) * m, y + (r + 5) * m, fill);
        c.drawText("Or scan with your phone", x, y + size + Ui.dp(28), stat);
    }
}
