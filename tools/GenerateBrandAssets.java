import java.awt.*;
import java.awt.font.GlyphVector;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Rebuilds the TV launcher banner using the app's own Outfit font. Run from the repository root. */
public final class GenerateBrandAssets {
    private static Shape mark() {
        Path2D.Float p = new Path2D.Float();
        p.moveTo(40, 0); p.lineTo(75, 0); p.quadTo(100, 0, 100, 25);
        p.lineTo(100, 45); p.quadTo(100, 70, 75, 70); p.lineTo(25, 70);
        p.quadTo(0, 70, 0, 45); p.lineTo(0, 25); p.quadTo(0, 0, 25, 0);
        p.lineTo(26, 0); p.lineTo(26, 45); p.quadTo(26, 57, 39, 57);
        p.lineTo(83, 57); p.lineTo(83, 44); p.lineTo(48, 44);
        p.quadTo(40, 44, 40, 36); p.lineTo(40, 0); p.closePath();
        return p;
    }

    private static void banner(Font font, int scale, String destination) throws Exception {
        BufferedImage image = new BufferedImage(320 * scale, 180 * scale, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(new Color(0x090909)); g.fillRect(0, 0, 320, 180);
        g.setColor(Color.WHITE);
        GlyphVector text = font.deriveFont(Font.BOLD, 46f).createGlyphVector(g.getFontRenderContext(), "Lumen");
        // Java loads the bundled variable font at its default weight; expand the
        // outline slightly so the wordmark stays clear on a distant TV screen.
        Area letters = new Area(text.getOutline());
        letters.add(new Area(new BasicStroke(1.6f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND).createStrokedShape(text.getOutline())));
        Rectangle2D bounds = letters.getBounds2D();
        GlyphVector descriptor = font.deriveFont(Font.PLAIN, 18f)
            .createGlyphVector(g.getFontRenderContext(), "IPTV");
        // Space the descriptor explicitly while keeping it as vector outlines.
        Area subtitle = new Area();
        for (int i = 0; i < descriptor.getNumGlyphs(); i++) {
            subtitle.add(new Area(AffineTransform.getTranslateInstance(i * 2.5, 0)
                .createTransformedShape(descriptor.getGlyphOutline(i))));
        }
        subtitle.add(new Area(new BasicStroke(.6f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND).createStrokedShape(subtitle)));
        Rectangle2D subtitleBounds = subtitle.getBounds2D();
        double textHeight = bounds.getHeight() + 8 + subtitleBounds.getHeight();
        double textTop = (180 - textHeight) / 2;
        double symbolWidth = 65, symbolHeight = 45.5, gap = 19;
        double left = (320 - symbolWidth - gap - bounds.getWidth()) / 2;
        AffineTransform symbol = AffineTransform.getTranslateInstance(left, (180 - symbolHeight) / 2);
        symbol.scale(.65, .65); g.fill(symbol.createTransformedShape(mark()));
        AffineTransform word = AffineTransform.getTranslateInstance(
            left + symbolWidth + gap - bounds.getX(), textTop - bounds.getY());
        g.fill(word.createTransformedShape(letters));
        AffineTransform label = AffineTransform.getTranslateInstance(
            left + symbolWidth + gap + bounds.getWidth() / 2 - subtitleBounds.getCenterX(),
            textTop + bounds.getHeight() + 8 - subtitleBounds.getY());
        g.fill(label.createTransformedShape(subtitle));
        g.dispose();
        File file = new File(destination); file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
    }

    public static void main(String[] args) throws Exception {
        Font font = Font.createFont(Font.TRUETYPE_FONT, new File("assets/Outfit.ttf"));
        banner(font, 1, "res/drawable-nodpi/banner_lumen.png");
    }
}
