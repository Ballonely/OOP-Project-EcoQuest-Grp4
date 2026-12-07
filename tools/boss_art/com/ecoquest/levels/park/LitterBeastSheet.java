package com.ecoquest.levels.park;

import com.ecoquest.levels.park.LitterBeastSprites.Clip;
import com.ecoquest.world.SheetWriter;
import com.ecoquest.world.boss.BossEvolution;

import java.io.File;
import java.io.IOException;

import static com.ecoquest.world.PixelCanvas.ease;
import static com.ecoquest.world.PixelCanvas.span;

/**
 * Exports the Level 2 boss sheet that {@link LitterBeastSprites} loads: for each clip frame it builds
 * the {@link LitterBeastArt.Pose} the beast used to build live, and paints it. Timings match
 * LitterBeast; the sideways shake is left out (the beast shakes the whole frame when it draws).
 */
public final class LitterBeastSheet {
    // timings from LitterBeast
    private static final double VOLLEY_TIME = 1.3, VOLLEY_RELEASE = 0.5, VOLLEY_GAP = 0.13;
    private static final double ROAR_TIME = 1.05, DEATH_TIME = 2.3;

    private LitterBeastSheet() {}

    public static void export(File root) throws IOException {
        SheetWriter.write(new File(root, LitterBeastSprites.PATH), LitterBeastSprites.LAYOUT,
                LitterBeastSprites.W, LitterBeastSprites.H,
                (c, form, clip, variant, u, i) -> LitterBeastArt.paint(c, pose(form, (Clip) clip, variant, u)));
    }

    /** The idle / prowl basics every clip starts from, at clock {@code t}. */
    private static LitterBeastArt.Pose base(int form, int spine, double t, double walk, double walkAmt) {
        LitterBeastArt.Pose p = new LitterBeastArt.Pose();
        p.t = t;
        p.walk = walk;
        p.walkAmt = walkAmt;
        p.breathe = Math.sin(t * 2 * Math.PI / 2.4);
        p.jaw = 0.12 + 0.08 * Math.sin(t * 2 * Math.PI / 2.4 - 0.5);
        p.ear = Math.sin(t * 2 * Math.PI / 2.4 - 0.8) * 0.15 * (1 - walkAmt)
                + Math.sin(walk * 4 * Math.PI - 1.2) * 0.3 * walkAmt;
        p.glow = 0.6;
        p.form = form;
        java.util.Arrays.fill(p.spikes, ease(LitterBeastSprites.spineLength(spine)));
        if (form == 3) { p.eyes = 2; p.glow = 1; }      // phase 3: always glaring
        return p;
    }

