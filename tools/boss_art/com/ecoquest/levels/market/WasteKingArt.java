package com.ecoquest.levels.market;

import com.ecoquest.world.PixelCanvas;

import static com.ecoquest.world.PixelCanvas.span;

/**
 * Procedural pixel art for the Level 3 boss, the Waste King, as the Rot King of
 * the market. A fat burlap produce sack with a faded stencil stripe and stitched patches, a face
 * with an orange-peel moustache and one bottle-cap gold tooth, a mantle of overlapping cabbage
 * leaves, a crown cut from the base of a green plastic bottle and set with bottle caps, an oven
 * mitt and a rubber glove, and a fish-skeleton sceptre. It sits on a heap of rotten produce.
 *
 * <p>The sprite is painted from a {@link Pose} of continuous values; {@link Pose#size} scales the
 * whole king about its base, and the static {@link #crown} draws the crown on its own. Only the
 * boss sheet exporter uses it: {@link WasteKingSheet} bakes every frame into the PNGs that
 * {@link WasteKingSprites} loads in the game.
 *
 * <p>Forms: 1 Rot King (tan sack, fresh green leaves, clear-green crown), 2 Rotten Tyrant (mouldy
 * grey-green sack, wilted brown leaves, murky crown with toxic jewels, toxic-green eyes),
 * 3 Emperor of Filth (charred sack split by molten seams, burnt black leaves edged with embers,
 * black-iron crown with red jewels, curling horns, a burning sceptre).
 */
final class WasteKingArt {
    static final int W = 100, H = 104;
    /** Where the heap meets the ground (the anchor the level draws the king at). */
    static final int AX = 50, GROUND = 96;
    static final int OUT = 0x150E10;
    private static final double FACE_Y = 0.32;

    // ---- palette (switched per form) ----
    private static int[] SACK, ARM, LEAF, LEAF_DK, HEAP, CROWN;
    private static int STENCIL, PATCH, PATCH_SH, STITCH, VEIN, IRIS, SCLERA, MOUSTACHE, MOUSTACHE_SH;
    private static int[] JEWELS;
    private static int SLUDGE, SLUDGE_DK, SLUDGE_HI;
    private static double crownSpikes;
    private static int form = 1;

    private static final int IRIS_RAGE = 0xFF3A2A, PUPIL = 0x180A08, MOUTH = 0x3A0E14, MOUTH_DEEP = 0x1C0808;
    private static final int TOOTH = 0xEFE6C8, TOOTH_SH = 0xB8AC86, GOLD = 0xF2C23A, GOLD_HI = 0xFFF0A0;
    private static final int TONGUE = 0xB0405A, MITT = 0xC8443A, MITT_HI = 0xF0F0E6, GLOVE = 0x5AB84A, GLOVE_SH = 0x2E7A2A;
    private static final int WOOD = 0xA8743A, WOOD_DK = 0x6E4620, WOOD_HI = 0xD39C5A;
    private static final int BONE = 0xE6E0CC, BONE_SH = 0xA8A08A, FISH = 0x9AB0B8, FISH_SH = 0x5E7480;
    private static final int TOMATO = 0xD8402E, TOMATO_HI = 0xFF8A6A, TOMATO_DK = 0x8A2018, STEM = 0x3E7A2A;
    private static final int CABBAGE_HI = 0xB8E08A, EGG = 0xF2EEE2, EGG_SH = 0xC8C2B0, PEEL = 0xF0D24A, PEEL_SH = 0xB8961E;
    private static final int TWINE = 0xC8A860, TWINE_SH = 0x8A7038, LAVA = 0xFF7A1E, LAVA_HI = 0xFFD070, EMBER = 0xFFE070;
    private static final int HORN = 0x2A2220, HORN_HI = 0x5A4A44, GRASS = 0x4E9A3A, GRASS_HI = 0x7ACB5A;
    private static final int STINK = 0xB6DB6E, FLY = 0x1A1A1A, FLY_WING = 0xC8D8E0;

