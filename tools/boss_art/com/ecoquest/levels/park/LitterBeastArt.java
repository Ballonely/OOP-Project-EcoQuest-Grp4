package com.ecoquest.levels.park;

import com.ecoquest.world.PixelCanvas;

import static com.ecoquest.world.PixelCanvas.lerp;

/**
 * Procedural pixel art for the Level 2 boss, the Litter Beast, as a hulking trash
 * raccoon, the park's classic bin raider. Matted grey fur snagged with plastic bags, a ringed
 * tail with a six-pack ring caught on it, a bandit mask over glowing eyes, and the five plastic
 * bottles it fires sticking out of its back. Close up: a dark saddle of coarse fur, shaggy belly
 * tufts, a torn ear with a pull-tab earring, scars, a banana peel over the rump, a tin can tied to
 * the tail, dregs of soda in the bottles, and long-fingered paws.
 *
 * <p>The sprite is painted from a {@link Pose} of continuous values (gait phase, breathing, squash
 * and stretch, jaw, ear lag...). Only the boss sheet exporter uses it: {@link LitterBeastSheet}
 * bakes every frame into the PNG that {@link LitterBeastSprites} loads in the game. It faces right.
 *
 * <p>Forms: 1 Litter Beast (grey raccoon), 2 Rotting Litter Beast (mangy purple fur, mould,
 * toxic-green eyes and drool, broken green-glass spine), 3 Blight Beast (charred fur split by
 * magma cracks, a bleached skull mask with red eyes, red-hot glass shards, embers).
 */
final class LitterBeastArt {
    static final int W = 66, H = 54;
    /** Anchor: the point between the feet on the ground. */
    static final int AX = 31, GROUND = 47;
    static final int OUT = 0x120E10;

    // ---- palette (switched per form) ----
    private static int[] FUR, FUR_FAR, MUZZLE, TAIL_DK;
    private static int MASK, BROW, EAR_IN, NOSE, EYE, EYE_HOT, PUPIL, DROOL, SPINE, SPINE_HI, SPINE_CAP, GLOW;
    private static int TAIL_LT;
    private static int form = 1;

    private static final int EYE_RAGE = 0xFF4A30, EYE_RAGE_HOT = 0xFFC0A8;
    private static final int TOOTH = 0xF2ECD8, MOUTH = 0x2A0A0E, TONGUE = 0xC44A66, TONGUE_HI = 0xF08AA2;
    private static final int BAG_W = 0xE6EBEF, BAG_W_SH = 0xA9B6C2, BAG_B = 0x6FA8DC, BAG_B_SH = 0x3C6E9E;
    private static final int CHIP = 0xF08A2E, CHIP_SH = 0xB85A16, CHIP_HI = 0xFFD06A;
    private static final int RING = 0xD8DEE2;
    private static final int CLAW = 0xEDE6D2, PAW = 0x2A2428;
    private static final int STINK = 0xA9C96A, FLY = 0x1A1A1A, FLY_WING = 0xC8D8E0;
    private static final int MOULD = 0x9CC24E, MOULD_DK = 0x5E8A2A, MAGMA = 0xFF7A1E, MAGMA_HOT = 0xFFD070;
    private static final int SCAR = 0xC98E92, SCAR_DK = 0x8A5A60, SILVER = 0xD6D8DC, SILVER_SH = 0x8E949A;
    private static final int CAN_RED = 0xC8382E, CAN_RED_DK = 0x86221E, PEEL = 0xF2D24A, PEEL_SH = 0xB8961E, PEEL_TIP = 0x5E3E16;
    private static final int LIQUID = 0xC89A4A, SHROOM = 0xC8503A, SHROOM_DOT = 0xF4ECD8, SHROOM_STEM = 0xE0D8C0;
    private static final int SMOKE = 0x4A4040;

    private static void applyForm(int f) {
        form = f;
        if (f == 2) {
            FUR = new int[] {OUT, 0x3A2A44, 0x56406A, 0x725A88, 0x8E78A2};
            FUR_FAR = new int[] {OUT, 0x2A1E32, 0x3E2E4E, 0x56426A};
            MUZZLE = new int[] {OUT, 0x8E8A6E, 0xB4B08E, 0xD0CCA6};
            TAIL_DK = new int[] {OUT, 0x22182A, 0x30223C, 0x40304E};
            TAIL_LT = 0x8E78A2;
            MASK = 0x1A1020; BROW = 0xB4B08E; EAR_IN = 0x8AAE52; NOSE = 0x140C16;
            EYE = 0xB8FF3C; EYE_HOT = 0xF0FFC0; PUPIL = 0x1E3A08; DROOL = 0x7CFF3A;
            SPINE = 0x3E8A3A; SPINE_HI = 0x8ADA7A; SPINE_CAP = 0x2A5A26; GLOW = 0x7CFF3A;
        } else if (f == 3) {
            FUR = new int[] {OUT, 0x241818, 0x382624, 0x4E3632, 0x664A42};
            FUR_FAR = new int[] {OUT, 0x1A1010, 0x281A1A, 0x3A2826};
            MUZZLE = new int[] {OUT, 0xB8AE98, 0xDCD4BE, 0xF4EEDC};
            TAIL_DK = new int[] {OUT, 0x140C0C, 0x1E1414, 0x2C1E1C};
            TAIL_LT = 0x7A3A22;
            MASK = 0xE8E0CC; BROW = 0x120A0A; EAR_IN = 0xFF6A2A; NOSE = 0x0E0808;
            EYE = 0xFF3A2A; EYE_HOT = 0xFFD0B8; PUPIL = 0x2A0000; DROOL = 0x1A0A0A;
            SPINE = 0xD8401E; SPINE_HI = 0xFFD070; SPINE_CAP = 0x7A1A0A; GLOW = MAGMA;
        } else {
            FUR = new int[] {OUT, 0x4A4248, 0x6B6168, 0x8E848A, 0xB1A7AC};
            FUR_FAR = new int[] {OUT, 0x383136, 0x50484E, 0x6A6168};
            MUZZLE = new int[] {OUT, 0xB8B0A6, 0xD8D0C6, 0xF0EAE0};
            TAIL_DK = new int[] {OUT, 0x262024, 0x342C32, 0x463C44};
            TAIL_LT = 0xA49AA0;
            MASK = 0x1E181C; BROW = 0xE4DDD4; EAR_IN = 0xC87A8C; NOSE = 0x120E10;
            EYE = 0xFFD84A; EYE_HOT = 0xFFF6C0; PUPIL = 0x2A1405; DROOL = 0xBFE6F0;
            SPINE = 0x9FD0DC; SPINE_HI = 0xE8F8FC; SPINE_CAP = 0xD8402E; GLOW = 0xFFD84A;
        }
    }

