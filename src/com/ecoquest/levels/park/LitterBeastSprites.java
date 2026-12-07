package com.ecoquest.levels.park;

import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.SpriteSheet;

/**
 * The Level 2 boss's frames, loaded from {@value #PATH}: the Litter Beast as a hulking trash
 * raccoon with five plastic bottles sticking out of its back. It faces right; the beast mirrors it.
 *
 * <p>The sheet holds every {@link Clip} for the three forms (1 Litter Beast, 2 Rotting Litter
 * Beast, 3 Blight Beast). Clips that can play while fired bottles grow back are baked
 * {@value #SPINES} times, from bare back to full spine. The sheet is exported by tools/boss_art.
 */
final class LitterBeastSprites {
    static final int W = 66, H = 54;
    /** Anchor: the point between the feet on the ground. */
    static final int AX = 31, GROUND = 47;
    static final String PATH = "assets/bosses/litter_beast.png";
    /** Spine lengths baked for the clips that can play while the bottles regrow: none, half, full. */
    static final int SPINES = 3;
    /** Seconds of the idle loop (two breaths, one blink and a sniff). */
    static final double IDLE_LOOP = 4.8;
    /** Seconds of one dizzy sway while dazed. */
    static final double DAZE_LOOP = 2 * Math.PI / 3.2;

    enum Clip implements SpriteSheet.Clip {
        /** Standing, breathing. Progress = seconds / {@link #IDLE_LOOP}. */
        IDLE(24, true, SPINES),
        /** Prowling. Progress = gait phase (cycles). */
        WALK(12, true, SPINES),
        /** Rearing up and roaring after it bursts out of the leaf pile. */
        ROAR(10, false, 1),
        /** Hunching, rattling and firing the five bottles one after another (always from a full spine). */
        VOLLEY(14, false, 1),
        /** Crouching to leap. */
        JUMP_WIND(6, false, SPINES),
        /** Stretched out in the air. */
        JUMP_AIR(6, false, SPINES),
        /** Squashed by the landing, springing back up. */
        JUMP_LAND(5, false, SPINES),
        /** Crouched low, glaring (diving into its pile, or about to burst out of it). */
        DIVE(1, false, SPINES),
        /** Bursting up out of the ground. */
        SURFACE(5, false, SPINES),
        /** Dizzy: swaying, tongue out. Progress = seconds / {@link #DAZE_LOOP}. */
        DAZED(12, true, SPINES),
        /** Shudders, deflates, flowers sprout. */
        DYING(16, false, SPINES),
        /** The evolution timeline (see BossEvolution); the frames after the swap are in the new form's rows. */
        EVOLVE(24, false, 1);

        private final int frames, variants;
        private final boolean loop;

        Clip(int frames, boolean loop, int variants) {
            this.frames = frames;
            this.loop = loop;
            this.variants = variants;
        }

        @Override public int frames() { return frames; }
        @Override public boolean loop() { return loop; }
        @Override public int variants() { return variants; }
    }

    static final SpriteSheet.Layout LAYOUT = new SpriteSheet.Layout(Clip.values(), 3);
    private static SpriteSheet sheet;

    private LitterBeastSprites() {}

    /** The spine variant closest to an average bottle length (0..1). */
    static int spineVariant(double length) {
        return (int) Math.round(Math.max(0, Math.min(1, length)) * (SPINES - 1));
    }

    /** Bottle length (0..1) baked into a spine variant. */
    static double spineLength(int variant) { return variant / (double) (SPINES - 1); }

    /** Fills the canvas with the frame for progress {@code u} through {@code clip}. */
    static void paint(PixelCanvas c, int form, Clip clip, int spine, double u) {
        sheet().paint(c, LAYOUT.index(form, clip, spine, u));
    }

    private static synchronized SpriteSheet sheet() {
        if (sheet == null) sheet = SpriteSheet.load(PATH, W, H);
        return sheet;
    }
}
