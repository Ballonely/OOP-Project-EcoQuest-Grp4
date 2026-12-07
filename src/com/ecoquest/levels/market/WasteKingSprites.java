package com.ecoquest.levels.market;

import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.SpriteSheet;

/**
 * The Level 3 boss's frames, loaded from {@value #PATH}: the Waste King as the Rot King of the
 * market, a fat burlap produce sack on a heap of rotten produce, with a cabbage-leaf mantle, a
 * bottle-base crown and a fish-skeleton sceptre. The thrown crown spins through {@value #CROWN_PATH}.
 *
 * <p>The sheets hold every {@link Clip} for the three forms (1 Rot King, 2 Rotten Tyrant, 3 Emperor of
 * Filth), drawn at {@link #SIZE} (its size at full HP); the king scales them down as it shrinks.
 * Most clips are baked with the crown on its head ({@link #CROWN}) and without it ({@link #BALD},
 * while the crown is thrown).
 * The idle loop also comes looking left, ahead and right, so its eyes can follow the player.
 * The sheets are exported by tools/boss_art.
 */
final class WasteKingSprites {
    static final int W = 100, H = 104;
    /** Where the heap meets the ground (the anchor the level draws the king at). */
    static final int AX = 50, GROUND = 96;
    static final String PATH = "assets/bosses/waste_king.png";
    static final String CROWN_PATH = "assets/bosses/waste_king_crown.png";
    /** The king's size the frames are baked at: its size at full HP, so it only ever shrinks them. */
    static final double SIZE = 0.88;
    /** Seconds of the idle loop (two breaths and a blink). */
    static final double IDLE_LOOP = 5.6;

    /** Crown variants. */
    static final int CROWN = 0, BALD = 1;
    /** Idle variants: bald, or crowned and looking left, ahead or right. */
    static final int IDLE_BALD = 0, IDLE_LEFT = 1, IDLE_AHEAD = 2, IDLE_RIGHT = 3;

    enum Clip implements SpriteSheet.Clip {
        /** Breathing, swaying, blinking. Progress = seconds / {@link #IDLE_LOOP}. Variants: IDLE_*. */
        IDLE(12, true, 4),
        /** Roaring with its arms up while it rises out of the ground. Progress = how far up (0 sunk .. 1 up). */
        RISE(12, false, 1),
        /** The springy landing right after it rises, crown popping up. */
        LAND(8, false, 1),
        /** Royal wave. */
        WAVE(10, false, 2),
        /** Royal decree: sceptre raised high. */
        DECREE(10, false, 2),
        /** Grabs the crown and hurls it (it leaves the head at the wind-up's end). */
        CROWN_THROW(10, false, 1),
        /** Produce throw / sceptre slam: wind up, swing, recover. */
        ANGRY(14, false, 2),
        /** Hit flinch. */
        HURT(8, false, 2),
        /** Collapse: shudders, deflates into the heap, sprouts. The crowned copy loses its crown early on. */
        DEFEAT(16, false, 2),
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

    /** The crown on its own, one full turn. */
    enum CrownClip implements SpriteSheet.Clip {
        SPIN(32);

        private final int frames;

        CrownClip(int frames) { this.frames = frames; }

        @Override public int frames() { return frames; }
        @Override public boolean loop() { return true; }
    }

    static final SpriteSheet.Layout LAYOUT = new SpriteSheet.Layout(Clip.values(), 3);
    static final SpriteSheet.Layout CROWN_LAYOUT = new SpriteSheet.Layout(CrownClip.values(), 3);
    /** Crown frame size, its anchor (the crown's centre), and the size it is baked at. */
    static final int CROWN_W = 46, CROWN_H = 46;
    static final double CROWN_AX = CROWN_W / 2.0, CROWN_AY = CROWN_H / 2.0 + 4, CROWN_SIZE = 1.3;

    private static SpriteSheet sheet, crownSheet;

    private WasteKingSprites() {}

    /** Fills the canvas with the frame for progress {@code u} through {@code clip}. */
    static void paint(PixelCanvas c, int form, Clip clip, int variant, double u) {
        sheet().paint(c, LAYOUT.index(form, clip, variant, u));
    }

    /** Fills a {@link #CROWN_W} x {@link #CROWN_H} canvas with the crown turned {@code rot} radians. */
    static void paintCrown(PixelCanvas c, int form, double rot) {
        crownSheet().paint(c, CROWN_LAYOUT.index(form, CrownClip.SPIN, 0, rot / (2 * Math.PI)));
    }

    private static synchronized SpriteSheet sheet() {
        if (sheet == null) sheet = SpriteSheet.load(PATH, W, H);
        return sheet;
    }

    private static synchronized SpriteSheet crownSheet() {
        if (crownSheet == null) crownSheet = SpriteSheet.load(CROWN_PATH, CROWN_W, CROWN_H);
        return crownSheet;
    }
}
