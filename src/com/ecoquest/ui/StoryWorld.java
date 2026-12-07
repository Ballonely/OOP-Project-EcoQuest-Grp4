package com.ecoquest.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The 2.5D pixel diorama of Malinis Town used by the story cutscenes: the five districts (street,
 * park, market, beach, city) side by side along one long street, each in a clean and a wasted
 * (2050) version.
 *
 * <p>Projection is oblique: a world point (x along the street, z into the screen, y up) is drawn
 * at screen (x + z/2, BASE - z/2 - y), so every box shows its lit top, its front and its shaded
 * right side at a clean 45 degree pixel step. The ground is a slab with a visible soil edge in
 * front; hills and a far skyline scroll behind it with parallax.</p>
 *
 * <p>Ground and buildings are painted once into wide images (one set clean, one set wasted).
 * Each frame only the sky, the parallax layers and the moving things (waves, smoke, flies, the
 * bus, townsfolk, turbines...) are drawn, then the wasted layer is blended over the clean one
 * district by district, by how restored each district is.</p>
 */
final class StoryWorld {
    static final int VIEW_W = 320, VIEW_H = 180;
    static final int DW = 200, WORLD_W = DW * 5;
    static final int BASE = 144, ZMAX = 100, PATH_Z0 = 12, PATH_Z1 = 34;
    /** Camera range, so the view never leaves the painted world. */
    static final double CAM_MIN = -60, CAM_MAX = WORLD_W - VIEW_W + 40;

    private static final int PAD = 90, IMG_W = WORLD_W + PAD * 2;
    private static final double FAR_F = 0.18, MID_F = 0.42;
    private static final int BG_OFF = 40;
    private static final int HORIZON = BASE - ZMAX / 2;

    // static layers, [0] = wasted, [1] = clean
    private final BufferedImage[] ground = new BufferedImage[2];
    private final BufferedImage[] objects = new BufferedImage[2];
    private final BufferedImage[] far = new BufferedImage[2];
    private final BufferedImage[] mid = new BufferedImage[2];
    private final List<int[]> flies = new ArrayList<>();      // waste heaps: x, y, w, h (world screen coords)
    private final List<int[]> smoke = new ArrayList<>();      // waste chimneys: x, y (world screen coords)
    private final List<int[]> midSmoke = new ArrayList<>();   // waste stacks in the mid layer (image coords)
    private final List<int[]> turbines = new ArrayList<>();   // clean turbine hubs in the mid layer (image coords)

    private final BufferedImage layerClean = new BufferedImage(VIEW_W, VIEW_H, BufferedImage.TYPE_INT_ARGB);
    private final BufferedImage layerWaste = new BufferedImage(VIEW_W, VIEW_H, BufferedImage.TYPE_INT_ARGB);

    private double[] restore = new double[5];
    private int cam;

    // ------------------------------------------------------------------ projection

    static int px(double x, double z) { return (int) Math.floor(x + z / 2.0); }
    static int py(double z, double y) { return (int) Math.floor(BASE - z / 2.0 - y); }

    // ------------------------------------------------------------------ frame

    /**
     * Paints the view at camera {@code camX} (world x of the left edge), blending each district
     * between its wasted (0) and clean (1) look by {@code restoreByDistrict}.
     */
    void render(Graphics2D a, double camX, double[] restoreByDistrict, double t, boolean litter2026) {
        ensureStatic();
        restore = restoreByDistrict.clone();
        cam = (int) Math.round(Math.max(CAM_MIN, Math.min(CAM_MAX, camX)));

        float maxWaste = 0;
        for (int x = 0; x < VIEW_W; x += 4) maxWaste = Math.max(maxWaste, wasteAlpha(x));
        float minWaste = 1;
        for (int x = 0; x < VIEW_W; x += 4) minWaste = Math.min(minWaste, wasteAlpha(x));

        if (minWaste < 0.997f) paintLayer(layerClean, true, t, litter2026);
        if (maxWaste > 0.003f) paintLayer(layerWaste, false, t, false);

        if (minWaste >= 0.997f) {
            a.drawImage(layerWaste, 0, 0, null);
        } else {
            a.drawImage(layerClean, 0, 0, null);
            if (maxWaste > 0.003f) blendWaste(a);
        }
        // people are drawn over the blend at full strength, so nobody fades in or out like a ghost:
        // townsfolk where a district is mostly restored, masked survivors where it is mostly lost
        Graphics2D p = (Graphics2D) a.create();
        p.translate(-cam, 0);
        for (int i = 0; i < 5; i++) {
            if (!visible(i * DW)) continue;
            if (restore[i] >= 0.5) townsfolk(p, i, t);
            else survivor(p, i, t);
        }
        p.dispose();
    }

