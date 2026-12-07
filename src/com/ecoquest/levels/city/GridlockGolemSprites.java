package com.ecoquest.levels.city;

import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.SpriteSheet;

/**
 * The Level 5 boss's frames, loaded from {@value #PATH}: the Gridlock Golem, a lumbering heap of
 * city scrap with a traffic-light head. It faces right; the golem mirrors it.
 *
 * <p>The sheet holds every {@link Clip} for the three forms (1 Gridlock Golem, 2 Overdrive Golem,
 * 3 Gridlock Titan). The lit lamp of its traffic-light head is either baked into a clip's frames
 * (when the clip always shows the same sequence) or baked once per lamp the clip can show
 * ({@link Clip#lights}), so the golem can keep picking its lamp the way it always has. The sheet
 * is exported by tools/boss_art.
 */
final class GridlockGolemSprites {
    static final int W = 72, H = 76;
    /** Anchor: the point between the feet on the ground. */
    static final int AX = 36, GROUND = 72;
    static final String PATH = "assets/bosses/gridlock_golem.png";

    /** Which lamp of the traffic-light head is lit. */
    static final int LIGHT_OFF = -1, GREEN = 0, YELLOW = 1, RED = 2;
    /** Seconds of the idle loop (two breaths while it looks around). */
    static final double IDLE_LOOP = 5.6;
    /** Seconds of one dizzy sway while it is dazed after a crash. */
    static final double CRASH_LOOP = 2 * Math.PI / 3.2;
    /** Seconds of one wave of its arms while it calls in the traffic jam. */
    static final double JAM_LOOP = 2 * Math.PI / 14;
    /** Seconds of one flame flicker while it revs or charges. */
    static final double REV_LOOP = 2 * Math.PI / 30;

    /**
     * Light lists: the lamp each variant shows. An empty list means the frames carry their own lamp.
     * (A holder class of its own, so the clips can use them before this class has initialised.)
     */
    private static final class Lights {
        static final int[] BAKED = {}, CALM = {GREEN, YELLOW}, OFF = {LIGHT_OFF}, AMBER = {YELLOW}, STOP = {RED},
                AIM = {YELLOW, RED}, SPUTTER = {LIGHT_OFF, YELLOW}, FLICKER = {LIGHT_OFF, RED};
    }

    enum Clip implements SpriteSheet.Clip {
        /** Standing, breathing, looking around. Progress = seconds / {@link #IDLE_LOOP}. */
        IDLE(16, true, Lights.CALM),
        /** Lumbering along. Progress = gait phase (cycles). */
        WALK(12, true, Lights.CALM),
        /** Hauling itself up out of the pothole. */
        CLIMB(1, false, Lights.OFF),
        /** Arms up, roaring, its lamp running green, yellow, red (after it climbs out, and after it reforms). */
        ROAR(12, false, Lights.BAKED),
        /** Battery barrage: winding up the throwing arm. */
        BARRAGE_WIND(6, false, Lights.AMBER),
        /** Battery barrage: one flick of the arm per battery. Progress = batteries thrown. */
        BARRAGE_FIRE(6, true, Lights.STOP),
        /** Battery barrage: lowering the arm. */
        BARRAGE_REC(6, false, Lights.STOP),
        /** Lobbing an oil can (yellow while it aims, red as it throws). */
        OIL(10, false, Lights.BAKED),
        /** Crouching and revving up for a charge. */
        REV(6, false, Lights.AIM),
        /** Revved up, flames flickering, waiting to charge. Progress = seconds / {@link #REV_LOOP}. */
        REV_HOLD(4, true, Lights.AIM),
        /** Charging, head down. Progress = seconds / {@link #REV_LOOP}. */
        CHARGE(4, true, Lights.STOP),
        /** Dazed after a crash: head lolling. Progress = seconds / {@link #CRASH_LOOP}. */
        CRASH(12, true, Lights.SPUTTER),
        /** Honk: squatting, grille opening wider. */
        HONK_WIND(6, false, Lights.AMBER),
        /** Honk: the blast and the recovery. */
        HONK_BLAST(8, false, Lights.STOP),
        /** Waving the traffic in with both arms. Progress = seconds / {@link #JAM_LOOP}. */
        JAM(8, true, Lights.AIM),
        /** Belching smog (yellow, then red). */
        SMOG(10, false, Lights.BAKED),
        /** Transform: shuddering and sagging as it breaks down, its lamp flickering through every colour. */
        TF_BREAK(8, false, Lights.BAKED),
        /** Transform: the heap pulling itself back up. */
        TF_REFORM(8, false, Lights.FLICKER),
        /** Falls apart; the lamp flickers, then settles on green. */
        DYING(16, false, Lights.BAKED);

        private final int frames;
        private final boolean loop;
        final int[] lights;

        Clip(int frames, boolean loop, int[] lights) {
            this.frames = frames;
            this.loop = loop;
            this.lights = lights;
        }

        @Override public int frames() { return frames; }
        @Override public boolean loop() { return loop; }
        @Override public int variants() { return Math.max(1, lights.length); }

        /** The variant showing lamp {@code light}, or the first one if the clip has no such lamp. */
        int variantFor(int light) {
            for (int i = 0; i < lights.length; i++) if (lights[i] == light) return i;
            return 0;
        }
    }

    static final SpriteSheet.Layout LAYOUT = new SpriteSheet.Layout(Clip.values(), 3);
    private static SpriteSheet sheet;

    private GridlockGolemSprites() {}

    /** Fills the canvas with the frame for progress {@code u} through {@code clip}, with lamp {@code light} lit. */
    static void paint(PixelCanvas c, int form, Clip clip, int light, double u) {
        sheet().paint(c, LAYOUT.index(form, clip, clip.variantFor(light), u));
    }

    private static synchronized SpriteSheet sheet() {
        if (sheet == null) sheet = SpriteSheet.load(PATH, W, H);
        return sheet;
    }
}