    private static void applyForm(int f) {
        form = f;
        if (f == 2) {
            SACK = new int[] {OUT, 0x3E4A36, 0x56644A, 0x707E5E, 0x8A9874};
            ARM = new int[] {OUT, 0x3E4A36, 0x56644A, 0x707E5E};
            LEAF = new int[] {OUT, 0x5A4626, 0x7A6234, 0x9A8048};
            LEAF_DK = new int[] {OUT, 0x3E301A, 0x584424, 0x6E5830};
            HEAP = new int[] {OUT, 0x2E2A1A, 0x423C24, 0x58502E, 0x6E6438};
            CROWN = new int[] {OUT, 0x4A5230, 0x6A7442, 0x8A9658, 0xB0BA7A};
            JEWELS = new int[] {0x7CFF3A, 0xB8FF3C, 0x7CFF3A};
            STENCIL = 0x5E3A30; PATCH = 0x4A5A3A; PATCH_SH = 0x34402A; STITCH = 0xA8B080; VEIN = 0xB8A070;
            IRIS = 0xB8FF3C; SCLERA = 0xD8DCB8; MOUSTACHE = 0x8A7A3A; MOUSTACHE_SH = 0x5E5226;
            SLUDGE = 0x4E7A22; SLUDGE_DK = 0x2E4A14; SLUDGE_HI = 0x8CFF4A;
            crownSpikes = 2;
        } else if (f == 3) {
            SACK = new int[] {OUT, 0x241616, 0x362220, 0x4A302C, 0x5E403A};
            ARM = new int[] {OUT, 0x241616, 0x362220, 0x4A302C};
            LEAF = new int[] {OUT, 0x1A1414, 0x2A2020, 0x3A2C2A};
            LEAF_DK = new int[] {OUT, 0x120E0E, 0x1E1616, 0x2A201E};
            HEAP = new int[] {OUT, 0x1E1412, 0x2E1E1A, 0x402A22, 0x52362A};
            CROWN = new int[] {OUT, 0x1A1618, 0x2C2628, 0x403A3C, 0x5E5658};
            JEWELS = new int[] {0xFF2A1A, 0xFF6A2A, 0xFF2A1A};
            STENCIL = 0x7A2A18; PATCH = 0x2A1C1A; PATCH_SH = 0x1A1010; STITCH = LAVA; VEIN = LAVA;
            IRIS = 0xFF3A2A; SCLERA = 0x1A1010; MOUSTACHE = 0x3A2A26; MOUSTACHE_SH = 0x241816;
            SLUDGE = 0x8A2A10; SLUDGE_DK = 0x4A140A; SLUDGE_HI = 0xFF9A2E;
            crownSpikes = 4.5;
        } else {
            SACK = new int[] {OUT, 0x8A6638, 0xA88050, 0xC69C64, 0xE0BC82};
            ARM = new int[] {OUT, 0x8A6638, 0xA88050, 0xC69C64};
            LEAF = new int[] {OUT, 0x4E8A32, 0x6CAE44, 0x90D060};
            LEAF_DK = new int[] {OUT, 0x34662A, 0x467E32, 0x5E9A3E};
            HEAP = new int[] {OUT, 0x4A3A22, 0x625030, 0x7C6840, 0x968050};
            CROWN = new int[] {OUT, 0x3E9A74, 0x5EBC90, 0x8ED8B0, 0xC8F5DE};
            JEWELS = new int[] {0xD8402E, 0x3F78D0, 0xF2C23A};
            STENCIL = 0xB04A3A; PATCH = 0x5A7AB0; PATCH_SH = 0x3A5A8A; STITCH = 0xF0E6C8; VEIN = 0xD6F0A8;
            IRIS = 0xFFC83A; SCLERA = 0xF4EEDC; MOUSTACHE = 0xF0902A; MOUSTACHE_SH = 0xB85A16;
            SLUDGE = 0x6A5A2A; SLUDGE_DK = 0x423818; SLUDGE_HI = 0xA89A5A;
            crownSpikes = 0;
        }
    }

    static { applyForm(1); }

    /** Every value the painter needs; all continuous so poses blend. */
    static final class Pose {
        double t, size = 1, emerge = 1;
        double breathe, squash, lean;
        /** Arm joint angles (radians, 0 = right, +pi/2 = down) and the fork's tilt from vertical. */
        double armL1 = 2.05, armL2 = 2.6, armR1 = 1.15, armR2 = -0.35, forkAng = 0.12;
        double jaw = 0.15, lookX, lookY, lid, brow;
        int eyes;                 // 0 open, 2 rage, 3 dizzy, 4 squeezed (hit)
        double crownLift, crownTilt;
        boolean crown = true, fork = true, flies = true, stink = true;
        double flash, rage, deflate, sprout, glow = 0.6;
        int form = 1;             // evolution form, 1-3
    }

    private final PixelCanvas c;
    private double s = 1;
    double forkTipX, forkTipY;

    WasteKingArt(PixelCanvas c) { this.c = c; }

    // ------------------------------------------------------------ local -> canvas
    private double X(double dx) { return AX + dx * s; }
    private double Y(double dy) { return GROUND + dy * s; }
    private void ball(double x, double y, double rx, double ry, int[] ramp) { c.ball(X(x), Y(y), rx * s, ry * s, ramp, 0); }
    private void oval(double x, double y, double rx, double ry, int rgb) { c.oval(X(x), Y(y), rx * s, ry * s, rgb); }
    private void cap(double x0, double y0, double x1, double y1, double r, int rgb) { c.capsule(X(x0), Y(y0), X(x1), Y(y1), Math.max(0.5, r * s), rgb); }
    private void line(double x0, double y0, double x1, double y1, int rgb) { c.line(X(x0), Y(y0), X(x1), Y(y1), rgb); }
    private void dot(double x, double y, int rgb) { c.set(X(x), Y(y), rgb); }
    private void dotOn(double x, double y, int rgb) { c.setOnPx(X(x), Y(y), rgb); }
    private void poly(double[] xs, double[] ys, int rgb) {
        double[] a = new double[xs.length], b = new double[ys.length];
        for (int i = 0; i < xs.length; i++) { a[i] = X(xs[i]); b[i] = Y(ys[i]); }
        c.poly(a, b, rgb);
    }

    // ------------------------------------------------------------ paint