    private void blendWaste(Graphics2D a) {
        Composite old = a.getComposite();
        int x = 0;
        while (x < VIEW_W) {
            float al = wasteAlpha(x);
            int x2 = x + 2;
            while (x2 < VIEW_W && Math.abs(wasteAlpha(x2) - al) < 0.02f) x2 += 2;
            if (al > 0.003f) {
                a.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, al)));
                a.drawImage(layerWaste, x, 0, x2, VIEW_H, x, 0, x2, VIEW_H, null);
            }
            x = x2;
        }
        a.setComposite(old);
    }

    int camera() { return cam; }

    /** Screen x (in the view) of a world point. */
    int sx(double wx, double z) { return px(wx, z) - cam; }

    /** A character standing at world (wx, z): soft shadow, then the sprite with its feet there. */
    void actor(Graphics2D a, BufferedImage sprite, double wx, double z, int lift) {
        int fx = sx(wx, z), fy = py(z, 0);
        a.setColor(new Color(0, 0, 0, Math.max(30, 80 - lift * 6)));
        a.fillOval(fx - 6 + lift / 3, fy - 2, 12 - lift / 2, 4);
        a.drawImage(sprite, fx - 8, fy - 16 - lift, null);
    }

    /** How wasted a screen column looks: districts blend over a short band at their borders. */
    private float wasteAlpha(int screenX) {
        double wx = screenX + cam - 30;          // content stands ~60 deep, shifted right by the projection
        int i = (int) Math.floor(wx / DW);
        double local = wx - i * (double) DW;
        double r;
        if (i < 0) r = restore[0];
        else if (i > 4) r = restore[4];
        else if (local < 14 && i > 0) r = mix(restore[i - 1], restore[i], 0.5 + local / 28);
        else if (local > DW - 14 && i < 4) r = mix(restore[i], restore[i + 1], (local - (DW - 14)) / 28);
        else r = restore[i];
        return (float) (1 - clamp01(r));
    }

    private void paintLayer(BufferedImage img, boolean clean, double t, boolean litter) {
        int c = clean ? 1 : 0;
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        sky(g, clean, t);
        g.drawImage(far[c], -(int) Math.round(cam * FAR_F) - BG_OFF, 0, null);
        g.drawImage(mid[c], -(int) Math.round(cam * MID_F) - BG_OFF, 0, null);
        midAnimation(g, clean, t);
        g.drawImage(ground[c], -cam - PAD, 0, null);
        g.translate(-cam, 0);
        groundAnimation(g, clean, t);
        g.translate(cam, 0);
        g.drawImage(objects[c], -cam - PAD, 0, null);
        g.translate(-cam, 0);
        objectAnimation(g, clean, t);
        if (litter) litter2026(g);
        g.dispose();
    }

    // ------------------------------------------------------------------ sky and parallax

    private void sky(Graphics2D g, boolean clean, double t) {
        int top = clean ? 0x4FA8E8 : 0x1E1814, low = clean ? 0xC4E8F6 : 0xA85A34;
        for (int y = 0; y < HORIZON + 4; y += 3) {
            int col = mix(top, low, Math.pow(y / (double) HORIZON, 1.3));
            R(g, 0, y, VIEW_W, 3, col);
            if (y % 6 == 0) {                         // dithered band edge, pixel-art style
                int next = mix(top, low, Math.pow(Math.min(1, (y + 3) / (double) HORIZON), 1.3));
                for (int x = (y / 3) % 2; x < VIEW_W; x += 2) R(g, x, y + 2, 1, 1, next);
            }
        }
        int sunX = 262, sunY = 26;
        if (clean) {
            for (int k = 0; k < 8; k++) {             // slow turning rays
                double ang = t * 0.25 + k * Math.PI / 4;
                int rx = sunX + (int) Math.round(Math.cos(ang) * 16), ry = sunY + (int) Math.round(Math.sin(ang) * 16);
                R(g, rx, ry, 2, 2, 0xFFF4B0);
            }
            disc(g, sunX, sunY, 11, 0xFFF2A0);
            disc(g, sunX, sunY, 9, 0xFFE070);
            R(g, sunX - 5, sunY - 6, 3, 2, 0xFFFBE0);
            for (int k = 0; k < 4; k++) {             // clouds
                int cx = (int) Math.floorMod((long) (k * 97 + t * 4 - cam * 0.08), VIEW_W + 70) - 35;
                int cy = 14 + k * 11 % 30;
                cloud(g, cx, cy, 0xF6FBFF, 0xC8DDEA);
            }
        } else {
            disc(g, sunX, sunY, 10, 0x8A4A2E);
            disc(g, sunX, sunY, 8, 0x9A5634);
            Composite old = g.getComposite();
            g.setComposite(AlphaComposite.SrcOver.derive(0.5f));
            for (int k = 0; k < 5; k++) {             // drifting smog banks
                int cx = (int) Math.floorMod((long) (k * 83 + t * 7 - cam * 0.1), VIEW_W + 120) - 60;
                g.setColor(new Color(k % 2 == 0 ? 0x5A4436 : 0x6A5040));
                g.fillOval(cx, 10 + k * 13, 90, 12);
            }
            g.setComposite(old);
        }
    }

    private static void cloud(Graphics2D g, int x, int y, int light, int shadow) {
        R(g, x + 2, y + 4, 26, 4, shadow);
        R(g, x, y + 2, 30, 4, light);
        R(g, x + 6, y, 12, 3, light);
        R(g, x + 14, y - 2, 8, 3, light);
        R(g, x + 2, y + 6, 24, 1, shadow);
    }

    private void buildFar(boolean clean) {
        int w = VIEW_W + (int) (WORLD_W * FAR_F) + BG_OFF * 2 + 40;
        BufferedImage img = new BufferedImage(w, VIEW_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        for (int x = 0; x < w; x++) {
            if (clean) {
                int y1 = (int) (66 + 8 * Math.sin(x * 0.021) + 5 * Math.sin(x * 0.05 + 1));
                R(g, x, y1, 1, HORIZON + 6 - y1, 0xA6D2CC);
                R(g, x, y1, 1, 1, 0xC6E6E0);
                int y2 = (int) (79 + 6 * Math.sin(x * 0.033 + 2) + 3 * Math.sin(x * 0.09));
                R(g, x, y2, 1, HORIZON + 6 - y2, 0x86C2A2);
                R(g, x, y2, 1, 1, 0xA8DABA);
                if (rnd(x, 3) % 9 == 0) R(g, x, y2 + 2 + rnd(x, 4) % 6, 1, 2, 0x5E9E7A);   // far trees
            } else {
                int y1 = (int) (56 + 14 * Math.sin(x * 0.017) + 8 * Math.sin(x * 0.043 + 1));
                for (int y = y1; y < HORIZON + 6; y += 2) {
                    int k = rnd(x / 2 + y * 31, 5) % 7;
                    int[] pal = {0x4A3A2E, 0x54402F, 0x3E3026, 0x5A4A3A, 0x6A4A36, 0x4E4438, 0x5C3E2C};
                    R(g, x, y, 1, 2, pal[k]);
                }
                R(g, x, y1, 1, 1, 0x7A5A44);
                int y2 = (int) (77 + 7 * Math.sin(x * 0.04) + 3 * Math.sin(x * 0.11 + 2));
                R(g, x, y2, 1, HORIZON + 6 - y2, 0x3A2C22);
            }
        }
        if (!clean) {                                   // landfill cranes
            for (int cx = 60; cx < w; cx += 170) {
                R(g, cx, 44, 2, 30, 0x2E241E);
                R(g, cx - 18, 44, 34, 2, 0x2E241E);
                R(g, cx - 16, 46, 1, 8, 0x2E241E);
            }
        }
        g.dispose();
        far[clean ? 1 : 0] = img;
    }

    private void buildMid(boolean clean) {
        int w = VIEW_W + (int) (WORLD_W * MID_F) + BG_OFF * 2 + 40;
        BufferedImage img = new BufferedImage(w, VIEW_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        int x = 0, n = 0;
        while (x < w) {
            int bw = 8 + rnd(n, 1) % 14, bh = 8 + rnd(n, 2) % 26;
            int body = clean ? (n % 2 == 0 ? 0x9CC0D2 : 0xB0CEDC) : (n % 2 == 0 ? 0x3A2C26 : 0x44342C);
            R(g, x, HORIZON + 4 - bh, bw, bh + 2, body);
            R(g, x, HORIZON + 4 - bh, 1, bh + 2, clean ? 0xC8E0EA : 0x4E3E34);
            for (int wy = HORIZON + 7 - bh; wy < HORIZON; wy += 4)
                for (int wx = x + 2; wx < x + bw - 1; wx += 3)
                    if (rnd(wx * 7 + wy, n) % (clean ? 3 : 9) == 0) R(g, wx, wy, 1, 2, clean ? 0xE6F2F8 : 0xC08040);
            if (!clean && rnd(n, 7) % 4 == 0) {          // smokestack
                int sxp = x + bw / 2;
                R(g, sxp, HORIZON + 4 - bh - 14, 3, 14, 0x2E2420);
                midSmoke.add(new int[] {sxp + 1, HORIZON + 4 - bh - 15});
            }
            if (clean && rnd(n, 8) % 4 == 0) {           // wind turbine
                int tx = x + bw + 4, top = HORIZON - 30 - rnd(n, 9) % 10;
                R(g, tx, top, 1, HORIZON + 4 - top, 0xF0F6FA);
                turbines.add(new int[] {tx, top});
            }
            x += bw + 1 + rnd(n, 3) % 6;
            n++;
        }
        g.dispose();
        mid[clean ? 1 : 0] = img;
    }

    private void midAnimation(Graphics2D g, boolean clean, double t) {
        int off = -(int) Math.round(cam * MID_F) - BG_OFF;
        if (clean) {
            g.setColor(new Color(0xF8FBFF));
            for (int[] tb : turbines) {
                int hx = tb[0] + off, hy = tb[1];
                if (hx < -12 || hx > VIEW_W + 12) continue;
                for (int k = 0; k < 3; k++) {
                    double ang = t * 2.2 + k * Math.PI * 2 / 3 + tb[0];
                    g.drawLine(hx, hy, hx + (int) Math.round(Math.cos(ang) * 7), hy + (int) Math.round(Math.sin(ang) * 7));
                }
                R(g, hx - 1, hy - 1, 2, 2, 0xD8E4EC);
            }
        } else {
            Composite old = g.getComposite();
            for (int[] s : midSmoke) {
                int sxp = s[0] + off;
                if (sxp < -20 || sxp > VIEW_W + 20) continue;
                for (int k = 0; k < 4; k++) {
                    double rise = (t * 5 + k * 5 + s[0]) % 20;
                    g.setComposite(AlphaComposite.SrcOver.derive((float) (0.55 * (1 - rise / 20))));
                    int r = 2 + (int) (rise / 6);
                    g.setColor(new Color(0x4A403A));
                    g.fillOval(sxp - r + (int) (rise / 3), s[1] - (int) rise - r, r * 2, r * 2);
                }
            }
            g.setComposite(old);
        }
    }

    // ------------------------------------------------------------------ static world

    private void ensureStatic() {
        if (ground[1] != null) return;
        for (int c = 0; c < 2; c++) {
            boolean clean = c == 1;
            buildFar(clean);
            buildMid(clean);
            ground[c] = new BufferedImage(IMG_W, VIEW_H, BufferedImage.TYPE_INT_ARGB);
            objects[c] = new BufferedImage(IMG_W, VIEW_H, BufferedImage.TYPE_INT_ARGB);
            Graphics2D gg = ground[c].createGraphics();
            gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            gg.translate(PAD, 0);
            Graphics2D go = objects[c].createGraphics();
            go.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            go.translate(PAD, 0);
            for (int i = 0; i < 5; i++) {
                paintGround(gg, i, clean);
                paintObjects(go, i, clean);
            }
            gg.dispose();
            go.dispose();
        }
    }

    private void paintGround(Graphics2D g, int i, boolean clean) {
        int X = i * DW, x0 = i == 0 ? -PAD : X, x1 = i == 4 ? WORLD_W + PAD : X + DW;
        int haze = clean ? 0xD2E8EE : 0x7A5A44;
        switch (i) {
            case 0 -> {
                plane(g, x0, x1, 0, PATH_Z0, clean ? 0x5A5E66 : 0x2E2E30, haze);
                for (int k = x0; k < x1; k += 16) R(g, px(k, 6), py(6, 0) - 1, 7, 1, clean ? 0xE8E2C8 : 0x5A5A50);
                plane(g, x0, x1, PATH_Z0, PATH_Z1, clean ? 0xCFC6B4 : 0x6A6258, haze);
                tiles(g, x0, x1, PATH_Z0, PATH_Z1, 10, 10, clean ? 0xAFA694 : 0x4E4840);
                plane(g, x0, x1, PATH_Z1, ZMAX, clean ? 0x5FB33A : 0x4A3E30, haze);
                specks(g, x0, x1, PATH_Z1, ZMAX, clean ? 0x4A9A2E : 0x3A3026, clean ? 0x8FD86A : 0x5E4E3A, 11);
                if (!clean) cracks(g, x0, x1, 0, PATH_Z1, 0x1E1A17, 12);
            }
            case 1 -> {
                plane(g, x0, x1, 0, ZMAX, clean ? 0x58B040 : 0x5E5A34, haze);
                specks(g, x0, x1, 0, ZMAX, clean ? 0x46982E : 0x4A4628, clean ? 0x86D466 : 0x7A7444, 21);
                plane(g, x0, x1, PATH_Z0 + 2, PATH_Z1 - 2, clean ? 0xD2AE74 : 0x5A4A36, haze);
                specks(g, x0, x1, PATH_Z0 + 2, PATH_Z1 - 2, clean ? 0xB8935A : 0x46382A, clean ? 0xE6C892 : 0x6A5A44, 22);
            }
            case 2 -> {
                plane(g, x0, x1, 0, ZMAX, clean ? 0xD8B890 : 0x5A4A3A, haze);
                checker(g, x0, x1, 0, ZMAX, 8, clean ? 0xC8A47A : 0x4A3E32);
                tiles(g, x0, x1, 0, ZMAX, 8, 8, clean ? 0xB08C64 : 0x3A3028);
                if (!clean) stains(g, x0, x1, 0, ZMAX, 0x2E2A1C, 31);
            }
            case 3 -> {
                plane(g, x0, x1, 0, 56, clean ? 0xEAD08A : 0x8A7A5A, haze);
                specks(g, x0, x1, 0, 56, clean ? 0xD8BA72 : 0x7A6A4A, clean ? 0xF6E4A8 : 0x9A8A66, 41);
                plane(g, x0, x1, PATH_Z0, PATH_Z1 - 2, clean ? 0xB98A52 : 0x5A4630, haze);
                for (int k = x0; k < x1; k += 6)
                    for (int zz = PATH_Z0; zz < PATH_Z1 - 2; zz += 2) R(g, px(k, zz), py(zz, 0) - 1, 1, 1, clean ? 0x8A6238 : 0x3A2C20);
                for (int zz = 56; zz < ZMAX; zz += 2) {
                    int water = mix(clean ? 0x3A9AE0 : 0x4E4E34, clean ? 0x1E6AB0 : 0x3A3A26, (zz - 56) / 44.0);
                    R(g, px(x0, zz), py(zz, 0) - 1, x1 - x0, 1, mix(water, haze, 0.3 * zz / ZMAX));
                }
                R(g, px(x0, 56), py(56, 0) - 1, x1 - x0, 1, clean ? 0xF4FAFF : 0x8A8A60);   // foam line
                R(g, px(x0, 58), py(58, 0) - 1, x1 - x0, 1, clean ? 0xA8DAF6 : 0x6A6A48);
            }
            default -> {
                plane(g, x0, x1, 0, PATH_Z0, clean ? 0x6FB848 : 0x4A4436, haze);
                plane(g, x0, x1, PATH_Z0, PATH_Z1, clean ? 0xC2C6CE : 0x5A5A5E, haze);
                tiles(g, x0, x1, PATH_Z0, PATH_Z1, 12, 11, clean ? 0xA2A6AE : 0x46464A);
                plane(g, x0, x1, PATH_Z1, 64, clean ? 0x50545C : 0x2A2A2C, haze);
                for (int k = x0; k < x1; k += 14) R(g, px(k, 48), py(48, 0) - 1, 7, 1, clean ? 0xF2E28A : 0x5A5440);
                for (int s = 0; s < 6; s++)                                        // crosswalk
                    for (int zz = PATH_Z1; zz < 64; zz += 2) R(g, px(X + 150 + s * 4, zz), py(zz, 0) - 1, 2, 1, clean ? 0xF0F0EC : 0x6A6A66);
                plane(g, x0, x1, 64, ZMAX, clean ? 0xAEB2BA : 0x4A4844, haze);
                tiles(g, x0, x1, 64, ZMAX, 16, 12, clean ? 0x9498A0 : 0x3A3836);
                if (!clean) cracks(g, x0, x1, PATH_Z1, 64, 0x161616, 51);
            }
        }
        // the slab's front edge: a cut through the ground, like a diorama
        int lip, body, band;
        switch (i) {
            case 3 -> { lip = clean ? 0xF6E4A8 : 0x9A8A66; body = clean ? 0xD8B472 : 0x6E5E42; band = clean ? 0xC49E5E : 0x5E4E36; }
            case 4 -> { lip = clean ? 0xD2D6DC : 0x6A6A6E; body = clean ? 0x9A9EA6 : 0x46464A; band = clean ? 0x868A92 : 0x3A3A3E; }
            case 2 -> { lip = clean ? 0xE8CCA4 : 0x6A5A48; body = clean ? 0x9A6A3E : 0x3E3024; band = clean ? 0x86582E : 0x32261C; }
            default -> { lip = clean ? 0x8FD86A : 0x6E5E46; body = clean ? 0x8A5A2E : 0x3E3226; band = clean ? 0x744A24 : 0x30261C; }
        }
        R(g, x0, BASE, x1 - x0, VIEW_H - BASE, body);
        R(g, x0, BASE, x1 - x0, 1, lip);
        for (int y = BASE + 6; y < VIEW_H; y += 9) R(g, x0, y, x1 - x0, 2, band);
        for (int k = 0; k < (x1 - x0) / 9; k++) {
            int rx = x0 + rnd(k, 60 + i) % (x1 - x0), ry = BASE + 3 + rnd(k, 70 + i) % (VIEW_H - BASE - 4);
            int rock = clean ? (i == 3 ? 0xE6CC8A : 0x6E4A2A) : (rnd(k, 80) % 3 == 0 ? 0x5A7A9A : 0x2A221A);
            R(g, rx, ry, 2, 1, rock);
        }
    }

    private void paintObjects(Graphics2D g, int i, boolean clean) {
        int X = i * DW;
        switch (i) {
            case 0 -> residential(g, X, clean);
            case 1 -> park(g, X, clean);
            case 2 -> market(g, X, clean);
            case 3 -> beach(g, X, clean);
            default -> city(g, X, clean);
        }
    }

    // ---------- districts (objects back to front)

    private void residential(Graphics2D g, int X, boolean clean) {
        if (clean) tree(g, X + 182, 86, 1.0, true);
        else deadTree(g, X + 182, 86, 1.0);
        house(g, X + 12, 62, 56, 28, 30, 14, clean ? 0xEFE3C8 : 0x6A6258, clean ? 0xC0503A : 0x3E302A, clean);
        house(g, X + 98, 60, 52, 26, 26, 12, clean ? 0xD8E8F0 : 0x5A5A58, clean ? 0x3C7BC8 : 0x30302E, clean);
        if (clean) {
            bush(g, X + 74, 56, 0x3F9B3F);
            bush(g, X + 158, 58, 0x4FA84A);
        }
        fence(g, X + 2, X + 176, 52, clean);
        if (clean) for (int k = 0; k < 14; k++) R(g, px(X + 6 + k * 12, 50), py(50, 0) - 2, 1, 1, k % 2 == 0 ? 0xF25A5A : 0xFFE070);
        box(g, X + 84, 40, 4, 4, 7, clean ? 0x3C7BC8 : 0x3A3A44);            // mailbox
        lamp(g, X + 150, 36, clean);
        if (!clean) {
            heap(g, X + 78, 48, 24, 12, TRASH, 1);
            heap(g, X + 30, 44, 18, 9, TRASH, 2);
            heap(g, X + 168, 42, 26, 13, TRASH, 3);
            heap(g, X + 120, 20, 12, 5, TRASH, 4);
        }
    }

    private void park(Graphics2D g, int X, boolean clean) {
        if (clean) {
            tree(g, X + 20, 88, 1.2, true);
            tree(g, X + 164, 90, 1.1, true);
        } else {
            deadTree(g, X + 20, 88, 1.2);
            deadTree(g, X + 164, 90, 1.1);
        }
        pond(g, X + 96, 64, 40, 16, clean);
        if (clean) tree(g, X + 188, 60, 0.9, true);
        else deadTree(g, X + 188, 60, 0.9);
        bench(g, X + 52, 40, clean);
        lamp(g, X + 132, 38, clean);
        if (clean) {
            flowerBed(g, X + 140, 44, 22, 8);
            flowerBed(g, X + 10, 42, 18, 8);
        } else {
            heap(g, X + 140, 46, 26, 12, TRASH, 5);
            heap(g, X + 30, 50, 18, 9, TRASH, 6);
            g.setColor(new Color(0x1E1A17));                                   // old tire
            g.drawOval(px(X + 108, 40) - 4, py(40, 0) - 7, 8, 7);
            g.drawOval(px(X + 108, 40) - 2, py(40, 0) - 5, 4, 3);
        }
    }

    private void market(Graphics2D g, int X, boolean clean) {
        stall(g, X + 14, 64, 52, 16, clean ? 0xD9443A : 0x6A5A48, clean);
        stall(g, X + 104, 66, 52, 16, clean ? 0x3F9B3F : 0x5A4E40, clean);
        if (clean) {
            for (int k = 0; k < 40; k++) {                                        // string lights
                int lx = px(X + 40 + k * 2, 70), ly = py(70, 34) + (int) Math.round(Math.sin(k / 40.0 * Math.PI) * 5);
                R(g, lx, ly, 1, 1, 0x3A3A3A);
                if (k % 5 == 0) R(g, lx, ly + 1, 1, 1, 0xFFE070);
            }
            box(g, X + 76, 50, 10, 10, 8, 0xB98A52);
            box(g, X + 78, 50, 8, 8, 16, 0xA8784A);
            produceTop(g, X + 78, 50, 8, 8, 16, 2);
            box(g, X + 170, 48, 12, 10, 7, 0xB98A52);
            produceTop(g, X + 170, 48, 12, 10, 7, 4);
        } else {
            heap(g, X + 44, 50, 28, 12, ROTTEN, 7);
            heap(g, X + 136, 52, 24, 11, ROTTEN, 8);
            heap(g, X + 90, 28, 14, 6, ROTTEN, 9);
            box(g, X + 76, 48, 10, 10, 5, 0x5A4630);
        }
    }

    private void beach(Graphics2D g, int X, boolean clean) {
        if (clean) palm(g, X + 182, 50, 1.0, true);
        else palm(g, X + 182, 50, 1.0, false);
        if (clean) {
            towel(g, X + 96, 38, 22, 8, 0x3C7BC8);
            box(g, X + 66, 44, 8, 6, 4, 0xE6C27A);                                // sandcastle
            box(g, X + 68, 46, 4, 4, 7, 0xE6C27A);
            umbrella(g, X + 120, 42, true);
        } else {
            umbrella(g, X + 120, 42, false);
            heap(g, X + 104, 44, 28, 10, BOTTLES, 10);
            heap(g, X + 50, 40, 18, 8, BOTTLES, 11);
            R(g, px(X + 80, 8), py(8, 0) - 2, 4, 1, 0xC8C8C0);                    // dead fish
            R(g, px(X + 84, 8), py(8, 0) - 3, 1, 3, 0xC8C8C0);
        }
        palm(g, X + 24, 46, 1.15, clean);
    }

    private void city(Graphics2D g, int X, boolean clean) {
        building(g, X + 6, 74, 40, 26, 84, clean ? 0x7FA8C8 : 0x3E3E46, clean, 1);
        building(g, X + 152, 70, 40, 28, 94, clean ? 0xC8B8A0 : 0x46423E, clean, 4);
        building(g, X + 54, 66, 46, 32, 112, clean ? 0x9AB8D0 : 0x46464E, clean, 2);
        building(g, X + 110, 76, 34, 24, 70, clean ? 0x88B890 : 0x3A3A40, clean, 3);
        if (clean) {
            tree(g, X + 48, 64, 0.7, true);
            tree(g, X + 104, 64, 0.7, true);
        } else {
            deadTree(g, X + 48, 64, 0.7);
            box(g, X + 192, 82, 6, 6, 44, 0x5A4A40);                                // smokestack
            smoke.add(new int[] {px(X + 195, 82), py(82, 46)});
            int[] cars = {0x8A3A30, 0x3A5A8A, 0x7A7A40, 0x5A5A5A, 0x6A3A5A};
            for (int k = 0; k < 5; k++) car(g, X + 4 + k * 38, 40 + (k % 2) * 10, cars[k]);
        }
    }

    // ---------- objects

    private static void house(Graphics2D g, int x, int z, int w, int d, int h, int rh, int wall, int roof, boolean clean) {
        groundShadow(g, x + w, z, d, 12);
        int fx = px(x, z), fy = py(z, h), hd = d / 2;
        box(g, x, z, w, d, h, wall, shade(wall, 1.1), shade(wall, 0.72));
        for (int c = 1; c <= hd; c++) {                                           // gable on the side
            int zz = z + 2 * c;
            int extra = (int) Math.round(rh * (1 - Math.abs(zz - (z + d / 2.0)) / (d / 2.0)));
            if (extra > 0) R(g, fx + w - 1 + c, fy - c - extra, 1, extra + 1, shade(wall, 0.66));
        }
        int yEave = py(z, h), yRidge = py(z + d / 2.0, h + rh);
        for (int y = yRidge; y <= yEave; y++) {                                   // roof slope facing us
            double tt = (yEave - y) / (double) (yEave - yRidge);
            double zz = z + tt * d / 2.0;
            int col = (yEave - y) % 3 == 0 ? shade(roof, 0.82) : roof;
            if (y == yRidge) col = shade(roof, 1.25);
            if (y == yEave) col = shade(roof, 0.6);
            R(g, px(x - 2, zz), y, w + 4, 1, col);
        }
        // chimney
        int cxw = x + w * 7 / 10;
        box(g, cxw, z + d / 2 - 2, 4, 4, h + rh + 3, clean ? 0x9A4A3A : 0x3A2A24);
        if (!clean) {
            R(g, px(x + 10, z + 8), py(z + 8, h + 5), 4, 2, 0x1E1A17);           // holes in the roof
            R(g, px(x + w - 16, z + 14), py(z + 14, h + 8), 3, 2, 0x1E1A17);
        }
        // front: door, windows, flower boxes
        int bottom = py(z, 0);
        int doorX = fx + w / 2 - 4;
        R(g, doorX, bottom - 13, 8, 13, clean ? 0x7A4A2A : 0x2A201A);
        R(g, doorX + 1, bottom - 12, 6, 1, clean ? 0x9A6A3A : 0x3A2E24);
        R(g, doorX + 6, bottom - 7, 1, 1, clean ? 0xFFE070 : 0x5A4A30);
        int[] wxs = {fx + 5, fx + w - 13};
        for (int wx : wxs) {
            int wy = fy + 6;
            R(g, wx - 1, wy - 1, 10, 9, clean ? 0xF4F4F0 : 0x4A443E);
            R(g, wx, wy, 8, 7, clean ? 0x8ED0F0 : 0x161412);
            if (clean) {
                R(g, wx, wy, 3, 2, 0xDDF2FC);
                R(g, wx + 4, wy, 1, 7, 0xF4F4F0);
                R(g, wx, wy + 3, 8, 1, 0xF4F4F0);
                R(g, wx - 1, wy + 8, 10, 2, 0x8A5A2E);
                for (int f = 0; f < 4; f++) R(g, wx + f * 2, wy + 7, 1, 1, f % 2 == 0 ? 0xF25A5A : 0xFFE070);
            } else {
                R(g, wx - 2, wy + 2, 12, 1, 0x8A6A42);                             // boarded up
                R(g, wx - 2, wy + 5, 12, 1, 0x7A5A36);
            }
        }
        if (!clean) for (int k = 0; k < w; k += 5) R(g, fx + k, fy, 1, 3 + rnd(k, x) % 9, shade(wall, 0.8));   // grime
    }

    private static void building(Graphics2D g, int x, int z, int w, int d, int h, int body, boolean clean, int seed) {
        groundShadow(g, x + w, z, d, 14);
        int fx = px(x, z), fy = py(z, h), hd = d / 2;
        box(g, x, z, w, d, h, body, shade(body, 1.18), shade(body, 0.7));
        R(g, fx, fy, 1, h, shade(body, 1.12));
        for (int wy = fy + 5; wy < fy + h - 8; wy += 7)                          // front windows
            for (int wx = fx + 4; wx < fx + w - 4; wx += 6) {
                int hash = rnd(wx * 13 + wy, seed) % 10;
                int col = clean ? (hash < 3 ? 0xF2E8A0 : 0xBFE3FA) : (hash == 0 ? 0x8A6A3A : 0x14120F);
                R(g, wx, wy, 3, 4, col);
                if (clean) R(g, wx, wy, 1, 1, 0xF4FAFF);
                else if (hash == 1) R(g, wx + 1, wy + 1, 1, 2, 0x3A3A3A);         // cracked
            }
        for (int c0 = 3; c0 < hd - 2; c0 += 5)                                      // side windows
            for (int wy = 5; wy < h - 8; wy += 7)
                for (int cc = 0; cc < 2; cc++) {
                    int hash = rnd(c0 * 17 + wy, seed + 5) % 10;
                    int col = clean ? (hash < 3 ? 0xC8BE7A : 0x8EB2CA) : (hash == 0 ? 0x6A5230 : 0x0E0C0A);
                    R(g, fx + w - 1 + c0 + cc, fy - (c0 + cc) + wy, 1, 4, col);
                }
        R(g, fx + w / 2 - 4, py(z, 0) - 9, 8, 9, clean ? 0x2E3A4A : 0x161412);   // entrance
        if (clean) {
            R(g, fx + w / 2 - 3, py(z, 0) - 8, 2, 8, 0x8EC8E8);
            // rooftop: solar panels or a garden
            for (int r = 2; r < hd - 1; r++) {
                int y = fy - r;
                for (int k = 3; k < w - 3; k++) {
                    int xx = fx + r + k;
                    if (seed % 2 == 0) R(g, xx, y, 1, 1, (k % 6 == 0 || r % 4 == 0) ? 0x9AB0D0 : 0x2E4E8A);
                    else if (rnd(xx, y + seed) % 3 == 0) R(g, xx, y, 1, 1, rnd(xx, y) % 2 == 0 ? 0x5FB33A : 0x3F9B3F);
                }
            }
        } else {
            for (int k = 0; k < 6; k++) R(g, fx + 3 + rnd(k, seed) % (w - 6), fy - 2 - rnd(k, seed + 1) % Math.max(1, hd - 3), 2, 1, 0x1E1A17);
            for (int k = 0; k < w; k += 4) R(g, fx + k, fy, 1, 4 + rnd(k, seed) % 14, shade(body, 0.8));
        }
        R(g, fx + w / 3, fy - hd / 2 - 6, 1, 6, clean ? 0xD8DEE6 : 0x2A2A2A);       // antenna
    }

    private static void stall(Graphics2D g, int x, int z, int w, int d, int awning, boolean clean) {
        groundShadow(g, x + w, z, d, 10);
        int post = clean ? 0x6B4A2A : 0x3E3026;
        box(g, x + 1, z + d - 2, 2, 2, 26, post);                                  // back posts
        box(g, x + w - 3, z + d - 2, 2, 2, clean ? 26 : 18, post);
        box(g, x + 2, z + 2, w - 4, d - 4, 10, clean ? 0xB98A52 : 0x5A4630);       // counter
        if (clean) produceTop(g, x + 2, z + 2, w - 4, d - 4, 10, x);
        box(g, x + 1, z, 2, 2, clean ? 26 : 14, post);                             // front posts
        box(g, x + w - 3, z, 2, 2, 26, post);
        int yBack = py(z + d, 30), yFront = py(z - 4, 24);
        for (int y = yBack; y <= yFront; y++) {                                    // sloped striped awning
            double tt = (y - yBack) / (double) Math.max(1, yFront - yBack);
            double zz = z + d - tt * (d + 4);
            int left = px(x - 2, zz);
            for (int s = 0; s < w + 4; s += 5) {
                if (!clean && rnd(s, y) % 5 == 0) continue;                         // torn
                int col = (s / 5) % 2 == 0 ? awning : (clean ? 0xF4F0E8 : 0x4A3E32);
                R(g, left + s, y, Math.min(5, w + 4 - s), 1, tt > 0.85 ? shade(col, 0.8) : col);
            }
        }
        int left = px(x - 2, z - 4);
        for (int s = 0; s < w + 4; s += 4) {                                       // scalloped edge
            int col = (s / 5) % 2 == 0 ? awning : (clean ? 0xF4F0E8 : 0x4A3E32);
            R(g, left + s, yFront + 1, 3, 1, shade(col, 0.75));
            if (clean) R(g, left + s + 1, yFront + 2, 1, 1, shade(col, 0.75));
        }
    }

    private static void produceTop(Graphics2D g, int x, int z, int w, int d, int h, int seed) {
        int[] produce = {0xF08A24, 0x5FB33A, 0xD9443A, 0xF2D23A, 0x9A5AC8, 0xE86A8A};
        int fx = px(x, z), fy = py(z, h);
        for (int r = 1; r < d / 2; r++)
            for (int k = 1; k < w - 1; k += 2) R(g, fx + r + k, fy - r, 2, 1, produce[rnd(k + r * 7, seed) % produce.length]);
    }

    private static void tree(Graphics2D g, int x, int z, double s, boolean clean) {
        int bx = px(x, z), by = py(z, 0);
        int cr = (int) Math.round(11 * s);
        shadowOval(g, bx - cr / 2, by - 3, cr * 2, 5);
        int th = (int) Math.round(14 * s);
        R(g, bx - 1, by - th, 3, th, 0x6B4A2A);
        R(g, bx + 1, by - th, 1, th, 0x4E3420);
        int cy = by - th - cr + 4;
        disc(g, bx + 1, cy + 2, cr, 0x2E7A30);
        disc(g, bx, cy, cr - 1, 0x3F9B3F);
        disc(g, bx - cr / 3, cy - cr / 3, cr / 2, 0x5FB33A);
        R(g, bx - cr / 2, cy - cr / 2, 2, 1, 0x8FD86A);
        if (clean) for (int k = 0; k < 4; k++) R(g, bx - cr + 2 + rnd(k, x) % (cr * 2 - 4), cy - cr / 2 + rnd(k, z) % cr, 1, 1, 0x86CC5E);
    }

    private static void deadTree(Graphics2D g, int x, int z, double s) {
        int bx = px(x, z), by = py(z, 0);
        shadowOval(g, bx - 4, by - 2, 12, 4);
        int c = 0x4A3A2E, th = (int) Math.round(20 * s);
        R(g, bx - 1, by - th, 3, th, c);
        R(g, bx + 1, by - th, 1, th, 0x34281E);
        int y = by - th;
        R(g, bx - 8, y + 4, 7, 1, c);
        R(g, bx - 8, y, 1, 4, c);
        R(g, bx + 2, y - 2, 7, 1, c);
        R(g, bx + 8, y - 6, 1, 4, c);
        R(g, bx, y - 8, 1, 8, c);
        R(g, bx - 3, y - 6, 3, 1, c);
    }

    private static void bush(Graphics2D g, int x, int z, int col) {
        int bx = px(x, z), by = py(z, 0);
        shadowOval(g, bx - 4, by - 2, 14, 4);
        disc(g, bx, by - 4, 5, shade(col, 0.8));
        disc(g, bx - 1, by - 5, 4, col);
        R(g, bx - 3, by - 8, 2, 1, shade(col, 1.3));
    }

    private static void fence(Graphics2D g, int x0, int x1, int z, boolean clean) {
        int col = clean ? 0xF4F4F0 : 0x7A7064;
        R(g, px(x0, z), py(z, 4), x1 - x0, 1, col);
        R(g, px(x0, z), py(z, 2), x1 - x0, 1, clean ? 0xD8D8D0 : 0x5A5248);
        for (int x = x0; x < x1; x += 6) {
            if (!clean && rnd(x, 9) % 3 == 0) continue;                              // broken
            box(g, x, z, 2, 2, clean ? 6 : 4 + rnd(x, 2) % 3, col);
        }
    }

    private static void lamp(Graphics2D g, int x, int z, boolean clean) {
        int bx = px(x, z), by = py(z, 0);
        shadowOval(g, bx - 2, by - 2, 8, 3);
        R(g, bx, by - 26, 2, 26, 0x3A3A44);
        R(g, bx + 1, by - 26, 1, 26, 0x2A2A30);
        R(g, bx - 2, by - 29, 6, 3, 0x3A3A44);
        R(g, bx - 1, by - 26, 4, 2, clean ? 0xFFF2A0 : 0x2A2420);
    }

    private static void bench(Graphics2D g, int x, int z, boolean clean) {
        int wood = clean ? 0x9A6A3A : 0x4A3A2A;
        box(g, x, z + 6, 18, 2, 9, wood);
        box(g, x, z, 18, 6, 4, wood);
        if (!clean) R(g, px(x + 6, z), py(z, 4), 4, 2, 0x1E1A17);
    }

    private static void pond(Graphics2D g, int cx, int cz, int rx, int rz, boolean clean) {
        for (int zz = cz - rz; zz <= cz + rz; zz += 2) {
            double k = (zz - cz) / (double) rz;
            int hw = (int) Math.round(rx * Math.sqrt(Math.max(0, 1 - k * k)));
            if (hw <= 0) continue;
            int y = py(zz, 0) - 1, left = px(cx - hw, zz);
            R(g, left - 2, y, hw * 2 + 4, 1, clean ? 0xB8B0A0 : 0x4A4436);         // stone rim
            int water = mix(clean ? 0x2F8FD8 : 0x5A5030, clean ? 0x1E70B8 : 0x463E22, (zz - cz + rz) / (2.0 * rz));
            R(g, left, y, hw * 2, 1, water);
        }
        if (clean) {
            for (int k = 0; k < 4; k++) {                                             // lily pads
                int lx = px(cx - 20 + k * 12, cz - 4 + k % 2 * 8), ly = py(cz - 4 + k % 2 * 8, 0) - 1;
                R(g, lx, ly, 3, 1, 0x4FA84A);
                if (k % 2 == 0) R(g, lx + 1, ly - 1, 1, 1, 0xF2A0C8);
            }
        }
    }

    private static void flowerBed(Graphics2D g, int x, int z, int w, int d) {
        int[] cols = {0xF25A5A, 0xFFE070, 0xF2A0C8, 0xFFFFFF, 0x9A5AC8};
        for (int zz = z; zz < z + d; zz += 2)
            for (int k = 0; k < w; k += 2) R(g, px(x + k, zz), py(zz, 0) - 2, 1, 1, cols[rnd(k, zz) % cols.length]);
        for (int zz = z; zz < z + d; zz += 2) R(g, px(x, zz), py(zz, 0) - 1, w, 1, 0x3F8A30);
    }

    private static void palm(Graphics2D g, int x, int z, double s, boolean clean) {
        int bx = px(x, z), by = py(z, 0);
        shadowOval(g, bx + 2, by - 2, 22, 5);
        int segs = (int) Math.round(12 * s);
        int tx = bx, ty = by;
        for (int k = 0; k < segs; k++) {                                            // curved trunk
            tx = bx + (int) Math.round(Math.pow(k / (double) segs, 2) * 6);
            ty = by - k * 3;
            R(g, tx - 1, ty - 3, 3, 3, clean ? 0x8A5A2E : 0x4A3A2E);
            R(g, tx - 1, ty - 1, 3, 1, clean ? 0x6E4622 : 0x3A2C22);
        }
        int leaf = clean ? 0x3F9B3F : 0x6A5A30, leafLight = clean ? 0x6FCB5A : 0x7A6A3A;
        int[][] fronds = clean
                ? new int[][] {{-12, 3}, {-9, -4}, {-3, -7}, {4, -6}, {10, -3}, {13, 4}}
                : new int[][] {{-7, 9}, {-4, 10}, {3, 10}, {7, 8}};
        for (int[] f : fronds) {
            int steps = Math.max(Math.abs(f[0]), Math.abs(f[1]));
            for (int k = 0; k <= steps; k++) {
                double u = k / (double) steps;
                int lx = tx + (int) Math.round(f[0] * u), ly = ty - 3 + (int) Math.round(f[1] * u + (clean ? u * u * 5 : 0));
                R(g, lx, ly, 2, 1, k % 3 == 0 ? leafLight : leaf);
                if (clean && k > 1) R(g, lx, ly + 1, 1, 1, shade(leaf, 0.7));
            }
        }
        if (clean) {
            R(g, tx - 1, ty - 2, 2, 2, 0x6B4A2A);
            R(g, tx + 1, ty - 1, 2, 2, 0x5A3A1E);
        }
    }

    private static void umbrella(Graphics2D g, int x, int z, boolean clean) {
        int bx = px(x, z), by = py(z, 0);
        if (!clean) {
            for (int k = 0; k < 18; k++) R(g, bx + k / 3, by - k, 1, 1, 0xB8B8B0);   // bent pole
            return;
        }
        shadowOval(g, bx - 6, by - 4, 28, 7);
        R(g, bx, by - 20, 1, 20, 0xF4F4F0);
        for (int r = 0; r < 6; r++) {
            int hw = 14 - r * 2, y = by - 20 - r;
            for (int s = -hw; s < hw; s += 4) R(g, bx + s, y, Math.min(4, hw - s), 1, ((s + 16) / 4) % 2 == 0 ? 0xD9443A : 0xF4F0E8);
        }
        R(g, bx - 14, by - 19, 28, 1, 0xA8302A);
    }

    private static void towel(Graphics2D g, int x, int z, int w, int d, int col) {
        for (int zz = z; zz < z + d; zz += 2) {
            R(g, px(x, zz), py(zz, 0) - 1, w, 1, (zz - z) % 4 == 0 ? col : 0xF4F4F0);
        }
    }

    private static void car(Graphics2D g, int x, int z, int col) {
        groundShadow(g, x + 22, z, 10, 5);
        box(g, x, z, 22, 10, 5, col);
        box(g, x + 5, z + 2, 12, 6, 9, shade(col, 0.9));
        R(g, px(x + 6, z + 2), py(z + 2, 8), 10, 2, 0x161412);
        R(g, px(x + 2, z), py(z, 1), 3, 2, 0x111111);
        R(g, px(x + 16, z), py(z, 1), 3, 2, 0x111111);
    }

    // ---------- moving things

    private void groundAnimation(Graphics2D g, boolean clean, double t) {
        int X = 3 * DW;                                                             // beach water
        if (visible(X)) {
            for (int zz = 60; zz < ZMAX; zz += 4) {
                int y = py(zz, 0) - 1;
                double phase = t * (clean ? 7 : 2.5) + zz * 1.7;
                int left = px(X, zz), right = px(X + DW, zz);
                for (int k = 0; k < 12; k++) {
                    int wx = left + (int) Math.floorMod((long) (k * 23 + phase), DW + 20) - 10;
                    if (wx < left || wx > right - 5) continue;
                    R(g, wx, y, 5 - zz / 30, 1, clean ? 0x9AD4F6 : 0x6A6A44);
                }
            }
            if (clean) {                                                             // boat
                int bob = (int) Math.round(Math.sin(t * 2) * 1.2);
                int bx = X + 140 + (int) Math.round(Math.sin(t * 0.3) * 10);
                Graphics2D b = (Graphics2D) g.create();
                b.translate(0, bob);
                box(b, bx, 84, 20, 6, 3, 0xF4F4F0);
                R(b, px(bx, 84), py(84, 1), 20, 1, 0xD9443A);
                int mx = px(bx + 9, 87), my = py(87, 3);
                R(b, mx, my - 14, 1, 14, 0x6B4A2A);
                for (int k = 0; k < 10; k++) R(b, mx + 1, my - 13 + k, 1 + k * 6 / 10, 1, 0xF4F0E8);
                b.translate(0, -3);                                                  // the fisherman, rod over the side
                person(b, bx + 4, 86, look(45), t, -1, false, PROP_NONE);
                int hx = px(bx + 4, 86) - 3, hy = py(86, 0) - 6;
                b.setColor(new Color(0x6B4A2A));
                b.drawLine(hx, hy, hx - 8, hy - 7);
                b.setColor(new Color(0xE8E8E8));
                int dip = (int) Math.round(Math.sin(t * 1.7) * 1.5);
                b.drawLine(hx - 8, hy - 7, hx - 10, hy + 9 + dip);
                R(b, hx - 10, hy + 9 + dip, 1, 1, 0xD9443A);
                b.dispose();
            } else {
                for (int k = 0; k < 8; k++) {                                         // bottles bobbing
                    int zz = 62 + k * 5 % 34, bx = X + (int) Math.floorMod((long) (k * 29 + t * 3), DW);
                    int bob = (int) Math.round(Math.sin(t * 2 + k) * 1.0);
                    R(g, px(bx, zz), py(zz, 0) - 2 + bob, 3, 1, k % 2 == 0 ? 0x8FD0F2 : 0x7A7F87);
                }
            }
        }
        X = DW;                                                                       // park pond
        if (visible(X)) {
            for (int k = 0; k < 7; k++) {
                double ang = t * 0.6 + k * 0.9;
                int ox = (int) Math.round(Math.cos(ang) * (10 + k * 3)), oz = (int) Math.round(Math.sin(ang * 1.3) * 8);
                int zz = 64 + oz;
                R(g, px(X + 96 + ox, zz), py(zz, 0) - 1, clean ? 2 : 1, 1, clean ? 0x8ECCF2 : (k % 3 == 0 && (int) (t * 3 + k) % 2 == 0 ? 0x8A7A40 : 0x5A5030));
            }
        }
        if (clean) {
            X = 3 * DW;                                                               // swimmers in the sea
            if (visible(X)) {
                swimmer(g, X + 60 + Math.sin(t * 0.35) * 18, 72, look(41), t);
                swimmer(g, X + 96 + Math.sin(t * 0.28 + 2) * 14, 78, look(42).asKid(), t + 0.7);
            }
        }
    }

    // ---------- townsfolk

    static final int PROP_NONE = 0, PROP_BROOM = 1, PROP_BASKET = 2, PROP_BALLOON = 3, PROP_BAG = 4, PROP_CAN = 5, PROP_WAVE = 6;

    /** What a townsperson looks like. {@code hat} 0 = none; {@code mask}: the dust masks of 2050. */
    record Look(int shirt, int pants, int skin, int hair, boolean kid, boolean skirt, boolean longHair, int hat, boolean mask, int seed) {
        Look asKid() { return new Look(shirt, pants, skin, hair, true, skirt, longHair, hat, mask, seed); }

        /** The same person in 2050: faded clothes and a dust mask. */
        Look wasted() {
            return new Look(mix(shirt, 0x4A423A, 0.65), mix(pants, 0x2E2A26, 0.5), mix(skin, 0x8A7A6A, 0.25), hair, kid, skirt, longHair, 0, true, seed);
        }
    }

    private static final int[] SHIRTS = {0xD9443A, 0x3C7BC8, 0xF2D23A, 0x9A5AC8, 0x3FB0A8, 0xF08A24, 0xE86A8A, 0x5FB33A};
    private static final int[] PANTS = {0x3A3A48, 0x2E4E8A, 0x6A4A2A, 0x4A4A4A, 0x8A7A5A};
    private static final int[] SKINS = {0xE0A878, 0xC88A5A, 0xF0C8A0, 0x9A6A48};
    private static final int[] HAIRS = {0x2A1E18, 0x6A4A2A, 0x1E1A17, 0x8A5A2E, 0xC8C0B0};
    private static final int[] HATS = {0xF2E8C8, 0xD9443A, 0x3C7BC8};

    /** A deterministic townsperson for {@code seed}. */
    static Look look(int seed) {
        int h = rnd(seed, 77);
        boolean skirt = (h >>> 9) % 3 == 0;
        return new Look(SHIRTS[h % SHIRTS.length], PANTS[(h >>> 3) % PANTS.length], SKINS[(h >>> 6) % SKINS.length],
                HAIRS[(h >>> 11) % HAIRS.length], false, skirt, skirt || (h >>> 14) % 4 == 0,
                (h >>> 17) % 5 == 0 ? HATS[(h >>> 20) % HATS.length] : 0, false, seed);
    }

    /**
     * A townsperson about 13 px tall with feet at world (wx, z). {@code dir}: +1 faces right,
     * -1 left, 0 faces the camera. Walking swings the legs and arms; the prop is held in the hand
     * on the facing side.
     */
    static void person(Graphics2D g, double wx, double z, Look lk, double t, int dir, boolean walking, int prop) {
        int fx = px(wx, z), fy = py(z, 0);
        int legH = lk.kid() ? 3 : 4, bodyH = lk.kid() ? 4 : 5, headH = lk.kid() ? 3 : 4;
        int phase = walking ? (int) Math.floor(t * 7 + lk.seed() * 0.37) & 3 : 0;
        boolean apart = walking && (phase & 1) == 0;
        int bob = walking && !apart ? 1 : 0;
        int shoe = 0x2A2420;

        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval(fx - 3, fy - 1, 7, 2);

        // legs (skin under a skirt)
        int legCol = lk.skirt() ? lk.skin() : lk.pants();
        int l1 = apart ? fx - 2 : fx - 1, l2 = apart ? fx + 2 : fx + 1;
        R(g, l1, fy - legH, 1, legH, legCol);
        R(g, l2, fy - legH, 1, legH, legCol);
        R(g, l1 + (dir < 0 ? -1 : 0), fy - 1, dir == 0 ? 1 : 2, 1, shoe);
        R(g, l2 + (dir < 0 ? -1 : 0), fy - 1, dir == 0 ? 1 : 2, 1, shoe);

        // body
        int by = fy - legH - bodyH - bob;
        R(g, fx - 2, by, 5, bodyH, lk.shirt());
        R(g, fx + 2, by, 1, bodyH, shade(lk.shirt(), 0.75));
        R(g, fx - 2, by, 5, 1, shade(lk.shirt(), 1.15));
        if (lk.skirt()) R(g, fx - 3, by + bodyH, 7, 2, lk.pants());

        // arms: they swing opposite to each other while walking
        int swing = walking ? (apart ? 1 : -1) : 0;
        int frontX = dir < 0 ? fx - 3 : fx + 3, backX = dir < 0 ? fx + 3 : fx - 3;
        int armCol = shade(lk.shirt(), 0.85);
        int frontHandY = by + bodyH - 1 - Math.max(0, swing), backHandY = by + bodyH - 1 - Math.max(0, -swing);
        if (prop == PROP_WAVE) {
            int wave = (int) Math.floor(t * 6) & 1;
            R(g, frontX + wave, by - 3, 1, 4, armCol);
            R(g, frontX + wave, by - 4, 1, 1, lk.skin());
        } else {
            R(g, frontX, by + 1, 1, frontHandY - by - 1, armCol);
            R(g, frontX, frontHandY, 1, 1, lk.skin());
        }
        R(g, backX, by + 1, 1, backHandY - by - 1, shade(armCol, 0.85));
        R(g, backX, backHandY, 1, 1, shade(lk.skin(), 0.9));

        // head, hair, eyes, hat, mask
        int hw = lk.kid() ? 3 : 4;
        int hx = dir > 0 ? fx - 1 : dir < 0 ? fx - hw + 2 : fx - hw / 2, hy = by - headH;
        R(g, hx, hy, hw, headH, lk.skin());
        R(g, hx, hy - 1, hw, 2, lk.hair());
        int hairLen = lk.longHair() ? headH + 2 : 2;
        if (dir >= 0) R(g, hx - (dir == 0 ? 1 : 0), hy, 1, hairLen, lk.hair());
        if (dir <= 0) R(g, hx + hw - 1 + (dir == 0 ? 1 : 0), hy, 1, hairLen, lk.hair());
        int eyeY = hy + (lk.kid() ? 1 : 2);
        if (dir > 0) R(g, hx + hw - 1, eyeY, 1, 1, 0x1E1A17);
        else if (dir < 0) R(g, hx, eyeY, 1, 1, 0x1E1A17);
        else {
            R(g, hx + 1, eyeY, 1, 1, 0x1E1A17);
            R(g, hx + hw - 2, eyeY, 1, 1, 0x1E1A17);
        }
        if (lk.hat() != 0) {
            R(g, hx - 1, hy - 1, hw + 2, 1, shade(lk.hat(), 0.8));
            R(g, hx, hy - 3, hw, 2, lk.hat());
        }
        if (lk.mask()) R(g, hx, hy + headH - 2, hw, 2, 0xC8C4B8);

        // prop
        int hand = frontX, handY = frontHandY, d = dir == 0 ? 1 : dir;
        switch (prop) {
            case PROP_BROOM -> {
                int sweep = (int) Math.round(Math.sin(t * 7) * 2);
                int tipX = hand + d * 4 + sweep;
                g.setColor(new Color(0x9A6A3A));
                g.drawLine(hand, handY - 3, tipX, fy - 2);
                R(g, tipX - 2, fy - 2, 5, 2, 0xD8B060);
                R(g, tipX - 2, fy - 1, 5, 1, 0xB08840);
            }
            case PROP_BASKET -> {
                R(g, hand - 2, handY + 1, 5, 3, 0xA8784A);
                R(g, hand - 2, handY + 1, 5, 1, 0xC8986A);
                R(g, hand - 1, handY, 1, 1, 0x5FB33A);
                R(g, hand + 1, handY, 1, 1, 0xD9443A);
            }
            case PROP_BALLOON -> {
                int bx = hand + d * 2 + (int) Math.round(Math.sin(t * 1.6 + lk.seed()) * 1.4), byy = handY - 13;
                g.setColor(new Color(0xE8E8E8));
                g.drawLine(hand, handY, bx, byy + 3);
                disc(g, bx, byy, 3, 0xE84A4A);
                R(g, bx - 1, byy - 2, 1, 1, 0xFFB0A8);
            }
            case PROP_BAG -> {
                int bx = backX - 1;
                R(g, bx - 1, backHandY + 1, 4, 4, 0x2A3A2E);
                R(g, bx, backHandY, 2, 1, 0x4A5A4E);
                R(g, bx - 1, backHandY + 1, 1, 1, 0x4A5A4E);
            }
            case PROP_CAN -> {
                R(g, hand, handY + 1, 1, 2, 0xD9443A);
                R(g, hand, handY + 1, 1, 1, 0xE8E8E8);
            }
            default -> { }
        }
    }

    /** A townsperson walking back and forth along x = a..b: returns {x, dir}. */
    static double[] patrol(double a, double b, double speed, double t, double phase) {
        double len = Math.max(1, b - a), p = ((t * speed + phase) % (2 * len) + 2 * len) % (2 * len);
        return p < len ? new double[] {a + p, 1} : new double[] {b - (p - len), -1};
    }

    /** Seated on a bench, facing right, reading a book and turning a page now and then. */
    private static void sitter(Graphics2D g, double wx, double z, Look lk, double t) {
        int fx = px(wx, z), fy = py(z, 0), seat = fy - 5;
        R(g, fx - 1, seat, 4, 2, lk.pants());                                      // thighs
        R(g, fx + 2, seat + 1, 2, 4, lk.pants());                                  // shins
        R(g, fx + 2, fy - 1, 3, 1, 0x2A2420);
        int by = seat - 5;
        R(g, fx - 2, by, 5, 5, lk.shirt());
        R(g, fx + 2, by, 1, 5, shade(lk.shirt(), 0.75));
        int hx = fx - 1, hy = by - 4;
        R(g, hx, hy, 4, 4, lk.skin());
        R(g, hx, hy - 1, 4, 2, lk.hair());
        R(g, hx, hy, 1, lk.longHair() ? 6 : 2, lk.hair());
        R(g, hx + 3, hy + 2, 1, 1, 0x1E1A17);
        boolean turn = (int) (t / 3) % 4 == 0 && (t % 3) < 0.4;
        R(g, fx + 3, by + 1, 3, 3, 0x3C7BC8);                                      // book
        R(g, fx + 3, by + 1, turn ? 1 : 2, 3, 0xF4F4F0);
        R(g, fx + 2, by + 3, 1, 1, lk.skin());
    }

    /** Lying on a towel, sunglasses on; one foot taps now and then. */
    private static void sunbather(Graphics2D g, double wx, double z, Look lk, double t) {
        int fx = px(wx, z), y = py(z, 0) - 3;
        R(g, fx, y, 3, 2, lk.skin());
        R(g, fx, y - 1, 3, 1, lk.hair());
        R(g, fx + 1, y, 2, 1, 0x1E1A17);                                           // sunglasses
        R(g, fx + 3, y, 6, 2, lk.shirt());
        R(g, fx + 9, y, 5, 2, lk.skin());
        int tap = (int) (t * 3) % 5 == 0 ? 1 : 0;
        R(g, fx + 14, y - tap, 1, 2, lk.skin());
    }

    /** A head and splashing arms in the water. */
    private static void swimmer(Graphics2D g, double wx, double z, Look lk, double t) {
        int fx = px(wx, z), fy = py(z, 0) - 2;
        int bob = (int) Math.round(Math.sin(t * 3) * 0.8);
        R(g, fx - 3, fy + 1, 7, 1, 0xB8E4F8);                                      // ripple
        R(g, fx - 1, fy - 2 + bob, 3, 3, lk.skin());
        R(g, fx - 1, fy - 3 + bob, 3, 1, lk.hair());
        boolean left = (int) (t * 2.5) % 2 == 0;
        int ax = left ? fx - 3 : fx + 3;
        R(g, ax, fy - 3 + bob, 1, 2, lk.skin());
        R(g, ax - 1, fy - 4 + bob, 3, 1, 0xF4FAFF);                                // splash
    }

    /** Riding a bike along the road, pedalling. */
    private static void cyclist(Graphics2D g, double wx, double z, Look lk, double t, int dir, int frame) {
        int fx = px(wx, z), fy = py(z, 0);
        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval(fx - 7, fy - 1, 14, 2);
        int back = fx - 4 * dir, front = fx + 4 * dir;
        g.setColor(new Color(0x1E1A17));
        g.drawOval(back - 2, fy - 5, 4, 4);
        g.drawOval(front - 2, fy - 5, 4, 4);
        g.setColor(new Color(frame));
        g.drawLine(back, fy - 3, fx, fy - 3);
        g.drawLine(fx, fy - 3, front, fy - 3);
        g.drawLine(back, fy - 3, fx - dir, fy - 6);
        g.drawLine(front, fy - 3, front - dir, fy - 8);
        int pedal = (int) Math.floor(t * 8) & 1;
        R(g, fx - dir, fy - 7, 1, 2 + pedal * 2, lk.pants());
        R(g, fx, fy - 7, 1, 4 - pedal * 2, shade(lk.pants(), 0.8));
        int by = fy - 12;
        R(g, fx - 2, by, 4, 5, lk.shirt());
        R(g, fx + dir, by + 1, 1, 1, shade(lk.shirt(), 0.8));
        g.setColor(new Color(lk.skin()));
        g.drawLine(fx + dir, by + 2, front - dir, fy - 8);                         // arm to the handlebar
        int hx = fx - 1 + dir, hy = by - 4;
        R(g, hx, hy, 3, 3, lk.skin());
        R(g, hx - 1, hy - 1, 5, 2, 0xF2D23A);                                      // helmet
        R(g, dir > 0 ? hx + 2 : hx, hy + 1, 1, 1, 0x1E1A17);
    }

    /** People of the clean town in district {@code i}: walkers on the path, and what they do there. */
    private void townsfolk(Graphics2D g, int i, double t) {
        {
            int X = i * DW;
            switch (i) {
                case 0 -> {                                                           // a neighbour sweeping their sidewalk
                    int dir = (int) (t / 3.2) % 2 == 0 ? 1 : -1;
                    person(g, X + 58, 30, look(3), t, dir, false, PROP_BROOM);
                }
                case 1 -> {                                                           // reading on the bench, a kid flying a kite
                    sitter(g, X + 60, 44, look(11), t);
                    double[] kid = patrol(X + 116, X + 140, 3, t, 0);
                    person(g, kid[0], 24, look(12).asKid(), t, 1, true, PROP_NONE);
                    int hand = px(kid[0], 24) + 3, handY = py(24, 0) - 7;
                    int kx = px(X + 170, 80) + (int) Math.round(Math.sin(t * 0.9) * 6), ky = 30 + (int) Math.round(Math.sin(t * 1.3) * 4);
                    g.setColor(new Color(0xE8E8E8));
                    g.drawLine(hand, handY, kx, ky + 4);
                    int[] xs = {kx, kx + 4, kx, kx - 4}, ys = {ky - 5, ky, ky + 5, ky};
                    g.setColor(new Color(0xF2D23A));
                    g.fillPolygon(xs, ys, 4);
                    R(g, kx - 3, ky, 7, 1, 0xD9443A);
                    R(g, kx, ky - 4, 1, 9, 0xD9443A);
                    for (int k = 0; k < 4; k++)                                       // tail
                        R(g, kx + (int) Math.round(Math.sin(t * 4 + k) * 1.5), ky + 6 + k * 2, 1, 1, k % 2 == 0 ? 0x3C7BC8 : 0xF4F4F0);
                }
                case 2 -> {                                                           // vendors calling out by their crates, a shopper
                    person(g, X + 72, 44, look(31), t, 0, false, (int) (t / 2.4) % 3 == 0 ? PROP_WAVE : PROP_NONE);
                    person(g, X + 164, 44, look(32), t, 0, false, (int) (t / 2.4 + 1.5) % 3 == 0 ? PROP_WAVE : PROP_NONE);
                    person(g, X + 92, 30, look(23), t, (int) (t / 2.6) % 2 == 0 ? -1 : 1, false, PROP_BASKET);
                }
                case 3 -> {                                                           // sunbathing, building a sandcastle
                    sunbather(g, X + 98, 42, look(43), t);
                    person(g, X + 80, 42, look(44).asKid(), t, -1, false, (int) (t / 1.5) % 2 == 0 ? PROP_WAVE : PROP_NONE);
                }
                default -> {
                    for (int k = 0; k < 2; k++) {                                     // cyclists ride up and down the city's bike lane
                        double[] c = patrol(X + 12, X + DW - 14, k == 0 ? 22 : 17, t, k * 130);
                        cyclist(g, c[0], 58 - k * 4, look(51 + k), t, (int) c[1], k == 0 ? 0xD9443A : 0x3C7BC8);
                    }
                    double bx = busX(X, t);                                           // electric bus: in from the right, stops, back out
                    boolean busLeft = (t % BUS_CYCLE) < BUS_IN + BUS_WAIT;
                    box(g, (int) bx, 42, 32, 12, 12, 0x3FB0A8, 0xF4F4F0, shade(0x3FB0A8, 0.7));
                    int fx = px(bx, 42), fy = py(42, 12);
                    for (int k = 2; k < 30; k += 5) R(g, fx + k, fy + 2, 4, 4, 0xDDF2FC);
                    for (int k = 7; k < 30; k += 10) {                                // passengers in the windows
                        R(g, fx + k, fy + 3, 2, 2, SKINS[k % SKINS.length]);
                        R(g, fx + k, fy + 3, 2, 1, HAIRS[k % HAIRS.length]);
                    }
                    R(g, fx + 2, py(42, 0) - 1, 4, 2, 0x111111);
                    R(g, fx + 24, py(42, 0) - 1, 4, 2, 0x111111);
                    R(g, busLeft ? fx : fx + 30, fy + 8, 2, 1, 0xFFF2A0);
                    int sxp = px(X + 112, 32), syp = py(32, 0);                       // bus stop and its queue
                    R(g, sxp, syp - 18, 1, 18, 0x6A6E76);
                    R(g, sxp - 2, syp - 22, 5, 5, 0x3C7BC8);
                    R(g, sxp - 1, syp - 21, 3, 3, 0xF4F4F0);
                    R(g, sxp, syp - 20, 1, 1, 0x3C7BC8);
                    person(g, X + 120, 31, look(54), t, -1, false, PROP_NONE);
                    person(g, X + 128, 30, look(55), t, 0, false, (int) (t / 3) % 3 == 0 ? PROP_WAVE : PROP_BASKET);
                }
            }
            // two walkers per district, turning around at its ends
            int[] props = {PROP_BAG, PROP_BALLOON, PROP_BASKET, PROP_NONE, PROP_NONE};
            for (int p = 0; p < 2; p++) {
                int seed = 100 + i * 2 + p, z = p == 0 ? 27 : 18;
                double[] w = patrol(X + 10, X + DW - 10, p == 0 ? 7 + i : 9 - i * 0.5, t, seed * 37);
                Look lk = look(seed);
                if (p == 1 && i == 1) lk = lk.asKid();
                person(g, w[0], z, lk, t, (int) w[1], true, p == 0 ? props[i] : PROP_NONE);
            }
        }
    }

    private static final double BUS_IN = 4, BUS_WAIT = 3, BUS_OUT = 4, BUS_CYCLE = BUS_IN + BUS_WAIT + BUS_OUT + 2;

    /** The bus never leaves the city: it drives in from past the right edge of town to the stop and back. */
    private static double busX(int X, double t) {
        double c = t % BUS_CYCLE, stop = X + 96, away = X + DW + 90;
        if (c < BUS_IN) return away + (stop - away) * smooth(c / BUS_IN);
        if (c < BUS_IN + BUS_WAIT) return stop;
        if (c < BUS_IN + BUS_WAIT + BUS_OUT) return stop + (away - stop) * smooth((c - BUS_IN - BUS_WAIT) / BUS_OUT);
        return away;
    }

    private static double smooth(double v) { double k = clamp01(v); return k * k * (3 - 2 * k); }

    /** The few people left in 2050 (one per district): dust mask, faded clothes, shuffling past the heaps. */
    private void survivor(Graphics2D g, int i, double t) {
        {
            int X = i * DW;
            double[] w = patrol(X + 20, X + DW - 30, 3.5, t, i * 53);
            boolean pause = (t + i * 1.7) % 6 < 1.4;                                   // stops to cough
            int cough = pause && (int) (t * 5) % 2 == 0 ? 1 : 0;
            Graphics2D c = (Graphics2D) g.create();
            c.translate(0, cough);
            person(c, w[0], 24, look(200 + i).wasted(), pause ? 0 : t, (int) w[1], !pause, i % 2 == 0 ? PROP_BAG : PROP_NONE);
            c.dispose();
        }
    }

    private void objectAnimation(Graphics2D g, boolean clean, double t) {
        if (clean) {
            int X = DW;                                                               // falling leaves in the park
            if (visible(X)) {
                for (int k = 0; k < 8; k++) {
                    double fall = (t * 9 + k * 13) % 50;
                    int lx = px(X + 20 + k * 22, 70) + (int) Math.round(Math.sin(t * 2 + k) * 4);
                    R(g, lx, 50 + (int) fall, 1, 1, k % 2 == 0 ? 0xF0A030 : 0x7CCB4E);
                }
            }
        } else {
            for (int[] f : flies) {
                if (f[0] < cam - 30 || f[0] > cam + VIEW_W + 30) continue;
                for (int k = 0; k < 3; k++) {
                    int fx = f[0] + (int) Math.round(Math.sin(t * 7 + k * 2.1 + f[0]) * f[2] / 3.0);
                    int fy = f[1] - f[3] - 3 + (int) Math.round(Math.cos(t * 9 + k + f[1]) * 2);
                    R(g, fx, fy, 1, 1, 0x111111);
                }
            }
            Composite old = g.getComposite();
            for (int[] s : smoke) {
                if (s[0] < cam - 40 || s[0] > cam + VIEW_W + 40) continue;
                for (int k = 0; k < 6; k++) {
                    double rise = (t * 8 + k * 6) % 36;
                    g.setComposite(AlphaComposite.SrcOver.derive((float) (0.7 * (1 - rise / 36))));
                    int r = 2 + (int) (rise / 7);
                    g.setColor(new Color(0x5A5652));
                    g.fillOval(s[0] - r + (int) (rise / 2 + Math.sin(t + k) * 2), s[1] - (int) rise - r, r * 2, r * 2);
                }
            }
            g.setComposite(old);
        }
    }

    /** A townsperson drawn by a cutscene, at world (wx, z) in view coordinates. */
    void townsperson(Graphics2D a, double wx, double z, int seed, double t, int dir, boolean walking, int prop) {
        Graphics2D g = (Graphics2D) a.create();
        g.translate(-cam, 0);
        person(g, wx, z, look(seed), t, dir, walking, prop);
        g.dispose();
    }

    private static void litter2026(Graphics2D g) {
        int[][] bits = {{24, 16, 0xD9443A}, {70, 26, 0x8FD0F2}, {118, 18, 0xE9C23A}, {166, 28, 0xF2F0E8},
                        {214, 20, 0x3C7BC8}, {262, 30, 0xEC953A}, {300, 14, 0x7A7F87}, {350, 24, 0x5FB33A}};
        for (int[] b : bits) {
            int x = px(b[0], b[1]), y = py(b[1], 0);
            R(g, x, y - 2, 3, 2, b[2]);
            R(g, x + 1, y - 2, 2, 1, shade(b[2], 1.3));
            R(g, x, y, 3, 1, 0x1E1A17);
        }
    }

    // ---------- primitives

    private static final int[] TRASH = {0x6A5A48, 0x8A7A60, 0x3C7BC8, 0xD9443A, 0xE9C23A, 0x7A7F87, 0x4F9A32, 0xF2F0E8, 0x5A4A3A};
    private static final int[] ROTTEN = {0x5A6A2E, 0x6A4A2A, 0x3E3A22, 0x7A6A3A, 0x8A5A2E, 0x4A5A2A};
    private static final int[] BOTTLES = {0x8FD0F2, 0x2E8B4E, 0x7A7F87, 0xF2F0E8, 0x6A5A48, 0xD9443A};

    /** A garbage mound, lit from the top left, with a shadow; its flies are added to the list. */
    private void heap(Graphics2D g, int x, int z, int w, int h, int[] pal, int seed) {
        int bx = px(x, z), by = py(z, 0), half = w / 2;
        shadowOval(g, bx - half + 3, by - 3, w + 4, 6);
        for (int dx = -half; dx <= half; dx++) {
            double k = dx / (double) half;
            int colH = (int) Math.round(h * Math.pow(Math.max(0, 1 - k * k), 0.75));
            for (int dy = 0; dy < colH; dy += 2) {
                int col = pal[rnd(Math.floorDiv(dx, 2) * 31 + dy / 2, seed) % pal.length];
                double f = 1;
                if (dy >= colH - 2) f = 1.22;
                else if (dx > half / 3) f = 0.74;
                else if (dy < 2) f = 0.7;
                R(g, bx + dx, by - dy - 2, 1, 2, shade(col, f));
            }
        }
        flies.add(new int[] {bx, by, w, h});
    }

    /** A box with its front at depth z: front face, lit top and shaded right side. */
    static void box(Graphics2D g, double x, double z, int w, int d, int h, int front) {
        box(g, x, z, w, d, h, front, shade(front, 1.2), shade(front, 0.7));
    }

    static void box(Graphics2D g, double x, double z, int w, int d, int h, int front, int top, int side) {
        int fx = px(x, z), fy = py(z, h), hd = d / 2;
        for (int c = 1; c <= hd; c++) R(g, fx + w - 1 + c, fy - c, 1, h, side);
        for (int r = 1; r <= hd; r++) R(g, fx + r, fy - r, w, 1, top);
        R(g, fx, fy, w, h, front);
    }

    /** Soft shadow on the ground behind an object's right side (light comes from the left). */
    private static void groundShadow(Graphics2D g, int xRight, int z, int d, int len) {
        g.setColor(new Color(0, 0, 0, 55));
        for (int zz = z; zz < z + d + 4; zz += 2) g.fillRect(px(xRight, zz), py(zz, 0) - 1, len, 1);
    }

    private static void shadowOval(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval(x, y, w, h);
    }

    private static void plane(Graphics2D g, int x0, int x1, int z0, int z1, int rgb, int haze) {
        for (int zz = z0; zz < z1; zz += 2) R(g, px(x0, zz), py(zz, 0) - 1, x1 - x0, 1, mix(rgb, haze, 0.32 * zz / ZMAX));
    }

    private static void tiles(Graphics2D g, int x0, int x1, int z0, int z1, int sx, int sz, int rgb) {
        for (int zz = z0; zz < z1; zz += 2) {
            int y = py(zz, 0) - 1;
            if ((zz - z0) % sz == 0) R(g, px(x0, zz), y, x1 - x0, 1, rgb);
            else for (int k = Math.floorDiv(x0, sx) * sx; k < x1; k += sx) if (k >= x0) R(g, px(k, zz), y, 1, 1, rgb);
        }
    }

    private static void checker(Graphics2D g, int x0, int x1, int z0, int z1, int size, int rgb) {
        for (int zz = z0; zz < z1; zz += 2) {
            int y = py(zz, 0) - 1, rowBand = (zz / size) % 2;
            for (int k = Math.floorDiv(x0, size) * size; k < x1; k += size)
                if (((k / size) + rowBand) % 2 == 0 && k >= x0) R(g, px(k, zz), y, size, 1, rgb);
        }
    }

    private static void specks(Graphics2D g, int x0, int x1, int z0, int z1, int dark, int light, int seed) {
        int n = (x1 - x0) * (z1 - z0) / 30;
        for (int k = 0; k < n; k++) {
            int x = x0 + rnd(k, seed) % Math.max(1, x1 - x0), zz = z0 + (rnd(k, seed + 1) % Math.max(1, (z1 - z0) / 2)) * 2;
            R(g, px(x, zz), py(zz, 0) - 1, 1, 1, k % 3 == 0 ? light : dark);
        }
    }

    private static void cracks(Graphics2D g, int x0, int x1, int z0, int z1, int rgb, int seed) {
        for (int k = 0; k < (x1 - x0) / 25; k++) {
            int x = x0 + rnd(k, seed) % Math.max(1, x1 - x0), zz = z0 + (rnd(k, seed + 1) % Math.max(1, (z1 - z0) / 2)) * 2;
            for (int s = 0; s < 5; s++) R(g, px(x + s * 2, zz + (s % 2) * 2), py(zz + (s % 2) * 2, 0) - 1, 2, 1, rgb);
        }
    }

    private static void stains(Graphics2D g, int x0, int x1, int z0, int z1, int rgb, int seed) {
        for (int k = 0; k < (x1 - x0) / 18; k++) {
            int x = x0 + rnd(k, seed) % Math.max(1, x1 - x0), zz = z0 + (rnd(k, seed + 1) % Math.max(1, (z1 - z0) / 2)) * 2;
            int w = 4 + rnd(k, seed + 2) % 8;
            for (int r = 0; r < 4; r += 2) R(g, px(x + r, zz + r), py(zz + r, 0) - 1, w - r, 1, rgb);
        }
    }

    private boolean visible(int districtX) {
        return districtX + DW + ZMAX > cam - 20 && districtX < cam + VIEW_W + 20;
    }

    private static void disc(Graphics2D g, int cx, int cy, int r, int rgb) {
        g.setColor(new Color(rgb));
        g.fillOval(cx - r, cy - r, r * 2, r * 2);
    }

    static int shade(int rgb, double f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * f + (f > 1 ? 8 : 0));
        int gr = (int) Math.min(255, ((rgb >> 8) & 255) * f + (f > 1 ? 8 : 0));
        int b = (int) Math.min(255, (rgb & 255) * f + (f > 1 ? 8 : 0));
        return (r << 16) | (gr << 8) | b;
    }

    static int mix(int a, int b, double k) {
        k = clamp01(k);
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * k);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * k);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        return (r << 16) | (g << 8) | bl;
    }

    private static double mix(double a, double b, double k) { return a + (b - a) * clamp01(k); }

    static double clamp01(double v) { return Math.max(0, Math.min(1, v)); }

    /** Deterministic pseudo-random non-negative int. */
    static int rnd(int n, int seed) {
        int h = n * 374761393 + seed * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return h & 0x7FFFFFFF;
    }

    static void R(Graphics2D g, int x, int y, int w, int h, int rgb) {
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }
}
