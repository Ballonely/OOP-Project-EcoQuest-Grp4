package com.ecoquest.levels.city;

import com.ecoquest.world.PixelCanvas;

import static com.ecoquest.world.PixelCanvas.lerp;

/**
 * Procedural pixel art for the Level 5 boss, the Gridlock Golem: a hulking city scrap-golem whose
 * torso is a crushed, rusty red hatchback (cracked windshield chest, chrome-grille mouth with an
 * engine glowing inside, mismatched headlights), with stacked-tyre legs and tyre shoulder pads,
 * two exhaust pipes on its back that belch smog, tangled e-waste cable arms (a car battery for one
 * fist, a red jumper-cable clamp for the other) and, for a head, a broken traffic light wearing a
 * traffic cone.
 *
 * <p>The lit lamp of the traffic light is its eye and its tell: green while it roams, yellow while
 * it winds up an attack, red as the attack goes off. The sprite is painted from a {@link Pose}.
 * Only the boss sheet exporter uses it: {@link GridlockGolemSheet} bakes every frame into the PNG
 * that {@link GridlockGolemSprites} loads in the game. It faces right.
 *
 * <p>Three forms, one per boss wave ({@link Pose#form}), each scarier than the last:
 * <ol>
 *   <li><b>Gridlock Golem</b>: the rusty red hatchback described above.</li>
 *   <li><b>Overdrive Golem</b>: burnt gunmetal paint split by glowing orange seams, a smoked,
 *       shattered windshield, rebar spikes bursting from its shoulders, four exhaust pipes, both
 *       headlights burning orange under angry brows, sawblade teeth and a traffic cone on fire.</li>
 *   <li><b>Gridlock Titan</b>: burnt-black armour with pulsing molten seams, its windshield smashed
 *       open over a white-hot engine heart, more and longer rebar, a ridge of scrap spikes on its back,
 *       spiked shoulder tyres, red-hot hubs, a dragging chain, red-hot headlight eyes, a mouth that never stops burning,
 *       exhaust that always flames, and street-sign poles bent into horns (a STOP sign impaled on one)
 *       in place of the cone. It stands in a glowing pool of heat.</li>
 * </ol>
 */
final class GridlockGolemArt {
    static final int W = 72, H = 76;
    /** Anchor: the point between the feet on the ground. */
    static final int AX = 36, GROUND = 72;

    /** Which lamp of the traffic-light head is lit. */
    static final int LIGHT_OFF = -1, GREEN = 0, YELLOW = 1, RED = 2;

    // ---- palette ----
    static final int OUT = 0x14100E;
    private static final int[] PAINT = {OUT, 0x5A1E1A, 0x8A2E24, 0xB04434, 0xCF6A4E};
    private static final int RUST = 0x8A4E22, RUST_DK = 0x5E3416, DENT = 0x4A1612;
    private static final int GLASS = 0x6FA8C4, GLASS_HI = 0xCDEBF5, GLASS_DK = 0x3E6E88, CRACK = 0xE8F6FA;
    private static final int[] CHROME = {OUT, 0x5C6266, 0x8D959A, 0xBFC6CA, 0xEEF2F4};
    private static final int[] RUBBER = {OUT, 0x1C1C1E, 0x2B2B2E, 0x3E3E42, 0x58585E};
    private static final int[] RUBBER_FAR = {OUT, 0x151517, 0x1F1F22, 0x2D2D31, 0x3E3E43};
    private static final int HUB = 0x9AA2A6, HUB_DK = 0x60686C;
    private static final int[] CABLE = {OUT, 0x1E2224, 0x2E3438, 0x465056};
    private static final int[] WIRES = {0xD8402E, 0xE8C440, 0x3C7EDC, 0x48A848};
    private static final int[] PIPE = {OUT, 0x4A4E50, 0x6E7476, 0x979EA0, 0xC4CACC};
    private static final int SOOT = 0x221E1A;
    private static final int HOUSING = 0x232B26, HOUSING_HI = 0x3C4A40, BACKPLATE = 0xE0A82E, BACKPLATE_DK = 0xA87618;
    private static final int[] LAMP_ON = {0x5CFF7A, 0xFFC83A, 0xFF3B2E};
    private static final int[] LAMP_HOT = {0xE0FFE6, 0xFFF6CC, 0xFFD6CC};
    private static final int[] LAMP_DIM = {0x1E4A2A, 0x5A4618, 0x5A1A16};
    private static final int CONE = 0xF07A1E, CONE_DK = 0xB4520E, CONE_STRIPE = 0xF4F4F0;
    private static final int BATTERY = 0x26282A, BATTERY_TOP = 0x3A3E40, TERM_RED = 0xD8402E, TERM_BLK = 0x111111, LABEL = 0xE8C440;
    private static final int CLAMP = 0xD8402E, CLAMP_DK = 0x8E2018, CLAMP_HI = 0xF27E6E;
    private static final int HEADLIGHT = 0xFFF2A8, HEADLIGHT_HOT = 0xFFFFFF, HEADLIGHT_DIM = 0x8A8458;
    private static final int MOUTH = 0x1A0C08, EMBER = 0xFF7A1E, EMBER_HI = 0xFFD060;
    private static final int PLATE = 0xF0EEE4, PLATE_TXT = 0x2A3A6A;
    private static final int FLAME = 0xFF9A2E, FLAME_HI = 0xFFE070;
    // ---- later forms ----
    private static final int[] PAINT_SCORCHED = {OUT, 0x242326, 0x353438, 0x4A4648, 0x625C5C};
    private static final int[] PAINT_TITAN = {OUT, 0x180A0A, 0x261010, 0x3A1714, 0x52221C};
    private static final int[] PIPE_BURNT = {OUT, 0x2E2A28, 0x46403C, 0x5E5650, 0x7A706A};
    private static final int SOOT_SPECK = 0x1A1412, SOOT_SPECK_HI = 0x3A2E2A;
    private static final int SEAM = 0xFF7A1E, SEAM_HOT = 0xFF3B1E, SEAM_CORE = 0xFFD060;
    private static final int GLASS_SMOKE = 0x34444C, GLASS_SMOKE_HI = 0x6A808A;
    private static final int REBAR = 0x8A5A34, REBAR_DK = 0x4E3018, REBAR_HI = 0xC8905A;
    private static final int EYE_OVERDRIVE = 0xFF9A2E, EYE_TITAN = 0xFF2A1E, EYE_HOT = 0xFFF0C0;
    private static final int STOP_RED = 0xC8241C, STOP_DK = 0x7A120E, STOP_TXT = 0xF4F4F0;