    void paint(Pose p) {
        c.clear();
        applyForm(Math.max(1, Math.min(3, p.form)));
        s = p.size;
        double t = p.t;
        double heapGrow = PixelCanvas.easeOutBack(span(p.emerge, 0, 0.45));
        double riseOff = (1 - PixelCanvas.easeOut(span(p.emerge, 0.25, 1))) * 46;
        boolean risen = p.emerge >= 1;

        double def = p.deflate;
        double tx = p.lean * 3;
        double ty = -31 + p.breathe * 0.6 + p.squash * 1.5 + def * 13 + riseOff;
        double rx = 16 + p.squash * 1.2 + def * 3 + p.breathe * 0.25;
        double ry = 15 - p.squash * 1.3 - def * 7 - p.breathe * 0.2;

        sludge(t, heapGrow);
        mantle(p, tx, ty, rx, ry);
        if (!risen) {
            leftArm(p, tx, ty, rx, ry);
            rightArm(p, tx, ty, rx, ry);
        }
        if (form == 3) horns(tx, ty, rx, ry);
        torso(p, tx, ty, rx, ry);
        face(p, tx + p.lean * 0.6, ty - ry * FACE_Y);
        if (p.crown) crown(c, X(tx + p.lean * 1.2), Y(ty - ry - 1.5 - p.crownLift), p.crownTilt + p.lean * 0.12, s);
        if (!risen) c.clearBelow((int) Math.round(Y(-3)));
        if (risen) leftArm(p, tx, ty, rx, ry);
        heap(p, heapGrow);
        if (risen) rightArm(p, tx, ty, rx, ry);

        c.outline(OUT);
        if (p.flash > 0) c.tint(0xFFFFFF, Math.min(1, p.flash) * 0.85);
        if (p.rage > 0) c.tint(0xFF2A1A, p.rage * 0.28);

        if (p.eyes == 0 || p.eyes == 2) {
            double pulse = 0.7 + 0.3 * Math.sin(t * 4);
            int col = p.eyes == 2 ? IRIS_RAGE : IRIS;
            double glow = form >= 2 ? Math.max(p.glow, 0.9) : p.glow;
            int a = (int) (glow * pulse * (p.eyes == 2 || form >= 2 ? 110 : 40) * (1 - p.lid));
            double fx = tx + p.lean * 0.6, fy = ty - ry * FACE_Y;
            c.ovalA(X(fx - 6), Y(fy - 1), 5.5 * s, 5 * s, col, a);
            c.ovalA(X(fx + 6.5), Y(fy - 1), 6 * s, 5.5 * s, col, a);
        }
        if (form == 3 && def < 0.8) {
            double heat = (0.7 + 0.3 * Math.sin(t * 5)) * (1 - def);
            c.ovalA(X(tx - rx * 0.45), Y(ty + ry * 0.15), 5 * s, 4 * s, LAVA, (int) (90 * heat));
            c.ovalA(X(tx + rx * 0.45), Y(ty - ry * 0.3), 4 * s, 4 * s, LAVA, (int) (80 * heat));
            if (p.fork) {
                double fl = 3 + Math.sin(t * 22) * 0.8 + Math.sin(t * 13) * 0.5;
                c.ovalA(forkTipX, forkTipY - fl * s * 0.5, 3.5 * s, fl * s * 0.8, 0xFF9A2E, 220);
                c.ovalA(forkTipX, forkTipY - fl * s * 0.35, 1.8 * s, fl * s * 0.45, EMBER, 240);
            }
        }
        if (p.sprout > 0) sprouts(p);
        if (p.stink) stink(t, heapGrow);
        if (p.flies) flies(t, ty - ry);
    }

    // ------------------------------------------------------------ body

    /** Overlapping cabbage leaves fanned out behind the sack, rippling slowly. */
    private void mantle(Pose p, double tx, double ty, double rx, double ry) {
        double t = p.t;
        int n = 7;
        for (int i = 0; i < n; i++) {
            double u = i / (double) (n - 1);                    // 0 left .. 1 right
            double ang = Math.PI * (1.08 - u * 1.16);           // fan from left-down to right-down
            double ripple = Math.sin(t * 2.2 + i * 0.9) * 0.05;
            double len = rx * 1.25 + (i % 2) * 2;
            double ox = tx + Math.cos(ang + ripple) * rx * 0.45, oy = ty - ry * 0.35;
            double ex = ox + Math.cos(ang + ripple) * len, ey = oy + Math.sin(ang + ripple) * len * 0.75 + 9;
            leaf(ox, oy, ex, ey, 6.5 - Math.abs(u - 0.5) * 2.5, i % 2 == 0 ? LEAF : LEAF_DK, t, i);
        }
    }

