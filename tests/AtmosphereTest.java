import dev.vexx.client.modules.visuals.AuraRings;
import dev.vexx.client.modules.visuals.SkyAtmosphere;
import dev.vexx.client.visual.SkyScape;
import dev.vexx.client.visual.SoftQuad;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import javax.imageio.ImageIO;

/** The layered sky and the aura rings: sane geometry, visible layers, honest settings. Also writes a preview sheet. */
public class AtmosphereTest {
    static int fails = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + n); if (!ok) fails++; }

    static SkyScape.Params p(String look, long ticks, boolean clouds, boolean stars, float glow) {
        return new SkyScape.Params(look, ticks, 3.0, clouds, 0.45f, 0.85f, 1f, stars, 0.7f, true, true, glow, 0.8f);
    }

    static double ink(List<SoftQuad> q) {
        double s = 0;
        for (SoftQuad f : q) for (int c : f.argb()) s += c >>> 24;
        return s;
    }

    public static void main(String[] args) throws Exception {
        check("sun is up at noon and down at midnight", SkyScape.sunDirection(6000)[1] > 0.99 && SkyScape.sunDirection(18000)[1] < -0.99);
        check("sun sets in the west", SkyScape.sunDirection(12000)[0] < -0.9);
        check("nothing is drawn with every layer off", SkyScape.build(p("Natural", 6000, false, false, 0f), 48, 14).isEmpty());
        check("clouds draw at noon", ink(SkyScape.build(p("Natural", 6000, true, false, 0f), 48, 14)) > 10000);
        check("stars only at night", SkyScape.build(p("Natural", 6000, false, true, 0f), 48, 14).isEmpty()
                && SkyScape.build(p("Natural", 18000, false, true, 0f), 48, 14).size() > 300);
        check("glow draws at sunset", ink(SkyScape.build(p("Natural", 12000, false, false, 1f), 48, 14)) > 2000);
        for (String look : new String[]{"Aurora", "Nebula"})
            check(look + " adds its own layer", ink(SkyScape.build(p(look, 18000, false, false, 0f), 48, 14)) > 5000);
        boolean finite = true, unit = true;
        for (String look : SkyScape.LOOKS)
            for (SoftQuad f : SkyScape.build(p(look, 18000, true, true, 1f), 96, 28))
                for (double[] v : f.v()) {
                    double len = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
                    finite &= Double.isFinite(len);
                    unit &= len > 0.9 && len < 1.02;
                }
        check("every corner is finite and on the dome", finite && unit);

        SkyAtmosphere a = new SkyAtmosphere();
        int with = a.dome(6000, 1000).size();
        check("the dome is cached between frames", a.dome(6000, 1010) == a.dome(6000, 1020));
        a.clouds.set(false);
        // rebuilt off the calling thread, so it arrives a moment later rather than stalling this frame
        int after = a.dome(6000, 1030).size();
        for (int i = 0; i < 400 && after >= with; i++) {
            try { Thread.sleep(5); } catch (InterruptedException e) { throw new RuntimeException(e); }
            after = a.dome(6000, 1031).size();
        }
        check("turning a setting off takes effect within moments", after < with);
        a.clouds.set(true);
        long t0 = System.nanoTime();
        for (int i = 0; i < 40; i++) a.dome(18000, 5000 + i * 60L);
        double ms = (System.nanoTime() - t0) / 40e6;
        System.out.println("info: one dome rebuild takes " + String.format("%.2f", ms) + " ms");
        check("asking for the dome never stalls a frame (under 3 ms once warm)", ms < 3);
        check("three aura styles make geometry", new AuraRings().previewItems().stream()
                .allMatch(i -> !new AuraRings().rings(i.id(), 0, 0, 0, 1).isEmpty()));

        hitsAndEmotes();
        looksDiffer();

        sheet(args.length > 0 ? args[0] : "docs");
        if (fails > 0) System.exit(1);
    }

    static void hitsAndEmotes() {
        var h = new dev.vexx.client.modules.visuals.HitEffects();
        h.hit(1, 2, 3);
        check("hits are ignored while Hit Effects is off", h.live() == 0);
        h.setEnabled(true);
        for (int i = 0; i < 40; i++) h.hit(i, 2, 3);
        check("hit effects are capped", h.live() == 12);
        h.setEnabled(false);
        check("turning Hit Effects off clears them", h.live() == 0);
        java.util.Set<Integer> sizes = new java.util.HashSet<>();
        boolean sane = true;
        for (String st : dev.vexx.client.modules.visuals.HitEffects.STYLES) {
            var faces = dev.vexx.client.modules.visuals.HitEffects.shape(st, 0.3f, 5);
            sizes.add(faces.size());
            double end = 0;
            for (double[][] f : faces) for (double[] v : f) sane &= Double.isFinite(v[0]) && Double.isFinite(v[1]) && Math.hypot(v[0], v[1]) < 2;
            for (double[][] f : dev.vexx.client.modules.visuals.HitEffects.shape(st, 1f, 5)) for (double[] v : f) end = Math.max(end, v[2]);
            check(st + " draws something and has faded out at the end", !faces.isEmpty() && end < 1e-6);
        }
        check("the four hit styles are different shapes", sizes.size() == 4 && sane);

        var e = new dev.vexx.client.modules.visuals.Emotes();
        check("no emote weight while off", e.weight(1000, false) == 0f && e.weight(1100, false) == 0f);
        e.setEnabled(true);
        float w1 = e.weight(1150, false), w2 = 0;
        for (int i = 1; i <= 60; i++) w2 = e.weight(1150 + i * 30L, false);
        check("the emote eases in", w1 > 0 && w1 < 0.9f && w2 == 1f);
        for (int i = 1; i <= 60; i++) w2 = e.weight(3000 + i * 30L, true);
        check("the emote stands down while moving", w2 == 0f);
        e.stopWhenMoving.set(false);
        for (int i = 1; i <= 60; i++) w2 = e.weight(6000 + i * 30L, true);
        check("...unless that setting is off", w2 == 1f);
        java.util.Set<String> poses = new java.util.HashSet<>();
        for (String n : dev.vexx.client.visual.EmotePose.NAMES) poses.add(dev.vexx.client.visual.EmotePose.at(n, 0.4).toString());
        check("five different emote poses", poses.size() == 5);
    }

    /** Every look must be clearly its own at the same time of day. */
    static void looksDiffer() {
        String[] looks = SkyScape.LOOKS;
        double[][] mean = new double[looks.length][4];
        for (int n = 0; n < looks.length; n++) {
            double wsum = 0;
            for (SoftQuad q : SkyScape.build(p(looks[n], 18000, true, true, 0.7f), 96, 28))
                for (int c : q.argb()) {
                    double al = (c >>> 24) / 255.0;
                    mean[n][0] += ((c >> 16) & 255) * al;
                    mean[n][1] += ((c >> 8) & 255) * al;
                    mean[n][2] += (c & 255) * al;
                    mean[n][3] += al;
                    wsum++;
                }
            for (int k = 0; k < 4; k++) mean[n][k] /= Math.max(1, wsum);
        }
        for (int i = 0; i < looks.length; i++) for (int j = i + 1; j < looks.length; j++) {
            double d = 0;
            for (int k = 0; k < 3; k++) d += Math.abs(mean[i][k] - mean[j][k]);
            d += Math.abs(mean[i][3] - mean[j][3]) * 255;
            check(looks[i] + " and " + looks[j] + " differ at midnight (" + String.format("%.1f", d) + ")", d > 3);
        }
    }

    /** Smoothly shaded triangle, blended over the picture, the way the game's GPU does it. */
    static void triangle(BufferedImage img, double[][] s, int[] c, int i, int j, int k) {
        double[] a = s[i], b = s[j], d = s[k];
        double area = (b[0] - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (b[1] - a[1]);
        if (Math.abs(area) < 1e-9) return;
        int x0 = (int) Math.max(0, Math.floor(Math.min(a[0], Math.min(b[0], d[0])))), x1 = (int) Math.min(img.getWidth() - 1, Math.ceil(Math.max(a[0], Math.max(b[0], d[0]))));
        int y0 = (int) Math.max(0, Math.floor(Math.min(a[1], Math.min(b[1], d[1])))), y1 = (int) Math.min(img.getHeight() - 1, Math.ceil(Math.max(a[1], Math.max(b[1], d[1]))));
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            double px = x + 0.5, py = y + 0.5;
            double wb = ((px - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (py - a[1])) / area;
            double wd = ((b[0] - a[0]) * (py - a[1]) - (px - a[0]) * (b[1] - a[1])) / area;
            double wa = 1 - wb - wd;
            if (wa < 0 || wb < 0 || wd < 0) continue;
            double al = (wa * (c[i] >>> 24) + wb * (c[j] >>> 24) + wd * (c[k] >>> 24)) / 255.0;
            int under = img.getRGB(x, y), out = 0;
            for (int sh = 16; sh >= 0; sh -= 8) {
                double v = wa * ((c[i] >> sh) & 255) + wb * ((c[j] >> sh) & 255) + wd * ((c[k] >> sh) & 255);
                out |= (int) Math.round(((under >> sh) & 255) * (1 - al) + v * al) << sh;
            }
            img.setRGB(x, y, out);
        }
    }

    /** Six views of the dome over a plain gradient, so the look can be judged without the game. */
    static void sheet(String dir) throws Exception {
        String[] looks = {"Natural", "Sunset", "Natural", "Aurora", "Nebula", "Overcast"};
        long[] ticks = {6000, 12300, 18000, 18000, 18000, 5000};
        int[][] bg = {{0x5C86C4, 0xBFD4EC}, {0x34456E, 0xD08A62}, {0x050913, 0x141C2C}, {0x050913, 0x141C2C}, {0x050913, 0x141C2C}, {0x525C6C, 0x8A93A2}};
        int w = 640, h = 360;
        BufferedImage img = new BufferedImage(w * 2, h * 3, BufferedImage.TYPE_INT_RGB);
        SkyAtmosphere a = new SkyAtmosphere();
        for (int n = 0; n < 6; n++) {
            Graphics2D g = img.createGraphics();
            g.translate((n % 2) * w, (n / 2) * h);
            g.setClip(0, 0, w, h);
            g.setPaint(new GradientPaint(0, 0, new Color(bg[n][0]), 0, h, new Color(bg[n][1])));
            g.fillRect(0, 0, w, h);
            double yaw = n == 1 ? Math.PI : n == 0 ? Math.PI * 0.75 : -Math.PI / 2;
            double fx = Math.cos(yaw), fz = Math.sin(yaw);
            SkyScape.Params pp = new SkyScape.Params(looks[n], ticks[n], 3.0, true, 0.45f, 0.85f, 1f, true, 0.7f, true, true, 0.7f, 0.8f);
            BufferedImage tile = img.getSubimage((n % 2) * w, (n / 2) * h, w, h);
            for (SoftQuad q : SkyScape.build(pp, SkyAtmosphere.COLS, SkyAtmosphere.ROWS)) {
                double[][] s = new double[4][];
                boolean ok = true;
                for (int i = 0; i < 4; i++) {
                    double[] v = q.v()[i];
                    double depth = v[0] * fx + v[2] * fz, side = v[0] * -fz + v[2] * fx;
                    if (depth < 0.15) { ok = false; break; }
                    s[i] = new double[]{w / 2.0 + side / depth * w * 0.6, h * 0.93 - v[1] / depth * w * 0.6};
                }
                if (!ok) continue;
                triangle(tile, s, q.argb(), 0, 1, 2);
                triangle(tile, s, q.argb(), 0, 2, 3);
            }
            g.setColor(new Color(0x14181A));
            g.fillRect(0, (int) (h * 0.93), w, h);
            g.dispose();
        }
        ImageIO.write(img, "png", new File(dir, "atmosphere_sheet.png"));
        check("the preview sheet was written", new File(dir, "atmosphere_sheet.png").length() > 0);
    }
}
