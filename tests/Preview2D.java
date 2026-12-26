import dev.vexx.client.gui.Renderer;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Java2D implementation of the GUI Renderer for tests and preview images. Also records what was drawn. */
public class Preview2D implements Renderer {
    public record Txt(String s, float x, float y) {}
    public record Grad(float x, float y, float w, float h, int c1, int c2, boolean horizontal) {}

    public final BufferedImage img;
    final Graphics2D g;
    final Map<String, BufferedImage> images = new HashMap<>();
    final Deque<Shape> clips = new ArrayDeque<>();
    public final List<Txt> texts = new ArrayList<>();
    public final List<Grad> grads = new ArrayList<>();

    public Preview2D(int w, int h, String logoPath) throws Exception {
        img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        if (logoPath != null && new File(logoPath).exists()) {
            images.put("logo", ImageIO.read(new File(logoPath)));
            File mark = new File(new File(logoPath).getParentFile(), "mark.png");
            if (mark.exists()) images.put("mark", ImageIO.read(mark));
        }
    }

    public void clearFrame() { texts.clear(); grads.clear(); }

    public void backdrop() {
        g.setColor(new Color(0x14141a));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(new Color(0x1b1b24));
        for (int x = 0; x < img.getWidth(); x += 32) g.drawLine(x, 0, x, img.getHeight());
        for (int y = 0; y < img.getHeight(); y += 32) g.drawLine(0, y, img.getWidth(), y);
    }

    private Font font(float scale) { return new Font(Font.SANS_SERIF, Font.PLAIN, 1).deriveFont(13f * scale); }
    private Color c(int argb) { return new Color(argb, true); }

    @Override public void fillRoundRect(float x, float y, float w, float h, float r, int col) {
        g.setColor(c(col)); g.fill(new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2));
    }
    @Override public void strokeRoundRect(float x, float y, float w, float h, float r, float t, int col) {
        g.setColor(c(col)); g.setStroke(new BasicStroke(t));
        g.draw(new RoundRectangle2D.Float(x + t / 2, y + t / 2, w - t, h - t, r * 2, r * 2));
    }
    @Override public void fillQuad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int col) {
        Path2D.Float p = new Path2D.Float();
        p.moveTo(x1, y1); p.lineTo(x2, y2); p.lineTo(x3, y3); p.lineTo(x4, y4); p.closePath();
        g.setColor(c(col)); g.fill(p);
    }
    @Override public void drawLine(float x1, float y1, float x2, float y2, float t, int col) {
        g.setColor(c(col)); g.setStroke(new BasicStroke(t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(x1, y1, x2, y2));
    }
    @Override public void fillGradientH(float x, float y, float w, float h, int l, int rr) {
        grads.add(new Grad(x, y, w, h, l, rr, true));
        g.setPaint(new GradientPaint(x, y, c(l), x + w, y, c(rr))); g.fill(new Rectangle2D.Float(x, y, w, h));
    }
    @Override public void fillGradientV(float x, float y, float w, float h, int t, int b) {
        grads.add(new Grad(x, y, w, h, t, b, false));
        g.setPaint(new GradientPaint(x, y, c(t), x, y + h, c(b))); g.fill(new Rectangle2D.Float(x, y, w, h));
    }
    @Override public void drawText(String t, float x, float y, int col, float sc) {
        texts.add(new Txt(t, x, y));
        g.setFont(font(sc)); g.setColor(c(col));
        g.drawString(t, x, y + g.getFontMetrics().getAscent());
    }
    @Override public float textWidth(String t, float sc) { return (float) font(sc).getStringBounds(t, g.getFontRenderContext()).getWidth(); }
    @Override public float lineHeight(float sc) { g.setFont(font(sc)); return g.getFontMetrics().getHeight(); }
    @Override public void drawImage(String id, float x, float y, float w, float h, float a) {
        BufferedImage i = images.get(id); if (i == null) return;
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0, Math.min(1, a))));
        g.drawImage(i, Math.round(x), Math.round(y), Math.round(w), Math.round(h), null);
        g.setComposite(old);
    }
    @Override public void pushClip(float x, float y, float w, float h) {
        clips.push(g.getClip() == null ? new Rectangle(0, 0, img.getWidth(), img.getHeight()) : g.getClip());
        g.clip(new Rectangle2D.Float(x, y, w, h));
    }
    @Override public void popClip() { g.setClip(clips.pop()); }

    public void save(String path) throws Exception { ImageIO.write(img, "png", new File(path)); }
    public Txt find(String text) { for (Txt t : texts) if (t.s().equals(text)) return t; throw new NoSuchElementException("no text drawn: " + text); }
}