    static { applyForm(1); }

        /** Every value the painter needs, all continuous so poses blend. */
    static final class Pose {
        double t;              // seconds, for looping secondary motion
        double walk;           // gait phase (cycles)
        double walkAmt;        // 0 standing .. 1 full stride
        double breathe;        // -1..1
        double crouch;         // 0..1 lowered and squashed (anticipation)
        double rear;           // 0..1 chest lifted and stretched
        double headDX, headDY;
        double jaw;            // 0..1
        double shake;          // horizontal jitter, px
        double ear;            // ear flop angle offset, radians
        double look;           // -1..1 pupils
        int eyes;              // 0 open, 1 closed, 2 rage, 3 dizzy
        double glow = 0.6;
        double deflate, legsFold, bloom;
        /** Spine bottles, back to front: length 0 (fired, regrowing) .. 1 (full) each. */
        final double[] spikes = {1, 1, 1, 1, 1};
        boolean flies = true, stink = true;
        int form = 1;          // evolution form, 1-3
    }

    private LitterBeastArt() {}

    static void paint(PixelCanvas c, Pose p) {
        c.clear();
        applyForm(Math.max(1, Math.min(3, p.form)));
        double t = p.t, cyc = p.walk * 2 * Math.PI, def = p.deflate;
        double bob = Math.abs(Math.sin(cyc)) * 1.3 * p.walkAmt;
        double bx = 28 + p.shake;
        double by = 33 + p.crouch * 3 - p.rear * 1.2 - bob + p.breathe * 0.35 + def * 8;
        double sq = p.breathe * 0.4 + p.crouch * 1.2 - p.rear * 0.8;

        // haunch (rear) and chest (front) masses
        double hx = bx - 6 - def, hy = by + 0.5;
        double hRx = 10.5 + sq * 0.5 + def * 4, hRy = 9.5 - sq * 0.6 - def * 5.5;
        double cx = bx + 5 + def, cy = by - 1 - p.rear * 2.5 + def * 0.5;
        double cRx = 9.5 + sq * 0.5 + def * 4, cRy = 9 - sq * 0.6 - def * 5;

        leg(c, p, hx + 2, hy + hRy - 3.5, 0.5, false, false);
        leg(c, p, cx + 6, cy + cRy - 3.5, 0.0, true, false);
        tail(c, p, hx - hRx + 2, hy - 2 + def * 3);

        c.ball(hx, hy, hRx, hRy, FUR, 0);
        c.ball(cx, cy, cRx, cRy, FUR, 0);
        bellyFringe(c, p, hx, hy, hRx, hRy, cx, cy, cRx, cRy);
        saddle(c, hx, hRx, cx, cRx);
        furDetails(c, p, hx, hy, hRx, hRy, cx, cy, cRx, cRy);
        spine(c, p, hx, hy, hRx, hRy, cx, cy, cRx, cRy, cyc);
        if (form == 2 && def < 0.85) {
            // toadstools sprouting from the rotten fur, in front of the broken glass
            mushroom(c, hx - hRx * 0.72, hy - hRy * Math.sqrt(1 - 0.72 * 0.72), 2.0);
            mushroom(c, cx + cRx * 0.62, cy - cRy * Math.sqrt(1 - 0.62 * 0.62), 1.5);
            mushroom(c, lerp(hx, cx, 0.5) + 1, lerp(hy - hRy, cy - cRy, 0.5) + 2.5, 1.2);
        }

        leg(c, p, hx - 2, hy + hRy - 3, 0.0, false, true);
        leg(c, p, cx + 2, cy + cRy - 2.5, 0.5, true, true);

        double headBob = Math.sin(cyc * 2 - 0.9) * 0.9 * p.walkAmt
                + Math.sin(t * 2 * Math.PI / 2.4 - 0.7) * 0.5 * (1 - p.walkAmt);
        double Hx = cx + 10 + p.headDX - def * 1.5;
        double Hy = cy - 4 + p.headDY - bob * 0.5 + headBob + def * 4;
        head(c, p, Hx, Hy);

        c.outline(OUT);

        if (p.eyes == 0 || p.eyes == 2) {
            double pulse = 0.65 + 0.35 * Math.sin(t * 4.2);
            int col = p.eyes == 2 ? EYE_RAGE : EYE;
            double g = form >= 2 ? Math.max(p.glow, 0.9) : p.glow;
            int a = (int) (g * pulse * (p.eyes == 2 || form >= 2 ? 120 : 70));
            c.ovalA(Hx + 3.4, Hy - 1.4, 3.6, 3.0, col, a);
            c.ovalA(Hx - 0.6, Hy - 1.6, 3.2, 2.8, col, a * 3 / 4);
        }
        if (form >= 2 && def < 0.8) {
            int a = (int) (85 * (0.7 + 0.3 * Math.sin(t * 5)) * (1 - def));
            c.ovalA(hx + 1, hy + 2, 4, 3, GLOW, a);
            c.ovalA(cx - 2, cy + 2, 3.5, 2.5, GLOW, a);
        }
        if (form == 3 && def < 0.9) smoke(c, t, hx - 3, hy - 2, cx, cy - 1);
        if (form == 2 && def < 0.9) slimeDrips(c, t, hx, hy + hRy - 1, cx, cy + cRy - 1);
        if (p.bloom > 0) flowers(c, p, hx, hy - hRy, cx, cy - cRy);
        if (p.stink) stink(c, t, hx + 1, hy - hRy - 4, cx - 2, cy - cRy - 5);
        if (p.flies) flies(c, t, bx + 2, by - 17);
    }

