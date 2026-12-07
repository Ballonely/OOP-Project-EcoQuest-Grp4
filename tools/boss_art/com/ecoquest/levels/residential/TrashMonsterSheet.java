package com.ecoquest.levels.residential;

import com.ecoquest.world.SheetWriter;

import java.io.File;
import java.io.IOException;

/** Exports the Level 1 boss sheet that {@link TrashMonsterSprites} loads. */
public final class TrashMonsterSheet {
    private TrashMonsterSheet() {}

    public static void export(File root) throws IOException {
        int w = TrashMonsterSprites.W, h = TrashMonsterSprites.H;
        SheetWriter.write(new File(root, TrashMonsterSprites.PATH), TrashMonsterSprites.LAYOUT, w, h,
                (c, form, clip, variant, u, i) -> {
                    int[] buf = TrashMonsterArt.renderFrame((TrashMonsterSprites.Anim) clip, u, i, form)
                            .getRGB(0, 0, w, h, null, 0, w);
                    c.image().setRGB(0, 0, w, h, buf, 0, w);
                });
    }
}