    /** Every value the painter needs, all continuous so poses blend. */
    static final class Pose {
        double t;              // seconds, for looping secondary motion
        double walk;           // gait phase (cycles)
        double walkAmt;        // 0 standing .. 1 full stride
        double breathe;        // -1..1
        double crouch;         // 0..1 squatting (anticipation)
        double lean;           // 0..1 leaning forward (charging)
        double armRaise;       // 0..1 throwing arm (clamp) lifted overhead
        double armRaiseL;      // 0..1 battery arm lifted (roar)
        double jaw;            // 0..1 grille mouth open
        double shake;          // horizontal jitter, px
        double headDX, headDY;
        int light = GREEN;     // lit lamp, see LIGHT_OFF / GREEN / YELLOW / RED
        double glow = 0.7;     // brightness of the lit lamp's glow
        double rev;            // 0..1 exhaust flames out of the pipes
        double collapse;       // 0..1 falling apart (death)
        int form = 1;          // 1 Gridlock Golem, 2 Overdrive Golem, 3 Gridlock Titan (fixed per boss)
    }

    private GridlockGolemArt() {}

    static void paint(PixelCanvas c, Pose p) {
        c.clear();
        int f = Math.max(1, Math.min(3, p.form));
        int[] paint = f == 3 ? PAINT_TITAN : f == 2 ? PAINT_SCORCHED : PAINT;
        int[] pipe = f == 3 ? PIPE_BURNT : PIPE;
        double cyc = p.walk * 2 * Math.PI, col = p.collapse;
        // seams pulse with heat; the Titan's exhaust always flames and its mouth never closes
        double heat = (f == 3 ? 0.7 + 0.3 * Math.sin(p.t * 5) : 0.6 + 0.25 * Math.sin(p.t * 3)) * (1 - col);
        double rev = f == 3 ? Math.max(p.rev, (0.3 + 0.1 * Math.sin(p.t * 9)) * (1 - col)) : p.rev;
        double jaw = f == 3 ? Math.max(p.jaw, 0.35 * (1 - col)) : p.jaw;
        double bob = Math.abs(Math.sin(cyc)) * 1.5 * p.walkAmt;
        double tx = AX + p.shake + p.lean * 3;
        double ty = GROUND - 26 + p.crouch * 4 - bob + p.breathe * 0.5 + col * 13;

        // ---- legs: two stacked tyres each, the far one first ----
        double liftNear = Math.max(0, Math.sin(cyc)) * 3 * p.walkAmt;
        double liftFar = Math.max(0, -Math.sin(cyc)) * 3 * p.walkAmt;
        double stride = Math.cos(cyc) * 2.5 * p.walkAmt;
        tyreLeg(c, AX + 7 - stride + p.lean, GROUND - liftFar, ty, RUBBER_FAR, col, f);

        // ---- exhaust pipes behind the torso (a second, shorter pair from form 2) ----
        if (f >= 2) {
            for (int side = -1; side <= 1; side += 2) {
                double px = tx + side * 5, top = ty - 19 + col * 5;
                c.limb(px, ty - 8, px + side * 2.5, top, 2.0, pipe);
                c.oval(px + side * 2.5, top, 2.2, 1.1, SOOT);
            }
        }
        double pipeLift = f == 3 ? 3 : 0;
        for (int side = -1; side <= 1; side += 2) {
            double px = tx + side * 10, top = ty - 24 - pipeLift + col * 6 + (side > 0 ? 1 : 0);
            c.limb(px, ty - 6, px + side * 1.5, top, 2.4, pipe);
            c.oval(px + side * 1.5, top, 2.6, 1.3, SOOT);
            c.set(px + side * 1.5 - 1, top - 1, pipe[4]);
        }

        // ---- Titan: a ridge of torn scrap plates along its back ----
        if (f == 3) {
            for (int i = -1; i <= 1; i++) {
                double sx = tx + i * 6, sh = (i == 0 ? 9 : 7) * (1 - col * 0.6);
                c.poly(new double[] {sx - 2.5, sx + 2.5, sx + 0.6}, new double[] {ty - 10, ty - 10, ty - 10 - sh}, paint[1]);
                c.line(sx - 1.6, ty - 10.5, sx + 0.3, ty - 9.5 - sh, paint[3]);
            }
        }

        // ---- rebar spikes bursting out of the shoulders (form 2+) ----
        if (f >= 2) {
            int n = f == 3 ? 3 : 2;
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < n; i++) {
                    double bx = tx + side * (12 + i * 2.5), by = ty - 9 + i * 2;
                    double len = Math.max(2, (f == 3 ? 14 : 12) - i * 3 - col * 6);
                    double ang = -Math.PI / 2 + side * (0.4 + i * 0.38);
                    double ex = bx + Math.cos(ang) * len, ey = by + Math.sin(ang) * len;
                    c.capsule(bx, by, ex, ey, 1.1, REBAR_DK);
                    c.line(bx - 0.4, by - 0.4, ex - 0.4, ey - 0.4, REBAR);
                    c.set(ex, ey, REBAR_HI);
                }
            }
        }

        // ---- battery arm (back side), behind the torso ----
        double shLX = tx - 16, shLY = ty - 6;
        double handLX = lerp(tx - 20 + Math.sin(p.t * 1.7) * 0.8, tx - 15, p.armRaiseL);
        double handLY = lerp(ty + 10 + col * 4, ty - 24, p.armRaiseL);
        double elbLX = lerp(tx - 22, tx - 24, p.armRaiseL), elbLY = lerp(ty + 2, ty - 10, p.armRaiseL);
        cableArm(c, shLX, shLY, elbLX, elbLY, handLX, handLY);
        battery(c, handLX, handLY + 2);
        if (f == 3) chain(c, handLX, handLY + 6, p.t, col);

        tyreLeg(c, AX - 7 + stride + p.lean * 0.5, GROUND - liftNear, ty, RUBBER, col, f);

        // ---- torso: a crushed hatchback seen from the front ----
        double[] bxs = {tx - 10, tx + 10, tx + 14, tx + 15, tx + 13, tx - 13, tx - 15, tx - 14};
        double[] bys = {ty - 11, ty - 11, ty - 3, ty + 9, ty + 12, ty + 12, ty + 9, ty - 3};
        c.poly(bxs, bys, paint[2]);
        // light from the upper left, shadow under the belly
        c.poly(new double[] {tx - 10, tx + 2, tx - 3, tx - 14}, new double[] {ty - 11, ty - 11, ty - 3, ty - 3}, paint[3]);
        c.poly(new double[] {tx - 14, tx - 11, tx - 13, tx - 15}, new double[] {ty - 3, ty - 3, ty + 9, ty + 9}, paint[3]);
        c.line(tx - 9, ty - 10, tx - 1, ty - 10, paint[4]);
        c.poly(new double[] {tx - 15, tx + 15, tx + 13, tx - 13}, new double[] {ty + 9, ty + 9, ty + 12, ty + 12}, paint[1]);
        c.poly(new double[] {tx + 11, tx + 14, tx + 15, tx + 12}, new double[] {ty - 3, ty - 3, ty + 9, ty + 9}, paint[1]);
        // rust patches (soot and blistered paint on the later forms) and dents
        for (int i = 0; i < 14; i++) {
            double rx = tx - 13 + hash(i, 1) * 26, ry = ty - 2 + hash(i, 2) * 11;
            if (f == 1) {
                c.setOnPx(rx, ry, i % 3 == 0 ? RUST_DK : RUST);
                if (i % 2 == 0) c.setOnPx(rx + 1, ry, RUST);
            } else {
                c.setOnPx(rx, ry, i % 3 == 0 ? SOOT_SPECK_HI : SOOT_SPECK);
            }
        }
        c.line(tx + 6, ty - 1, tx + 10, ty + 2, f == 1 ? DENT : paint[1]);
        c.line(tx - 12, ty + 5, tx - 10, ty + 7, f == 1 ? DENT : paint[1]);
        if (f >= 2) {                                            // glowing seams split the armour
            int seam = f == 3 ? SEAM_HOT : SEAM;
            c.line(tx - 13, ty + 1, tx - 9, ty + 4, seam);
            c.line(tx - 9, ty + 4, tx - 8, ty + 7, seam);
            c.line(tx + 8, ty - 2, tx + 10, ty + 1, seam);
            c.line(tx + 10, ty + 1, tx + 14, ty + 0, seam);
            if (f == 3) {
                c.line(tx - 14, ty - 2, tx - 11, ty - 1, seam);
                c.line(tx + 9, ty + 6, tx + 13, ty + 9, seam);
                c.set(tx - 9, ty + 4, SEAM_CORE);
                c.set(tx + 10, ty + 1, SEAM_CORE);
            }
        }

        // windshield chest: cracked; smoked and punched through (form 2); smashed open on a burning heart (form 3)
        double[] wsx = {tx - 9, tx + 9, tx + 12, tx - 12}, wsy = {ty - 9.5, ty - 9.5, ty - 3.5, ty - 3.5};
        if (f == 1) {
            c.poly(wsx, wsy, GLASS);
            c.poly(new double[] {tx + 3, tx + 9, tx + 12, tx + 6}, new double[] {ty - 9.5, ty - 9.5, ty - 3.5, ty - 3.5}, GLASS_DK);
            c.line(tx - 7, ty - 5, tx - 4, ty - 9, GLASS_HI);
            c.line(tx - 5, ty - 5, tx - 3, ty - 8, GLASS_HI);
            c.line(tx + 1, ty - 7, tx + 4, ty - 9, CRACK);
            c.line(tx + 1, ty - 7, tx + 3, ty - 4, CRACK);
            c.line(tx + 1, ty - 7, tx - 2, ty - 6, CRACK);
        } else if (f == 2) {
            c.poly(wsx, wsy, GLASS_SMOKE);
            c.poly(new double[] {tx - 2, tx + 3, tx + 1}, new double[] {ty - 9.5, ty - 9.5, ty - 6}, MOUTH);   // punched-out hole
            c.line(tx + 1, ty - 6, tx - 6, ty - 4, GLASS_SMOKE_HI);
            c.line(tx + 1, ty - 6, tx + 8, ty - 4, GLASS_SMOKE_HI);
            c.line(tx + 1, ty - 6, tx - 4, ty - 9, GLASS_SMOKE_HI);
            c.line(tx + 1, ty - 6, tx + 7, ty - 9, GLASS_SMOKE_HI);
            c.line(tx + 1, ty - 6, tx + 2, ty - 4, GLASS_SMOKE_HI);
        } else {
            c.poly(wsx, wsy, MOUTH);
            // jagged shards still stuck in the frame
            c.poly(new double[] {tx - 12, tx - 7, tx - 10}, new double[] {ty - 3.5, ty - 3.5, ty - 7}, GLASS_SMOKE);
            c.poly(new double[] {tx - 9, tx - 4, tx - 8}, new double[] {ty - 9.5, ty - 9.5, ty - 6.5}, GLASS_SMOKE);
            c.poly(new double[] {tx + 5, tx + 9, tx + 8}, new double[] {ty - 9.5, ty - 9.5, ty - 6}, GLASS_SMOKE);
            c.poly(new double[] {tx + 7, tx + 12, tx + 10}, new double[] {ty - 3.5, ty - 3.5, ty - 7.5}, GLASS_SMOKE);
            // the engine heart, beating white-hot
            double beat = 1 + 0.25 * Math.sin(p.t * 7) * (1 - col);
            c.oval(tx, ty - 6.5, 4 * beat, 2.4 * beat, SEAM_HOT);
            c.oval(tx, ty - 6.5, 2.4 * beat, 1.4 * beat, SEAM);
            c.oval(tx, ty - 6.6, 1.1, 0.8, SEAM_CORE);
        }

        // headlights: form 1's left one is cracked and dim; later forms glare with both, under angry brows
        double hl = 0.5 + 0.5 * p.glow;
        if (f == 1) {
            c.oval(tx - 11.5, ty + 3, 2.4, 2, CHROME[2]);
            c.oval(tx - 11.5, ty + 3, 1.6, 1.3, HEADLIGHT_DIM);
            c.set(tx - 12, ty + 2, CRACK);
            c.oval(tx + 11.5, ty + 3, 2.4, 2, CHROME[2]);
            c.oval(tx + 11.5, ty + 3, 1.6, 1.3, hl > 0.6 ? HEADLIGHT : HEADLIGHT_DIM);
            c.set(tx + 11, ty + 2, HEADLIGHT_HOT);
        } else {
            int eye = f == 3 ? EYE_TITAN : EYE_OVERDRIVE;
            for (int side = -1; side <= 1; side += 2) {
                double ex = tx + side * 11.5;
                c.oval(ex, ty + 3, 2.4, 2, CHROME[1]);
                c.oval(ex, ty + 3, 1.7, 1.3, eye);
                c.set(ex - side * 0.5, ty + 2.5, EYE_HOT);
                // brow: a bent strip of bumper slanting down toward the grille
                c.line(ex + 3 * side, ty - 0.5, ex - 2.5 * side, ty + 1.2, paint[0]);
                c.line(ex + 3 * side, ty - 1.3, ex - 2.5 * side, ty + 0.4, paint[3]);
            }
        }

        // grille mouth: chrome teeth (sawblade fangs from form 2), the engine glowing inside when it opens
        double open = jaw * 3.5;
        double gTop = ty + 1, gBot = ty + 6 + open;
        for (double y = gTop; y <= gBot; y++) for (double x = tx - 7; x <= tx + 7; x++) c.set(x, y, MOUTH);
        if (open > 0.6) {
            int fire = f == 3 ? SEAM_HOT : EMBER;
            c.ovalA(tx, (gTop + gBot) / 2 + 0.5, 5.5, Math.max(1, open * 0.6), fire, 200);
            c.ovalA(tx, (gTop + gBot) / 2 + 0.5, 3, Math.max(0.8, open * 0.35), EMBER_HI, 220);
        }
        if (f == 1) {
            for (double x = tx - 7; x <= tx + 7; x += 2) {      // upper and lower teeth
                c.set(x, gTop, CHROME[3]);
                c.set(x, gTop + 1, CHROME[2]);
                c.set(x, gBot, CHROME[2]);
                c.set(x, gBot - 1, CHROME[1]);
            }
        } else {
            double fang = f == 3 ? 3 : 2.2;
            for (double x = tx - 6; x <= tx + 6; x += 3) {      // jagged sawblade fangs
                c.poly(new double[] {x - 1.4, x + 1.4, x}, new double[] {gTop, gTop, gTop + fang}, CHROME[3]);
                c.poly(new double[] {x + 0.1, x + 2.9, x + 1.5}, new double[] {gBot + 1, gBot + 1, gBot + 1 - fang}, CHROME[2]);
            }
        }
        c.line(tx - 8, gTop - 1, tx + 8, gTop - 1, CHROME[3]);
        // bumper and a crooked number plate
        double bumpY = Math.max(gBot + 1, ty + 9);
        c.line(tx - 14, bumpY, tx + 14, bumpY, CHROME[3]);
        c.line(tx - 13, bumpY + 1, tx + 13, bumpY + 1, CHROME[1]);
        c.polyRot(tx + 1, bumpY + 3, 0.12, new double[] {-4, 4, 4, -4}, new double[] {-1.5, -1.5, 1.5, 1.5}, PLATE);
        c.set(tx - 1, bumpY + 3, PLATE_TXT);
        c.set(tx + 1, bumpY + 3, PLATE_TXT);
        c.set(tx + 3, bumpY + 3.4, PLATE_TXT);

        // ---- tyre shoulder pads (studded with spikes on the Titan) ----
        tyre(c, tx - 15, ty - 7, 4.6, 4, RUBBER);
        tyre(c, tx + 15, ty - 7, 4.6, 4, RUBBER);
        if (f == 3) {
            spikes(c, tx - 15, ty - 7, 4.6, 4, 3, -Math.PI * 0.8);
            spikes(c, tx + 15, ty - 7, 4.6, 4, 3, -Math.PI * 0.2);
        }

        // ---- neck pole with dangling wires, and the traffic-light head ----
        double hx = tx + p.lean * 2.5 + p.headDX, hb = ty - 12 + p.headDY + col * 5;
        c.limb(tx, ty - 9, hx, hb + 1, 1.6, pipe);
        c.line(hx - 1, hb, hx - 3, hb + 4 + Math.sin(p.t * 3) * 0.6, WIRES[0]);
        c.line(hx + 1, hb, hx + 3, hb + 3 + Math.sin(p.t * 3 + 1) * 0.6, WIRES[1]);
        double tilt = col * 0.5 + p.headDX * 0.04;
        double headTop = hb - 18;
        double s = Math.sin(tilt), co = Math.cos(tilt);
        if (f == 3) {                                            // bent street-sign poles for horns
            horn(c, hx, hb, s, co, -1, col);
            horn(c, hx, hb, s, co, 1, col);
        }
        c.polyRot(hx, hb, tilt, new double[] {-6.5, 6.5, 6.5, -6.5}, new double[] {-16, -16, -2, -2}, f == 1 ? BACKPLATE : BACKPLATE_DK);
        c.polyRot(hx, hb, tilt, new double[] {4.5, 6.5, 6.5, 4.5}, new double[] {-16, -16, -2, -2}, f == 1 ? BACKPLATE_DK : paint[2]);
        c.polyRot(hx, hb, tilt, new double[] {-4.5, 4.5, 4.5, -4.5}, new double[] {-18, -18, 0, 0}, HOUSING);
        c.polyRot(hx, hb, tilt, new double[] {-4.5, -3.5, -3.5, -4.5}, new double[] {-18, -18, 0, 0}, HOUSING_HI);
        if (f == 1) {                                            // traffic cone hat, knocked askew
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-4, 4, 0.6, -0.6}, new double[] {0, 0, -7, -7}, CONE);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {1.5, 4, 0.6, 0.4}, new double[] {0, 0, -7, -7}, CONE_DK);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-2.6, 2.6, 2.2, -2.2}, new double[] {-2.5, -2.5, -4, -4}, CONE_STRIPE);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-5, 5, 5, -5}, new double[] {0, 0, 1, 1}, CONE_DK);
        } else if (f == 2) {                                     // the cone is scorched black and on fire
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-4, 4, 0.6, -0.6}, new double[] {0, 0, -6, -6}, CONE_DK);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {1.5, 4, 0.6, 0.4}, new double[] {0, 0, -6, -6}, SOOT);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-2.6, 2.6, 2.2, -2.2}, new double[] {-2.5, -2.5, -3.6, -3.6}, SOOT_SPECK_HI);
            c.polyRot(hx + 1, headTop, tilt - 0.25, new double[] {-5, 5, 5, -5}, new double[] {0, 0, 1, 1}, SOOT);
        } else {                                                 // a crown of torn housing spikes
            for (int i = -1; i <= 1; i++)
                c.polyRot(hx, hb, tilt, new double[] {i * 3 - 1.3, i * 3 + 1.3, i * 3},
                        new double[] {-18, -18, i == 0 ? -22.5 : -21.5}, HOUSING);
        }

        // three lamps with visors; the lit one is its eye
        double[] lampY = {-3.8, -9, -14.2};                      // green at the bottom, red on top
        int lit = p.light;
        for (int i = 0; i < 3; i++) {
            double ly = lampY[i], lx = 0;
            double cx = hx + lx * co - ly * s, cy = hb + lx * s + ly * co;
            int which = i;                                       // lampY is indexed GREEN, YELLOW, RED
            boolean on = lit == which;
            c.oval(cx, cy, 2.6, 2.4, OUT);
            c.oval(cx, cy, 2.0, 1.8, on ? LAMP_ON[which] : LAMP_DIM[which]);
            if (on) {
                c.set(cx - 0.6, cy - 0.6, LAMP_HOT[which]);
                c.set(cx + 0.4, cy - 0.6, LAMP_HOT[which]);
            }
            // visor: slanted down toward the face, an angry brow on the lit lamp
            double v = on ? 1.2 : 0.4;
            c.line(cx - 3, cy - 2.6 - v * 0.5, cx + 3, cy - 2.6 + v * 0.8, HOUSING_HI);
        }

        c.outline(OUT);

        // ---- clamp arm (front side, throws), over the torso ----
        double shRX = tx + 16, shRY = ty - 6;
        double handRX = lerp(tx + 20 + Math.sin(p.t * 1.7 + 1.4) * 0.8, tx + 12, p.armRaise);
        double handRY = lerp(ty + 9 + col * 4, ty - 26, p.armRaise);
        double elbRX = lerp(tx + 22, tx + 24, p.armRaise), elbRY = lerp(ty + 2, ty - 12, p.armRaise);
        cableArm(c, shRX, shRY, elbRX, elbRY, handRX, handRY);
        clamp(c, handRX, handRY + 1.5, p.armRaise > 0.5 ? 0.8 : 0.2 + 0.15 * Math.sin(p.t * 4));

        // ---- glows, painted after the outline so they stay soft ----
        if (f >= 2 && heat > 0.02) {                             // molten seams and burning eyes
            int seam = f == 3 ? SEAM_HOT : SEAM;
            int a = (int) ((f == 3 ? 130 : 90) * heat);
            c.ovalA(tx - 9, ty + 4, 4, 3, seam, a);
            c.ovalA(tx + 10, ty + 1, 4, 3, seam, a);
            int eye = f == 3 ? EYE_TITAN : EYE_OVERDRIVE;
            c.ovalA(tx - 11.5, ty + 3, 4.5, 3.2, eye, (int) (110 * hl * (1 - col)));
            c.ovalA(tx + 11.5, ty + 3, 4.5, 3.2, eye, (int) (110 * hl * (1 - col)));
            if (f == 3) {
                c.ovalA(tx, ty - 6.5, 7, 4.5, SEAM_HOT, (int) (150 * heat));   // the heart's glare
                c.ovalA(AX, GROUND - 1, 21, 4, SEAM_HOT, (int) (90 * heat));    // pool of heat at its feet
            }
        }
        if (f == 2 && col < 0.6) {                               // flames licking off the cone's tip
            double tipX = hx + 1 + 6 * Math.sin(tilt - 0.25), tipY = headTop - 6 * Math.cos(tilt - 0.25);
            double fl = 3 + Math.sin(p.t * 22) * 0.8 + Math.sin(p.t * 13) * 0.5;
            c.ovalA(tipX, tipY - fl * 0.5, 2.6, fl * 0.7, FLAME, 220);
            c.ovalA(tipX, tipY - fl * 0.35, 1.3, fl * 0.4, FLAME_HI, 240);
        }
        if (lit != LIGHT_OFF) {
            int which = lit;
            double ly = lampY[which];
            double cx = hx - ly * s, cy = hb + ly * co;
            c.ovalA(cx, cy, 6 + 2 * p.glow, 5 + 2 * p.glow, LAMP_ON[which], (int) (70 + 80 * p.glow));
        }
        if (f == 1 && hl > 0.6) c.ovalA(tx + 12, ty + 3.5, 4, 3, HEADLIGHT, 70);
        if (rev > 0.02) {                                        // exhaust flames out of the pipes
            for (int side = -1; side <= 1; side += 2) {
                double px = tx + side * 11.5, top = ty - 25 - pipeLift + (side > 0 ? 1 : 0);
                double len = 3 + 4 * rev + Math.sin(p.t * 40 + side) * 1.2 * rev;
                c.ovalA(px, top - len * 0.5, 2.6, len * 0.6, FLAME, (int) (220 * rev));
                c.ovalA(px, top - len * 0.35, 1.4, len * 0.35, FLAME_HI, (int) (240 * rev));
                if (f >= 2) {                                    // the short pair flames too
                    double qx = tx + side * 7.5, qtop = ty - 20;
                    c.ovalA(qx, qtop - len * 0.4, 2.0, len * 0.5, FLAME, (int) (200 * rev));
                    c.ovalA(qx, qtop - len * 0.3, 1.0, len * 0.3, FLAME_HI, (int) (230 * rev));
                }
            }
        }
    }

    /**
     * Two stacked tyres with a cable thigh up to the torso. {@code col} squashes them as it falls
     * apart; the Titan's ({@code form} 3) glow red-hot at the hubs.
     */
    private static void tyreLeg(PixelCanvas c, double x, double footY, double ty, int[] ramp, double col, int form) {
        double sq = 1 - col * 0.45;
        c.limb(x, ty + 8, x, footY - 9 * sq, 2.4, CABLE);
        tyre(c, x, footY - 9 * sq, 5, 3.4 * sq, ramp);
        tyre(c, x, footY - 3.4 * sq, 5.5, 3.6 * sq, ramp);
        if (form == 3 && col < 0.5) {
            c.oval(x - 0.3, footY - 9 * sq - 0.3, 1.4, 1, SEAM_HOT);
            c.oval(x - 0.3, footY - 3.4 * sq - 0.3, 1.5, 1.1, SEAM_HOT);
        }
    }

    /** {@code n} short chrome studs sticking out of a tyre's rim, fanned around angle {@code dir}. */
    private static void spikes(PixelCanvas c, double cx, double cy, double rx, double ry, int n, double dir) {
        for (int i = 0; i < n; i++) {
            double a = dir + (i - (n - 1) / 2.0) * 0.55;
            double x0 = cx + Math.cos(a) * rx, y0 = cy + Math.sin(a) * ry;
            double x1 = cx + Math.cos(a) * (rx + 3), y1 = cy + Math.sin(a) * (ry + 3);
            c.line(x0, y0, x1, y1, CHROME[1]);
            c.set(x1, y1, CHROME[3]);
        }
    }

    /**
     * A street-sign pole bent into a horn, growing out of one side ({@code side} -1 / 1) of the
     * traffic-light head; the left one has a STOP sign impaled on it. (s, co): the head's tilt.
     */
    private static void horn(PixelCanvas c, double hx, double hb, double s, double co, int side, double col) {
        double droop = col * 6;
        double[][] pts = side < 0
                ? new double[][] {{-4.5, -14}, {-9.5, -18 + droop}, {-8.5, -26 + droop * 1.5}}
                : new double[][] {{4.5, -14}, {9.5, -19 + droop}, {10.5, -27 + droop * 1.5}};
        double[] wx = new double[3], wy = new double[3];
        for (int i = 0; i < 3; i++) {
            wx[i] = hx + pts[i][0] * co - pts[i][1] * s;
            wy[i] = hb + pts[i][0] * s + pts[i][1] * co;
        }
        for (int i = 0; i < 2; i++) {
            c.capsule(wx[i], wy[i], wx[i + 1], wy[i + 1], 1.3, PIPE_BURNT[1]);
            c.line(wx[i] - 0.4, wy[i] - 0.4, wx[i + 1] - 0.4, wy[i + 1] - 0.4, PIPE_BURNT[3]);
        }
        if (side < 0) {                                          // a bent STOP sign skewered on the tip
            double sx = wx[2], sy = wy[2] + 1;
            double[] ox = new double[8], oy = new double[8], ix = new double[8], iy = new double[8];
            for (int i = 0; i < 8; i++) {
                double a = Math.PI / 8 + i * Math.PI / 4 + 0.2;
                ox[i] = sx + Math.cos(a) * 3.6;
                oy[i] = sy + Math.sin(a) * 3.3;
                ix[i] = sx + Math.cos(a) * 2.6;
                iy[i] = sy + Math.sin(a) * 2.3;
            }
            c.poly(ox, oy, STOP_DK);
            c.poly(ix, iy, STOP_RED);
            c.line(sx - 1.5, sy, sx + 1.5, sy - 0.3, STOP_TXT);
        } else {                                                 // the other tip is snapped off, jagged
            c.set(wx[2] + 0.8, wy[2] - 1, PIPE_BURNT[4]);
            c.set(wx[2] - 0.6, wy[2] - 1.6, PIPE_BURNT[3]);
        }
    }

    /** A chain swinging from the Titan's battery fist; it hangs limp as the boss falls apart. */
    private static void chain(PixelCanvas c, double x, double y, double t, double col) {
        double sway = Math.sin(t * 2.3) * 1.6 * (1 - col);
        for (int i = 0; i < 6; i++) {
            double k = i / 5.0;
            double lx = x + sway * k * k, ly = y + i * 1.6;
            c.set(lx, ly, i % 2 == 0 ? CHROME[2] : CHROME[1]);
            if (i % 2 == 0) c.set(lx + 1, ly, CHROME[1]);
        }
        c.set(x + sway + 0.5, y + 9.5, CHROME[3]);              // a hook on the end
        c.set(x + sway + 1.5, y + 9, CHROME[2]);
    }

    private static void tyre(PixelCanvas c, double cx, double cy, double rx, double ry, int[] ramp) {
        c.ball(cx, cy, rx, ry, ramp, 1);
        c.oval(cx, cy, rx * 0.45, ry * 0.45, HUB_DK);
        c.oval(cx - 0.3, cy - 0.3, rx * 0.28, ry * 0.28, HUB);
        for (int i = 0; i < 6; i++) {                            // tread marks round the rim
            double a = i * Math.PI / 3 + 0.3;
            c.setOnPx(cx + Math.cos(a) * (rx - 1.2), cy + Math.sin(a) * (ry - 1), ramp[1]);
        }
    }

    /** A thick bundle of black cable with coloured wires twisting along it. */
    private static void cableArm(PixelCanvas c, double sx, double sy, double ex, double ey, double hx, double hy) {
        c.limb(sx, sy, ex, ey, 2.4, CABLE);
        c.limb(ex, ey, hx, hy, 2.2, CABLE);
        for (int w = 0; w < 3; w++) {
            int rgb = WIRES[w];
            for (int i = 0; i <= 8; i++) {
                double k = i / 8.0, wob = Math.sin(k * Math.PI * 3 + w * 2.1) * 1.2;
                double ax = lerp(sx, ex, k), ay = lerp(sy, ey, k);
                c.setOnPx(ax + wob, ay - wob * 0.4, rgb);
                double bx = lerp(ex, hx, k), by = lerp(ey, hy, k);
                c.setOnPx(bx - wob, by + wob * 0.4, rgb);
            }
        }
    }

    /** The left fist: a leaking car battery. */
    private static void battery(PixelCanvas c, double cx, double cy) {
        for (double y = cy - 3; y <= cy + 3; y++) for (double x = cx - 4; x <= cx + 4; x++) c.set(x, y, BATTERY);
        c.line(cx - 4, cy - 3, cx + 4, cy - 3, BATTERY_TOP);
        c.line(cx - 3, cy, cx + 3, cy, LABEL);
        c.set(cx - 3, cy - 4, TERM_RED);
        c.set(cx - 2, cy - 4, TERM_RED);
        c.set(cx + 2, cy - 4, TERM_BLK);
        c.set(cx + 3, cy - 4, TERM_BLK);
        c.set(cx + 1, cy + 4, 0x9AD04A);                          // acid drip
    }

    /** The right fist: a red jumper-cable clamp, jaws {@code open} 0..1. */
    private static void clamp(PixelCanvas c, double cx, double cy, double open) {
        double o = open * 2.5;
        c.capsule(cx - 2, cy - 1, cx + 4, cy - 1 - o, 1.4, CLAMP_DK);
        c.capsule(cx - 2, cy - 1, cx + 4, cy - 1.4 - o, 0.8, CLAMP);
        c.set(cx + 1, cy - 2 - o * 0.6, CLAMP_HI);
        c.capsule(cx - 2, cy + 1, cx + 4, cy + 1 + o, 1.4, CLAMP_DK);
        c.capsule(cx - 2, cy + 1, cx + 4, cy + 1 + o, 0.8, CLAMP);
        c.set(cx + 5, cy - 1 - o, CHROME[3]);                      // copper teeth
        c.set(cx + 5, cy + 1 + o, CHROME[3]);
        c.oval(cx - 2, cy, 1.6, 1.6, CHROME[2]);
    }

    /** Stable pseudo-random 0..1 for decoration placement. */
    private static double hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
    }
}
