package com.ecoquest.levels.market;

import com.ecoquest.levels.market.WasteKingSprites.Clip;
import com.ecoquest.world.SheetWriter;
import com.ecoquest.world.boss.BossEvolution;

import java.io.File;
import java.io.IOException;

import static com.ecoquest.world.PixelCanvas.ease;
import static com.ecoquest.world.PixelCanvas.easeIn;
import static com.ecoquest.world.PixelCanvas.lerp;
import static com.ecoquest.world.PixelCanvas.span;

/**
 * Exports the Level 3 boss sheets that {@link WasteKingSprites} loads: for each clip frame it builds
 * the {@link WasteKingArt.Pose} the king used to build live, and paints it at
 * {@link WasteKingSprites#SIZE}. Timings match Level3Market. The white flash, red rage tint and sideways shake are left out: the king lays
 * them over the frame when it draws.
 */
public final class WasteKingSheet {
    // timings from Level3Market
    private static final double KING_RISE = 1.5, KING_ANGRY = 1.1, KING_HURT = 0.55, KING_DEFEAT = 2.6;
    private static final double SUMMON_TIME = 0.9, CROWN_WIND = 0.9;

    private WasteKingSheet() {}

    public static void export(File root) throws IOException {
        SheetWriter.write(new File(root, WasteKingSprites.PATH), WasteKingSprites.LAYOUT, WasteKingSprites.W, WasteKingSprites.H,
                (c, form, clip, variant, u, i) -> new WasteKingArt(c).paint(pose(form, (Clip) clip, variant, u)));
        SheetWriter.write(new File(root, WasteKingSprites.CROWN_PATH), WasteKingSprites.CROWN_LAYOUT,
                WasteKingSprites.CROWN_W, WasteKingSprites.CROWN_H, (c, form, clip, variant, u, i) -> {
                    WasteKingArt.Pose p = new WasteKingArt.Pose();
                    p.form = form;
                    new WasteKingArt(c).paint(p);         // switches the palette to this form's
                    c.clear();
                    WasteKingArt.crown(c, WasteKingSprites.CROWN_AX, WasteKingSprites.CROWN_AY, u * 2 * Math.PI,
                            WasteKingSprites.CROWN_SIZE);
                    c.outline(WasteKingArt.OUT);
                });
    }

    /** The idle basics every clip starts from, at clock {@code t}. */
    private static WasteKingArt.Pose base(int form, double t, boolean enraged) {
        WasteKingArt.Pose p = new WasteKingArt.Pose();
        double br = Math.sin(t * 2 * Math.PI / 2.8);
        p.t = t;
        p.form = form;
        p.size = WasteKingSprites.SIZE;
        p.breathe = br;
        p.lean = Math.sin(t * 0.9) * 0.15;
        p.armL1 = 2.05 + br * 0.04;
        p.armL2 = 2.6 + br * 0.05;
        p.armR1 = 1.15 + Math.sin(t * 1.3) * 0.05;
        p.armR2 = -0.35 + Math.sin(t * 1.3 - 0.3) * 0.05;
        p.forkAng = 0.12 + Math.sin(t * 1.3 - 0.5) * 0.06;
        p.jaw = 0.12 + 0.05 * Math.sin(t * 2 * Math.PI / 2.8 - 0.6);
        p.brow = 0.25;
        p.crownLift = Math.max(0, Math.sin(t * 2 * Math.PI / 2.8 - 1.0)) * 0.7;
        p.crownTilt = Math.sin(t * 1.1) * 0.05;
        p.glow = 0.6;
        if (enraged && form == 3) {                       // phase 3: red-eyed
            p.eyes = 2;
            p.brow = 0.8;
            p.glow = 1;
        }
        return p;
    }

    /** Its crown is out (thrown): bald and furious. */
    private static void bald(WasteKingArt.Pose p) {
        p.crown = false;
        p.brow = 1;
        p.eyes = 2;
        p.jaw = Math.max(p.jaw, 0.4);
    }