    // ------------------------------------------------------------ body

    private static void leg(PixelCanvas c, Pose p, double hipX, double hipY, double phase,
                            boolean front, boolean near) {
        double a = (p.walk + phase) * 2 * Math.PI;
        double lift = Math.max(0, Math.sin(a)) * 2.6 * p.walkAmt;
        double fx = hipX + 1 - Math.cos(a) * 3.2 * p.walkAmt + (front ? 1 : -1) * p.crouch * 1.5;
        double fy = GROUND - 1 - lift;
        if (front) fx += p.rear * 1.5;
        fx = lerp(fx, hipX + (front ? 4 : -4), p.legsFold);
        fy = lerp(fy, hipY + 2, p.legsFold);
        int[] ramp = near ? FUR : FUR_FAR;
        double r = near ? 3.0 : 2.6;
        c.limb(hipX, hipY, fx, fy - 1.5, r, ramp);
        // dark raccoon hands/feet
        c.oval(fx + 0.8, fy, r + 0.6, 1.9, near ? PAW : 0x1C181A);
        c.set(fx - 0.2, fy - 1, near ? 0x4A4246 : 0x2A2428);
        if (near) {
            // knuckles of the long raccoon fingers, and shaggy tufts over the wrist
            c.set(fx + 1.4, fy - 1.1, 0x4A4246);
            c.set(fx + 2.8, fy - 0.8, 0x4A4246);
            c.set(fx - r + 0.1, fy - 2.1, ramp[2]);
            c.set(fx + r + 0.3, fy - 2.4, ramp[2]);
            if (form == 3) {                                   // magma cracks running down the leg
                c.setOnPx(lerp(hipX, fx, 0.35) + 0.5, lerp(hipY, fy - 1.5, 0.35), MAGMA);
                c.setOnPx(lerp(hipX, fx, 0.5), lerp(hipY, fy - 1.5, 0.5), MAGMA);
                c.setOnPx(lerp(hipX, fx, 0.62) + 0.6, lerp(hipY, fy - 1.5, 0.62), MAGMA_HOT);
            } else {                                           // a lighter stripe of fur down the shin
                c.setOnPx(lerp(hipX, fx, 0.4) - 0.8, lerp(hipY, fy - 1.5, 0.4), ramp[4]);
                c.setOnPx(lerp(hipX, fx, 0.6) - 0.8, lerp(hipY, fy - 1.5, 0.6), ramp[4]);
            }
        }
        if (near && p.legsFold < 0.6)
            for (int i = 0; i < 3; i++) c.set(fx + r + 0.8 - i * 1.5, fy + 1.3, CLAW);
    }