    private void leaf(double x0, double y0, double x1, double y1, double wdt, int[] ramp, double t, int i) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
        double nx = -dy / len, ny = dx / len;
        int seg = 10;
        double[] xs = new double[seg * 2 + 2], ys = new double[seg * 2 + 2];
        for (int k = 0; k <= seg; k++) {
            double u = k / (double) seg;
            double wv = Math.sin(u * Math.PI) * wdt * (1 + 0.12 * Math.sin(u * 14 + t * 1.5 + i)); // frilly edge
            double cx = x0 + dx * u, cy = y0 + dy * u;
            xs[k] = cx + nx * wv; ys[k] = cy + ny * wv;
            xs[seg * 2 + 1 - k] = cx - nx * wv; ys[seg * 2 + 1 - k] = cy - ny * wv;
        }
        poly(xs, ys, ramp[2]);
        // light half and vein
        for (int k = 1; k < seg; k++) {
            double u = k / (double) seg;
            double wv = Math.sin(u * Math.PI) * wdt * 0.55;
            dot(x0 + dx * u + nx * wv, y0 + dy * u + ny * wv, ramp[3]);
        }
        line(x0, y0, x0 + dx * 0.9, y0 + dy * 0.9, form == 3 ? (i % 2 == 0 ? LAVA : ramp[1]) : VEIN);
        for (int k = 1; k < 4; k++) {
            double u = k * 0.22;
            double bx = x0 + dx * u, by = y0 + dy * u;
            line(bx, by, bx + dx * 0.12 + nx * wdt * 0.45, by + dy * 0.12 + ny * wdt * 0.45, ramp[1]);
        }
    }

    private void torso(Pose p, double tx, double ty, double rx, double ry) {
        // the sack body, slightly pear-shaped
        ball(tx, ty + ry * 0.12, rx, ry * 0.9, SACK);
        ball(tx, ty - ry * 0.45, rx * 0.72, ry * 0.5, SACK);
        // burlap weave texture
        for (int yy = (int) Math.floor(Y(ty - ry)); yy <= (int) Math.ceil(Y(ty + ry)); yy++)
            for (int xx = (int) Math.floor(X(tx - rx)); xx <= (int) Math.ceil(X(tx + rx)); xx++)
                if (((xx + yy) & 3) == 0 && ((xx * 7 + yy * 3) % 5) == 0) c.setOn(xx, yy, SACK[1]);
        // gathered top: twine tie and frilled sack mouth (the crown sits on it)
        double ny = ty - ry * 0.88;
        cap(tx - rx * 0.38, ny, tx + rx * 0.38, ny, 1.6, TWINE);
        line(tx - rx * 0.38, ny + 0.8, tx + rx * 0.38, ny + 0.8, TWINE_SH);
        for (int i = -3; i <= 3; i++) {
            double fx = tx + i * rx * 0.1;
            poly(new double[] {fx - 1.6, fx + 1.6, fx + (i % 2) * 0.8}, new double[] {ny - 0.5, ny - 0.5, ny - 3.5 - (i % 2 == 0 ? 1 : 0)}, SACK[3]);
        }
        // faded stencil stripe and a stitched patch
        double sy = ty + ry * 0.45;
        for (int xx = (int) Math.round(X(tx - rx * 0.92)); xx <= (int) Math.round(X(tx + rx * 0.92)); xx++) {
            c.setOn(xx, (int) Math.round(Y(sy)), STENCIL);
            c.setOn(xx, (int) Math.round(Y(sy + 1.2)), STENCIL);
            if ((xx & 1) == 0) c.setOn(xx, (int) Math.round(Y(sy + 3.4)), STENCIL);   // stencilled letters
        }
        double px = tx - rx * 0.55, py = ty - ry * 0.05;
        poly(new double[] {px - 3, px + 3, px + 3.4, px - 2.6}, new double[] {py - 3, py - 3.4, py + 2.6, py + 3}, PATCH);
        line(px - 2.6, py + 3, px + 3.4, py + 2.6, PATCH_SH);
        for (int i = 0; i < 4; i++) {
            dot(px - 3.6 + i * 2, py - 3.6 + i * -0.1, STITCH);
            dot(px + 3.9, py - 2.6 + i * 1.6, STITCH);
        }
        if (form == 2) {
            double[][] spots = {{-0.5, -0.1}, {0.35, -0.45}, {0.6, 0.3}, {-0.2, 0.6}, {0.1, 0.05}, {-0.7, 0.35}};
            for (double[] sp : spots) {
                double x = tx + sp[0] * rx, y = ty + sp[1] * ry;
                dotOn(x, y, 0x9CC24E);
                dotOn(x + 1 / s, y, 0x5E8A2A);
                dotOn(x, y + 1 / s, 0x5E8A2A);
            }
        } else if (form == 3) {
            double[][] seam = {{-0.8, -0.05}, {-0.5, 0.15}, {-0.32, -0.1}, {-0.05, 0.22}};
            for (int i = 0; i < seam.length - 1; i++)
                line(tx + seam[i][0] * rx, ty + seam[i][1] * ry, tx + seam[i + 1][0] * rx, ty + seam[i + 1][1] * ry, i % 2 == 0 ? LAVA : LAVA_HI);
            line(tx + 0.4 * rx, ty - 0.55 * ry, tx + 0.6 * rx, ty - 0.2 * ry, LAVA);
        }
        // leaf epaulettes on the shoulders
        for (int side = -1; side <= 1; side += 2) {
            double ex = tx + side * rx * 0.78, ey = ty - ry * 0.32;
            leaf(ex - side * 2, ey - 1, ex + side * 6, ey + 4, 3.2, LEAF, p.t, side + 5);
        }
    }

    private void face(Pose p, double fx, double fy) {
        // eyes: mismatched, the right one bigger
        double[][] eyes = {{fx - 6, fy - 1, 3.4, 3.2}, {fx + 6.5, fy - 1, 4.2, 3.9}};
        for (int k = 0; k < 2; k++) {
            double ex = eyes[k][0], ey = eyes[k][1], erx = eyes[k][2], ery = eyes[k][3];
            if (p.eyes == 3) {                              // dizzy spiral
                oval(ex, ey, erx, ery, SCLERA);
                for (int i = 0; i < 10; i++) {
                    double a = i * 0.9 + p.t * 6, r = i * 0.32;
                    dot(ex + Math.cos(a) * r, ey + Math.sin(a) * r, PUPIL);
                }
                continue;
            }
            if (p.eyes == 4) {                              // squeezed shut
                line(ex - erx, ey - 1, ex + erx * 0.2, ey, OUT);
                line(ex + erx * 0.2, ey, ex - erx, ey + 1, OUT);
                continue;
            }
            oval(ex, ey, erx + 0.8, ery + 0.8, OUT);
            oval(ex, ey, erx, ery, SCLERA);
            int iris = p.eyes == 2 ? IRIS_RAGE : IRIS;
            double ix = ex + p.lookX * 1.2, iy = ey + 0.3 + p.lookY * 0.8;
            oval(ix, iy, erx * 0.5, ery * 0.55, iris);
            oval(ix, iy, erx * 0.22, ery * 0.25, PUPIL);
            dot(ix - erx * 0.3, iy - ery * 0.35, 0xFFFFFF);
            // eyelid (blink)
            if (p.lid > 0.02) {
                double lidY = ey - ery + p.lid * ery * 2;
                for (double yy = ey - ery - 0.5; yy <= lidY; yy += 0.5)
                    line(ex - erx, yy, ex + erx, yy, SACK[2]);
                line(ex - erx, lidY, ex + erx, lidY, OUT);
            }
            // brow: a bushy twist of twine
            double b = p.brow;
            double inner = k == 0 ? ex + erx : ex - erx, outer = k == 0 ? ex - erx - 1 : ex + erx + 1;
            cap(outer, ey - ery - 1.5, inner, ey - ery - 1.5 + b * 2.4, 1.1, TWINE_SH);
            line(outer, ey - ery - 2, inner, ey - ery - 2 + b * 2.4, TWINE);
        }
        // mouth
        double jaw = Math.max(0, Math.min(1, p.jaw));
        double my = fy + 7, mw = 8, mh = 1.2 + jaw * 6;
        poly(new double[] {fx - mw, fx + mw, fx + mw * 0.75, fx - mw * 0.75},
             new double[] {my, my, my + mh, my + mh}, MOUTH);
        line(fx - mw + 1, my + 0.6, fx + mw - 1, my + 0.6, MOUTH_DEEP);
        for (int i = 0; i < 6; i++) {                       // jagged teeth
            double x = fx - mw + 1.6 + i * 2.8;
            boolean gold = i == 4;
            poly(new double[] {x - 1.1, x + 1.1, x}, new double[] {my - 0.2, my - 0.2, my + 2.2}, gold ? GOLD : TOOTH);
            dot(x + 0.6, my + 0.4, gold ? GOLD_HI : TOOTH_SH);
        }
        if (mh > 3) {
            for (int i = 0; i < 4; i++) {
                double x = fx - mw * 0.6 + i * 3.2;
                poly(new double[] {x - 1, x + 1, x}, new double[] {my + mh + 0.2, my + mh + 0.2, my + mh - 1.8}, TOOTH);
            }
            oval(fx, my + mh - 1.2, 3.2, 1.2, TONGUE);
        }
        // orange-peel moustache curling up at both ends
        for (int side = -1; side <= 1; side += 2) {
            double x0 = fx + side * 0.8, y0 = my - 1.6;
            double[][] pts = {{0, 0}, {side * 3.2, 0.8}, {side * 6, 0.8}, {side * 8.2, -0.2}, {side * 9, -1.6}};
            for (int i = 0; i < pts.length - 1; i++) {
                double r = 1.5 - i * 0.22;
                cap(x0 + pts[i][0], y0 + pts[i][1], x0 + pts[i + 1][0], y0 + pts[i + 1][1], r, MOUSTACHE);
                line(x0 + pts[i][0], y0 + pts[i][1] + r * 0.6, x0 + pts[i + 1][0], y0 + pts[i + 1][1] + r * 0.6, MOUSTACHE_SH);
            }
        }
        dot(fx - 0.5, my - 2.4, MOUSTACHE_SH);              // the knot in the middle
    }

    private void horns(double tx, double ty, double rx, double ry) {
        for (int side = -1; side <= 1; side += 2) {
            double bx = tx + side * rx * 0.55, by = ty - ry * 0.6;
            double[][] pts = {{0, 0}, {side * 5, -3}, {side * 8, -8}, {side * 7, -13}, {side * 4, -15.5}};
            for (int i = 0; i < pts.length - 1; i++) {
                double r = 2.6 - i * 0.5;
                cap(bx + pts[i][0], by + pts[i][1], bx + pts[i + 1][0], by + pts[i + 1][1], r + 0.8, OUT);
                cap(bx + pts[i][0], by + pts[i][1], bx + pts[i + 1][0], by + pts[i + 1][1], r, HORN);
                line(bx + pts[i][0] - side * 0.6, by + pts[i][1], bx + pts[i + 1][0] - side * 0.6, by + pts[i + 1][1], HORN_HI);
            }
        }
    }

    // ------------------------------------------------------------ arms and sceptre

    private void leftArm(Pose p, double tx, double ty, double rx, double ry) {
        double sx = tx - rx * 0.86, sy = ty - ry * 0.12;
        double ex = sx + Math.cos(p.armL1) * 9.5, ey = sy + Math.sin(p.armL1) * 9.5;
        double hx = ex + Math.cos(p.armL2) * 8.5, hy = ey + Math.sin(p.armL2) * 8.5;
        limb(sx, sy, ex, ey, 3.1);
        limb(ex, ey, hx, hy, 2.8);
        // checkered oven mitt
        ball(hx, hy, 3.8, 3.4, new int[] {OUT, 0x8A2A22, MITT, 0xE0645A});
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++)
            if (((i + j) & 1) == 0) dot(hx + i * 1.6, hy + j * 1.5, MITT_HI);
        double th = p.armL2 - 1.2;
        cap(hx, hy, hx + Math.cos(th) * 3.8, hy + Math.sin(th) * 3.8, 1.5, MITT);   // thumb
    }

    private void rightArm(Pose p, double tx, double ty, double rx, double ry) {
        double sx = tx + rx * 0.86, sy = ty - ry * 0.12;
        double ex = sx + Math.cos(p.armR1) * 9.5, ey = sy + Math.sin(p.armR1) * 9.5;
        double hx = ex + Math.cos(p.armR2) * 8.5, hy = ey + Math.sin(p.armR2) * 8.5;
        limb(sx, sy, ex, ey, 3.1);
        limb(ex, ey, hx, hy, 2.8);
        if (p.fork) sceptre(hx, hy, p.forkAng);
        // rubber glove
        ball(hx, hy, 3.2, 3.0, new int[] {OUT, GLOVE_SH, GLOVE, 0x9AE07A});
        double cx = hx - Math.cos(p.armR2) * 2.4, cy = hy - Math.sin(p.armR2) * 2.4;
        cap(cx, cy, hx - Math.cos(p.armR2) * 1.0, hy - Math.sin(p.armR2) * 1.0, 2.7, GLOVE_SH);   // cuff
    }

    private void limb(double x0, double y0, double x1, double y1, double r) {
        c.limb(X(x0), Y(y0), X(x1), Y(y1), Math.max(1.2, r * s), ARM);
    }

    /** A fish skeleton on a stick, held upright and tilted by {@code ang} from vertical. */
    private void sceptre(double hx, double hy, double ang) {
        double dx = Math.sin(ang), dy = -Math.cos(ang);
        double bx = hx - dx * 6, by = hy - dy * 6;               // stick end below the hand
        double nkx = hx + dx * 10, nky = hy + dy * 10;           // top of the stick
        cap(bx, by, nkx, nky, 1.1, form == 3 ? 0x2A2020 : WOOD_DK);
        line(bx - 0.4, by, nkx - 0.4, nky, form == 3 ? 0x4A3A36 : WOOD);
        // spine with ribs
        double sx = nkx, sy = nky, ex = nkx + dx * 10, ey = nky + dy * 10;
        double px = -dy, py = dx;                                 // perpendicular
        int bone = form == 3 ? 0x5A4A44 : BONE, boneSh = form == 3 ? 0x3A2A26 : BONE_SH;
        line(sx, sy, ex, ey, bone);
        for (int i = 1; i <= 4; i++) {
            double u = i / 5.0, ribs = 2.8 * Math.sin(u * Math.PI) + 0.6;
            double rx0 = sx + (ex - sx) * u, ry0 = sy + (ey - sy) * u;
            line(rx0, ry0, rx0 + px * ribs + dx * 0.8, ry0 + py * ribs + dy * 0.8, bone);
            line(rx0, ry0, rx0 - px * ribs + dx * 0.8, ry0 - py * ribs + dy * 0.8, boneSh);
        }
        // tail fin at the stick, head at the top
        poly(new double[] {sx, sx + px * 2.6 - dx * 2.2, sx - px * 2.6 - dx * 2.2},
             new double[] {sy, sy + py * 2.6 - dy * 2.2, sy - py * 2.6 - dy * 2.2}, bone);
        double hdx = ex + dx * 2.6, hdy = ey + dy * 2.6;
        ball(hdx, hdy, 2.8, 2.8, new int[] {OUT, form == 3 ? 0x2A2020 : FISH_SH, form == 3 ? 0x3A2C2A : FISH, form == 3 ? 0x5A4A44 : 0xC8DCE2});
        dot(hdx + px * 0.8, hdy + py * 0.8, OUT);                 // eye socket
        dot(hdx + dx * 2.2 - px * 0.6, hdy + dy * 2.2 - py * 0.6, OUT);   // gaping mouth
        forkTipX = X(hdx + dx * 2.6);
        forkTipY = Y(hdy + dy * 2.6);
    }

    // ------------------------------------------------------------ crown

    /** A crown cut from the base of a plastic bottle, set with bottle caps; base centre at (ox, oy). */
    static void crown(PixelCanvas c, double ox, double oy, double tilt, double sc) {
        int lobes = 5;
        // petal lobes (the bottle base's feet, turned upward)
        for (int i = 0; i < lobes; i++) {
            double x = -7.6 + i * 3.8;
            double tip = -11.5 - (i == 2 ? 1.5 : i % 2 == 1 ? 0.8 : 0) - crownSpikes * (i == 2 ? 1.3 : 1);
            double[] lx = {(x - 1.1) * sc, (x - 1.6) * sc, (x - 0.9) * sc, x * sc, (x + 0.9) * sc, (x + 1.6) * sc, (x + 1.1) * sc};
            double[] ly = {-3 * sc, (tip + 3) * sc, (tip + 0.6) * sc, tip * sc, (tip + 0.6) * sc, (tip + 3) * sc, -3 * sc};
            double[] ox1 = new double[7], oy1 = new double[7];
            for (int k = 0; k < 7; k++) { ox1[k] = x * sc + (lx[k] - x * sc) * 1.25 + (k < 3 ? -0.6 : k > 3 ? 0.6 : 0) * sc; oy1[k] = ly[k] - (k == 0 || k == 6 ? 0 : 1.0) * sc; }
            c.polyRot(ox, oy, tilt, ox1, oy1, OUT);
            c.polyRot(ox, oy, tilt, lx, ly, CROWN[2]);
            double[] hx = {(x - 0.7) * sc, (x - 1.0) * sc, (x - 0.4) * sc, (x - 0.1) * sc};
            double[] hy = {-3 * sc, (tip + 3) * sc, (tip + 1) * sc, -3 * sc};
            c.polyRot(ox, oy, tilt, hx, hy, CROWN[4]);
            double[] dx = {(x + 0.5) * sc, (x + 1.4) * sc, (x + 1.0) * sc}, dy = {-3 * sc, (tip + 3) * sc, -3 * sc};
            c.polyRot(ox, oy, tilt, dx, dy, CROWN[1]);
        }
        // band
        double[] bx = {-10 * sc, 10 * sc, 10 * sc, -10 * sc}, by = {1 * sc, 1 * sc, -5 * sc, -5 * sc};
        c.polyRot(ox, oy, tilt, bx, by, OUT);
        double[] fx = {-9 * sc, 9 * sc, 9 * sc, -9 * sc}, fy = {0, 0, -4 * sc, -4 * sc};
        c.polyRot(ox, oy, tilt, fx, fy, CROWN[2]);
        double[] lx = {-9 * sc, 9 * sc, 9 * sc, -9 * sc}, ly = {-4 * sc, -4 * sc, -3.1 * sc, -3.1 * sc};
        c.polyRot(ox, oy, tilt, lx, ly, CROWN[3]);
        double[] dx = {-9 * sc, 9 * sc, 9 * sc, -9 * sc}, dy = {-1.1 * sc, -1.1 * sc, 0, 0};
        c.polyRot(ox, oy, tilt, dx, dy, CROWN[1]);
        // plastic shine streak and bottle-cap jewels
        double co = Math.cos(tilt), si = Math.sin(tilt);
        for (int i = 0; i < 3; i++) {
            double jx = (-5.5 + i * 5.5) * sc, jy = -2 * sc;
            double px = ox + jx * co - jy * si, py = oy + jx * si + jy * co;
            c.oval(px, py, 1.9 * sc, 1.9 * sc, OUT);
            c.oval(px, py, 1.3 * sc, 1.3 * sc, JEWELS[i]);
            for (int k = 0; k < 6; k++) {                     // crimped cap edge
                double a = k * Math.PI / 3;
                c.set(px + Math.cos(a) * 1.6 * sc, py + Math.sin(a) * 1.6 * sc, 0xD8D8D0);
            }
            c.set(px - 0.5 * sc, py - 0.6 * sc, 0xFFFFFF);
        }
        double sx0 = -8 * sc, sy0 = -3.6 * sc;
        c.set(ox + sx0 * co - sy0 * si, oy + sx0 * si + sy0 * co, 0xFFFFFF);
    }

    // ------------------------------------------------------------ heap of rotten produce

    private void sludge(double t, double grow) {
        if (grow <= 0.05) return;
        oval(0, -1.5, 31 * grow, 3.8 * grow, SLUDGE_DK);
        oval(-1, -1.8, 28 * grow, 2.7 * grow, SLUDGE);
        for (int i = 0; i < 5; i++) {
            double k = (t * 0.35 + i * 0.2) % 1;
            double x = (-22 + i * 11) * grow + Math.sin(t + i) * 2;
            int a = (int) (200 * Math.sin(k * Math.PI));
            c.blend(X(x), Y(-1.8 + (i % 2) * 0.8), SLUDGE_HI, a);
        }
    }

    private void heap(Pose p, double g) {
        if (g <= 0.03) return;
        double fl = 1 - p.deflate * 0.25;
        ball(-17 * g, -7 * fl * g, 13 * g, 8 * fl * g, HEAP);
        ball(18 * g, -6.5 * fl * g, 12.5 * g, 7.5 * fl * g, HEAP);
        ball(0, -8 * fl * g, 24 * g, 9.5 * fl * g, HEAP);
        if (g < 0.55) return;
        double k = g * fl;
        crateSlats(-25 * g, -14 * k);
        tomato(-9 * g, -12 * k, 2.6);
        tomato(-5 * g, -10 * k, 2.1);
        tomato(21 * g, -10 * k, 2.4);
        cabbage(9 * g, -12 * k);
        cabbage(-19 * g, -5 * k);
        fishHead(24 * g, -4 * k);
        banana(-1 * g, -5 * k);
        egg(13 * g, -4 * k);
        egg(-28 * g, -3 * k);
        tomato(30 * g, -3 * k, 1.8);
        // squashed mush and drips
        double t = p.t;
        double[] drips = {-20, 3, 17};
        for (int i = 0; i < drips.length; i++) {
            double len = 1 + (Math.sin(t * 1.3 + i * 2.1) * 0.5 + 0.5) * 3;
            for (int j = 0; j < len; j++) dot(drips[i] * g, -3 + j, SLUDGE);
            dot(drips[i] * g, -3 + (int) len, SLUDGE_HI);
        }
    }

    private void crateSlats(double x, double y) {
        cap(x, y, x + 10, y - 2, 1.6, OUT);
        cap(x, y, x + 10, y - 2, 1.0, WOOD);
        line(x, y - 0.6, x + 10, y - 2.6, WOOD_HI);
        cap(x + 2, y + 3, x + 11, y + 4, 1.6, OUT);
        cap(x + 2, y + 3, x + 11, y + 4, 1.0, WOOD_DK);
        dot(x + 5, y - 1, 0x3A2A1A);                  // nail
    }

    private void tomato(double x, double y, double r) {
        ball(x, y, r, r * 0.9, new int[] {OUT, TOMATO_DK, TOMATO, TOMATO_HI});
        dot(x, y - r * 0.9, STEM);
        dot(x - 0.8, y - r * 0.8, STEM);
        if (r > 2.2) dot(x + 0.6, y + 0.4, 0x6A5A2A);   // a rotten spot
    }

    private void cabbage(double x, double y) {
        ball(x, y, 3.6, 3.0, new int[] {OUT, LEAF[1], LEAF[2], CABBAGE_HI});
        line(x - 1.5, y - 1, x + 1, y + 1.5, LEAF[1]);
        line(x + 1.2, y - 1.8, x + 0.4, y + 0.2, LEAF[1]);
    }

    private void fishHead(double x, double y) {
        poly(new double[] {x - 3, x + 2, x + 3.5, x + 2, x - 3}, new double[] {y - 2, y - 2.4, y, y + 2.2, y + 1.6}, FISH);
        line(x - 3, y + 1.2, x + 2, y + 1.8, FISH_SH);
        dot(x + 1.4, y - 0.8, OUT);
        line(x - 4.5, y, x - 3, y, BONE);
    }

    private void banana(double x, double y) {
        cap(x - 3, y, x + 2, y - 1.4, 1.1, PEEL);
        line(x - 3, y + 0.8, x + 2, y - 0.6, PEEL_SH);
        dot(x + 2.8, y - 2, 0x5A3A1A);
        dot(x - 3.8, y + 0.2, 0x5A3A1A);
    }

    private void egg(double x, double y) {
        poly(new double[] {x - 2, x + 2, x + 1.4, x + 0.4, x - 0.4, x - 1.4}, new double[] {y + 1, y + 1, y - 1.2, y - 0.4, y - 1.4, y - 0.6}, EGG);
        dot(x + 1, y + 0.4, EGG_SH);
    }

    // ------------------------------------------------------------ extras

    private void sprouts(Pose p) {
        double[][] spots = {{-18, -12}, {-6, -16}, {7, -15}, {19, -11}, {0, -9}, {-26, -6}, {26, -7}};
        for (int i = 0; i < spots.length; i++) {
            double k = span(p.sprout, i * 0.08, i * 0.08 + 0.5);
            if (k <= 0) continue;
            double x = spots[i][0], y = spots[i][1] * (1 - p.deflate * 0.25);
            int stem = (int) Math.round(k * 4);
            for (int j = 0; j < stem; j++) dot(x, y - j / s, GRASS);
            double top = y - stem / s;
            if (k > 0.45) { dot(x - 1 / s, top + 0.5 / s, GRASS_HI); dot(x + 1 / s, top, GRASS_HI); }
            if (k > 0.8 && i % 2 == 0) dot(x, top - 1 / s, i % 4 == 0 ? 0xFFFFFF : 0xF6B3C8);
        }
    }

    private void stink(double t, double grow) {
        if (grow < 0.5) return;
        for (int s2 = 0; s2 < 3; s2++)
            for (int i = 0; i < 4; i++) {
                double u = (t * 0.5 + i * 0.25 + s2 * 0.33) % 1;
                double x = -22 + s2 * 22 + Math.sin(u * 7 + s2) * 1.6, y = -14 - u * 12;
                c.blend(X(x), Y(y), form == 3 ? 0x4A3A36 : STINK, (int) (150 * Math.sin(u * Math.PI)));
            }
    }

    private void flies(double t, double top) {
        for (int i = 0; i < 4; i++) {
            double a = t * (2.0 + i * 0.4) + i * 1.7;
            double fx = Math.cos(a) * (12 + i * 3), fy = top - 6 + Math.sin(a * 1.3) * 3;
            dot(fx, fy, form == 3 ? EMBER : FLY);
            if (((int) (t * 20) + i) % 2 == 0) c.blend(X(fx), Y(fy) - 1, FLY_WING, 200);
        }
    }
}
