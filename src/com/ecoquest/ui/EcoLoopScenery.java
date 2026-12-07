package com.ecoquest.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * The one-time painting for {@link EcoLoopBackground}: every parallax plane in its clean and
 * polluted version, plus the shape and colour helpers the painters and the animated actors share.
 * The painters also record anchor points (chimneys, turbines, pipes, floating trash ...) that
 * the background reads every frame to place its moving actors on the painted scenery.
 */
final class EcoLoopScenery {

    static final int W = 640;          // internal pixel-art width
    static final int H = 360;          // internal pixel-art height
    static final int S = 2;            // frame buffer scale (smooth sub-pixel motion)
    static final int BW = W * S;
    static final int BH = H * S;
    static final int SW = 1280;        // parallax strip width (tiles horizontally)
    static final double T = EcoLoopBackground.LOOP_SECONDS;
    static final double TAU = Math.PI * 2;

    static final int WATER_TOP = 268;
    static final int WATER_BOT = 306;

    // Depth of each plane: how strongly it follows the camera sway.
    static final double D_CLOUD = 0.08;
    static final double D_FAR = 0.15;
    static final double D_FAR2 = 0.30;
    static final double D_MID = 0.50;
    static final double D_WATER = 0.62;
    static final double D_NEAR = 0.85;
    static final double D_FG = 1.20;

    // Strip widths each plane scrolls per loop (integers keep the loop seamless).
    static final int SH_CLOUD = 2;
    static final int SH_FAR = 1;
    static final int SH_FAR2 = 2;
    static final int SH_MID = 3;
    static final int SH_WATER = 4;
    static final int SH_NEAR = 5;
    static final int SH_FG = 7;

    static final Color HAZE_CLEAN = new Color(196, 228, 250);
    static final Color HAZE_DIRTY = new Color(178, 156, 112);

    // Anchor points the painters record, so the animated actors line up with the painted scenery.
    final List<double[]> chimneys = new ArrayList<>(); // {x, topY} far2 coords
    final List<double[]> flares = new ArrayList<>();   // {x, topY} far2 coords
    final List<double[]> turbines = new ArrayList<>(); // {hubX, hubY, len, revs} far2 coords
    final List<double[]> panels = new ArrayList<>();   // {x, y} far2 coords
    final List<double[]> pipes = new ArrayList<>();    // {x, y} mid coords (sludge outflows)
    final List<double[]> trash = new ArrayList<>();    // {x, y, type} water coords

    /** Runs {@code p} three times, shifted by -SW, 0, +SW, so shapes tile seamlessly. */
    static void wrapped(Graphics2D g, Consumer<Graphics2D> p) {
        for (int k = -1; k <= 1; k++) {
            Graphics2D c = (Graphics2D) g.create();
            c.translate(k * SW, 0);
            p.accept(c);
            c.dispose();
        }
    }

    /** Periodic terrain offset: sum of sines whose frequencies tile in SW. */
    static double wave(double x, double[][] terms) {
        double v = 0;
        for (double[] tm : terms) {
            v += tm[1] * Math.sin(TAU * tm[0] * x / SW + tm[2]);
        }
        return v;
    }

    static int terrainY(double base, double[][] terms, double x) {
        return (int) Math.round(base + wave(x, terms));
    }

    /**
     * Fills rolling terrain with slope lighting: slopes facing right (towards
     * {@code lightRight}) get the lit colour, others the shadow colour.
     */
    static void fillTerrain(Graphics2D g, double base, double[][] terms, int bottom,
                                    Color rim, Color lit, Color shadow, Color body, Color deep, boolean lightRight) {
        for (int x = 0; x < SW; x++) {
            int y = terrainY(base, terms, x);
            int yn = terrainY(base, terms, x + 2);
            boolean facesRight = yn >= y;
            boolean isLit = facesRight == lightRight;
            int span = bottom - y;
            g.setColor(deep);
            g.fillRect(x, y, 1, span);
            g.setColor(body);
            g.fillRect(x, y, 1, Math.max(1, (int) (span * 0.55)));
            g.setColor(isLit ? lit : shadow);
            g.fillRect(x, y, 1, Math.min(span, 4 + Math.abs(yn - y) * 2));
            g.setColor(rim);
            g.fillRect(x, y, 1, 1);
        }
    }

    // ----------------------------------------------------------- sky + post