    private static void tail(PixelCanvas c, Pose p, double kx, double ky) {
        double sway = Math.sin(p.t * 2.7) * 0.18 + Math.sin(p.walk * 4 * Math.PI - 1.4) * 0.25 * p.walkAmt;
        double droop = p.deflate * 0.9 + p.crouch * 0.25 - p.rear * 0.2;
        int n = 7;
        double x = kx, y = ky;
        double ang = Math.PI + 0.25 + droop * 0.6;         // starts straight back
        double[][] pts = new double[n][2];
        for (int i = 0; i < n; i++) {
            pts[i][0] = x; pts[i][1] = y;
            ang += 0.2 + sway * (0.6 + i * 0.12) - droop * 0.1;   // curls up toward the tip
            double step = 2.6 - i * 0.12;
            x += Math.cos(ang) * step;
            y += Math.sin(ang) * step;
        }
        for (int i = n - 1; i >= 0; i--) {
            double r = 3.4 - Math.abs(i - 3) * 0.35;
            if (i == n - 1) r = 2.4;
            boolean dark = i % 2 == 1 || i == n - 1;
            int[] ramp = dark ? TAIL_DK : new int[] {OUT, FUR[2], TAIL_LT, FUR[4]};
            c.ball(pts[i][0], pts[i][1], r, r * 0.92, ramp, 0);
            // fluffy guard hairs sticking out of each ring, and a crack of fire on the charred tail
            double a = Math.atan2(pts[Math.max(0, i - 1)][1] - pts[i][1], pts[Math.max(0, i - 1)][0] - pts[i][0]) + Math.PI / 2;
            c.set(pts[i][0] + Math.cos(a) * (r + 0.6), pts[i][1] + Math.sin(a) * (r + 0.6), ramp[dark ? 2 : 3]);
            if (form == 3 && dark && i < n - 1) c.setOnPx(pts[i][0], pts[i][1] + r * 0.5, MAGMA);
        }
        if (form == 1 && p.deflate < 0.85) {
            // a tin can tied to the tail on a bit of string, swinging as it walks
            int far = 0;
            for (int i = 1; i < n; i++) if (pts[i][0] < pts[far][0]) far = i;   // the part of the tail furthest out
            double tx = pts[far][0] - 1, ty = pts[far][1] + 2;
            double swing = Math.sin(p.t * 2.7 + 0.8) * 1.2 + Math.sin(p.walk * 4 * Math.PI) * 1.4 * p.walkAmt;
            double canX = Math.max(2.5, tx - 2 + swing), canY = ty + 6;   // kept on the canvas
            c.line(tx, ty, canX, canY - 2, 0xC8C0A8);
            c.poly(new double[] {canX - 1.6, canX + 1.6, canX + 1.9, canX - 1.3},
                   new double[] {canY - 2, canY - 2.2, canY + 2.4, canY + 2.6}, SILVER);
            c.line(canX - 1.4, canY - 1.6, canX + 1.4, canY - 1.8, SILVER_SH);          // rim
            c.line(canX - 1.2, canY + 0.2, canX + 1.6, canY, CAN_RED);                  // red label band
            c.line(canX - 1.1, canY + 1.0, canX + 1.7, canY + 0.8, CAN_RED_DK);
            c.line(canX + 1.2, canY - 1.2, canX + 1.6, canY + 2.0, SILVER_SH);          // shaded side
            c.set(canX - 0.8, canY - 0.8, 0xFFFFFF);
        }
        // a six-pack ring snagged on the tail
        double rx = pts[3][0], ry = pts[3][1];
        c.line(rx - 3, ry - 1, rx + 2, ry - 3, RING);
        c.line(rx - 3, ry + 1, rx + 2, ry - 1, RING);
        c.set(rx - 3.5, ry, RING);
        c.set(rx + 2.5, ry - 2, RING);
    }

    /** Lowest point of the body (haunch and chest ellipses) at column x, or NaN past both. */
    private static double bellyAt(double x, double hx, double hy, double hRx, double hRy,
                                  double cx, double cy, double cRx, double cRy) {
        double b = Double.NaN;
        double kh = 1 - Math.pow((x - hx) / hRx, 2), kc = 1 - Math.pow((x - cx) / cRx, 2);
        if (kh > 0) b = hy + hRy * Math.sqrt(kh);
        if (kc > 0) b = Double.isNaN(b) ? cy + cRy * Math.sqrt(kc) : Math.max(b, cy + cRy * Math.sqrt(kc));
        return b;
    }

    /** Shaggy tufts hanging under the belly, so the underside reads as fur and not a smooth blob. */
    private static void bellyFringe(PixelCanvas c, Pose p, double hx, double hy, double hRx, double hRy,
                                    double cx, double cy, double cRx, double cRy) {
        if (p.deflate > 0.7) return;
        int x0 = (int) Math.round(hx - hRx * 0.75), x1 = (int) Math.round(cx + cRx * 0.7);
        for (int x = x0; x <= x1; x++) {
            double b = bellyAt(x + 0.5, hx, hy, hRx, hRy, cx, cy, cRx, cRy);
            if (Double.isNaN(b)) continue;
            int k = Math.floorMod(x * 7 + 3, 5);
            if (k == 0 || k == 3) {
                c.set(x, b + 0.2, FUR[2]);
                if (k == 0) c.set(x, b + 1.2, FUR[1]);
            }
        }
    }

    /** A darker saddle of coarse fur along the back, with a ragged lower edge and light fur tips. */
    private static void saddle(PixelCanvas c, double hx, double hRx, double cx, double cRx) {
        int x0 = (int) Math.round(hx - hRx * 0.6), x1 = (int) Math.round(cx + cRx * 0.55);
        for (int x = x0; x <= x1; x++) {
            int top = -1;
            for (int y = 0; y < GROUND; y++) if (c.opaque(x, y)) { top = y; break; }
            if (top < 0) continue;
            int k = Math.floorMod(x * 37 + 11, 5);
            int depth = 2 + (k > 2 ? 1 : 0) + (k == 4 ? 1 : 0);
            for (int d = 1; d <= depth; d++) c.setOn(x, top + d, d == depth ? FUR[2] : FUR[form == 3 ? 1 : 2]);
            if (k == 0) c.setOn(x, top + 1, form == 3 ? MAGMA : FUR[3]);       // fur tips (embers in form 3)
            if (k == 2) c.setOn(x, top + depth + 1, FUR[2]);                   // stray strand below the edge
        }
    }

