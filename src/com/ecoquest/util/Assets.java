package com.ecoquest.util;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/** Image loading with one error policy: required assets fail loudly, optional ones fall back to null. */
public final class Assets {

    private Assets() {
    }

    /**
     * Reads an image the game cannot run without.
     *
     * @throws AssetLoadException if the file is missing, unreadable or not an image
     */
    public static BufferedImage requireImage(String path) {
        File file = new File(path);
        if (!file.isFile()) throw new AssetLoadException(path, "file not found");
        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null) throw new AssetLoadException(path, "unsupported image format");
            return image;
        } catch (IOException e) {
            throw new AssetLoadException(path, e);
        }
    }

    /**
     * Reads an image the game can do without (it then draws a fallback). Returns null when the
     * file is missing; an unreadable file is also logged, since that points to a damaged install.
     */
    public static BufferedImage optionalImage(String path) {
        File file = new File(path);
        if (!file.isFile()) return null;
        try {
            return ImageIO.read(file);
        } catch (IOException e) {
            System.err.println("Could not read " + path + ": " + e.getMessage());
            return null;
        }
    }
}
