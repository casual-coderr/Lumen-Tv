package app.lumentv;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import java.text.DateFormat;
import java.util.Date;

/** Shared drawing helpers. All layout is designed in dp on a 960x540dp canvas (1080p at 320dpi). */
final class Ui {
    static float d = 2f;
    static Typeface regular = Typeface.DEFAULT, bold = Typeface.DEFAULT_BOLD;
    private static DateFormat timeFmt;

    static void init(Context c) {
        d = c.getResources().getDisplayMetrics().density;
        try {
            // Outfit is a variable font whose default weight is Thin, too faint to read across a room.
            regular = outfit(c, 400);
            bold = outfit(c, 600);
        } catch (Exception ignored) { }
        timeFmt = android.text.format.DateFormat.getTimeFormat(c);
    }

    private static Typeface outfit(Context c, int weight) {
        return new Typeface.Builder(c.getAssets(), "Outfit.ttf")
                .setFontVariationSettings("'wght' " + weight).setWeight(weight).build();
    }

    static float dp(float v) { return v * d; }

    static TextPaint text(float sizeDp, int color, boolean isBold) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(dp(sizeDp));
        p.setColor(color);
        p.setTypeface(isBold ? bold : regular);
        return p;
    }

    static String fit(String s, TextPaint p, float width) {
        return TextUtils.ellipsize(s, p, width, TextUtils.TruncateAt.END).toString();
    }

    static synchronized String time(long t) { return timeFmt.format(new Date(t)); }
}