    private static void furDetails(PixelCanvas c, Pose p, double hx, double hy, double hRx, double hRy,
                                   double cx, double cy, double cRx, double cRy) {
        // belly: lighter fur along the underside
        c.oval(lerp(hx, cx, 0.55), cy + cRy * 0.55, cRx * 0.9, cRy * 0.32, FUR[3]);
        // shoulder crease where the chest overlaps the haunch
        for (double a = 2.15; a <= 3.5; a += 0.12)
            c.setOnPx(cx + Math.cos(a) * cRx * 0.9, cy + Math.sin(a) * cRy * 0.9, FUR[2]);
        // coarse fur strokes all over: a dark stroke with a light tip above it
        for (int i = 0; i < 14; i++) {
            double u = i / 13.0;
            double x = lerp(hx - hRx * 0.55, cx + cRx * 0.65, u) + ((i * 3) % 4 - 1.5) * 0.6;
            double y = lerp(hy, cy, u) + ((i * 5) % 3 - 1) * 2.8 + (i % 2) * 0.8;
            c.setOnPx(x, y, FUR[1]);
            c.setOnPx(x - 1, y + 1, FUR[2]);
            c.setOnPx(x + 1, y - 1, FUR[4]);
        }
        // shaggy tufts along the back
        for (int i = 0; i < 8; i++) {
            double u = i / 7.0;
            double x = lerp(hx - hRx * 0.7, cx + cRx * 0.6, u);
            double topY = u < 0.5 ? hy - hRy * Math.sqrt(1 - Math.pow((x - hx) / hRx, 2))
                    : cy - cRy * Math.sqrt(Math.max(0, 1 - Math.pow((x - cx) / cRx, 2)));
            if (Double.isNaN(topY)) continue;
            c.set(x, topY - 1, FUR[i % 2 == 0 ? 3 : 2]);
            c.set(x + 1, topY - 0.2, FUR[4]);
        }
        if (p.deflate > 0.85) return;
        if (form == 1) {
            // white plastic bag snagged on the haunch, a blue one on the shoulder, a chip bag on the side
            double bxp = hx - 3, byp = hy - 1;
            c.poly(new double[] {bxp - 3, bxp + 2, bxp + 4, bxp + 1, bxp - 4},
                   new double[] {byp - 3, byp - 4, byp, byp + 3, byp + 1}, BAG_W);
            c.line(bxp - 2, byp + 1, bxp + 2, byp - 2, BAG_W_SH);
            c.set(bxp + 3, byp + 1, BAG_W_SH);
            c.set(bxp - 4, byp - 4, BAG_W);                // torn handle
            c.set(bxp - 5, byp - 5, BAG_W);
            double sx = cx + 1, sy = cy - cRy * 0.45;
            c.poly(new double[] {sx - 3, sx + 2, sx + 3, sx - 2}, new double[] {sy - 1, sy - 2, sy + 1.5, sy + 2}, BAG_B);
            c.line(sx - 2, sy + 1, sx + 2, sy - 1, BAG_B_SH);
            double kx = hx + 4, ky = hy + hRy * 0.35;
            c.poly(new double[] {kx - 2, kx + 2.5, kx + 2, kx - 2.5}, new double[] {ky - 2, ky - 1.5, ky + 2, ky + 1.5}, CHIP);
            c.line(kx - 2, ky - 2, kx + 2.5, ky - 1.5, CHIP_HI);
            c.line(kx - 2.5, ky + 1.5, kx + 2, ky + 2, CHIP_SH);
            c.set(kx, ky, 0xFFFFFF);
            // an old stitched scar on the chest
            double sx0 = cx + 2, sy0 = cy + 1.5, sx1 = cx + 6, sy1 = cy - 1;
            c.line(sx0, sy0, sx1, sy1, SCAR);
            for (int k = 0; k < 3; k++) {
                double u = 0.2 + k * 0.3, qx = lerp(sx0, sx1, u), qy = lerp(sy0, sy1, u);
                c.setOnPx(qx - 0.6, qy - 1, SCAR_DK);
                c.setOnPx(qx + 0.6, qy + 1, SCAR_DK);
            }
            // a banana peel slung over the rump
            double px = hx - hRx * 0.62, py = hy - hRy * Math.sqrt(1 - 0.62 * 0.62) + 0.5;
            c.line(px, py, px - 2.6, py + 3.6, PEEL);
            c.line(px, py, px + 0.2, py + 4.4, PEEL_SH);
            c.line(px + 0.6, py, px + 2.6, py + 3.2, PEEL);
            c.set(px - 2.8, py + 4.2, PEEL_TIP);
            c.set(px + 2.8, py + 3.8, PEEL_TIP);
            c.set(px + 0.2, py - 1, PEEL_TIP);
            c.set(px + 0.8, py - 1.8, PEEL_TIP);
        } else if (form == 2) {
            // mange: bald mouldy patches and drips of sludge
            double[][] spots = {{hx - 4, hy}, {hx + 3, hy + 3}, {cx - 1, cy - 2}, {cx + 4, cy + 3}};
            for (double[] s : spots) {
                c.oval(s[0], s[1], 2.2, 1.6, MOULD_DK);
                c.set(s[0] - 0.5, s[1] - 0.5, MOULD);
                c.set(s[0] + 0.8, s[1], MOULD);
            }
            c.line(hx - 7, hy + 3, hx - 7, hy + 6, DROOL);
            // a raw sore where the fur fell out
            c.oval(hx + 6, hy - 2, 1.8, 1.2, SCAR);
            c.set(hx + 5.6, hy - 2.4, SCAR_DK);
            c.set(hx + 6.8, hy - 1.6, DROOL);
        } else {
            // magma cracks splitting the charred fur
            c.line(hx - 6, hy - 3, hx - 2, hy + 1, MAGMA);
            c.line(hx - 2, hy + 1, hx + 1, hy, MAGMA);
            c.line(hx - 2, hy + 1, hx - 3, hy + 5, MAGMA);
            c.set(hx - 3, hy - 1, MAGMA_HOT);
            c.line(cx - 3, cy - 2, cx + 1, cy + 1, MAGMA);
            c.line(cx + 1, cy + 1, cx + 4, cy + 0, MAGMA);
            c.set(cx, cy, MAGMA_HOT);
            c.line(cx + 3, cy + 3, cx + 6, cy + 5, MAGMA);
            c.line(hx + 3, hy + 4, hx + 6, hy + 3, MAGMA);
            c.set(hx + 4, hy + 4, MAGMA_HOT);
            // flakes of ash on the charred back
            for (int k = 0; k < 5; k++) c.setOnPx(hx - 4 + k * 3.4, hy - hRy * 0.55 + (k % 2) * 1.5, 0x8A7E78);
        }
    }