    static WasteKingArt.Pose pose(int form, Clip clip, int variant, double u) {
        boolean noCrown = variant == WasteKingSprites.BALD;
        switch (clip) {
            case IDLE -> {
                // a seamless loop: every sway completes a whole number of cycles
                double t = u * WasteKingSprites.IDLE_LOOP, ph = u * 2 * Math.PI;
                WasteKingArt.Pose p = base(form, t, true);
                p.lean = Math.sin(ph) * 0.15;
                p.armR1 = 1.15 + Math.sin(ph) * 0.05;
                p.armR2 = -0.35 + Math.sin(ph - 0.3) * 0.05;
                p.forkAng = 0.12 + Math.sin(ph - 0.5) * 0.06;
                p.crownTilt = Math.sin(ph) * 0.05;
                if (u >= 0.25 && u < 0.3) p.lid = 1;     // blink
                if (variant == WasteKingSprites.IDLE_BALD) bald(p);
                else p.lookX = variant == WasteKingSprites.IDLE_LEFT ? -1 : variant == WasteKingSprites.IDLE_RIGHT ? 1 : 0;
                return p;
            }
            case RISE -> {
                double t = u * KING_RISE;
                WasteKingArt.Pose p = base(form, t, false);
                rising(p, t);
                p.emerge = u;
                return p;
            }
            case LAND -> {
                double r = u * 0.7, t = KING_RISE + r, k = ease(r / 0.45);
                WasteKingArt.Pose p = base(form, t, true);
                p.squash = Math.sin(r * Math.PI / 0.22) * 1.8 * Math.exp(-r * 5.5);
                p.crownLift += 7 * Math.sin(Math.min(1, r / 0.45) * Math.PI);
                p.crownTilt += 0.25 * Math.sin(r * 14) * Math.exp(-r * 4);
                p.armL1 = lerp(-2.3, p.armL1, k);
                p.armL2 = lerp(-1.9, p.armL2, k);
                p.armR1 = lerp(-1.0, p.armR1, k);
                p.armR2 = lerp(-1.5, p.armR2, k);
                p.forkAng = lerp(0, p.forkAng, k);
                p.jaw = lerp(0.85, p.jaw, k);
                return p;
            }
            case WAVE -> {
                double t = u * 1.6;
                WasteKingArt.Pose p = base(form, t, true);
                double k = ease(u / 0.2) * (1 - ease((u - 0.8) / 0.2));
                p.armL1 = lerp(p.armL1, -2.25, k);
                p.armL2 = lerp(p.armL2, -1.75 + Math.sin(t * 9) * 0.45, k);
                p.jaw = lerp(p.jaw, 0.35, k);
                p.lean -= 0.2 * k;
                if (noCrown) bald(p);
                return p;
            }
            case DECREE -> {
                double t = u * SUMMON_TIME;
                WasteKingArt.Pose p = base(form, t, true);
                double k = ease(u / 0.25) * (1 - ease((u - 0.75) / 0.25));
                p.armR1 = lerp(p.armR1, -1.3, k);
                p.armR2 = lerp(p.armR2, -1.65, k);
                p.forkAng = lerp(p.forkAng, Math.sin(t * 18) * 0.12, k);
                p.armL1 = lerp(p.armL1, -0.9, k);
                p.armL2 = lerp(p.armL2, -0.5, k);
                p.jaw = Math.max(p.jaw, 0.7 * k);
                p.brow = Math.max(p.brow, 0.7 * k);
                p.crownLift += 2 * k;
                p.eyes = 2;
                p.glow = 1;
                if (noCrown) bald(p);
                return p;
            }
            case CROWN_THROW -> {
                double cw = u * (CROWN_WIND + 0.3);
                WasteKingArt.Pose p = base(form, cw, true);
                double up = ease(cw / CROWN_WIND), fling = ease((cw - CROWN_WIND) / 0.15);
                double back = ease((cw - CROWN_WIND - 0.15) / 0.15);
                double reach = up * (1 - fling), throwArm = fling * (1 - back);
                p.armL1 = lerp(lerp(p.armL1, -1.95, reach), -0.7, throwArm);
                p.armL2 = lerp(lerp(p.armL2, -1.0, reach), -0.4, throwArm);
                p.crownLift += 3 * reach;
                p.crownTilt += 0.4 * reach;
                p.lean += -0.3 * reach + 0.4 * throwArm;
                p.jaw = Math.max(p.jaw, 0.6 * (reach + throwArm));
                if (cw >= CROWN_WIND) bald(p);              // the crown has left its head
                return p;
            }
            case ANGRY -> {
                double t = u * KING_ANGRY;
                WasteKingArt.Pose p = base(form, t, true);
                if (noCrown) bald(p);
                double wind = ease(u / 0.42), hit = easeIn(span(u, 0.42, 0.5)), back = ease(span(u, 0.6, 1));
                double up = wind * (1 - hit), down = hit * (1 - back), rest = 1 - up - down;
                p.armR1 = p.armR1 * rest + -1.25 * up + 0.6 * down;
                p.armR2 = p.armR2 * rest + -1.6 * up + 0.9 * down;
                p.forkAng = p.forkAng * rest + -0.25 * up + 2.2 * down;
                p.lean = p.lean * rest + -0.4 * up + 0.6 * down;
                p.squash = -1.0 * up + 1.8 * down * (1 - span(u, 0.5, 0.75) * 0.6);
                double fury = Math.sin(Math.min(1, u / 0.9) * Math.PI);
                if (!noCrown) {
                    p.armL1 = lerp(p.armL1, -2.3, fury);
                    p.armL2 = lerp(p.armL2, -1.9 + Math.sin(t * 30) * 0.22, fury);
                }
                p.jaw = Math.max(p.jaw, 0.75 * fury);
                p.brow = Math.max(p.brow, fury);
                p.crownLift += 3 * down;
                if (u < 0.92) { p.eyes = 2; p.glow = 1; }
                return p;
            }
            case HURT -> {
                double t = u * KING_HURT;
                WasteKingArt.Pose p = base(form, t, true);
                if (noCrown) bald(p);
                p.squash += 2.2 * Math.exp(-u * 5) * Math.cos(u * 14);
                p.lean += -0.5 * (1 - u) * Math.sin(u * 18);
                p.jaw = Math.max(p.jaw, 0.45 * (1 - u));
                p.brow = 0;
                p.crownLift += 4 * Math.sin(Math.min(1, u * 2) * Math.PI);
                p.crownTilt += 0.3 * (1 - u) * Math.sin(u * 20);
                if (u < 0.6) p.eyes = 4;
                return p;
            }
            case DEFEAT -> {
                double t = u * KING_DEFEAT;
                WasteKingArt.Pose p = base(form, t, false);
                double fall = ease(span(u, 0.2, 0.7));
                p.lean = 0;
                p.eyes = u < 0.1 ? 4 : u < 0.72 ? 3 : 0;
                p.lid = u < 0.72 ? 0 : ease(span(u, 0.72, 0.8));
                p.brow = 0;
                p.crown = !noCrown && u < 0.14;               // knocked off early in the collapse
                p.deflate = fall;
                p.jaw = lerp(0.8, 0.2, fall);
                p.armL1 = lerp(-2.0, 2.6, fall);
                p.armL2 = lerp(-1.7, 2.9, fall);
                p.armR1 = lerp(-1.0, 0.45, fall);
                p.armR2 = lerp(-1.4, 0.95, fall);
                p.forkAng = lerp(0, 2.0, easeIn(span(u, 0.2, 0.45)));
                p.fork = u < 0.45;
                p.breathe = 0;
                p.squash = 0;
                p.flies = p.stink = u < 0.35;
                p.sprout = span(u, 0.7, 1);
                p.crownLift = 0;
                return p;
            }
            case EVOLVE -> {
                double t = u * BossEvolution.TIME;
                WasteKingArt.Pose p = base(form, t, false);
                BossEvolution evo = new BossEvolution();
                evo.start(2);
                evo.update(Math.min(u, 0.999) * BossEvolution.TIME);
                double sag = evo.sag(), roar = evo.roar();
                p.deflate = 0.55 * sag;
                p.lean = 0;
                p.eyes = evo.breaking() ? 3 : 2;
                p.brow = roar;
                p.glow = 1;
                p.jaw = Math.max(0.6 * sag, 0.9 * roar);
                p.armL1 = lerp(lerp(2.05, 2.6, sag), -2.3, roar);
                p.armL2 = lerp(lerp(2.6, 2.9, sag), -1.9 + Math.sin(t * 26) * 0.2, roar);
                p.armR1 = lerp(lerp(1.15, 0.45, sag), -1.0, roar);
                p.armR2 = lerp(lerp(-0.35, 0.95, sag), -1.5, roar);
                p.forkAng = lerp(0.12, 0, roar);
                p.crownLift = 5 * roar;
                p.flies = p.stink = !evo.reforming();
                return p;
            }
            default -> throw new IllegalArgumentException("clip " + clip);
        }
    }

    /** Roaring with its arms up (rising out of the ground, or warping). */
    private static void rising(WasteKingArt.Pose p, double t) {
        p.eyes = 2;
        p.brow = 1;
        p.jaw = 0.85;
        p.armL1 = -2.3;
        p.armL2 = -1.9 + Math.sin(t * 26) * 0.2;
        p.armR1 = -1.0;
        p.armR2 = -1.5;
        p.forkAng = 0;
        p.glow = 1;
    }
}