    static LitterBeastArt.Pose pose(int form, Clip clip, int spine, double u) {
        switch (clip) {
            case IDLE -> {
                double t = u * LitterBeastSprites.IDLE_LOOP;
                LitterBeastArt.Pose p = base(form, spine, t, 0, 0);
                if (form != 3 && u >= 0.125 && u < 0.15) p.eyes = 1;                     // blink
                if (u >= 0.55 && u < 0.8) p.headDX = 0.6 * Math.max(0, Math.sin((u - 0.55) / 0.25 * 6 * Math.PI));   // sniff
                return p;
            }
            case WALK -> {
                return base(form, spine, u * 2.4, u, 1);
            }
            case ROAR -> {
                LitterBeastArt.Pose p = base(form, 2, u * ROAR_TIME, 0, 0);
                double amt = ease(u / 0.2) * (1 - ease((u - 0.8) / 0.2));
                p.rear = 0.7 * amt;
                p.jaw = Math.max(p.jaw, amt);
                p.headDY = -2.5 * amt;
                p.headDX = 1.5 * amt;
                p.ear = -0.5 * amt;
                p.eyes = 2;
                p.glow = 1;
                return p;
            }
            case VOLLEY -> {
                double st = u * VOLLEY_TIME;
                LitterBeastArt.Pose p = base(form, 2, st, 0, 0);
                double wind = ease(span(st, 0, VOLLEY_RELEASE)), rec = ease(span(u, 0.8, 1));
                p.crouch = 0.8 * wind * (1 - rec);
                p.headDX = -1.5 * wind * (1 - rec);
                p.headDY = 2 * wind * (1 - rec);
                p.ear = -0.5 * wind;
                p.jaw = Math.max(p.jaw, 0.5 * wind * (1 - rec));
                if (u < 0.9) { p.eyes = 2; p.glow = 1; }
                for (int i = 0; i < p.spikes.length; i++)
                    if (st >= VOLLEY_RELEASE + i * VOLLEY_GAP) p.spikes[i] = 0;      // the bottle has left its back
                return p;
            }
            case JUMP_WIND -> {
                LitterBeastArt.Pose p = base(form, spine, u * 0.35, 0, 0);
                double k = ease(u);
                p.crouch = k;
                p.headDX = -1.5 * k;
                p.headDY = 1.5 * k;
                p.ear = -0.5 * k;
                p.jaw = Math.max(p.jaw, 0.35 * k);
                p.eyes = 2;
                p.glow = 1;
                return p;
            }
            case JUMP_AIR -> {
                LitterBeastArt.Pose p = base(form, spine, u * 0.75, 0, 0);
                p.rear = 0.6 * (1 - u) + 0.1;
                p.headDX = 3.5 * (1 - u);
                p.headDY = -1 + 3 * u;
                p.jaw = 1;
                p.ear = -0.6;
                p.legsFold = 0.5 * Math.sin(u * Math.PI);
                p.eyes = 2;
                p.glow = 1;
                return p;
            }
            case JUMP_LAND -> {
                LitterBeastArt.Pose p = base(form, spine, u * 0.5, 0, 0);
                double k = 1 - ease(u);
                p.crouch = k;
                p.jaw = Math.max(p.jaw, 0.5 * k);
                return p;
            }
            case DIVE -> {
                LitterBeastArt.Pose p = base(form, spine, 0, 0, 0);
                p.crouch = 1;
                p.headDY = 2;
                p.ear = -0.6;
                p.eyes = 2;
                return p;
            }
            case SURFACE -> {
                LitterBeastArt.Pose p = base(form, spine, u * 0.45, 0, 0);
                double k = 1 - ease(u);
                p.rear = 0.7 * k;
                p.jaw = Math.max(p.jaw, k);
                p.headDY = -2 * k;
                p.eyes = 2;
                p.glow = 1;
                return p;
            }
            case DAZED -> {
                double t = u * LitterBeastSprites.DAZE_LOOP;
                LitterBeastArt.Pose p = base(form, spine, t, 0, 0);
                p.eyes = 3;
                p.glow = 0.6;
                p.jaw = Math.max(p.jaw, 0.55);
                p.headDY = 2.2;
                p.headDX = Math.sin(t * 3.2) * 1.2;
                p.ear = 0.5;
                p.crouch = 0.3;
                return p;
            }
            case DYING -> {
                double st = u * DEATH_TIME;
                LitterBeastArt.Pose p = base(form, spine, st, 0, 0);
                double shudder = 1 - span(u, 0.15, 0.3);
                p.jaw = 0.8 * shudder + 0.25 * (1 - shudder);
                p.rear = 0.3 * shudder;
                p.eyes = u < 0.08 ? 2 : u < 0.7 ? 3 : 1;
                double d = ease(span(u, 0.25, 0.7));
                p.deflate = d;
                p.legsFold = d;
                p.headDY = d * 3;
                p.headDX = -d * 2;
                p.breathe = 0;
                p.flies = p.stink = u < 0.3;
                p.bloom = span(u, 0.72, 1);
                return p;
            }
            case EVOLVE -> {
                BossEvolution evo = evolution(u);
                LitterBeastArt.Pose p = base(form, 2, u * BossEvolution.TIME, 0, 0);
                double sag = evo.sag(), roar = evo.roar();
                p.deflate = 0.7 * sag;
                p.legsFold = 0.6 * sag;
                p.headDY = 3 * sag - 2.5 * roar;
                p.headDX = -1.5 * sag + 1.5 * roar;
                p.jaw = Math.max(0.5 * sag, roar);
                p.rear = 0.7 * roar;
                p.ear = -0.5 * roar;
                p.eyes = evo.breaking() ? 3 : 2;
                p.glow = 1;
                p.flies = p.stink = !evo.reforming();
                return p;
            }
            default -> throw new IllegalArgumentException("clip " + clip);
        }
    }

    /** An evolution timeline stopped at progress {@code u} (0..1 of {@link BossEvolution#TIME}). */
    static BossEvolution evolution(double u) {
        BossEvolution evo = new BossEvolution();
        evo.start(2);
        evo.update(Math.min(u, 0.999) * BossEvolution.TIME);
        return evo;
    }
}