    private static void mushroom(PixelCanvas c, double x, double top, double r) {
        c.set(x, top - 1, SHROOM_STEM);
        c.set(x, top - 2, SHROOM_STEM);
        c.oval(x, top - 2.8, r, r * 0.6, SHROOM);
        c.set(x - r * 0.5, top - 3.1, SHROOM_DOT);
        c.set(x + r * 0.4, top - 2.6, SHROOM_DOT);
    }

    /** The five bottles stuck in its back, back to front; spikes[i] is each one's length 0..1. */
    private static void spine(PixelCanvas c, Pose p, double hx, double hy, double hRx, double hRy,
                              double cx, double cy, double cRx, double cRy, double cyc) {
        for (int i = 0; i < 5; i++) {
            double len = p.spikes[i] * (1 - p.deflate * 0.6);
            if (len <= 0.05) continue;
            double u = 0.12 + i * 0.19;
            double baseX = lerp(hx - hRx * 0.45, cx + cRx * 0.35, u);
            double baseY = u < 0.5 ? hy - hRy * 0.82 : cy - cRy * 0.86;
            double rattle = Math.sin(p.t * 9 + i * 1.3) * 0.06 + Math.sin(cyc * 2 + i) * 0.05 * p.walkAmt;
            double ang = -Math.PI / 2 - 0.55 + i * 0.16 + rattle;       // leaning back
            double L = (form == 1 ? 7.5 : 6.5) * len;
            double tx = baseX + Math.cos(ang) * L, ty = baseY + Math.sin(ang) * L;
            if (form == 1) {
                c.capsule(baseX, baseY, tx, ty, 1.6, SPINE);
                // dregs of old soda sloshing in the bottom of each bottle
                c.capsule(baseX, baseY, lerp(baseX, tx, 0.3), lerp(baseY, ty, 0.3), 1.3, i % 2 == 0 ? LIQUID : 0x8AB86A);
                c.line(baseX - 0.6, baseY - 0.2, tx - 0.6, ty - 0.2, SPINE_HI);
                c.set(lerp(baseX, tx, 0.78) + 0.7, lerp(baseY, ty, 0.78), 0x6E9EAA);   // moulded ridge
                // label band and cap
                double mx = lerp(baseX, tx, 0.45), my = lerp(baseY, ty, 0.45);
                c.capsule(mx, my, lerp(baseX, tx, 0.6), lerp(baseY, ty, 0.6), 1.7, i % 2 == 0 ? 0x5E9A6A : 0xE8E4D8);
                double nx = tx + Math.cos(ang) * 1.4, ny = ty + Math.sin(ang) * 1.4;
                c.capsule(tx, ty, nx, ny, 0.9, SPINE_CAP);
            } else {
                // broken glass (form 2) or red-hot shards (form 3): jagged triangles
                double px = Math.cos(ang + Math.PI / 2) * 1.8, py = Math.sin(ang + Math.PI / 2) * 1.8;
                c.poly(new double[] {baseX - px, baseX + px, tx + px * 0.2},
                       new double[] {baseY - py, baseY + py, ty + py * 0.2}, SPINE);
                c.line(baseX - px * 0.4, baseY - py * 0.4, tx, ty, SPINE_HI);
            }
        }
    }

    // ------------------------------------------------------------ head