    static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};

    static BufferedImage makeSky(Color top, Color mid, Color hor, Color grade) {
        if (grade != null) {
            double k = grade.getAlpha() / 255.0;
            top = mix(top, grade, k);
            mid = mix(mid, grade, k);
            hor = mix(hor, grade, k);
        }
        BufferedImage small = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        int bands = 18;
        for (int y = 0; y < H; y++) {
            double v = Math.min(1, y / 250.0);
            double band = v * bands;
            int b0 = (int) Math.floor(band);
            double f = band - b0;
            Color c0 = skyAt(top, mid, hor, b0 / (double) bands);
            Color c1 = skyAt(top, mid, hor, Math.min(1, (b0 + 1) / (double) bands));
            for (int x = 0; x < W; x++) {
                boolean use1 = f * 16 > BAYER[y & 3][x & 3];
                small.setRGB(x, y, (use1 ? c1 : c0).getRGB());
            }
        }
        BufferedImage big = new BufferedImage(BW, BH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(small, 0, 0, BW, BH, null);
        g.dispose();
        return noAccel(big);
    }

    static Color skyAt(Color top, Color mid, Color hor, double v) {
        return v < 0.55 ? mix(top, mid, v / 0.55) : mix(mid, hor, (v - 0.55) / 0.45);
    }

    static BufferedImage makeVignette() {
        BufferedImage v = new BufferedImage(BW, BH, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = v.createGraphics();
        g.setPaint(new RadialGradientPaint(BW / 2f, BH * 0.45f, BW * 0.72f,
                new float[] {0.5f, 0.85f, 1f},
                new Color[] {new Color(0, 0, 0, 0), new Color(0, 0, 0, 40), new Color(0, 0, 0, 95)}));
        g.fillRect(0, 0, BW, BH);
        g.dispose();
        return noAccel(v);
    }

    // ----------------------------------------------------------- sprites

    static BufferedImage sprite(int size) {
        return new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    /** Draws a circle centred in a sprite, in internal units. */
    static void spriteDisc(Graphics2D g, double c, double cx, double cy, double r, Color col) {
        g.setColor(col);
        int d = (int) Math.round(r * 2 * S);
        g.fillOval((int) Math.round(c + (cx - r) * S), (int) Math.round(c + (cy - r) * S), d, d);
    }

    static BufferedImage makeSunSprite() {
        int size = 54 * 2 * S;
        BufferedImage img = sprite(size);
        Graphics2D g = img.createGraphics();
        double c = size / 2.0;
        spriteDisc(g, c, 0, 0, 52, new Color(255, 252, 215, 26));
        spriteDisc(g, c, 0, 0, 40, new Color(255, 248, 190, 44));
        spriteDisc(g, c, 0, 0, 30, new Color(255, 242, 160, 70));
        spriteDisc(g, c, 0, 0, 21, new Color(255, 214, 70));
        spriteDisc(g, c, 0, 0, 19, new Color(255, 228, 92));
        spriteDisc(g, c, -4, -4, 11, new Color(255, 242, 150));
        spriteDisc(g, c, -6, -6, 4, new Color(255, 252, 215));
        g.dispose();
        return noAccel(img);
    }

    static BufferedImage makeSmogSunSprite() {
        int size = 42 * 2 * S;
        BufferedImage img = sprite(size);
        Graphics2D g = img.createGraphics();
        double c = size / 2.0;
        spriteDisc(g, c, 0, 0, 40, new Color(220, 150, 80, 30));
        spriteDisc(g, c, 0, 0, 26, new Color(225, 155, 85, 50));
        spriteDisc(g, c, 0, 0, 15, new Color(232, 168, 100, 140));
        g.dispose();
        return noAccel(img);
    }

    /** Three-tone smoke puff lit from the upper left (the smog sun). */
    static BufferedImage makePuff(double r, int shade) {
        int size = (int) Math.ceil((r * 1.4) * 2 * S) + 4;
        BufferedImage img = sprite(size);
        Graphics2D g = img.createGraphics();
        double c = size / 2.0;
        spriteDisc(g, c, r * 0.15, r * 0.2, r, new Color(shade - 22, shade - 26, shade - 30));
        spriteDisc(g, c, 0, 0, r * 0.9, new Color(shade, shade - 4, shade - 10));
        spriteDisc(g, c, -r * 0.3, -r * 0.3, r * 0.5, new Color(shade + 26, shade + 20, shade + 10));
        g.dispose();
        return noAccel(img);
    }

    static BufferedImage makeWisp(double rw) {
        int w = (int) Math.ceil(rw * 2 * S) + 2;
        int h = (int) Math.ceil(rw * 0.36 * S) + 2;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(150, 134, 104, 26));
        g.fillOval(0, 0, w - 2, h - 2);
        g.setColor(new Color(170, 154, 120, 20));
        g.fillOval((int) (rw * 0.4 * S), (int) (rw * 0.06 * S), (int) (rw * 1.2 * S), (int) (rw * 0.2 * S));
        g.dispose();
        return noAccel(img);
    }

    // ----------------------------------------------------------- clouds

    void paintCloudsClean(Graphics2D g, Random r) {
        for (int i = 0; i < 10; i++) { // thin high streaks
            int x = r.nextInt(SW), y = 14 + r.nextInt(40), len = 30 + r.nextInt(60);
            wrapped(g, c -> {
                c.setColor(new Color(255, 255, 255, 70));
                c.fillRect(x, y, len, 1);
                c.fillRect(x + 8, y + 2, len - 16, 1);
            });
        }
        for (int i = 0; i < 11; i++) {
            double cx = i * (SW / 11.0) + r.nextInt(70);
            double cy = 34 + r.nextInt(80);
            double sc = 0.7 + (cy - 34) / 80.0 * 0.6;
            double w = (44 + r.nextInt(60)) * sc;
            int n = 4 + r.nextInt(4);
            double[][] p = new double[n][3];
            for (int k = 0; k < n; k++) {
                double u = (k + 0.5) / n;
                p[k][2] = (6 + r.nextInt(6) + 8 * Math.sin(Math.PI * u)) * sc;
                p[k][0] = cx - w / 2 + u * w + r.nextInt(7) - 3;
                p[k][1] = cy - p[k][2] * 0.55 - r.nextInt(4);
            }
            wrapped(g, c -> {
                c.setColor(new Color(176, 196, 228));
                c.fillRect((int) (cx - w / 2), (int) cy, (int) w, 4);
                for (double[] b : p) {
                    disc(c, b[0] + 1, b[1] + 3, b[2]);
                }
                c.setColor(new Color(216, 228, 246));
                c.fillRect((int) (cx - w / 2), (int) cy - 2, (int) w, 4);
                for (double[] b : p) {
                    disc(c, b[0], b[1] + 1, b[2]);
                }
                c.setColor(new Color(244, 248, 255));
                for (double[] b : p) {
                    disc(c, b[0] + b[2] * 0.15, b[1] - b[2] * 0.1, b[2] * 0.8);
                }
                c.setColor(Color.WHITE);
                for (double[] b : p) {
                    disc(c, b[0] + b[2] * 0.35, b[1] - b[2] * 0.35, b[2] * 0.4);
                }
            });
        }
    }

    void paintCloudsDirty(Graphics2D g, Random r) {
        for (int y = 0; y < 90; y++) {
            g.setColor(new Color(62, 58, 54, (int) (170 * (1 - y / 90.0))));
            g.fillRect(0, y, SW, 1);
        }
        for (int i = 0; i < 34; i++) {
            double cx = i * (SW / 34.0) + r.nextInt(30);
            double cy = 8 + r.nextInt(110);
            int rad = 16 + r.nextInt(22);
            int shade = 64 + r.nextInt(40);
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                c.setColor(new Color(shade - 16, shade - 20, shade - 24, 220));
                c.fillOval((int) (cx - rad * 1.6), (int) (cy - rad * 0.5 + 4), (int) (rad * 3.2), (int) (rad * 1.2));
                c.setColor(new Color(shade + 4, shade, shade - 8, 215));
                c.fillOval((int) (cx - rad * 1.3), (int) (cy - rad * 0.65), (int) (rad * 2.6), (int) (rad * 1.15));
                c.setColor(new Color(shade + 26, shade + 20, shade + 8, 200));
                c.fillOval((int) (cx - rad * 0.9), (int) (cy - rad * 0.7), (int) (rad * 1.3), (int) (rad * 0.55));
                c.setColor(new Color(shade, shade - 4, shade - 10, 180));
                for (int k = 0; k < 40; k++) {
                    double a = rr.nextDouble() * TAU;
                    c.fillRect((int) (cx + Math.cos(a) * rad * 1.6), (int) (cy + 2 + Math.sin(a) * rad * 0.62), 1, 1);
                }
            });
        }
    }

    // ----------------------------------------------------------- far plane

    void paintFarClean(Graphics2D g, Random r) {
        for (int x = 0; x < SW; x++) {
            int y = (int) Math.round(ridge(x));
            double slope = (ridge(x + 3) - ridge(x - 3)) / 6.0; // >0: face turns towards the sun (right)
            double light = Math.max(-1, Math.min(1, slope * 2.2));
            for (int yy = y; yy < 262; yy++) {
                double depth = (yy - y) / 45.0;              // light fades down the face
                double k = light * Math.max(0.15, 1 - depth);
                Color base = mix(new Color(116, 142, 186), new Color(150, 176, 206), (yy - 150) / 110.0);
                Color c = k >= 0 ? mix(base, new Color(184, 206, 234), k) : mix(base, new Color(86, 108, 156), -k);
                double n = hash(x * 7 + yy * 1031);
                if (n < 0.12 && yy > y + 3) {      // rocky texture: darker flecks on shaded faces
                    c = shade(c, k < 0 ? 0.88 : 0.95);
                } else if (n > 0.95 && k > 0.2) {
                    c = shade(c, 1.06);
                }
                g.setColor(c);
                g.fillRect(x, yy, 1, 1);
            }
            if (y < 178) {
                int snow = (int) ((178 - y) * 0.6) + 2;
                g.setColor(light > -0.1 ? new Color(246, 250, 255) : new Color(204, 216, 238));
                g.fillRect(x, y, 1, snow);
                g.setColor(new Color(220, 230, 246));
                g.fillRect(x, y + snow, 1, 1);
            }
        }
        double[][] hills = {{3, 9, 0.2}, {7, 5, 1.0}, {15, 2, 2.0}};
        fillTerrain(g, 234, hills, 262, new Color(170, 210, 180), new Color(150, 196, 162),
                new Color(124, 172, 146), new Color(130, 180, 150), new Color(116, 164, 140), true);
        for (int i = 0; i < 120; i++) { // distant woods
            int x = r.nextInt(SW);
            int y = terrainY(234, hills, x) + 2 + r.nextInt(14);
            wrapped(g, c -> {
                c.setColor(new Color(96, 146, 120));
                c.fillRect(x, y, 3, 2);
                c.fillRect(x + 1, y - 1, 1, 1);
            });
        }
    }

    /** Mountain skyline: pointed peaks, rounded valleys; periodic in SW. */
    static double ridge(double x) {
        return 214 - 30 * peak(2, 0.3, x) - 22 * peak(5, 1.1, x) - 9 * peak(11, 0.2, x) - 3 * peak(23, 2.0, x);
    }

    static double peak(int freq, double phase, double x) {
        double s = (Math.sin(TAU * freq * x / SW + phase) + 1) / 2;
        return s * s * s;
    }

    void paintFarDirty(Graphics2D g, Random r) {
        double[][] hills = {{2, 6, 0.4}, {6, 3, 1.3}};
        fillTerrain(g, 238, hills, 262, new Color(124, 112, 92), new Color(112, 102, 86),
                new Color(100, 92, 78), new Color(104, 96, 82), new Color(96, 88, 74), false);
        int x = 0;
        while (x < SW) {
            int bw = 12 + r.nextInt(20);
            int bh = 22 + r.nextInt(80);
            int shade = 96 + r.nextInt(26);
            int fx = x;
            boolean antenna = bh > 60 && r.nextBoolean();
            boolean stepped = r.nextInt(3) == 0;
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                box(c, fx, 246, bw, bh, 4, new Color(shade, shade - 8, shade - 18),
                        new Color(shade - 16, shade - 22, shade - 30), new Color(shade + 10, shade + 2, shade - 8));
                if (stepped) {
                    box(c, fx + bw / 4, 246 - bh, bw / 2, 10, 3, new Color(shade, shade - 8, shade - 18),
                            new Color(shade - 16, shade - 22, shade - 30), new Color(shade + 10, shade + 2, shade - 8));
                }
                if (antenna) {
                    c.setColor(new Color(shade - 20, shade - 26, shade - 34));
                    c.fillRect(fx + bw / 2, 246 - bh - 16, 1, 16);
                }
                for (int wy = 246 - bh + 4; wy < 244; wy += 4) {
                    for (int wx = fx + 2; wx < fx + bw - 2; wx += 3) {
                        if (rr.nextInt(9) == 0) {
                            c.setColor(new Color(170, 146, 90));
                            c.fillRect(wx, wy, 1, 2);
                        } else if (rr.nextInt(3) == 0) {
                            c.setColor(new Color(shade - 22, shade - 28, shade - 34));
                            c.fillRect(wx, wy, 1, 2);
                        }
                    }
                }
            });
            x += bw - 3 + r.nextInt(5);
        }
    }

    // ----------------------------------------------------------- second plane

    void paintFar2Clean(Graphics2D g, Random r) {
        double[][] hills = {{2, 12, 0.0}, {5, 7, 1.0}, {11, 3, 2.3}};
        fillTerrain(g, 242, hills, 272, new Color(176, 228, 132), new Color(140, 208, 108),
                new Color(100, 170, 86), new Color(116, 188, 94), new Color(98, 166, 80), true);
        // patchwork crop fields
        for (int f = 0; f < 10; f++) {
            int fx = r.nextInt(SW);
            int fw = 30 + r.nextInt(50);
            Color a = r.nextBoolean() ? new Color(196, 214, 104) : new Color(150, 200, 96);
            Color b = new Color(a.getRed() - 24, a.getGreen() - 18, a.getBlue() - 10);
            wrapped(g, c -> {
                for (int xx = fx; xx < fx + fw; xx++) {
                    int yy = terrainY(242, hills, xx) + 5;
                    for (int k = 0; k < 10; k++) {
                        c.setColor(k % 2 == 0 ? a : b);
                        c.fillRect(xx, yy + k, 1, 1);
                    }
                }
            });
        }
        // tree clumps
        for (int i = 0; i < 70; i++) {
            int x = r.nextInt(SW);
            int y = terrainY(242, hills, x) + 1 + r.nextInt(16);
            int sz = 2 + r.nextInt(3);
            wrapped(g, c -> {
                c.setColor(new Color(40, 100, 60, 90));
                c.fillOval(x - sz - 1, y + sz - 1, sz * 2, 2);
                c.setColor(new Color(52, 130, 62));
                c.fillOval(x - sz, y - sz, sz * 2, sz * 2);
                c.setColor(new Color(92, 170, 80));
                c.fillRect(x, y - sz + 1, Math.max(1, sz - 1), 1);
            });
        }
        // wind farm + solar farms + cottages
        for (int i = 0; i < 9; i++) {
            int tx = i * (SW / 9) + 20 + r.nextInt(70);
            int hy = terrainY(242, hills, tx);
            int th = 40 + r.nextInt(26);
            double len = th * 0.42;
            turbines.add(new double[] {tx + 0.5, hy - th, len, 36 + r.nextInt(30)});
            wrapped(g, c -> {
                for (int yy = 0; yy < th + 2; yy++) {
                    double u = yy / (double) th;
                    int w = u < 0.5 ? 2 : 3;
                    c.setColor(new Color(214, 222, 230));
                    c.fillRect(tx - w / 2, hy - th + yy, w, 1);
                    c.setColor(new Color(252, 253, 255));
                    c.fillRect(tx - w / 2 + w - 1, hy - th + yy, 1, 1);
                }
                c.setColor(new Color(236, 240, 244));
                c.fillRect(tx - 3, hy - th - 1, 5, 3);
                c.setColor(new Color(200, 208, 218));
                c.fillRect(tx - 3, hy - th + 1, 5, 1);
                c.setColor(new Color(60, 110, 60, 90));
                c.fillRect(tx - 4, hy, 6, 1);
            });
            if (i % 2 == 0) {
                int px0 = tx + 26 + r.nextInt(16);
                int count = 4 + r.nextInt(3);
                for (int k = 0; k < count; k++) {
                    int px = px0 + k * 15;
                    int py = terrainY(242, hills, px + 7) - 6;
                    panels.add(new double[] {px, py});
                    wrapped(g, c -> drawSolarPanel(c, px, py));
                }
            } else {
                int hx = tx + 30 + r.nextInt(20);
                int hb = terrainY(242, hills, hx + 6) + 2;
                long seed = r.nextLong();
                wrapped(g, c -> cottage(c, new Random(seed), hx, hb, 12, 8, 4));
            }
        }
    }

    static void drawSolarPanel(Graphics2D c, int px, int py) {
        c.setColor(new Color(40, 90, 40, 90));
        c.fillRect(px - 1, py + 9, 16, 2);
        c.setColor(new Color(120, 126, 132));
        c.fillRect(px + 3, py + 5, 1, 5);
        c.fillRect(px + 11, py + 4, 1, 6);
        c.setColor(new Color(30, 54, 128));
        for (int yy = 0; yy < 7; yy++) {
            c.fillRect(px + (6 - yy) / 2, py + yy, 13, 1);
        }
        c.setColor(new Color(70, 110, 196));
        c.fillRect(px + 3, py, 13, 1);
        c.fillRect(px + 2, py + 2, 13, 1);
        c.fillRect(px + 1, py + 4, 13, 1);
        c.setColor(new Color(130, 170, 236));
        c.fillRect(px + 7, py, 1, 7);
        c.fillRect(px + 11, py, 1, 7);
        c.setColor(new Color(214, 220, 226));
        c.fillRect(px, py + 7, 14, 1);
    }

    void paintFar2Dirty(Graphics2D g, Random r) {
        double[][] ground = {{3, 2.5, 0.4}, {8, 1.5, 1.1}};
        fillTerrain(g, 248, ground, 272, new Color(110, 100, 84), new Color(92, 84, 72),
                new Color(80, 74, 64), new Color(84, 78, 68), new Color(74, 68, 60), false);
        // pylons with sagging wires
        int pylons = 7;
        int[] px = new int[pylons];
        for (int i = 0; i < pylons; i++) {
            px[i] = i * (SW / pylons) + 60;
        }
        wrapped(g, c -> {
            for (int i = 0; i < pylons; i++) {
                pylon(c, px[i], terrainY(248, ground, px[i]), 52);
            }
            c.setColor(new Color(50, 48, 46));
            for (int i = 0; i < pylons; i++) {
                int x0 = px[i], x1 = (i + 1 < pylons) ? px[i + 1] : px[0] + SW;
                for (int wire = -1; wire <= 1; wire += 2) {
                    int ay0 = terrainY(248, ground, x0) - 48;
                    int ay1 = terrainY(248, ground, x1) - 48;
                    for (int xx = x0; xx <= x1; xx++) {
                        double u = (xx - x0) / (double) (x1 - x0);
                        int yy = (int) Math.round(ay0 + (ay1 - ay0) * u + 14 * 4 * u * (1 - u));
                        c.fillRect(xx + wire * 7, yy, 1, 1);
                    }
                }
            }
        });
        for (int f = 0; f < 6; f++) {
            int fx = f * (SW / 6) + r.nextInt(50);
            int fw = 62 + r.nextInt(30);
            int fh = 34 + r.nextInt(18);
            int base = 250;
            int stacks = 2 + r.nextInt(2);
            int[][] st = new int[stacks][3];
            for (int s = 0; s < stacks; s++) {
                st[s][0] = fx + 8 + s * (fw / stacks) + r.nextInt(6);
                st[s][1] = 8 + r.nextInt(3);
                st[s][2] = 60 + r.nextInt(50);
                chimneys.add(new double[] {st[s][0] + st[s][1] / 2.0, base - fh - st[s][2] - 2});
            }
            boolean tower = f % 2 == 0;
            boolean flare = f % 3 == 1;
            boolean tanks = !tower;
            int tx = fx + fw + 12;
            if (flare) {
                flares.add(new double[] {fx - 6.5, base - 92});
            }
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                if (tower) {
                    coolingTower(c, tx, base, 44);
                }
                if (tanks) {
                    cylinder(c, tx, base - 18, 22, 18, new Color(150, 140, 120), 0.3);
                    cylinder(c, tx + 26, base - 14, 18, 14, new Color(140, 126, 104), 0.3);
                    c.setColor(new Color(140, 80, 50));
                    c.fillRect(tx + 4, base - 14, 1, 8);
                    c.fillRect(tx + 30, base - 10, 1, 6);
                }
                if (flare) {
                    cylinder(c, fx - 8, base - 92, 3, 92, new Color(90, 90, 96), 0.3);
                }
                for (int[] s : st) {
                    cylinder(c, s[0], base - fh - s[2], s[1], s[2] + fh, new Color(70, 70, 78), 0.3);
                    c.setColor(new Color(170, 86, 52));
                    c.fillRect(s[0], base - fh - s[2] + 7, s[1], 3);
                    c.fillRect(s[0], base - fh - s[2] + 15, s[1], 2);
                    c.setColor(new Color(30, 30, 34));
                    c.fillRect(s[0] - 1, base - fh - s[2], s[1] + 2, 2);
                }
                box(c, fx, base, fw, fh, 9, new Color(78, 80, 88), new Color(56, 58, 64), new Color(98, 100, 106));
                // saw-tooth roof
                for (int sx = fx; sx < fx + fw - 9; sx += 11) {
                    for (int yy = 0; yy < 7; yy++) {
                        c.setColor(yy == 0 ? new Color(120, 122, 128) : new Color(66, 68, 74));
                        c.fillRect(sx + yy, base - fh - 7 + yy, 11 - yy, 1);
                    }
                    c.setColor(new Color(150, 140, 90));
                    c.fillRect(sx + 9, base - fh - 6, 1, 6);
                }
                for (int wy = base - fh + 6; wy < base - 8; wy += 9) {
                    for (int wx = fx + 4; wx < fx + fw - 5; wx += 8) {
                        boolean lit = rr.nextInt(7) == 0;
                        c.setColor(lit ? new Color(220, 176, 90) : new Color(34, 36, 40));
                        c.fillRect(wx, wy, 4, 4);
                        c.setColor(new Color(100, 102, 110));
                        c.fillRect(wx, wy + 4, 4, 1);
                    }
                }
                c.setColor(new Color(110, 110, 104));
                c.fillRect(fx + fw / 2 - 7, base - 12, 14, 12);
                c.setColor(new Color(84, 84, 80));
                for (int dy = base - 11; dy < base; dy += 2) {
                    c.fillRect(fx + fw / 2 - 7, dy, 14, 1);
                }
                // pipe run to the side
                c.setColor(new Color(112, 100, 86));
                c.fillRect(fx + fw + 9, base - 22, 14, 3);
                c.setColor(new Color(140, 128, 110));
                c.fillRect(fx + fw + 9, base - 22, 14, 1);
            });
        }
    }

    static void pylon(Graphics2D c, int x, int base, int h) {
        c.setColor(new Color(64, 62, 60));
        for (int yy = 0; yy < h; yy++) {
            double u = yy / (double) h;
            int half = (int) Math.round(1 + 7 * u);
            c.fillRect(x - half, base - h + yy, 1, 1);
            c.fillRect(x + half, base - h + yy, 1, 1);
            if (yy % 8 == 0) {
                c.fillRect(x - half, base - h + yy, half * 2 + 1, 1);
            }
            if (yy % 8 < 8) { // X bracing
                int k = yy % 8;
                int span = half * 2;
                c.fillRect(x - half + k * span / 8, base - h + yy, 1, 1);
                c.fillRect(x + half - k * span / 8, base - h + yy, 1, 1);
            }
        }
        c.fillRect(x - 8, base - h + 4, 17, 1);
        c.fillRect(x - 6, base - h + 10, 13, 1);
    }

    static void coolingTower(Graphics2D c, int x, int base, int h) {
        for (int yy = 0; yy < h; yy++) {
            double u = yy / (double) h;
            int half = (int) Math.round(12 + 9 * Math.pow((u - 0.38) / 0.62, 2) * (u > 0.38 ? 1.0 : 0.55));
            for (int xx = -half; xx < half; xx++) {
                double s = (xx + half) / (double) (half * 2);
                double f = 0.78 + 0.32 * (1 - Math.abs(s - 0.3) * 1.6);
                c.setColor(shade(new Color(140, 134, 122), f));
                c.fillRect(x + 22 + xx, base - h + yy, 1, 1);
            }
        }
        c.setColor(new Color(96, 92, 86));
        c.fillRect(x + 10, base - h, 24, 2);
        c.setColor(new Color(166, 160, 148));
        c.fillRect(x + 10, base - h, 24, 1);
        c.setColor(new Color(120, 104, 84));
        c.fillRect(x + 14, base - h + 6, 16, 2);
    }

    // ----------------------------------------------------------- mid plane

    static final double[][] MID_HILLS = {{3, 7, 0.3}, {7, 4, 1.4}, {17, 2, 0.2}};

    void paintMidClean(Graphics2D g, Random r) {
        fillTerrain(g, 249, MID_HILLS, 263, new Color(170, 230, 120), new Color(122, 206, 90),
                new Color(82, 166, 70), new Color(94, 182, 74), new Color(80, 162, 64), true);
        bankFace(g, r, true);
        for (int i = 0; i < 380; i++) { // meadow flowers
            int x = r.nextInt(SW);
            int y = terrainY(249, MID_HILLS, x) + 2 + r.nextInt(10);
            int k = r.nextInt(5);
            g.setColor(k == 0 ? new Color(250, 230, 80) : k == 1 ? new Color(255, 255, 245)
                    : k == 2 ? new Color(250, 160, 200) : k == 3 ? new Color(180, 150, 255) : new Color(66, 146, 58));
            g.fillRect(x, y, 1, 1);
        }
        for (int i = 0; i < 3; i++) { // cottages
            int hx = i * (SW / 3) + 150 + r.nextInt(60);
            int hb = terrainY(249, MID_HILLS, hx + 12) + 4;
            long seed = r.nextLong();
            wrapped(g, c -> cottage(c, new Random(seed), hx, hb, 24, 15, 8));
        }
        for (int i = 0; i < 4; i++) { // wooden fences
            int fx = r.nextInt(SW);
            int len = 30 + r.nextInt(30);
            wrapped(g, c -> {
                for (int xx = fx; xx < fx + len; xx++) {
                    int yy = terrainY(249, MID_HILLS, xx) + 6;
                    c.setColor(new Color(150, 110, 72));
                    c.fillRect(xx, yy - 5, 1, 1);
                    c.fillRect(xx, yy - 2, 1, 1);
                    if ((xx - fx) % 6 == 0) {
                        c.setColor(new Color(120, 84, 56));
                        c.fillRect(xx, yy - 7, 2, 7);
                        c.setColor(new Color(176, 134, 92));
                        c.fillRect(xx + 1, yy - 7, 1, 7);
                    }
                }
            });
        }
        for (int i = 0; i < 34; i++) { // trees
            int tx = i * (SW / 34) + r.nextInt(24);
            int base = terrainY(249, MID_HILLS, tx) + 4;
            int kind = r.nextInt(6); // 0-1 round, 2-3 blossom, 4 pine, 5 bush
            int size = 7 + r.nextInt(7);
            long seed = r.nextLong();
            wrapped(g, c -> tree(c, new Random(seed), tx, base, size, kind));
        }
    }

    void paintMidDirty(Graphics2D g, Random r) {
        fillTerrain(g, 250, MID_HILLS, 263, new Color(150, 134, 100), new Color(128, 114, 88),
                new Color(98, 88, 68), new Color(110, 98, 78), new Color(94, 84, 66), false);
        for (int i = 0; i < 500; i++) {
            int x = r.nextInt(SW);
            int y = terrainY(250, MID_HILLS, x) + 2 + r.nextInt(10);
            g.setColor(r.nextBoolean() ? new Color(84, 76, 60) : new Color(130, 120, 96));
            g.fillRect(x, y, 2, 1);
        }
        bankFace(g, r, false);
        // utility poles + wires
        int poles = 9;
        int[] px = new int[poles];
        for (int i = 0; i < poles; i++) {
            px[i] = i * (SW / poles) + 30;
        }
        wrapped(g, c -> {
            for (int i = 0; i < poles; i++) {
                int b = terrainY(250, MID_HILLS, px[i]) + 4;
                c.setColor(new Color(80, 62, 48));
                c.fillRect(px[i], b - 40, 2, 40);
                c.setColor(new Color(104, 82, 62));
                c.fillRect(px[i], b - 40, 1, 40);
                c.setColor(new Color(70, 54, 42));
                c.fillRect(px[i] - 6, b - 36, 14, 2);
                c.setColor(new Color(170, 170, 160));
                c.fillRect(px[i] - 6, b - 37, 1, 1);
                c.fillRect(px[i] + 7, b - 37, 1, 1);
            }
            c.setColor(new Color(40, 38, 36));
            for (int i = 0; i < poles; i++) {
                int x0 = px[i], x1 = (i + 1 < poles) ? px[i + 1] : px[0] + SW;
                int y0 = terrainY(250, MID_HILLS, x0) + 4 - 36;
                int y1 = terrainY(250, MID_HILLS, x1) + 4 - 36;
                for (int w = 0; w < 2; w++) {
                    for (int xx = x0; xx <= x1; xx++) {
                        double u = (xx - x0) / (double) (x1 - x0);
                        int yy = (int) Math.round(y0 + (y1 - y0) * u + (8 + w * 3) * 4 * u * (1 - u));
                        c.fillRect(xx + (w == 0 ? -6 : 7), yy - 1, 1, 1);
                    }
                }
            }
        });
        for (int i = 0; i < 5; i++) { // warehouses
            int bx = i * (SW / 5) + r.nextInt(90);
            int bw = 46 + r.nextInt(26);
            int bh = 30 + r.nextInt(20);
            int base = terrainY(250, MID_HILLS, bx + bw / 2.0) + 6;
            long seed = r.nextLong();
            wrapped(g, c -> warehouse(c, new Random(seed), bx, base, bw, bh));
        }
        for (int i = 0; i < 16; i++) { // dead trees
            int tx = r.nextInt(SW);
            int base = terrainY(250, MID_HILLS, tx) + 4;
            int th = 12 + r.nextInt(12);
            long seed = r.nextLong();
            wrapped(g, c -> {
                c.setColor(new Color(30, 24, 20, 80));
                c.fillRect(tx - 1, base, 8, 1);
                deadBranch(c, new Random(seed), tx, base, -Math.PI / 2, th, 4);
            });
        }
        for (int i = 0; i < 10; i++) { // junk heaps
            int jx = r.nextInt(SW);
            int base = terrainY(250, MID_HILLS, jx) + 7;
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                c.setColor(new Color(70, 66, 60));
                c.fillOval(jx - 7, base - 5, 14, 7);
                for (int k = 0; k < 7; k++) {
                    int kc = rr.nextInt(4);
                    c.setColor(kc == 0 ? new Color(170, 60, 50) : kc == 1 ? new Color(200, 200, 190)
                            : kc == 2 ? new Color(60, 90, 140) : new Color(40, 40, 40));
                    c.fillRect(jx - 6 + rr.nextInt(11), base - 5 + rr.nextInt(4), 2, 1);
                }
            });
        }
    }

    /** Vertical bank face where the far shore meets the water: earth (clean) or concrete (dirty). */
    void bankFace(Graphics2D g, Random r, boolean clean) {
        int top = 262, bottom = 276;
        if (clean) {
            g.setColor(new Color(112, 80, 54));
            g.fillRect(0, top, SW, bottom - top);
            g.setColor(new Color(132, 96, 64));
            g.fillRect(0, top, SW, 2);
            g.setColor(new Color(92, 64, 42));
            g.fillRect(0, top + 5, SW, bottom - top - 5);
            for (int i = 0; i < 260; i++) { // stones
                int x = r.nextInt(SW), y = top + 1 + r.nextInt(6);
                g.setColor(new Color(156, 146, 128));
                g.fillRect(x, y, 2, 1);
                g.setColor(new Color(110, 102, 90));
                g.fillRect(x, y + 1, 2, 1);
            }
            for (int x = 0; x < SW; x++) { // grass overhang
                int len = (int) (hash(x * 3 + 11) * 3);
                g.setColor(new Color(86, 170, 70));
                g.fillRect(x, top, 1, len);
            }
        } else {
            g.setColor(new Color(124, 120, 110));
            g.fillRect(0, top, SW, bottom - top);
            g.setColor(new Color(150, 146, 134));
            g.fillRect(0, top, SW, 1);
            g.setColor(new Color(96, 94, 88));
            g.fillRect(0, top + 3, SW, 1);
            for (int x = 0; x < SW; x += 12) {
                g.fillRect(x, top + 1, 1, 2);
                g.fillRect(x + 6, top + 4, 1, bottom - top - 4);
            }
            for (int i = 0; i < 90; i++) { // stains
                int x = r.nextInt(SW);
                g.setColor(new Color(84, 90, 60, 170));
                g.fillRect(x, top + 2, 1, 2 + r.nextInt(8));
            }
            for (int i = 0; i < 6; i++) { // drain pipes
                int x = i * (SW / 6) + 40 + r.nextInt(80);
                pipes.add(new double[] {x + 0.5, top + 3.5});
                wrapped(g, c -> {
                    c.setColor(new Color(60, 58, 54));
                    c.fillOval(x - 3, top + 1, 7, 5);
                    c.setColor(new Color(150, 146, 138));
                    c.drawOval(x - 3, top + 1, 7, 5);
                    c.setColor(new Color(24, 24, 22));
                    c.fillRect(x - 1, top + 3, 3, 2);
                });
            }
        }
    }

    static void cottage(Graphics2D c, Random r, int x, int base, int w, int h, int dep) {
        int dx = dep, dy = dep / 2;
        int top = base - h;
        int rh = Math.max(4, w / 3);
        int ridgeX = x + w / 2;
        // cast shadow (sun is to the right)
        c.setColor(new Color(30, 80, 30, 80));
        c.fillRect(x - dep / 2, base - 1, w + dep / 2, 2);
        // side wall
        c.setColor(new Color(204, 190, 160));
        poly(c, x + w, top, x + w + dx, top - dy, x + w + dx, base - dy, x + w, base);
        // roof slopes
        c.setColor(new Color(150, 60, 52));
        poly(c, ridgeX, top - rh, ridgeX + dx, top - rh - dy, x - 1 + dx, top - dy, x - 1, top);
        c.setColor(new Color(196, 84, 66));
        poly(c, ridgeX, top - rh, ridgeX + dx, top - rh - dy, x + w + 1 + dx, top - dy, x + w + 1, top);
        c.setColor(new Color(220, 110, 86));
        c.drawLine(ridgeX, top - rh, ridgeX + dx, top - rh - dy);
        // solar panel on the lit slope
        if (w >= 16) {
            c.setColor(new Color(36, 64, 140));
            poly(c, ridgeX + 2, top - rh + 2, ridgeX + 2 + dx - 2, top - rh + 2 - dy + 1,
                    x + w - 1 + dx - 2, top - dy, x + w - 1, top - 1);
            c.setColor(new Color(110, 150, 220));
            c.drawLine(ridgeX + 3, top - rh + 3, x + w - 2, top - 1);
        }
        // front wall + gable
        c.setColor(new Color(240, 230, 204));
        c.fillRect(x, top, w, h);
        poly(c, x, top, ridgeX, top - rh + 1, x + w, top);
        c.setColor(new Color(216, 204, 176));
        c.fillRect(x, base - 2, w, 2);
        // door & windows
        int doorX = x + w / 2 - Math.max(1, w / 10);
        c.setColor(new Color(120, 76, 48));
        c.fillRect(doorX, base - Math.max(4, h / 2), Math.max(2, w / 6), Math.max(4, h / 2));
        if (w >= 16) {
            for (int k = 0; k < 2; k++) {
                int wx = (k == 0) ? x + 2 : x + w - 6;
                c.setColor(new Color(120, 190, 230));
                c.fillRect(wx, top + 3, 4, 4);
                c.setColor(new Color(220, 245, 255));
                c.fillRect(wx, top + 3, 2, 2);
                c.setColor(new Color(150, 110, 80));
                c.fillRect(wx - 1, top + 7, 6, 1);
                c.setColor(new Color(240, 120, 150));
                c.fillRect(wx, top + 6, 1, 1);
                c.fillRect(wx + 2, top + 6, 1, 1);
            }
        } else {
            c.setColor(new Color(120, 190, 230));
            c.fillRect(x + 1, top + 2, 2, 2);
        }
        // chimney
        c.setColor(new Color(160, 96, 80));
        c.fillRect(x + w / 4, top - rh, 3, rh - 1);
    }

    static void warehouse(Graphics2D c, Random r, int x, int base, int w, int h) {
        c.setColor(new Color(30, 26, 20, 90));
        c.fillRect(x + 4, base - 1, w + 8, 2);
        box(c, x, base, w, h, 9, new Color(108, 116, 92), new Color(80, 88, 70), new Color(128, 134, 112));
        c.setColor(new Color(96, 104, 82));
        for (int s = x + 2; s < x + w; s += 3) {
            c.fillRect(s, base - h, 1, h);
        }
        c.setColor(new Color(150, 92, 58));
        for (int s = x + 3; s < x + w - 3; s += 7 + r.nextInt(6)) {
            c.fillRect(s, base - h + 1, 2, 4 + r.nextInt(10));
        }
        for (int wy = base - h + 6; wy < base - 14; wy += 9) {
            for (int wx = x + 4; wx < x + w - 8; wx += 9) {
                c.setColor(new Color(36, 42, 42));
                c.fillRect(wx, wy, 6, 5);
                if (r.nextInt(3) == 0) { // broken pane
                    c.setColor(new Color(150, 170, 160));
                    c.fillRect(wx, wy, 2, 1);
                    c.fillRect(wx, wy + 1, 1, 2);
                } else {
                    c.setColor(new Color(70, 84, 82));
                    c.fillRect(wx, wy, 6, 1);
                }
            }
        }
        int dx = x + (r.nextBoolean() ? 4 : w - 20);
        c.setColor(new Color(122, 122, 116));
        c.fillRect(dx, base - 13, 15, 13);
        c.setColor(new Color(96, 96, 92));
        for (int yy = base - 12; yy < base; yy += 2) {
            c.fillRect(dx, yy, 15, 1);
        }
        // graffiti
        Color[] tags = {new Color(220, 80, 140), new Color(80, 200, 220), new Color(240, 200, 60)};
        c.setColor(tags[r.nextInt(tags.length)]);
        int gx = x + w / 2, gy = base - 8;
        for (int k = 0; k < 9; k++) {
            c.fillRect(gx + k, gy + (int) Math.round(Math.sin(k * 1.3) * 2), 1, 2);
        }
        // roof vents
        c.setColor(new Color(90, 94, 86));
        c.fillRect(x + w / 3, base - h - 6, 4, 3);
        c.fillRect(x + 2 * w / 3, base - h - 6, 4, 3);
    }

    static void deadBranch(Graphics2D c, Random r, double x, double y, double ang, double len, int depth) {
        double x2 = x + Math.cos(ang) * len, y2 = y + Math.sin(ang) * len;
        c.setColor(depth >= 3 ? new Color(66, 52, 42) : new Color(84, 68, 56));
        c.drawLine((int) x, (int) y, (int) x2, (int) y2);
        if (depth >= 3) {
            c.drawLine((int) x + 1, (int) y, (int) x2 + 1, (int) y2);
        }
        if (depth > 0) {
            deadBranch(c, r, x2, y2, ang - 0.45 - r.nextDouble() * 0.3, len * 0.62, depth - 1);
            deadBranch(c, r, x2, y2, ang + 0.4 + r.nextDouble() * 0.3, len * 0.58, depth - 1);
        }
    }

    static void tree(Graphics2D c, Random r, int x, int base, int size, int kind) {
        // cast shadow falls left (sun on the right)
        c.setColor(new Color(20, 70, 20, 80));
        c.fillOval(x - size - size / 2, base - 2, size * 2, 4);
        if (kind == 4) { // pine
            int h = size * 3;
            c.setColor(new Color(96, 66, 46));
            c.fillRect(x - 1, base - 4, 3, 4);
            int tiers = 4;
            for (int ti = 0; ti < tiers; ti++) {
                int ty = base - 4 - h + ti * h / (tiers + 1);
                int th = h / tiers + 4;
                int half = 3 + ti * size / 5;
                c.setColor(new Color(28, 92, 58));
                poly(c, x, ty, x - half, ty + th, x + half + 1, ty + th);
                c.setColor(new Color(50, 128, 74));
                poly(c, x + 1, ty + 1, x + 1, ty + th, x + half + 1, ty + th);
                c.setColor(new Color(22, 74, 46));
                c.fillRect(x - half, ty + th - 1, half * 2 + 1, 1);
            }
            return;
        }
        if (kind == 5) { // bush
            c.setColor(new Color(40, 118, 52));
            c.fillOval(x - size, base - size, size * 2, size + 2);
            c.setColor(new Color(70, 156, 66));
            c.fillOval(x - size + 3, base - size + 1, size + 2, size / 2 + 2);
            c.setColor(new Color(120, 196, 92));
            c.fillOval(x, base - size + 1, size / 2, 2);
            return;
        }
        boolean blossom = kind == 2 || kind == 3;
        int trunkH = size + 1;
        c.setColor(new Color(96, 64, 44));
        c.fillRect(x - 1, base - trunkH, 3, trunkH);
        c.setColor(new Color(140, 98, 64));
        c.fillRect(x + 1, base - trunkH, 1, trunkH);
        c.fillRect(x + 2, base - trunkH + 2, 2, 1);
        Color dark = blossom ? new Color(200, 106, 150) : new Color(36, 112, 52);
        Color mid = blossom ? new Color(238, 152, 188) : new Color(62, 150, 62);
        Color light = blossom ? new Color(255, 200, 220) : new Color(108, 190, 84);
        Color glint = blossom ? new Color(255, 236, 244) : new Color(160, 222, 110);
        int cy = base - trunkH - size + 3;
        int n = 5;
        int[][] cl = new int[n][3];
        for (int k = 0; k < n; k++) {
            double a = k / (double) n * TAU;
            cl[k][2] = (int) (size * (0.5 + r.nextDouble() * 0.2));
            cl[k][0] = x + (int) (Math.cos(a) * size * 0.45);
            cl[k][1] = cy + (int) (Math.sin(a) * size * 0.32);
        }
        c.setColor(dark);
        for (int[] b : cl) {
            disc(c, b[0], b[1] + 1, b[2]);
        }
        disc(c, x, cy, size * 0.7);
        c.setColor(mid);
        for (int[] b : cl) {
            disc(c, b[0] + 1, b[1] - 1, b[2] * 0.8);
        }
        c.setColor(light);
        for (int[] b : cl) {
            disc(c, b[0] + b[2] * 0.35 + 1, b[1] - b[2] * 0.35, b[2] * 0.42);
        }
        c.setColor(glint);
        for (int k = 0; k < size; k++) {
            c.fillRect(x + r.nextInt(size) - size / 4, cy - r.nextInt(size) + 2, 1, 1);
        }
        c.setColor(dark);
        for (int k = 0; k < size; k++) { // leaf texture
            c.fillRect(x - size + r.nextInt(size * 2), cy - size / 2 + r.nextInt(size), 1, 1);
        }
    }

    // ----------------------------------------------------------- water strips

    void paintWaterBaseClean(Graphics2D g, Random r) {
        for (int y = WATER_TOP; y < WATER_BOT + 6; y++) {
            double k = Math.min(1, (y - WATER_TOP) / (double) (WATER_BOT - WATER_TOP));
            g.setColor(mix(new Color(70, 150, 214), new Color(40, 104, 178), k));
            g.fillRect(0, y, SW, 1);
        }
    }

    void paintWaterBaseDirty(Graphics2D g, Random r) {
        for (int y = WATER_TOP; y < WATER_BOT + 6; y++) {
            double k = Math.min(1, (y - WATER_TOP) / (double) (WATER_BOT - WATER_TOP));
            g.setColor(mix(new Color(80, 86, 58), new Color(48, 52, 38), k));
            g.fillRect(0, y, SW, 1);
        }
    }

    void paintWaterTopClean(Graphics2D g, Random r) {
        // shoreline foam
        for (int x = 0; x < SW; x++) {
            if (hash(x + 77) < 0.7) {
                g.setColor(new Color(226, 244, 255, 200));
                g.fillRect(x, WATER_TOP, 1, 1);
            }
        }
        // perspective ripples: short & thin near the far bank, long near the viewer
        for (int i = 0; i < 260; i++) {
            int y = WATER_TOP + 2 + (int) (Math.pow(r.nextDouble(), 0.8) * (WATER_BOT - WATER_TOP - 2));
            double f = (y - WATER_TOP) / (double) (WATER_BOT - WATER_TOP);
            int x = r.nextInt(SW);
            int len = 2 + (int) (f * 12) + r.nextInt(4);
            Color c = r.nextInt(3) == 0 ? new Color(214, 240, 255, 200) : new Color(140, 204, 244, 170);
            wrapped(g, gg -> {
                gg.setColor(c);
                gg.fillRect(x, y, len, 1);
            });
        }
        // reeds & cattails by the far bank
        for (int i = 0; i < 12; i++) {
            int x = r.nextInt(SW);
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                for (int k = 0; k < 6; k++) {
                    int rx = x + k * 2 + rr.nextInt(2);
                    int rh = 6 + rr.nextInt(9);
                    c.setColor(new Color(60, 140, 60));
                    c.fillRect(rx, WATER_TOP + 3 - rh, 1, rh);
                    if (k % 2 == 0) {
                        c.setColor(new Color(130, 84, 50));
                        c.fillRect(rx, WATER_TOP + 3 - rh, 1, 3);
                    }
                }
            });
        }
        // lily pads (3D-ish: dark rim, lit top, pink flowers)
        for (int i = 0; i < 22; i++) {
            int x = r.nextInt(SW);
            int y = WATER_TOP + 6 + r.nextInt(26);
            double f = (y - WATER_TOP) / (double) (WATER_BOT - WATER_TOP);
            int pw = 7 + (int) (f * 6);
            boolean flower = r.nextInt(3) == 0;
            wrapped(g, c -> {
                c.setColor(new Color(30, 80, 110, 120));
                c.fillOval(x, y + 1, pw, 3);
                c.setColor(new Color(40, 120, 60));
                c.fillOval(x, y, pw, 3);
                c.setColor(new Color(84, 172, 84));
                c.fillOval(x + 1, y, pw - 3, 2);
                c.setColor(new Color(70, 150, 214));
                c.fillRect(x + pw / 2, y, 1, 2);
                if (flower) {
                    c.setColor(new Color(255, 180, 214));
                    c.fillRect(x + 2, y - 2, 3, 2);
                    c.setColor(new Color(255, 230, 240));
                    c.fillRect(x + 3, y - 3, 1, 1);
                    c.setColor(new Color(255, 236, 120));
                    c.fillRect(x + 3, y - 1, 1, 1);
                }
            });
        }
    }

    void paintWaterTopDirty(Graphics2D g, Random r) {
        // scum line along the bank
        for (int x = 0; x < SW; x++) {
            int len = 1 + (int) (hash(x + 99) * 3);
            g.setColor(new Color(176, 170, 128, 200));
            g.fillRect(x, WATER_TOP, 1, len);
        }
        // oil sheen streaks
        Color[] sheen = {new Color(150, 100, 170, 170), new Color(80, 160, 150, 160), new Color(200, 180, 90, 150),
            new Color(110, 116, 76, 200)};
        for (int i = 0; i < 220; i++) {
            int y = WATER_TOP + 3 + r.nextInt(WATER_BOT - WATER_TOP - 2);
            double f = (y - WATER_TOP) / (double) (WATER_BOT - WATER_TOP);
            int x = r.nextInt(SW);
            int len = 3 + (int) (f * 12) + r.nextInt(5);
            int ci = r.nextInt(sheen.length);
            wrapped(g, c -> {
                c.setColor(sheen[ci]);
                c.fillRect(x, y, len, 1);
                if (ci < 3) {
                    c.setColor(sheen[(ci + 1) % 3]);
                    c.fillRect(x + 1, y + 1, Math.max(1, len - 2), 1);
                }
            });
        }
        // foam blobs
        for (int i = 0; i < 26; i++) {
            int x = r.nextInt(SW), y = WATER_TOP + 2 + r.nextInt(8), w = 4 + r.nextInt(8);
            wrapped(g, c -> {
                c.setColor(new Color(200, 196, 160, 200));
                c.fillOval(x, y, w, 2);
            });
        }
        for (int i = 0; i < 30; i++) {
            trash.add(new double[] {i * (SW / 30.0) + r.nextInt(25), WATER_TOP + 6 + r.nextInt(26), r.nextInt(5)});
        }
    }

    // ----------------------------------------------------------- near plane

    static final double[][] NEAR_EDGE = {{4, 2.5, 0.0}, {9, 1.5, 1.7}};
    static final int NEAR_BASE = 303;

    static int nearEdge(double x) {
        return terrainY(NEAR_BASE, NEAR_EDGE, x);
    }

    /** 0 at the far edge of the near ground, 1 at the bottom of the screen. */
    static double depthF(int y) {
        return Math.max(0, Math.min(1, (y - NEAR_BASE) / (double) (H + 12 - NEAR_BASE)));
    }

    void paintNearClean(Graphics2D g, Random r) {
        for (int x = 0; x < SW; x++) {
            int y = nearEdge(x);
            for (int yy = y; yy < H + 12; yy += 2) {
                g.setColor(mix(new Color(128, 206, 98), new Color(66, 158, 54), depthF(yy)));
                g.fillRect(x, yy, 1, 2);
            }
            g.setColor(new Color(212, 192, 136));
            g.fillRect(x, y, 1, 1);
            g.setColor(new Color(160, 222, 110));
            g.fillRect(x, y + 1, 1, 1);
        }
        // perspective mowing bands
        for (int j = 1; j < 9; j++) {
            int y = NEAR_BASE + 3 + (int) (Math.pow(j / 9.0, 1.7) * 66);
            g.setColor(new Color(60, 140, 50, 50));
            g.fillRect(0, y, SW, 1 + j / 4);
        }
        for (int i = 0; i < 2200; i++) { // grass tufts, larger nearer the viewer
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 3 + (int) (r.nextDouble() * 70);
            double f = depthF(y);
            int th = 1 + (int) Math.round(f * 4);
            boolean light = r.nextInt(3) == 0;
            wrapped(g, c -> {
                c.setColor(light ? new Color(150, 220, 104) : new Color(48, 128, 46));
                c.fillRect(x, y - th, 1, th);
                if (th > 2) {
                    c.fillRect(x + 1, y - th + 1, 1, th - 1);
                }
            });
        }
        for (int i = 0; i < 90; i++) { // flowers
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 6 + r.nextInt(62);
            int sz = depthF(y) > 0.55 ? 2 : 1;
            int k = r.nextInt(4);
            Color petal = k == 0 ? new Color(255, 224, 70) : k == 1 ? new Color(255, 255, 250)
                    : k == 2 ? new Color(250, 140, 190) : new Color(176, 146, 255);
            wrapped(g, c -> {
                c.setColor(new Color(40, 110, 40));
                c.fillRect(x + sz, y + sz, 1, 2 + sz * 2);
                c.setColor(petal);
                c.fillRect(x, y + sz / 2, sz * 2 + 1, sz);
                c.fillRect(x + sz / 2, y - sz / 2, sz, sz * 2 + 1);
                c.setColor(new Color(250, 180, 50));
                c.fillRect(x + sz / 2 + (sz > 1 ? 0 : 0), y + sz / 2, sz, sz);
            });
        }
        for (int i = 0; i < 14; i++) { // rocks
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 10 + r.nextInt(52);
            double f = depthF(y);
            int rw = 5 + (int) (f * 12), rh = 3 + (int) (f * 6);
            wrapped(g, c -> {
                c.setColor(new Color(30, 70, 30, 90));
                c.fillOval(x - rw / 3, y + rh - 2, rw, 3);
                c.setColor(new Color(116, 118, 116));
                c.fillOval(x, y, rw, rh);
                c.setColor(new Color(160, 162, 158));
                c.fillOval(x + rw / 3, y, rw * 2 / 3, rh * 2 / 3);
                c.setColor(new Color(196, 198, 192));
                c.fillRect(x + rw / 2, y + 1, Math.max(1, rw / 4), 1);
                c.setColor(new Color(90, 150, 70));
                c.fillRect(x + 1, y + rh - 2, rw / 3, 1); // moss
            });
        }
        for (int i = 0; i < 8; i++) { // mushrooms
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 14 + r.nextInt(46);
            int s = 1 + (int) (depthF(y) * 2);
            wrapped(g, c -> {
                c.setColor(new Color(240, 232, 214));
                c.fillRect(x + s, y, s, s * 2);
                c.setColor(new Color(214, 50, 46));
                c.fillRect(x, y - s, s * 3, s + 1);
                c.setColor(new Color(255, 255, 255));
                c.fillRect(x + 1, y - s, 1, 1);
            });
        }
    }

    void paintNearDirty(Graphics2D g, Random r) {
        for (int x = 0; x < SW; x++) {
            int y = nearEdge(x);
            for (int yy = y; yy < H + 12; yy += 2) {
                g.setColor(mix(new Color(122, 116, 104), new Color(80, 76, 68), depthF(yy)));
                g.fillRect(x, yy, 1, 2);
            }
            g.setColor(new Color(150, 144, 130));
            g.fillRect(x, y, 1, 2);
            g.setColor(new Color(64, 60, 54));
            g.fillRect(x, y + 2, 1, 1);
        }
        for (int i = 0; i < 1600; i++) { // grit, larger nearer the viewer
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 4 + r.nextInt(68);
            int s = depthF(y) > 0.6 ? 2 : 1;
            g.setColor(r.nextBoolean() ? new Color(70, 66, 60) : new Color(130, 124, 112));
            g.fillRect(x, y, s, 1);
        }
        for (int i = 0; i < 18; i++) { // cracks
            int x0 = r.nextInt(SW);
            int y0 = NEAR_BASE + 8 + r.nextInt(58);
            int w = depthF(y0) > 0.5 ? 2 : 1;
            int[] dx = new int[10];
            int[] dy = new int[10];
            for (int k = 0; k < 10; k++) {
                dx[k] = 2 + r.nextInt(4);
                dy[k] = r.nextInt(3) - 1;
            }
            wrapped(g, c -> {
                c.setColor(new Color(52, 48, 44));
                int cx = x0, cy = y0;
                for (int k = 0; k < 10; k++) {
                    c.fillRect(cx, cy, dx[k], w);
                    cx += dx[k];
                    cy += dy[k];
                }
            });
        }
        for (int i = 0; i < 12; i++) { // oily puddles reflecting the smog
            int x = r.nextInt(SW);
            int y = NEAR_BASE + 10 + r.nextInt(52);
            double f = depthF(y);
            int w = 14 + (int) (f * 24), h = 3 + (int) (f * 5);
            wrapped(g, c -> {
                c.setColor(new Color(56, 58, 56));
                c.fillOval(x, y, w, h);
                c.setColor(new Color(150, 134, 104));
                c.fillOval(x + 2, y + 1, w - 4, Math.max(1, h - 2));
                c.setColor(new Color(140, 100, 160));
                c.fillRect(x + 4, y + h / 2, w / 3, 1);
                c.setColor(new Color(90, 160, 140));
                c.fillRect(x + w / 2, y + h / 2 + 1, w / 4, 1);
            });
        }
        for (int i = 0; i < 34; i++) { // litter
            int x = i * (SW / 34) + r.nextInt(24);
            int y = NEAR_BASE + 12 + r.nextInt(54);
            int kind = r.nextInt(6);
            double sc = 0.7 + depthF(y) * 0.9;
            wrapped(g, c -> litter(c, x, y, kind, sc));
        }
    }

    static void litter(Graphics2D c, int x, int y, int kind, double sc) {
        int s = (int) Math.round(10 * sc);
        c.setColor(new Color(20, 18, 16, 90)); // cast shadow (dim light from the left)
        c.fillOval(x + s / 4, y - 1, s + 3, Math.max(2, s / 3));
        switch (kind) {
            case 0, 1 -> { // trash bag
                Color dark = kind == 0 ? new Color(30, 34, 32) : new Color(50, 70, 46);
                Color midc = kind == 0 ? new Color(52, 58, 54) : new Color(74, 98, 66);
                Color hi = kind == 0 ? new Color(104, 112, 108) : new Color(120, 146, 106);
                c.setColor(dark);
                c.fillOval(x, y - s, s + 2, s);
                c.setColor(midc);
                c.fillOval(x + 1, y - s, s - 2, s - 3);
                c.setColor(hi);
                c.fillRect(x + s / 4, y - s + 2, Math.max(1, s / 5), Math.max(1, s / 6));
                c.setColor(dark);
                c.fillRect(x + s / 2, y - s - 2, 2, 3);
                c.fillRect(x + s / 2 - 1, y - s - 3, 1, 1);
                c.fillRect(x + s / 2 + 2, y - s - 3, 1, 1);
            }
            case 2 -> { // toxic barrel (cylinder)
                int bw = Math.max(5, s * 2 / 3), bh = s;
                cylinder(c, x, y - bh, bw, bh, new Color(60, 120, 64), 0.3);
                c.setColor(new Color(230, 200, 40));
                c.fillRect(x, y - bh / 2 - 1, bw, 2);
                c.setColor(new Color(30, 30, 30));
                c.fillRect(x + bw / 2 - 1, y - bh / 2 - 1, 2, 2);
                c.setColor(new Color(150, 220, 60, 200)); // leak
                c.fillOval(x + bw - 1, y - 2, s, 3);
            }
            case 3 -> { // tire
                c.setColor(new Color(24, 24, 26));
                c.fillOval(x, y - s / 2 - 1, s + 4, s / 2 + 2);
                c.setColor(new Color(56, 56, 58));
                c.fillOval(x + 1, y - s / 2 - 1, s + 1, s / 3);
                c.setColor(new Color(90, 86, 78));
                c.fillOval(x + s / 3 + 1, y - s / 3, s / 2, Math.max(1, s / 6));
            }
            case 4 -> { // crushed can + bottle
                c.setColor(new Color(196, 46, 40));
                c.fillRect(x, y - 3, Math.max(3, s / 2), 3);
                c.setColor(new Color(220, 220, 220));
                c.fillRect(x, y - 3, 1, 3);
                c.setColor(new Color(90, 160, 100));
                c.fillRect(x + s / 2 + 2, y - 2, Math.max(3, s / 2), 2);
                c.setColor(new Color(170, 220, 180));
                c.fillRect(x + s / 2 + 3, y - 2, 2, 1);
            }
            default -> { // soggy cardboard
                c.setColor(new Color(150, 120, 80));
                poly(c, x, y - 2, x + s / 3, y - s / 2, x + s + 2, y - s / 2 + 1, x + s, y);
                c.setColor(new Color(120, 94, 62));
                c.drawLine(x + 2, y - 2, x + s - 1, y - s / 2 + 2);
            }
        }
    }

    // ----------------------------------------------------------- blurred foreground

    void paintFgClean(Graphics2D g, Random r) {
        for (int cl = 0; cl < 14; cl++) {
            int cx = cl * (SW / 14) + r.nextInt(40);
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                int blades = 14 + rr.nextInt(12);
                for (int b = 0; b < blades; b++) {
                    int bx = cx + rr.nextInt(40) - 20;
                    int bh = 22 + rr.nextInt(42);
                    double lean = (rr.nextDouble() - 0.5) * 0.9;
                    int k = rr.nextInt(3);
                    c.setColor(k == 0 ? new Color(30, 82, 40) : k == 1 ? new Color(44, 106, 50) : new Color(64, 132, 60));
                    for (int yy = 0; yy < bh; yy++) {
                        double u = yy / (double) bh;
                        int w = u < 0.6 ? 2 : 1;
                        int x = bx + (int) Math.round(lean * u * u * bh * 0.5);
                        c.fillRect(x, H + 16 - yy, w, 1);
                    }
                }
                if (rr.nextInt(2) == 0) { // tall daisy
                    int fx = cx + rr.nextInt(20) - 10;
                    int fh = 44 + rr.nextInt(18);
                    c.setColor(new Color(40, 100, 44));
                    c.fillRect(fx, H + 16 - fh, 2, fh);
                    c.setColor(new Color(250, 250, 240));
                    c.fillOval(fx - 5, H + 16 - fh - 5, 12, 10);
                    c.setColor(new Color(250, 200, 60));
                    c.fillOval(fx - 1, H + 16 - fh - 2, 4, 4);
                }
            });
        }
    }

    void paintFgDirty(Graphics2D g, Random r) {
        for (int cl = 0; cl < 12; cl++) {
            int cx = cl * (SW / 12) + r.nextInt(50);
            long seed = r.nextLong();
            wrapped(g, c -> {
                Random rr = new Random(seed);
                int kind = rr.nextInt(3);
                if (kind == 0) { // rubble mound with rebar
                    int w = 40 + rr.nextInt(30), h = 14 + rr.nextInt(10);
                    c.setColor(new Color(62, 60, 56));
                    c.fillOval(cx - w / 2, H + 16 - h, w, h * 2);
                    c.setColor(new Color(92, 88, 82));
                    for (int k = 0; k < 8; k++) {
                        c.fillRect(cx - w / 3 + rr.nextInt(w * 2 / 3), H + 16 - h + rr.nextInt(h), 4 + rr.nextInt(4), 3);
                    }
                    c.setColor(new Color(110, 70, 50));
                    for (int k = 0; k < 3; k++) {
                        int rx = cx - 10 + rr.nextInt(20);
                        c.drawLine(rx, H + 16 - h + 2, rx + rr.nextInt(12) - 6, H + 16 - h - 12 - rr.nextInt(10));
                    }
                } else if (kind == 1) { // broken fence posts
                    for (int k = 0; k < 3; k++) {
                        int px = cx + k * 14;
                        int ph = 26 + rr.nextInt(24);
                        c.setColor(new Color(76, 60, 46));
                        c.fillRect(px, H + 16 - ph, 4, ph);
                        c.setColor(new Color(100, 82, 62));
                        c.fillRect(px, H + 16 - ph, 1, ph);
                    }
                    c.setColor(new Color(80, 80, 80));
                    c.drawLine(cx, H - 10, cx + 30, H - 6);
                    c.drawLine(cx, H - 22, cx + 30, H - 20);
                } else { // dead weeds
                    for (int b = 0; b < 14; b++) {
                        int bx = cx + rr.nextInt(30) - 15;
                        int bh = 14 + rr.nextInt(30);
                        double lean = (rr.nextDouble() - 0.5) * 1.2;
                        c.setColor(rr.nextBoolean() ? new Color(110, 94, 66) : new Color(84, 72, 52));
                        for (int yy = 0; yy < bh; yy++) {
                            double u = yy / (double) bh;
                            c.fillRect(bx + (int) Math.round(lean * u * u * bh * 0.5), H + 16 - yy, 1, 1);
                        }
                    }
                }
            });
        }
    }

    // =====================================================================
    // Shape helpers
    // =====================================================================

    /** Box with a lit top face and a receding right side face (2.5D). */
    static void box(Graphics2D g, int x, int base, int w, int h, int dep, Color front, Color side, Color top) {
        int dx = dep, dy = dep / 2;
        g.setColor(side);
        poly(g, x + w, base - h, x + w + dx, base - h - dy, x + w + dx, base - dy, x + w, base);
        g.setColor(top);
        poly(g, x, base - h, x + dx, base - h - dy, x + w + dx, base - h - dy, x + w, base - h);
        g.setColor(front);
        g.fillRect(x, base - h, w, h);
    }

    /** Vertical cylinder shaded across its width; {@code lightU} is where the highlight sits (0..1). */
    static void cylinder(Graphics2D g, int x, int top, int w, int h, Color base, double lightU) {
        for (int i = 0; i < w; i++) {
            double u = (i + 0.5) / w;
            double f = 0.62 + 0.55 * Math.max(0, 1 - Math.abs(u - lightU) * 1.7);
            g.setColor(shade(base, f));
            g.fillRect(x + i, top, 1, h);
        }
        int eh = Math.max(2, w / 3);
        g.setColor(shade(base, 1.18));
        g.fillOval(x, top - eh / 2, w, eh);
        g.setColor(shade(base, 0.7));
        g.fillOval(x + 1, top - eh / 2 + 1, Math.max(1, w - 2), Math.max(1, eh - 2));
    }

    static void poly(Graphics2D g, int... xy) {
        int n = xy.length / 2;
        int[] xs = new int[n], ys = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = xy[i * 2];
            ys[i] = xy[i * 2 + 1];
        }
        g.fillPolygon(xs, ys, n);
    }

    static void disc(Graphics2D g, double cx, double cy, double r) {
        int d = Math.max(1, (int) Math.round(r * 2));
        g.fillOval((int) Math.round(cx - r), (int) Math.round(cy - r), d, d);
    }

    // =====================================================================
    // Misc helpers
    // =====================================================================

    /**
     * Keeps an image in system memory. Without this, Direct3D caches frequently drawn
     * images in VRAM and every blit into the software frame buffer becomes a slow readback.
     */
    static BufferedImage noAccel(BufferedImage img) {
        img.setAccelerationPriority(0f);
        return img;
    }

    static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    static Color mix(Color a, Color b, double k) {
        k = Math.max(0, Math.min(1, k));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    static Color shade(Color c, double f) {
        return new Color(clamp((int) (c.getRed() * f)), clamp((int) (c.getGreen() * f)), clamp((int) (c.getBlue() * f)));
    }

    static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /** Fills an internal-space rectangle snapped to the frame buffer's pixel grid. */
    static void rect(Graphics2D g, double x, double y, double w, double h) {
        int px = (int) Math.floor(x * S);
        int py = (int) Math.floor(y * S);
        g.fillRect(px, py, Math.max(1, (int) Math.round(w * S)), Math.max(1, (int) Math.round(h * S)));
    }

    /** Fills an internal-space circle of radius {@code r} centred on (cx, cy). */
    static void oval(Graphics2D g, double cx, double cy, double r, Color c) {
        g.setColor(c);
        int d = (int) Math.round(r * 2 * S);
        g.fillOval((int) Math.round((cx - r) * S), (int) Math.round((cy - r) * S), d, d);
    }

    static double frac(double v) {
        return v - Math.floor(v);
    }

    /** Deterministic hash in [0, 1). */
    static double hash(int n) {
        long x = n * 0x9E3779B97F4A7C15L;
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 29;
        return (x >>> 11) * 0x1.0p-53;
    }
}
