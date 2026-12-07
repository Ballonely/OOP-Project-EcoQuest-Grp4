package com.ecoquest.world;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * A boss spritesheet: equal-sized frames packed {@value #COLUMNS} to a row in one PNG.
 *
 * <p>The frames are laid out by a {@link Layout}: form by form, then clip by clip, then variant by
 * variant, then frame by frame. The boss's sprites class and the exporter in {@code tools/boss_art}
 * build the same layout from the same clip list, so they always agree on where each frame lives.
 */
public final class SpriteSheet {
    /** Frames per row in every sheet. */
    public static final int COLUMNS = 16;

    /** One animation in a sheet. Boss sprites classes list theirs as an enum. */
    public interface Clip {
        /** Number of frames. */
        int frames();
        /** True when the last frame leads back into the first. */
        boolean loop();
        /** Copies baked with a different detail (spine length, signal light, crown on or off...). */
        default int variants() { return 1; }
        int ordinal();
    }

    /** Where every (form, clip, variant) run of frames starts in a sheet. */
    public static final class Layout {
        private final Clip[] clips;
        private final int forms;
        private final int[][][] start;
        private final int total;

        public Layout(Clip[] clips, int forms) {
            this.clips = clips.clone();
            this.forms = forms;
            start = new int[forms + 1][clips.length][];
            int n = 0;
            for (int f = 1; f <= forms; f++)
                for (Clip c : clips) {
                    start[f][c.ordinal()] = new int[c.variants()];
                    for (int v = 0; v < c.variants(); v++) {
                        start[f][c.ordinal()][v] = n;
                        n += c.frames();
                    }
                }
            total = n;
        }

        public int total() { return total; }
        public int forms() { return forms; }
        public Clip[] clips() { return clips.clone(); }

        /** Sheet index of frame {@code frame} (clamped) of a clip; form and variant are clamped too. */
        public int index(int form, Clip clip, int variant, int frame) {
            int f = Math.max(1, Math.min(forms, form));
            int v = Math.max(0, Math.min(clip.variants() - 1, variant));
            return start[f][clip.ordinal()][v] + Math.max(0, Math.min(clip.frames() - 1, frame));
        }

        /** Sheet index of the frame showing progress {@code u} through a clip, see {@link #frameAt}. */
        public int index(int form, Clip clip, int variant, double u) {
            return index(form, clip, variant, frameAt(clip, u));
        }

        /**
         * The frame for progress {@code u}: a looping clip wraps every 1.0 (u counts cycles), a
         * one-shot clip runs 0 (first frame) to 1 (last frame) and holds there.
         */
        public static int frameAt(Clip c, double u) {
            int n = c.frames();
            if (n <= 1) return 0;
            if (c.loop()) return Math.floorMod((int) Math.floor(u * n), n);
            return (int) Math.round(Math.max(0, Math.min(1, u)) * (n - 1));
        }

        /** The progress frame {@code i} was rendered at: the inverse of {@link #frameAt}. */
        public static double sampleU(Clip c, int i) {
            int n = c.frames();
            if (n <= 1) return 0;
            return c.loop() ? i / (double) n : i / (double) (n - 1);
        }
    }

    public final int cellW, cellH;
    private final int[] px;
    private final int sheetW, count;

    private SpriteSheet(BufferedImage img, int cellW, int cellH) {
        this.cellW = cellW;
        this.cellH = cellH;
        sheetW = img.getWidth();
        px = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        count = (img.getWidth() / cellW) * (img.getHeight() / cellH);
    }

    /**
     * Loads a sheet from {@code path} (relative to the game folder, or on the classpath).
     *
     * @throws IllegalStateException if the PNG is missing or does not fit the cell size
     */
    public static SpriteSheet load(String path, int cellW, int cellH) {
        BufferedImage img = null;
        try {
            File f = new File(path);
            if (f.isFile()) img = ImageIO.read(f);
            else try (InputStream in = SpriteSheet.class.getResourceAsStream("/" + path)) {
                if (in != null) img = ImageIO.read(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read sprite sheet " + path, e);
        }
        if (img == null)
            throw new IllegalStateException("Missing sprite sheet " + path + " (export it with tools/boss_art, see its README)");
        if (img.getWidth() != COLUMNS * cellW || img.getHeight() % cellH != 0)
            throw new IllegalStateException("Sprite sheet " + path + " is " + img.getWidth() + "x" + img.getHeight()
                    + ", which does not fit " + COLUMNS + " columns of " + cellW + "x" + cellH + " frames");
        return new SpriteSheet(img, cellW, cellH);
    }

    /** Number of frame cells in the sheet (the last row may be partly empty). */
    public int frames() { return count; }

    /** Replaces the canvas contents with frame {@code index}; the canvas must be the cell size. */
    public void paint(PixelCanvas c, int index) {
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException("frame " + index + " of " + count);
        c.copyFrom(px, sheetW, (index % COLUMNS) * cellW, (index / COLUMNS) * cellH);
    }

    /** A new image holding frame {@code index}. */
    public BufferedImage image(int index) {
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException("frame " + index + " of " + count);
        BufferedImage img = new BufferedImage(cellW, cellH, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, cellW, cellH, px, (index / COLUMNS) * cellH * sheetW + (index % COLUMNS) * cellW, sheetW);
        return img;
    }

    /** A copy of {@code src} with every opaque pixel pulled toward (tr, tg, tb) by {@code amount} (0..1). */
    public static BufferedImage tint(BufferedImage src, int tr, int tg, int tb, double amount) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) {
                int argb = src.getRGB(x, y);
                int a = argb >>> 24;
                if (a == 0) continue;
                int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                r = (int) (r + (tr - r) * amount);
                g = (int) (g + (tg - g) * amount);
                b = (int) (b + (tb - b) * amount);
                out.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        return out;
    }
}