    private static void head(PixelCanvas c, Pose p, double Hx, double Hy) {
        double t = p.t;
        // ears (flop with p.ear)
        ear(c, Hx - 3.2, Hy - 4.2, -0.45 + p.ear * 0.8, true);
        double nearEar = 0.05 + p.ear;
        ear(c, Hx + 1.8, Hy - 5.0, nearEar, false);

        // cheek ruff spikes sweeping back over the neck
        c.poly(new double[] {Hx - 4.6, Hx - 8.6, Hx - 4.8}, new double[] {Hy + 0.2, Hy + 1.6, Hy + 2.6}, FUR[3]);
        c.poly(new double[] {Hx - 4.2, Hx - 7.6, Hx - 3.8}, new double[] {Hy + 2.2, Hy + 4.6, Hy + 4.0}, FUR[2]);
        c.ball(Hx, Hy, 6.6, 5.6, FUR, 0);
        // tufts sticking up between the ears
        c.line(Hx - 1.6, Hy - 5.0, Hx - 2.2, Hy - 6.6, FUR[3]);
        c.line(Hx - 0.4, Hy - 5.2, Hx - 0.2, Hy - 7.0, FUR[4]);
        c.set(Hx + 0.6, Hy - 6.0, FUR[2]);
        // cheek ruff
        c.ball(Hx - 2.6, Hy + 2.3, 3.8, 2.4, new int[] {OUT, FUR[3], FUR[4], MUZZLE[3]}, 0);
        c.set(Hx - 4.4, Hy + 2.0, FUR[2]);
        c.set(Hx - 3.0, Hy + 3.4, FUR[2]);
        if (form != 3) {
            // a bent soda-can pull tab pierced through the near ear like an earring
            double cs = Math.cos(nearEar), sn = Math.sin(nearEar);
            double ex = Hx + 1.8 + 2.2 * cs - (-1.4) * sn, ey = Hy - 5.0 + 2.2 * sn + (-1.4) * cs;
            c.set(ex, ey, SILVER);
            c.set(ex + 0.9, ey + 0.6, SILVER);
            c.set(ex + 0.9, ey + 1.5, SILVER_SH);
            c.set(ex, ey + 1.3, SILVER);
        }

        // jaw / mouth
        double jaw = Math.max(0, Math.min(1, p.jaw));
        double mx0 = Hx + 2.5, my = Hy + 2.6, mx1 = Hx + 9.2;
        double drop = 0.6 + jaw * 4.2;
        c.poly(new double[] {mx0, mx1, mx1 - 0.6, mx0 + 0.6},
               new double[] {my, my - 0.4, my + drop, my + drop * 0.7}, MOUTH);
        if (jaw > 0.45) {
            c.oval(lerp(mx0, mx1, 0.45), my + drop * 0.7, 2.2, 1.0, TONGUE);
            c.set(lerp(mx0, mx1, 0.4), my + drop * 0.6, TONGUE_HI);
        }
        // lower jaw
        c.capsule(mx0 + 0.5, my + drop * 0.8 + 0.8, mx1 - 1.2, my + drop + 0.3, 1.2, MUZZLE[1]);
        c.line(mx0 + 1, my + drop * 0.8 + 0.4, mx1 - 1.5, my + drop - 0.2, MUZZLE[2]);
        // fangs
        for (int i = 0; i < 3; i++) c.set(mx0 + 1.2 + i * 2.2, my + 0.6, TOOTH);
        if (jaw > 0.3) for (int i = 0; i < 2; i++) c.set(mx0 + 2.4 + i * 2.4, my + drop - 0.4, TOOTH);
        if (form != 3 && jaw > 0.15) {
            c.set(mx0 + 1.6, my + drop + 1.4, DROOL);
            c.set(mx0 + 1.6, my + drop + 2.4, DROOL);
        }

        // snout and nose
        c.ball(Hx + 6.2, Hy + 1.2, 3.6, 2.4, MUZZLE, 0);
        c.oval(Hx + 9.2, Hy + 0.4, 1.5, 1.1, NOSE);
        c.set(Hx + 8.8, Hy - 0.1, 0x6A6066);

        // bandit mask (form 3: a bleached skull mask with dark sockets)
        if (form == 3) {
            c.ball(Hx + 1.2, Hy - 1.4, 5.6, 3.4, new int[] {OUT, 0xA89E88, MASK, 0xF8F2E2}, 0);
            c.oval(Hx - 0.6, Hy - 1.6, 1.8, 1.5, 0x140808);
            c.oval(Hx + 3.4, Hy - 1.4, 1.8, 1.5, 0x140808);
            c.line(Hx + 1.4, Hy - 3.8, Hx + 1.8, Hy - 2.8, 0x5A4A3A);   // crack
        } else {
            c.oval(Hx + 1.4, Hy - 1.2, 5.6, 2.1, MASK);
            c.oval(Hx - 3.6, Hy - 0.2, 1.6, 1.6, MASK);
            c.line(Hx - 2.5, Hy - 3.6, Hx + 5.2, Hy - 3.4, BROW);      // white brow stripe
            // the dark streak down the bridge of the snout, and an old scar through the brow
            c.line(Hx + 4.6, Hy - 2.2, Hx + 7.0, Hy - 1.0, MASK);
            c.line(Hx + 2.0, Hy - 4.6, Hx + 3.6, Hy - 2.8, SCAR);
            c.set(Hx + 4.4, Hy + 0.0, SCAR);
            c.set(Hx + 4.9, Hy + 0.7, SCAR);
        }
        eyes(c, p, Hx, Hy);

        // whiskers
        int wh = form == 3 ? 0x5A4A3A : form == 2 ? MUZZLE[1] : 0xF0EAE0;
        c.line(Hx + 7.5, Hy + 2.2, Hx + 11, Hy + 1.4, wh);
        c.line(Hx + 7.5, Hy + 3.0, Hx + 10.6, Hy + 3.6, wh);
        if (form == 3) {
            // ember sparks over the head
            for (int i = 0; i < 3; i++) {
                double u = (t * 0.7 + i * 0.33) % 1;
                c.blend(Hx - 3 + i * 3 + Math.sin(t * 3 + i) * 1.2, Hy - 7 - u * 7, MAGMA_HOT, (int) (230 * (1 - u)));
            }
        }
    }

    private static void ear(PixelCanvas c, double x, double y, double ang, boolean torn) {
        // the torn ear has a bite-shaped notch out of its back edge
        double[] xs = torn ? new double[] {-2.4, -1.6, -0.4, -0.9, 0.3, 2.4} : new double[] {-2.4, 0.3, 2.4};
        double[] ys = torn ? new double[] {1.2, -1.4, -1.6, -2.8, -4.6, 1.2} : new double[] {1.2, -4.6, 1.2};
        c.polyRot(x, y, ang, xs, ys, FUR[2]);
        double[] ix = {-1.2, 0.2, 1.3}, iy = {0.6, -3.0, 0.6};
        c.polyRot(x, y, ang, ix, iy, EAR_IN);
        double[] tx = {-0.5, 0.3, 1.0}, ty = {-3.0, -4.6, -3.0};
        c.polyRot(x, y, ang, tx, ty, form == 3 ? 0x0E0808 : 0x2A2428);   // dark ear tip
    }

