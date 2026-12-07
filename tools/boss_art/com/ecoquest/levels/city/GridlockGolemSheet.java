package com.ecoquest.levels.city;

import com.ecoquest.levels.city.GridlockGolemSprites.Clip;
import com.ecoquest.world.SheetWriter;

import java.io.File;
import java.io.IOException;

import static com.ecoquest.world.PixelCanvas.ease;
import static com.ecoquest.world.PixelCanvas.span;

/**
 * Exports the Level 5 boss sheet that {@link GridlockGolemSprites} loads: for each clip frame it
 * builds the {@link GridlockGolemArt.Pose} the golem used to build live, and paints it. Timings
 * match GridlockGolem; the sideways shake is left out (the golem shakes the whole frame when it draws).
 */
public final class GridlockGolemSheet {
    // timings from GridlockGolem
    private static final double BARRAGE_RECOVER = 0.35, OIL_WIND = 0.5, OIL_TIME = 0.9;
    private static final double HONK_WIND = 0.7, HONK_RECOVER = 0.5, SMOG_TIME = 1.2;
    private static final double ROAR_TIME = 1.1, TF_BREAK = 0.9, TF_REFORM = 1.5, DEATH_TIME = 2.6;

    private GridlockGolemSheet() {}

    public static void export(File root) throws IOException {
        SheetWriter.write(new File(root, GridlockGolemSprites.PATH), GridlockGolemSprites.LAYOUT,
                GridlockGolemSprites.W, GridlockGolemSprites.H, (c, form, clip, variant, u, i) -> {
                    Clip k = (Clip) clip;
                    int light = k.lights.length > 0 ? k.lights[variant] : GridlockGolemSprites.GREEN;
                    GridlockGolemArt.paint(c, pose(form, k, light, u, i));
                });
    }

    /** The idle / walking basics every clip starts from, at clock {@code t}. */
    private static GridlockGolemArt.Pose base(int form, int light, double t, double walk, double walkAmt) {
        GridlockGolemArt.Pose p = new GridlockGolemArt.Pose();
        p.t = t;
        p.form = form;
        p.walk = walk;
        p.walkAmt = walkAmt;
        p.breathe = Math.sin(t * 2 * Math.PI / 2.8);
        p.jaw = 0.1 + 0.08 * Math.sin(t * 2 * Math.PI / 2.8 - 0.5);
        p.glow = 0.7;
        p.light = light;
        return p;
    }

    /** A lamp flickering through every colour, as the golem's signal does while it breaks down. */
    private static int flicker(int frame) { return frame % 3; }

