package com.ecoquest.world;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Tool side of {@link SpriteSheet}: renders every frame of a {@link SpriteSheet.Layout} into one PNG. */
public final class SheetWriter {
    /** Paints one frame: {@code u} is the clip progress the frame stands for (see {@link SpriteSheet.Layout#sampleU}). */
    public interface Painter {
        void paint(PixelCanvas c, int form, SpriteSheet.Clip clip, int variant, double u, int frame);
    }

    private SheetWriter() {}

    public static void write(File out, SpriteSheet.Layout layout, int cellW, int cellH, Painter painter) throws IOException {
        int n = layout.total();
        int cols = SpriteSheet.COLUMNS, rows = (n + cols - 1) / cols;
        BufferedImage sheet = new BufferedImage(cols * cellW, rows * cellH, BufferedImage.TYPE_INT_ARGB);
        PixelCanvas c = new PixelCanvas(cellW, cellH);
        int[] buf = new int[cellW * cellH];
        for (int f = 1; f <= layout.forms(); f++)
            for (SpriteSheet.Clip clip : layout.clips())
                for (int v = 0; v < clip.variants(); v++)
                    for (int i = 0; i < clip.frames(); i++) {
                        c.clear();
                        painter.paint(c, f, clip, v, SpriteSheet.Layout.sampleU(clip, i), i);
                        c.image().getRGB(0, 0, cellW, cellH, buf, 0, cellW);
                        int idx = layout.index(f, clip, v, i);
                        sheet.setRGB((idx % cols) * cellW, (idx / cols) * cellH, cellW, cellH, buf, 0, cellW);
                    }
        out.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", out);
        System.out.println("wrote " + out.getPath() + " (" + n + " frames, " + sheet.getWidth() + "x" + sheet.getHeight() + ")");
    }
}