    private static void eyes(PixelCanvas c, Pose p, double Hx, double Hy) {
        double[][] at = {{Hx - 0.8, Hy - 1.6}, {Hx + 3.3, Hy - 1.4}};
        double look = Math.max(-1, Math.min(1, p.look));
        for (int k = 0; k < 2; k++) {
            double ex = at[k][0], ey = at[k][1];
            switch (p.eyes) {
                case 1 -> {                                   // closed
                    c.line(ex - 1, ey + 0.3, ex + 1, ey + 0.3, EYE_HOT);
                }
                case 3 -> {                                   // dizzy: little spirals
                    c.set(ex, ey, EYE);
                    c.set(ex + 1, ey - 1, EYE);
                    c.set(ex - 1, ey + 1, EYE);
                    c.set(ex + 1, ey + 1, EYE_HOT);
                    c.set(ex - 1, ey - 1, EYE_HOT);
                }
                default -> {
                    boolean rage = p.eyes == 2;
                    int col = rage ? EYE_RAGE : EYE, hot = rage ? EYE_RAGE_HOT : EYE_HOT;
                    c.oval(ex, ey, 1.4, 1.1, col);
                    c.set(ex - 0.6, ey - 0.5, hot);
                    c.set(ex + 0.4 + look * 0.6, ey + 0.2, PUPIL);
                    if (rage) {                               // angry brow, slanting to the snout
                        c.line(ex - 1.6, ey - 2.2 + (k == 0 ? -0.4 : 0), ex + 1.4, ey - 1.4, OUT);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ extras

    private static void flowers(PixelCanvas c, Pose p, double x0, double y0, double x1, double y1) {
        double[][] spots = {{x0 - 4, y0 + 1}, {x0 + 2, y0}, {lerp(x0, x1, 0.5), y0 - 0.5}, {x1 - 2, y1 + 1}, {x1 + 4, y1 + 2}};
        for (int i = 0; i < spots.length; i++) {
            double k = PixelCanvas.span(p.bloom, i * 0.12, i * 0.12 + 0.45);
            if (k <= 0) continue;
            double x = spots[i][0], y = spots[i][1];
            int stem = (int) Math.round(k * 3);
            for (int j = 0; j < stem; j++) c.set(x, y - j, 0x4E9A3A);
            if (k > 0.6) {
                int col = i % 2 == 0 ? 0xF6B3C8 : 0xFFFFFF;
                double top = y - stem;
                c.set(x - 1, top, col); c.set(x + 1, top, col); c.set(x, top - 1, col); c.set(x, top + 1, col);
                c.set(x, top, 0xF5D33C);
            }
        }
    }

    private static void stink(PixelCanvas c, double t, double x0, double y0, double x1, double y1) {
        double[][] src = {{x0, y0}, {x1, y1}};
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < 4; i++) {
                double u = (t * 0.6 + i * 0.25 + s * 0.4) % 1;
                double x = src[s][0] + Math.sin(u * 7 + s) * 1.5, y = src[s][1] - u * 8;
                c.blend(x, y, form == 3 ? 0x4A3A36 : STINK, (int) (170 * Math.sin(u * Math.PI)));
            }
        }
    }

    /** Form 3: grey smoke and the odd ember curling up out of the magma cracks. */
    private static void smoke(PixelCanvas c, double t, double x0, double y0, double x1, double y1) {
        double[][] src = {{x0, y0}, {x1, y1}};
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < 4; i++) {
                double u = (t * 0.5 + i * 0.25 + s * 0.37) % 1;
                double x = src[s][0] + Math.sin(u * 6 + s * 2) * 1.6 - u * 2.5, y = src[s][1] - 3 - u * 12;
                int a = (int) (120 * Math.sin(u * Math.PI));
                c.blend(x, y, SMOKE, a);
                c.blend(x + 1, y, SMOKE, a * 2 / 3);
                if (i == 0 && u < 0.5) c.blend(x, y + 1, MAGMA_HOT, (int) (240 * (1 - u * 2)));
            }
        }
    }

    /** Form 2: glowing slime stretching off the belly in drips that fall away. */
    private static void slimeDrips(PixelCanvas c, double t, double x0, double y0, double x1, double y1) {
        double[][] at = {{x0 - 2, y0}, {lerp(x0, x1, 0.5), lerp(y0, y1, 0.5) + 0.5}, {x1 + 3, y1 - 0.5}};
        for (int k = 0; k < at.length; k++) {
            double u = (t * 0.7 + k * 0.37) % 1;
            double x = at[k][0], y = at[k][1];
            if (u < 0.7) {
                int len = (int) Math.round(u / 0.7 * 3);
                for (int j = 0; j <= len; j++) c.set(x, y + j, j == len ? 0xD8FF9A : DROOL);
            } else {
                c.set(x, y, DROOL);
                c.blend(x, y + 3 + (u - 0.7) * 20, DROOL, (int) (255 * (1 - u) / 0.3));
            }
        }
    }

    private static void flies(PixelCanvas c, double t, double x, double y) {
        for (int i = 0; i < 3; i++) {
            double a = t * (2.2 + i * 0.5) + i * 2.1;
            double fx = x + Math.cos(a) * (6 + i * 2), fy = y + Math.sin(a * 1.3) * 2.5;
            c.set(fx, fy, form == 3 ? MAGMA_HOT : FLY);
            if (((int) (t * 20) + i) % 2 == 0) c.blend(fx, fy - 1, FLY_WING, 200);
        }
    }
}
