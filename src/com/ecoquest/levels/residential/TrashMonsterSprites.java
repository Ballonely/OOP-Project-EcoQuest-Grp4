package com.ecoquest.levels.residential;

import com.ecoquest.world.SpriteSheet;

import java.awt.image.BufferedImage;
import java.util.EnumMap;

/**
 * The Level 1 Trash Monster boss's frames, loaded from {@value #PATH}: a hulking, overflowing
 * wheelie bin with a toothy mouth, glowing eyes, garbage-bag arms, worn-out sneakers and a lid that
 * flaps like a hat. The art faces right; the boss mirrors it when it faces left.
 *
 * <p>The sheet holds every {@link Anim} for the three forms (1 Trash Monster, 2 Toxic Trash Monster,
 * 3 Dumpster Overlord). The white (hit) and red (rage) copies are tinted here when a form is first
 * used. The sheet is exported by tools/boss_art.
 */
public final class TrashMonsterSprites {
    static final int W = 56, H = 48;
    static final int NORMAL = 0, WHITE = 1, RED = 2;
    static final String PATH = "assets/bosses/trash_monster.png";

    enum Anim implements SpriteSheet.Clip {
        IDLE(12, 8, true), WALK(12, 14, true), THROW(12, 20, false),
        ROAR(8, 12, true), DEFEAT(16, 12, false);

        final int count;
        final double fps;
        final boolean loop;

        Anim(int count, double fps, boolean loop) {
            this.count = count;
            this.fps = fps;
            this.loop = loop;
        }

        @Override public int frames() { return count; }
        @Override public boolean loop() { return loop; }

        int index(double time) {
            int i = (int) Math.floor(time * fps);
            return loop ? Math.floorMod(i, count) : Math.max(0, Math.min(count - 1, i));
        }

        double duration() { return count / fps; }
    }

    static final SpriteSheet.Layout LAYOUT = new SpriteSheet.Layout(Anim.values(), 3);

    /** Frames per form (index = form, 1-3), each [variant][frame]. */
    @SuppressWarnings("unchecked")
    private static final EnumMap<Anim, BufferedImage[][]>[] cache = new EnumMap[4];
    private static SpriteSheet sheet;

    private TrashMonsterSprites() {}

    /** The frame of {@code anim} at {@code time} seconds; variant is NORMAL, WHITE (hit) or RED (rage). */
    static BufferedImage frame(Anim anim, double time, int variant) {
        return frame(anim, time, variant, 1);
    }

    /** As {@link #frame(Anim, double, int)}, for evolution form {@code f} (1-3). */
    static BufferedImage frame(Anim anim, double time, int variant, int f) {
        int k = Math.max(1, Math.min(3, f));
        load(k);
        return cache[k].get(anim)[variant][anim.index(time)];
    }

    private static synchronized void load(int f) {
        if (cache[f] != null) return;
        if (sheet == null) sheet = SpriteSheet.load(PATH, W, H);
        EnumMap<Anim, BufferedImage[][]> built = new EnumMap<>(Anim.class);
        for (Anim a : Anim.values()) {
            BufferedImage[][] v = new BufferedImage[3][a.count];
            for (int i = 0; i < a.count; i++) {
                BufferedImage img = sheet.image(LAYOUT.index(f, a, 0, i));
                v[NORMAL][i] = img;
                v[WHITE][i] = SpriteSheet.tint(img, 255, 255, 255, 0.85);
                v[RED][i] = SpriteSheet.tint(img, 255, 40, 30, 0.4);
            }
            built.put(a, v);
        }
        cache[f] = built;
    }
}