    static GridlockGolemArt.Pose pose(int form, Clip clip, int light, double u, int frame) {
        switch (clip) {
            case IDLE -> {
                GridlockGolemArt.Pose p = base(form, light, u * GridlockGolemSprites.IDLE_LOOP, 0, 0);
                p.headDX = Math.sin(u * 2 * Math.PI) * 0.8;     // looks around
                return p;
            }
            case WALK -> {
                return base(form, light, u * 2.8, u, 1);
            }
            case CLIMB -> {
                GridlockGolemArt.Pose p = base(form, light, 0, 0, 0);
                p.crouch = 0.6;
                p.armRaise = p.armRaiseL = 0.6;
                return p;
            }
            case ROAR -> {
                GridlockGolemArt.Pose p = base(form, GridlockGolemSprites.GREEN, u * ROAR_TIME, 0, 0);
                double amt = ease(u / 0.2) * (1 - ease((u - 0.85) / 0.15));
                p.armRaise = p.armRaiseL = amt;
                p.jaw = Math.max(p.jaw, amt);
                p.headDY = -1.5 * amt;
                p.rev = amt * 0.7;
                p.light = u < 0.33 ? GridlockGolemSprites.GREEN : u < 0.66 ? GridlockGolemSprites.YELLOW : GridlockGolemSprites.RED;
                p.glow = 1;
                return p;
            }
            case BARRAGE_WIND -> {
                GridlockGolemArt.Pose p = base(form, light, u * 0.65, 0, 0);
                double wind = ease(u);
                p.armRaise = wind;
                p.crouch = 0.3 * wind;
                p.jaw = Math.max(p.jaw, 0.4 * wind);
                p.glow = 1;
                return p;
            }
            case BARRAGE_FIRE -> {
                GridlockGolemArt.Pose p = base(form, light, u * 0.16, 0, 0);
                double flick = Math.abs(Math.sin(u * Math.PI));
                p.armRaise = 1 - 0.35 * flick;
                p.crouch = 0.3;
                p.jaw = Math.max(p.jaw, 0.4);
                p.glow = 1;
                return p;
            }
            case BARRAGE_REC -> {
                GridlockGolemArt.Pose p = base(form, light, u * BARRAGE_RECOVER, 0, 0);
                double rec = ease(u);
                p.armRaise = 1 - rec;
                p.crouch = 0.3 * (1 - rec);
                p.jaw = Math.max(p.jaw, 0.4 * (1 - rec));
                p.glow = 1;
                return p;
            }
            case OIL -> {
                double st = u * OIL_TIME;
                GridlockGolemArt.Pose p = base(form, GridlockGolemSprites.YELLOW, st, 0, 0);
                double wind = ease(st / OIL_WIND), rec = ease(span(st, OIL_WIND + 0.1, OIL_TIME));
                p.armRaise = wind * (1 - rec);
                p.headDX = -1 * wind * (1 - rec);
                p.light = st < OIL_WIND ? GridlockGolemSprites.YELLOW : GridlockGolemSprites.RED;
                p.glow = 1;
                return p;
            }
            case REV -> {
                GridlockGolemArt.Pose p = base(form, light, u * 0.3, 0, 0);
                double k = ease(u);
                p.crouch = 0.8 * k;
                p.lean = 0.6 * k;
                p.rev = k * 0.8;
                p.jaw = Math.max(p.jaw, 0.6 * k);
                p.glow = 1;
                return p;
            }
            case REV_HOLD -> {
                double t = u * GridlockGolemSprites.REV_LOOP;
                GridlockGolemArt.Pose p = base(form, light, t, 0, 0);
                p.crouch = 0.8;
                p.lean = 0.6;
                p.rev = 0.6 + 0.4 * Math.sin(t * 30);
                p.jaw = Math.max(p.jaw, 0.6);
                p.glow = 1;
                return p;
            }
            case CHARGE -> {
                double t = u * GridlockGolemSprites.REV_LOOP;
                GridlockGolemArt.Pose p = base(form, light, t, 0, 0);
                p.lean = 1;
                p.crouch = 0.3;
                p.rev = 0.85 + 0.15 * Math.sin(t * 30);
                p.jaw = 0.8;
                p.armRaise = 0.2;
                p.glow = 1;
                return p;
            }
            case CRASH -> {
                double t = u * GridlockGolemSprites.CRASH_LOOP;
                GridlockGolemArt.Pose p = base(form, light, t, 0, 0);
                p.crouch = 0.5;
                p.headDX = Math.sin(t * 3.2) * 1.6;
                p.headDY = 2;
                p.jaw = Math.max(p.jaw, 0.5);
                return p;
            }
            case HONK_WIND -> {
                GridlockGolemArt.Pose p = base(form, light, u * HONK_WIND, 0, 0);
                double wind = ease(u);
                p.crouch = 0.6 * wind;
                p.jaw = Math.max(p.jaw, wind * 0.8);
                p.headDY = 1.2 * wind;
                p.glow = 1;
                return p;
            }
            case HONK_BLAST -> {
                GridlockGolemArt.Pose p = base(form, light, HONK_WIND + u * HONK_RECOVER, 0, 0);
                double blast = 1 - ease(u);
                p.crouch = 0.1 * blast;
                p.jaw = Math.max(p.jaw, blast);
                p.headDY = -2 * blast;
                p.armRaise = p.armRaiseL = 0.5 * blast;
                p.glow = 1;
                return p;
            }
            case JAM -> {
                double t = u * GridlockGolemSprites.JAM_LOOP;
                GridlockGolemArt.Pose p = base(form, light, t, 0, 0);
                p.armRaise = 0.75 + 0.25 * Math.sin(t * 14);
                p.armRaiseL = 0.75 + 0.25 * Math.sin(t * 14 + Math.PI);
                p.jaw = Math.max(p.jaw, 0.5);
                p.glow = 1;
                return p;
            }
            case SMOG -> {
                double st = u * SMOG_TIME;
                GridlockGolemArt.Pose p = base(form, GridlockGolemSprites.YELLOW, st, 0, 0);
                double k = ease(st / 0.3) * (1 - ease(span(st, SMOG_TIME * 0.7, SMOG_TIME)));
                p.crouch = 0.4 * k;
                p.headDY = 1.5 * k;
                p.jaw = Math.max(p.jaw, 0.9 * k);
                p.rev = 0.4 * k;
                p.light = st < SMOG_TIME * 0.6 ? GridlockGolemSprites.YELLOW : GridlockGolemSprites.RED;
                p.glow = 1;
                return p;
            }
            case TF_BREAK -> {
                GridlockGolemArt.Pose p = base(form, flicker(frame), u * TF_BREAK, 0, 0);
                double k = ease(u);
                p.collapse = 0.85 * k;
                p.jaw = 0.8;
                p.headDY = 2 * k;
                p.glow = 0.6;
                return p;
            }
            case TF_REFORM -> {
                GridlockGolemArt.Pose p = base(form, light, TF_BREAK + u * TF_REFORM, 0, 0);
                double k = ease(u);
                p.collapse = 0.85 * (1 - k);
                p.crouch = 0.7 * k;
                p.armRaise = p.armRaiseL = 0.4 * k;
                p.rev = 0.6 * k;
                p.jaw = 0.3 + 0.5 * k;
                p.glow = 1;
                return p;
            }
            case DYING -> {
                GridlockGolemArt.Pose p = base(form, GridlockGolemSprites.GREEN, u * DEATH_TIME, 0, 0);
                double shudder = 1 - span(u, 0.2, 0.4);
                p.jaw = 0.8 * shudder;
                p.collapse = ease(span(u, 0.3, 0.8));
                p.breathe = 0;
                // the light flickers through every colour, then settles on green: go
                p.light = u < 0.75 ? flicker(frame) : GridlockGolemSprites.GREEN;
                p.glow = u < 0.75 ? 0.6 : 1;
                return p;
            }
            default -> throw new IllegalArgumentException("clip " + clip);
        }
    }
}
