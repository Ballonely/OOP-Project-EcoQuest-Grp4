package com.ecoquest.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.DataBufferInt;
import java.awt.image.Kernel;
import java.util.Arrays;
import java.util.Random;

import static com.ecoquest.ui.EcoLoopScenery.*;

/**
 * Fully procedural, seamlessly looping 2.5D pixel-art backdrop: "the healing wave".
 *
 * <p>A side-scrolling panorama drifts left to right across a wavy restoration
 * front. Everything left of the front is drawn polluted (smog, factories,
 * smoking chimneys, a gas flare, murky water full of trash, littered asphalt);
 * everything right of it is drawn restored (blue sky, light shafts, wind
 * turbines, solar farms, cottages, blossom trees, clean water with ducks and
 * fish, flower meadows). As the scenery scrolls through the front it "heals".
 *
 * <p>2.5D depth cues: eight parallax planes, a slowly swaying camera that
 * moves near planes more than far ones, atmospheric haze on distant planes,
 * box/cylinder shading with cast shadows, perspective-scaled ground detail,
 * live water reflections and a blurred (depth-of-field) foreground.
 *
 * <p>No image assets are needed. The scene is painted once at construction
 * into tileable strips at an internal resolution of 640x360, then composited
 * each frame. Every motion is periodic in {@link #LOOP_SECONDS}, so the
 * animation loops perfectly. Same API as {@link AnimatedBackground}.
 */
public final class EcoLoopBackground {

    /** Length of one perfect loop, in seconds. */
    public static final double LOOP_SECONDS = 180.0;


    private static final int TILE = 32;        // strip tile width (buffer px) for empty-space skipping
    private static final Color GRADE_DIRTY = new Color(120, 96, 50, 34);

    /**
     * Premultiplied ARGB pixels composited by hand. Blitting BufferedImages through
     * Java2D degrades badly on Windows once Direct3D starts caching the source images,
     * so every per-frame image copy in this class goes through {@link #blend} instead.
     */
    private static class Pixels {
        final int[] px;
        final int w;
        final int h;

        Pixels(BufferedImage img) {
            w = img.getWidth();
            h = img.getHeight();
            px = new int[w * h];
            BufferedImage pre = img;
            if (img.getType() != BufferedImage.TYPE_INT_ARGB_PRE) {
                pre = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
                Graphics2D g = pre.createGraphics();
                g.drawImage(img, 0, 0, null);
                g.dispose();
            }
            pre.getRaster().getDataElements(0, 0, w, h, px);
        }
    }

    /** A frame-buffer-scaled horizontal band of one parallax plane. */
    private static final class Strip extends Pixels {
        final int y0;
        final double depth;
        final int shift;
        final int[] tileTop; // first non-empty row per tile, -1 if the tile is empty
        final int[] tileBot; // one past the last non-empty row per tile

        Strip(BufferedImage img, int y0, double depth, int shift) {
            super(img);
            this.y0 = y0;
            this.depth = depth;
            this.shift = shift;
            int tiles = w / TILE;
            tileTop = new int[tiles];
            tileBot = new int[tiles];
            Arrays.fill(tileTop, -1);
            for (int y = 0; y < h; y++) {
                for (int ti = 0; ti < tiles; ti++) {
                    for (int x = ti * TILE; x < (ti + 1) * TILE; x++) {
                        if ((px[y * w + x] >>> 24) != 0) {
                            if (tileTop[ti] < 0) {
                                tileTop[ti] = y;
                            }
                            tileBot[ti] = y + 1;
                            break;
                        }
                    }
                }
            }
        }
    }

    private final int[] skyClean;
    private final int[] skyDirty;
    private final byte[] vignetteA;          // darkening alpha per frame-buffer pixel
    private final int[][] vignetteSpans;     // per row: {x0, x1, x2, x3} ranges with alpha > 0
    private final Pixels sunSprite;
    private final Pixels smogSunSprite;
    private final Pixels[] puffSprites = new Pixels[16]; // smoke puff by age
    private final Pixels[] wispSprites = new Pixels[7];
    private int clipX0, clipX1;
    private int[] dst;                       // pixels of the buffer being drawn this pass

    private final Strip cloudsClean, cloudsDirty;
    private final Strip farClean, farDirty;
    private final Strip far2Clean, far2Dirty;
    private final Strip midClean, midDirty;
    private final Strip waterBaseClean, waterBaseDirty;
    private final Strip waterTopClean, waterTopDirty;
    private final Strip nearClean, nearDirty;
    private final Strip fgClean, fgDirty;

    private final EcoLoopScenery scenery = new EcoLoopScenery();

    private final BufferedImage frame = noAccel(new BufferedImage(BW, BH, BufferedImage.TYPE_INT_RGB));
    private final BufferedImage cleanBuf = noAccel(new BufferedImage(BW, BH, BufferedImage.TYPE_INT_RGB));
    private final int[] framePx = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
    private final int[] cleanPx = ((DataBufferInt) cleanBuf.getRaster().getDataBuffer()).getData();
    /**
     * Copy of the frame that Java2D is allowed to track. {@code frame} and {@code cleanBuf}
     * expose their pixel arrays, which makes them untrackable: drawing them directly builds
     * new surface data every call and slows down over time, so only this image is drawn.
     */
    private final BufferedImage present = new BufferedImage(BW, BH, BufferedImage.TYPE_INT_RGB);
    private final long startNanos = System.nanoTime();

    // per-frame state
    private double t;
    private double cam;

    public EcoLoopBackground() {
        skyClean = new Pixels(makeSky(new Color(48, 122, 220), new Color(110, 178, 242), new Color(204, 234, 252), null)).px;
        skyDirty = new Pixels(makeSky(new Color(64, 60, 58), new Color(118, 104, 84), new Color(192, 164, 112), GRADE_DIRTY)).px;
        Pixels vig = new Pixels(makeVignette());
        vignetteA = new byte[BW * BH];
        vignetteSpans = new int[BH][];
        for (int y = 0; y < BH; y++) {
            int first = -1, last = -1;
            for (int x = 0; x < BW; x++) {
                int a = vig.px[y * BW + x] >>> 24;
                vignetteA[y * BW + x] = (byte) a;
            }
            // alpha grows outward from the centre, so each row is clear in one middle span
            int x = 0;
            while (x < BW && vignetteA[y * BW + x] != 0) {
                x++;
            }
            first = x;
            x = BW - 1;
            while (x >= 0 && vignetteA[y * BW + x] != 0) {
                x--;
            }
            last = x + 1;
            vignetteSpans[y] = first >= last ? new int[] {0, BW, BW, BW} : new int[] {0, first, last, BW};
        }
        sunSprite = new Pixels(makeSunSprite());
        smogSunSprite = new Pixels(makeSmogSunSprite());
        for (int i = 0; i < puffSprites.length; i++) {
            double a = i / (double) (puffSprites.length - 1);
            puffSprites[i] = new Pixels(makePuff(3 + a * 17, 88 + (int) (a * 34)));
        }
        for (int i = 0; i < wispSprites.length; i++) {
            wispSprites[i] = new Pixels(makeWisp(60 + hash(i + 8020) * 70));
        }

        cloudsClean = strip(0, 150, D_CLOUD, SH_CLOUD, scenery::paintCloudsClean, null, false, false);
        cloudsDirty = strip(0, 150, D_CLOUD, SH_CLOUD, scenery::paintCloudsDirty, null, false, true);
        farClean = strip(110, 262, D_FAR, SH_FAR, scenery::paintFarClean, alpha(HAZE_CLEAN, 80), false, false);
        farDirty = strip(80, 262, D_FAR, SH_FAR, scenery::paintFarDirty, alpha(HAZE_DIRTY, 130), false, true);
        far2Clean = strip(60, 272, D_FAR2, SH_FAR2, scenery::paintFar2Clean, alpha(HAZE_CLEAN, 45), false, false);
        far2Dirty = strip(40, 272, D_FAR2, SH_FAR2, scenery::paintFar2Dirty, alpha(HAZE_DIRTY, 60), false, true);
        midClean = strip(160, 276, D_MID, SH_MID, scenery::paintMidClean, null, false, false);
        midDirty = strip(160, 276, D_MID, SH_MID, scenery::paintMidDirty, null, false, true);
        waterBaseClean = strip(WATER_TOP, WATER_BOT + 6, D_WATER, SH_WATER, scenery::paintWaterBaseClean, null, false, false);
        waterBaseDirty = strip(WATER_TOP, WATER_BOT + 6, D_WATER, SH_WATER, scenery::paintWaterBaseDirty, null, false, true);
        waterTopClean = strip(WATER_TOP - 14, WATER_BOT + 6, D_WATER, SH_WATER, scenery::paintWaterTopClean, null, false, false);
        waterTopDirty = strip(WATER_TOP - 4, WATER_BOT + 6, D_WATER, SH_WATER, scenery::paintWaterTopDirty, null, false, true);
        nearClean = strip(294, H + 12, D_NEAR, SH_NEAR, scenery::paintNearClean, null, false, false);
        nearDirty = strip(294, H + 12, D_NEAR, SH_NEAR, scenery::paintNearDirty, null, false, true);
        fgClean = strip(290, H + 16, D_FG, SH_FG, scenery::paintFgClean, null, true, false);
        fgDirty = strip(290, H + 16, D_FG, SH_FG, scenery::paintFgDirty, null, true, true);
    }

    /** Always true: the scene is procedural and needs no files. */
    public boolean isLoaded() {
        return true;
    }

    /** Draws the current animation frame scaled to cover {@code w x h}. */
    public void render(Graphics2D target, int w, int h) {
        double now = ((System.nanoTime() - startNanos) / 1e9) % T;
        renderFrame(now);
        double scale = Math.max((double) w / W, (double) h / H);
        int dw = (int) Math.ceil(W * scale);
        int dh = (int) Math.ceil(H * scale);
        Graphics2D g = (Graphics2D) target.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        present.getRaster().setDataElements(0, 0, BW, BH, framePx);
        g.drawImage(present, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
        g.dispose();
    }

    /** Renders the frame at loop time {@code time} (seconds) into the internal buffer. */
    void renderFrame(double time) {
        this.t = time;
        this.cam = 5.0 * Math.sin(TAU * 2 * time / T) + 2.0 * Math.sin(TAU * 5 * time / T + 0.7);

        double minF = Double.MAX_VALUE, maxF = -Double.MAX_VALUE;
        for (int y = 0; y <= H; y += 2) {
            double fx = frontX(y, time);
            minF = Math.min(minF, fx);
            maxF = Math.max(maxF, fx);
        }

        Graphics2D g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        clipX0 = 0;
        clipX1 = Math.min(BW, (int) Math.ceil((maxF + 3) * S));
        g.setClip(clipX0, 0, clipX1 - clipX0, BH);
        dst = framePx;
        drawWorld(g, false);
        g.dispose();

        Graphics2D c = cleanBuf.createGraphics();
        c.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        clipX0 = Math.max(0, (int) Math.floor((minF - 3) * S));
        clipX1 = BW;
        c.setClip(clipX0, 0, clipX1 - clipX0, BH);
        dst = cleanPx;
        drawWorld(c, true);
        c.dispose();

        // splice the restored world in to the right of the wavy front
        for (int yb = 0; yb < BH; yb++) {
            int fx = (int) Math.round(frontX((yb + 0.5) / S, time) * S);
            fx = Math.max(0, Math.min(BW, fx));
            System.arraycopy(cleanPx, yb * BW + fx, framePx, yb * BW + fx, BW - fx);
        }

        g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        drawFront(g);
        g.dispose();
        applyVignette();
    }

    /** Exposes the raw frame for offline previews. */
    BufferedImage frameBuffer() {
        return frame;
    }

    // =====================================================================
    // Frame composition
    // =====================================================================

    private void drawWorld(Graphics2D g, boolean clean) {
        if (clean) {
            copySky(skyClean);
            drawSun(g);
            drawStrip(g, cloudsClean);
            drawStrip(g, farClean);
            drawStrip(g, far2Clean);
            drawPanelGlints(g);
            drawTurbines(g);
            drawGodRays(g);
            drawBirds(g);
            drawStrip(g, midClean);
            drawWater(g, waterBaseClean, waterTopClean, midClean, 0.45f);
            drawDucks(g);
            drawFish(g);
            drawWaterSparkles(g);
            drawDragonflies(g);
            drawStrip(g, nearClean);
            drawButterflies(g);
            drawStrip(g, fgClean);
            drawPetals(g);
            drawPollen(g);
        } else {
            copySky(skyDirty);
            drawSmogSun(g);
            drawStrip(g, cloudsDirty);
            drawStrip(g, farDirty);
            drawStrip(g, far2Dirty);
            drawFlares(g);
            drawSmoke(g);
            drawStrip(g, midDirty);
            drawWater(g, waterBaseDirty, waterTopDirty, midDirty, 0.25f);
            drawSludge(g);
            drawFloatingTrash(g);
            drawToxicBubbles(g);
            drawStrip(g, nearDirty);
            drawStrip(g, fgDirty);
            drawAsh(g);
            drawSmogWisps(g);
        }
    }

    private int stripOx(int shift) {
        int full = SW * S;
        int ox = (int) Math.round(t / T * shift * SW * S) % full;
        return ox < 0 ? ox + full : ox;
    }

    private void drawStrip(Graphics2D g, Strip s) {
        int full = SW * S;
        int ox = stripOx(s.shift);
        int y = (int) Math.round((s.y0 + cam * s.depth) * S);
        for (int copy = 0; copy < 2; copy++) {
            int base = copy == 0 ? ox - full : ox;
            for (int ti = 0; ti < s.tileTop.length; ti++) {
                int sx = ti * TILE;
                int dx = base + sx;
                int top = s.tileTop[ti];
                if (top < 0 || dx + TILE <= clipX0 || dx >= clipX1) {
                    continue;
                }
                int x0 = Math.max(dx, clipX0), x1 = Math.min(dx + TILE, clipX1);
                for (int r = top; r < s.tileBot[ti]; r++) {
                    blendRow(s.px, r * s.w + (x0 - base), y + r, x0, x1, 256);
                }
            }
        }
    }

    /** Water: base, a rippling mirror image of the far bank, then surface detail. */
    private void drawWater(Graphics2D g, Strip base, Strip top, Strip mirror, float reflect) {
        drawStrip(g, base);
        int full = SW * S;
        int ox = stripOx(mirror.shift);
        int wTop = (int) Math.round((WATER_TOP + cam * D_WATER) * S);
        int rows = (WATER_BOT - WATER_TOP) * S;
        int k256 = Math.round(reflect * 256);
        for (int k = 0; k < rows; k++) {
            double kin = k / (double) S;
            int srcY = (int) Math.round((WATER_TOP - 0.5 - kin * 1.3 - mirror.y0) * S);
            if (srcY < 0) {
                break;
            }
            double amp = 0.6 + kin * 0.07;
            int dx = (int) Math.round(Math.sin(TAU * (kin / 4.0 + 12 * t / T)) * amp * S);
            int yb = wTop + k;
            // source column for screen x is (x - ox - dx) mod full
            int shiftX = Math.floorMod(ox + dx, full);
            int x = clipX0;
            while (x < clipX1) {
                int sx = Math.floorMod(x - shiftX, full);
                int run = Math.min(clipX1 - x, full - sx);
                blendRow(mirror.px, srcY * mirror.w + sx, yb, x, x + run, k256);
                x += run;
            }
        }
        drawStrip(g, top);
    }

    /**
     * Blends one row of premultiplied source pixels over the opaque destination.
     * {@code src[srcIdx]} lands at ({@code x0}, {@code y}); {@code k256} is an extra opacity (256 = 1).
     */
    private void blendRow(int[] src, int srcIdx, int y, int x0, int x1, int k256) {
        if (y < 0 || y >= BH) {
            return;
        }
        int[] d = dst;
        int di = y * BW + x0;
        int si = srcIdx;
        for (int x = x0; x < x1; x++, di++, si++) {
            int p = src[si];
            int a = p >>> 24;
            if (a == 0) {
                continue;
            }
            if (k256 < 256) {
                a = (a * k256) >> 8;
                if (a == 0) {
                    continue;
                }
                p = (((p >> 16 & 255) * k256 >> 8) << 16) | (((p >> 8 & 255) * k256 >> 8) << 8) | ((p & 255) * k256 >> 8);
            } else if (a == 255) {
                d[di] = p;
                continue;
            }
            int q = d[di];
            int inv = 255 - a;
            int r = (p >> 16 & 255) + (((q >> 16 & 255) * inv * 257 + 32896) >> 16);
            int gg = (p >> 8 & 255) + (((q >> 8 & 255) * inv * 257 + 32896) >> 16);
            int b = (p & 255) + (((q & 255) * inv * 257 + 32896) >> 16);
            d[di] = 0xFF000000 | (Math.min(255, r) << 16) | (Math.min(255, gg) << 8) | Math.min(255, b);
        }
    }

    /** Blends a sprite centred on the internal point (cx, cy) with extra opacity {@code k}. */
    private void blitSprite(Pixels sp, double cx, double cy, double k) {
        int k256 = (int) Math.round(Math.max(0, Math.min(1, k)) * 256);
        if (k256 == 0) {
            return;
        }
        int x = (int) Math.round(cx * S) - sp.w / 2;
        int y = (int) Math.round(cy * S) - sp.h / 2;
        int x0 = Math.max(x, clipX0), x1 = Math.min(x + sp.w, clipX1);
        if (x0 >= x1) {
            return;
        }
        for (int r = 0; r < sp.h; r++) {
            blendRow(sp.px, r * sp.w + (x0 - x), y + r, x0, x1, k256);
        }
    }

    private void copySky(int[] sky) {
        for (int y = 0; y < BH; y++) {
            System.arraycopy(sky, y * BW + clipX0, dst, y * BW + clipX0, clipX1 - clipX0);
        }
    }

    private void applyVignette() {
        int[] d = framePx;
        for (int y = 0; y < BH; y++) {
            int[] sp = vignetteSpans[y];
            for (int seg = 0; seg < 2; seg++) {
                int x0 = sp[seg * 2], x1 = sp[seg * 2 + 1];
                for (int i = y * BW + x0, e = y * BW + x1; i < e; i++) {
                    int inv = 255 - (vignetteA[i] & 255);
                    int q = d[i];
                    d[i] = 0xFF000000
                            | ((((q >> 16 & 255) * inv * 257 + 32896) >> 16) << 16)
                            | ((((q >> 8 & 255) * inv * 257 + 32896) >> 16) << 8)
                            | (((q & 255) * inv * 257 + 32896) >> 16);
                }
            }
        }
    }

    /** Screen x (internal px) of a strip-space x for a plane scrolling {@code shift} widths per loop. */
    private double scr(double stripX, int shift) {
        double x = (stripX + t / T * shift * SW) % SW;
        if (x < 0) {
            x += SW;
        }
        if (x > W + 150) {
            x -= SW;
        }
        return x;
    }

    private double oy(double depth) {
        return cam * depth;
    }

    // ----------------------------------------------------------- restoration front

    private static double frontX(double y, double t) {
        return W * 0.5
                + 20 * Math.sin(TAU * (y / 140.0 + 2 * t / T))
                + 8 * Math.sin(TAU * (y / 52.0 - 5 * t / T))
                + 16 * Math.sin(TAU * t / T);
    }

    private static final Color SEAM_OUTER = new Color(170, 255, 170, 40);
    private static final Color SEAM_MID = new Color(210, 255, 200, 80);
    private static final Color SEAM_CORE = new Color(250, 255, 240, 150);
    private static final Color FLECK_CLEAN = new Color(150, 225, 120, 190);
    private static final Color FLECK_DIRTY = new Color(110, 96, 74, 170);

    private Path2D.Double seamBand(double halfWidth) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo((frontX(0, t) - halfWidth) * S, 0);
        for (int y = 2; y <= H; y += 2) {
            p.lineTo((frontX(y, t) - halfWidth) * S, y * S);
        }
        for (int y = H; y >= 0; y -= 2) {
            p.lineTo((frontX(y, t) + halfWidth) * S, y * S);
        }
        p.closePath();
        return p;
    }

    private void drawFront(Graphics2D g) {
        g.setColor(SEAM_OUTER);
        g.fill(seamBand(3));
        g.setColor(SEAM_MID);
        g.fill(seamBand(1.5));
        g.setColor(SEAM_CORE);
        g.fill(seamBand(0.5));
        int tick = (int) Math.floor(t * 8);
        for (int y = 0; y < H; y += 2) {
            double fy = frontX(y, t);
            for (int k = -6; k <= 6; k++) {
                if (k == 0) {
                    continue;
                }
                double hsh = hash(y * 131 + k * 17 + tick * 7919);
                if (hsh < 0.16) {
                    g.setColor(k > 0 ? FLECK_CLEAN : FLECK_DIRTY);
                    rect(g, fy + k * 2.2, y, 1, 1);
                }
            }
        }
        for (int i = 0; i < 110; i++) {
            double a = frac(t / (T / 36) + hash(i));
            double y0 = hash(i + 500) * (H + 40);
            double y = y0 - a * 50;
            double x = frontX(y, t) + (hash(i + 900) - 0.5) * 26 + a * 10;
            int alpha = (int) (255 * Math.sin(Math.PI * a));
            Color c = switch (i % 5) {
                case 0 -> new Color(255, 255, 225, alpha);
                case 1 -> new Color(170, 240, 120, alpha);
                case 2 -> new Color(255, 232, 120, alpha);
                case 3 -> new Color(120, 220, 170, alpha);
                default -> new Color(255, 190, 215, alpha);
            };
            g.setColor(c);
            if (i % 7 == 0) { // tumbling leaf
                boolean flip = Math.sin(TAU * (a * 4 + hash(i + 3))) > 0;
                g.setColor(new Color(110, 200, 90, alpha));
                rect(g, x, y, flip ? 3 : 1, flip ? 1 : 3);
                rect(g, x + 1, y + (flip ? -1 : 1), 1, 1);
            } else if (i % 5 == 0) { // twinkle
                rect(g, x - 1.5, y, 4, 1);
                rect(g, x, y - 1.5, 1, 4);
            } else {
                double sz = (i % 3 == 0) ? 1.5 : 1;
                rect(g, x, y, sz, sz);
            }
        }
    }

    // ----------------------------------------------------------- sky actors (clean)

    private void drawSun(Graphics2D g) {
        double cx = 540, cy = 64 + oy(0.03);
        float pulse = (float) (0.85 + 0.15 * Math.sin(TAU * 45 * t / T));
        blitSprite(sunSprite, cx, cy, pulse);
        g.setColor(new Color(255, 240, 150, 160));
        for (int i = 0; i < 16; i++) {
            double ang = TAU * (i / 16.0 + 3 * t / T);
            int len = (i % 2 == 0) ? 12 : 7;
            for (int d = 26; d < 26 + len; d += 2) {
                rect(g, cx + Math.cos(ang) * d - 0.5, cy + Math.sin(ang) * d - 0.5, 1.5, 1.5);
            }
        }
        oval(g, cx, cy, 21, new Color(255, 214, 70));
        oval(g, cx, cy, 19, new Color(255, 228, 92));
        oval(g, cx - 4, cy - 4, 11, new Color(255, 242, 150));
        oval(g, cx - 6, cy - 6, 4, new Color(255, 252, 215));
    }

    private void drawGodRays(Graphics2D g) {
        double cx = 540 * S, cy = (64 + oy(0.03)) * S;
        for (int i = 0; i < 5; i++) {
            double base = Math.PI * 0.64 + i * 0.16 + 0.035 * Math.sin(TAU * (2 * t / T) + i * 1.3);
            double half = 0.018 + 0.016 * hash(i + 40);
            int alpha = (int) (16 + 12 * (0.5 + 0.5 * Math.sin(TAU * (3 * t / T) + i)));
            double len = 360 * S;
            Path2D.Double p = new Path2D.Double();
            p.moveTo(cx, cy);
            p.lineTo(cx + Math.cos(base - half) * len, cy + Math.sin(base - half) * len);
            p.lineTo(cx + Math.cos(base + half) * len, cy + Math.sin(base + half) * len);
            p.closePath();
            g.setColor(new Color(255, 250, 215, alpha));
            g.fill(p);
        }
    }

    private void drawBirds(Graphics2D g) {
        g.setColor(new Color(38, 48, 70));
        for (int flock = 0; flock < 2; flock++) {
            double a = frac(t / (T / 4) + flock * 0.5);
            double bx = -60 + (W + 120) * a;
            double by = 56 + flock * 34 + Math.sin(TAU * (8 * t / T + flock)) * 6 + oy(0.1);
            for (int i = 0; i < 7; i++) {
                int row = (i + 1) / 2;
                int side = (i % 2 == 0) ? 1 : -1;
                double x = bx - row * 10;
                double y = by + side * row * 6;
                double flap = Math.sin(TAU * (360 * t / T + i * 0.3));
                double wy = flap > 0 ? -2 : 1;
                rect(g, x, y, 1.5, 1);
                rect(g, x - 2.5, y + wy * 0.5, 2.5, 1);
                rect(g, x + 1.5, y + wy * 0.5, 2.5, 1);
                rect(g, x - 4, y + wy, 1.5, 1);
                rect(g, x + 4, y + wy, 1.5, 1);
            }
        }
    }

    private void drawTurbines(Graphics2D g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.scale(S, S);
        double dy = oy(D_FAR2);
        for (double[] tb : scenery.turbines) {
            double x = scr(tb[0], SH_FAR2);
            if (x < -60 || x > W + 60) {
                continue;
            }
            double y = tb[1] + dy, len = tb[2];
            double base = TAU * tb[3] * t / T;
            for (int b = 0; b < 3; b++) {
                double ang = base + b * TAU / 3;
                double ca = Math.cos(ang), sa = Math.sin(ang);
                double nx = -sa, ny = ca;
                double w0 = Math.max(1.2, len * 0.075);
                Path2D.Double blade = new Path2D.Double();
                blade.moveTo(x + nx * w0, y + ny * w0);
                blade.lineTo(x + ca * len * 0.35 + nx * w0 * 1.2, y + sa * len * 0.35 + ny * w0 * 1.2);
                blade.lineTo(x + ca * len, y + sa * len);
                blade.lineTo(x - nx * w0 * 0.3, y - ny * w0 * 0.3);
                blade.closePath();
                g2.setColor(new Color(250, 252, 252));
                g2.fill(blade);
                Path2D.Double edge = new Path2D.Double();
                edge.moveTo(x - nx * w0 * 0.3, y - ny * w0 * 0.3);
                edge.lineTo(x + ca * len, y + sa * len);
                edge.lineTo(x + ca * len * 0.5 - nx * w0 * 0.1, y + sa * len * 0.5 - ny * w0 * 0.1);
                edge.closePath();
                g2.setColor(new Color(196, 206, 220));
                g2.fill(edge);
            }
            g2.setColor(new Color(214, 220, 228));
            g2.fillOval((int) Math.round(x - 1.5), (int) Math.round(y - 1.5), 3, 3);
            g2.setColor(new Color(255, 255, 255));
            g2.fillRect((int) Math.round(x - 1), (int) Math.round(y - 1), 1, 1);
        }
        g2.dispose();
    }

    private void drawPanelGlints(Graphics2D g) {
        double dy = oy(D_FAR2);
        for (double[] p : scenery.panels) {
            double x = scr(p[0], SH_FAR2);
            if (x < -20 || x > W + 20) {
                continue;
            }
            double ph = frac(6 * t / T + p[0] / SW * 3);
            if (ph < 0.05) {
                double k = ph / 0.05;
                g.setColor(new Color(255, 255, 255, (int) (220 * Math.sin(Math.PI * k))));
                double gx = x + k * 14;
                double y = p[1] + dy;
                rect(g, gx + 2, y, 2, 1);
                rect(g, gx + 1, y + 1, 2, 1);
                rect(g, gx, y + 2, 2, 1);
                rect(g, gx - 1, y + 3, 2, 1);
            }
        }
    }

    // ----------------------------------------------------------- water actors (clean)

    private void drawDucks(Graphics2D g) {
        double dy = oy(D_WATER);
        for (int i = 0; i < 3; i++) {
            double baseX = 380 + i * 70 + 30 * Math.sin(TAU * (t / T * 2 + i * 0.3));
            double x = baseX;
            double y = WATER_TOP + 12 + i * 7 + dy + Math.sin(TAU * (30 * t / T + i)) * 0.6;
            boolean right = Math.cos(TAU * (t / T * 2 + i * 0.3)) > 0;
            int dir = right ? 1 : -1;
            // wake
            g.setColor(new Color(220, 242, 255, 140));
            for (int w = 1; w <= 3; w++) {
                rect(g, x - dir * (6 + w * 4) - w, y + 2 + w * 0.6, 2 + w, 0.5);
            }
            // reflection
            g.setColor(new Color(40, 90, 150, 110));
            rect(g, x - 4, y + 3, 9, 2);
            // body
            g.setColor(new Color(132, 98, 70));
            rect(g, x - 4, y - 1, 9, 3);
            g.setColor(new Color(224, 218, 206));
            rect(g, x - dir * 2 - 1, y - 1, 3, 1);
            g.setColor(new Color(90, 70, 52));
            rect(g, x - dir * 4 - (right ? 1 : 0), y - 2, 2, 2);
            // head
            g.setColor(new Color(38, 120, 70));
            rect(g, x + dir * 3 - 1, y - 4, 3, 3);
            g.setColor(new Color(250, 250, 250));
            rect(g, x + dir * 3 - 1, y - 1.5, 3, 0.5);
            g.setColor(new Color(240, 190, 60));
            rect(g, x + dir * 5 - (right ? 0 : 1), y - 3, 2, 1);
        }
    }

    private void drawFish(Graphics2D g) {
        double dy = oy(D_WATER);
        for (int i = 0; i < 5; i++) {
            double cyc = T / (14 + i * 3);
            double a = frac(t / cyc + hash(i + 80));
            double fx = 400 + i * 46 + hash(i + 90) * 18;
            double waterY = WATER_TOP + 9 + (i % 3) * 9 + dy;
            if (a < 0.12) {
                double k = a / 0.12;
                double x = fx + (k - 0.5) * 22;
                double y = waterY - Math.sin(Math.PI * k) * 18;
                g.setColor(new Color(250, 140, 70));
                rect(g, x - 3, y - 1, 6, 3);
                g.setColor(new Color(255, 206, 130));
                rect(g, x - 2, y - 1, 3, 1);
                g.setColor(new Color(220, 100, 56));
                rect(g, x - 2, y + 1, 4, 1);
                double tail = k < 0.5 ? -4.5 : 3;
                rect(g, x + tail, y - 2, 1.5, 4);
                g.setColor(new Color(30, 30, 30));
                rect(g, x + (k < 0.5 ? 1.5 : -2), y - 0.5, 0.5, 0.5);
            } else if (a < 0.26) {
                double k = (a - 0.12) / 0.14;
                int alpha = (int) (220 * (1 - k));
                g.setColor(new Color(232, 248, 255, alpha));
                double rr = 3 + k * 12;
                rect(g, fx + 11 - rr, waterY, rr * 2, 1);
                rect(g, fx + 11 - rr * 0.6, waterY + 1.5, rr * 1.2, 0.5);
                rect(g, fx - 11 - rr * 0.6, waterY + 1, rr * 1.2, 0.5);
                if (k < 0.45) {
                    rect(g, fx + 9, waterY - 3 - k * 8, 1, 1);
                    rect(g, fx + 13, waterY - 2 - k * 9, 1, 1);
                    rect(g, fx + 11, waterY - 4 - k * 10, 1, 1);
                }
            }
        }
    }

    private void drawWaterSparkles(Graphics2D g) {
        double dy = oy(D_WATER);
        for (int i = 0; i < 60; i++) {
            double ph = t / (T / 60) + hash(i + 1200);
            double a = frac(ph);
            if (a > 0.5) {
                continue;
            }
            int gen = Math.floorMod((int) Math.floor(ph), 60);
            double x = W * 0.3 + hash(i * 61 + gen + 1210) * W * 0.7;
            double y = WATER_TOP + 3 + hash(i + 1220) * (WATER_BOT - WATER_TOP - 6) + dy;
            int alpha = (int) (240 * Math.sin(Math.PI * a * 2));
            g.setColor(new Color(255, 255, 255, alpha));
            rect(g, x, y, 2, 0.5);
            if (i % 4 == 0) {
                rect(g, x + 0.5, y - 1, 1, 2.5);
            }
        }
    }

    private void drawDragonflies(Graphics2D g) {
        for (int i = 0; i < 2; i++) {
            double cx = 430 + i * 110;
            double x = cx + 40 * Math.sin(TAU * (3 * t / T + i * 0.4)) + 8 * Math.sin(TAU * (23 * t / T + i));
            double y = WATER_TOP - 8 + 6 * Math.sin(TAU * (5 * t / T + i * 0.7)) + 3 * Math.sin(TAU * (31 * t / T)) + oy(D_WATER);
            boolean up = Math.sin(TAU * (900 * t / T + i)) > 0;
            g.setColor(new Color(220, 240, 255, 150));
            rect(g, x - 3, y + (up ? -1.5 : 0), 3, 1);
            rect(g, x + 1, y + (up ? -1.5 : 0), 3, 1);
            g.setColor(new Color(40, 150, 170));
            rect(g, x - 1, y, 6, 1);
            g.setColor(new Color(30, 90, 120));
            rect(g, x - 1.5, y - 0.5, 1.5, 1.5);
        }
    }

    private void drawButterflies(Graphics2D g) {
        Color[] cols = {new Color(255, 210, 60), new Color(250, 250, 255), new Color(130, 190, 255),
            new Color(255, 150, 90), new Color(230, 140, 255)};
        double dy = oy(D_NEAR);
        for (int i = 0; i < 5; i++) {
            double cx = 380 + i * 52;
            double cy = 318 + (i % 2) * 14 + dy;
            double x = cx + 32 * Math.sin(TAU * ((2 + i % 2) * t / T + hash(i + 50)));
            double y = cy + 10 * Math.sin(TAU * ((4 + 2 * (i % 2)) * t / T + hash(i + 60)));
            boolean open = Math.sin(TAU * (540 * t / T + i * 0.25)) > 0;
            g.setColor(new Color(0, 40, 0, 50));
            rect(g, x - 2, cy + 14, 5, 1); // shadow on the grass
            g.setColor(cols[i]);
            if (open) {
                rect(g, x - 3, y - 2, 2.5, 2.5);
                rect(g, x + 1, y - 2, 2.5, 2.5);
                rect(g, x - 2, y + 0.5, 1.5, 1.5);
                rect(g, x + 1, y + 0.5, 1.5, 1.5);
            } else {
                rect(g, x - 1, y - 3, 1, 3);
                rect(g, x + 1, y - 3, 1, 3);
            }
            g.setColor(new Color(50, 40, 40));
            rect(g, x, y - 2, 1, 3.5);
        }
    }

    private void drawPetals(Graphics2D g) {
        for (int i = 0; i < 48; i++) {
            double a = frac(t / (T / 12) + hash(i + 300));
            double x = W * 0.3 + hash(i + 310) * W * 0.7 + a * 60 + Math.sin(TAU * (a * 3 + hash(i + 320))) * 8;
            double y = 120 + a * 250 - 14 * hash(i + 330);
            boolean flip = Math.sin(TAU * (a * 7 + hash(i))) > 0;
            g.setColor(i % 3 == 0 ? new Color(255, 238, 245) : new Color(250, 168, 200));
            rect(g, x, y, flip ? 2 : 1, flip ? 1 : 2);
        }
    }

    private void drawPollen(Graphics2D g) {
        for (int i = 0; i < 40; i++) {
            double a = frac(t / (T / 6) + hash(i + 4300));
            double x = W * 0.35 + hash(i + 4310) * W * 0.65 + 14 * Math.sin(TAU * (a * 2 + hash(i + 4320)));
            double y = 150 + hash(i + 4330) * 190 - a * 30;
            int alpha = (int) (200 * Math.sin(Math.PI * a));
            g.setColor(new Color(255, 250, 200, alpha / 3));
            rect(g, x - 1, y - 1, 3, 3);
            g.setColor(new Color(255, 255, 230, alpha));
            rect(g, x, y, 1, 1);
        }
    }

    // ----------------------------------------------------------- polluted actors

    private void drawSmogSun(Graphics2D g) {
        double cx = 130, cy = 72 + oy(0.03);
        float pulse = (float) (0.85 + 0.15 * Math.sin(TAU * 12 * t / T));
        blitSprite(smogSunSprite, cx, cy, pulse);
    }

    private void drawSmoke(Graphics2D g) {
        double dy = oy(D_FAR2);
        for (int c = 0; c < scenery.chimneys.size(); c++) {
            double[] ch = scenery.chimneys.get(c);
            double baseX = scr(ch[0], SH_FAR2);
            if (baseX < -100 || baseX > W + 20) {
                continue;
            }
            double top = ch[1] + dy;
            if (frac(t / (T / 90) + hash(c) * 0.5) < 0.5) {
                g.setColor(new Color(255, 60, 40));
                rect(g, baseX - 0.5, top - 3, 1.5, 1.5);
                g.setColor(new Color(255, 80, 60, 70));
                rect(g, baseX - 2, top - 4.5, 4.5, 4.5);
            }
            int puffs = 12;
            for (int j = puffs - 1; j >= 0; j--) {
                double a = frac(t / (T / 45) + (double) j / puffs + hash(c + 40));
                double x = baseX + a * 50 + Math.sin(TAU * (a * 1.5 + hash(c))) * 4;
                double y = top - 3 - a * 80;
                float alpha = (float) (0.82 * (1 - a) * Math.min(1, a * 6 + 0.3));
                if (alpha <= 0.01f) {
                    continue;
                }
                blitSprite(puffSprites[(int) Math.round(a * (puffSprites.length - 1))], x, y, alpha);
            }
        }
    }

    private void drawFlares(Graphics2D g) {
        double dy = oy(D_FAR2);
        int tick = (int) Math.floor(t * 12);
        for (int i = 0; i < scenery.flares.size(); i++) {
            double[] f = scenery.flares.get(i);
            double x = scr(f[0], SH_FAR2);
            if (x < -20 || x > W + 20) {
                continue;
            }
            double y = f[1] + dy;
            double h = 9 + 3 * Math.sin(TAU * 60 * t / T) + hash(tick * 13 + i) * 4;
            oval(g, x, y - h * 0.5, h * 0.9, new Color(255, 140, 40, 40));
            g.setColor(new Color(240, 90, 30));
            rect(g, x - 2, y - h * 0.7, 4, h * 0.7);
            g.setColor(new Color(255, 170, 50));
            rect(g, x - 1.5, y - h * 0.55, 3, h * 0.55);
            rect(g, x - 0.5 + (hash(tick + i * 7) - 0.5) * 2, y - h, 1, h * 0.4);
            g.setColor(new Color(255, 240, 160));
            rect(g, x - 0.5, y - h * 0.35, 1, h * 0.35);
        }
    }

    private void drawSludge(Graphics2D g) {
        double dy = oy(D_MID);
        for (int i = 0; i < scenery.pipes.size(); i++) {
            double[] p = scenery.pipes.get(i);
            double x = scr(p[0], SH_MID);
            if (x < -20 || x > W + 20) {
                continue;
            }
            double y = p[1] + dy;
            double bottom = WATER_TOP + oy(D_WATER) + 1;
            g.setColor(new Color(118, 128, 52));
            rect(g, x - 1, y, 3, bottom - y);
            g.setColor(new Color(150, 160, 70));
            rect(g, x - 0.5, y, 1, bottom - y);
            for (int k = 0; k < 3; k++) { // falling globs
                double a = frac(t / (T / 180) + k / 3.0 + hash(i + 70));
                g.setColor(new Color(96, 108, 40));
                rect(g, x - 1.5, y + a * (bottom - y), 4, 1.5);
            }
            double pulse = 1 + 0.3 * Math.sin(TAU * 40 * t / T + i);
            g.setColor(new Color(140, 140, 80, 170));
            rect(g, x - 6 * pulse, bottom, 13 * pulse, 1.5);
            g.setColor(new Color(170, 165, 110, 140));
            rect(g, x - 3 * pulse, bottom + 1.5, 7 * pulse, 1);
        }
    }

    private void drawFloatingTrash(Graphics2D g) {
        double dy = oy(D_WATER);
        for (int i = 0; i < scenery.trash.size(); i++) {
            double[] tr = scenery.trash.get(i);
            double x = scr(tr[0], SH_WATER);
            if (x < -12 || x > W + 12) {
                continue;
            }
            double y = tr[1] + dy + Math.sin(TAU * (12 * t / T + hash(i + 2000))) * 0.8;
            g.setColor(new Color(150, 110, 170, 60));
            rect(g, x - 3, y + 2, 14, 1);
            switch ((int) tr[2]) {
                case 0 -> { // bottle
                    g.setColor(new Color(140, 196, 160));
                    rect(g, x, y, 7, 2.5);
                    g.setColor(new Color(200, 236, 210));
                    rect(g, x + 1, y, 4, 0.5);
                    g.setColor(new Color(60, 110, 200));
                    rect(g, x + 7, y + 0.5, 1.5, 1.5);
                }
                case 1 -> { // plastic bag
                    g.setColor(new Color(214, 214, 204));
                    rect(g, x, y - 1, 6, 3.5);
                    g.setColor(new Color(240, 240, 232));
                    rect(g, x + 1, y - 1, 3, 1);
                    rect(g, x + 1, y - 2.5, 1, 1.5);
                    rect(g, x + 4, y - 2.5, 1, 1.5);
                }
                case 2 -> { // can
                    g.setColor(new Color(196, 48, 42));
                    rect(g, x, y, 5, 2.5);
                    g.setColor(new Color(220, 220, 220));
                    rect(g, x, y, 1, 2.5);
                    g.setColor(new Color(250, 250, 250));
                    rect(g, x + 2, y + 1, 2, 0.5);
                }
                case 3 -> { // tire
                    g.setColor(new Color(28, 28, 30));
                    rect(g, x, y - 1, 10, 3.5);
                    g.setColor(new Color(70, 70, 72));
                    rect(g, x + 1, y - 1, 8, 0.5);
                    g.setColor(new Color(60, 66, 48));
                    rect(g, x + 3.5, y, 3, 1);
                }
                default -> { // dead fish
                    g.setColor(new Color(170, 176, 170));
                    rect(g, x, y, 7, 2);
                    rect(g, x + 7, y - 0.5, 2, 3);
                    g.setColor(new Color(40, 40, 40));
                    rect(g, x + 1, y, 1, 1);
                }
            }
        }
    }

    private void drawToxicBubbles(Graphics2D g) {
        double dy = oy(D_WATER);
        for (int i = 0; i < 18; i++) {
            double ph = t / (T / 45) + hash(i + 5000);
            double a = frac(ph);
            int gen = Math.floorMod((int) Math.floor(ph), 45);
            double x = hash(i * 47 + gen + 5010) * W * 0.62;
            double y = WATER_TOP + 4 + hash(i * 53 + gen + 5020) * (WATER_BOT - WATER_TOP - 8) + dy;
            if (a < 0.7) {
                double r = 0.8 + a * 2.2;
                g.setColor(new Color(150, 170, 80, 200));
                rect(g, x - r, y - r, r * 2, r * 2);
                g.setColor(new Color(210, 220, 150, 220));
                rect(g, x - r * 0.5, y - r * 0.8, 1, 1);
            } else {
                double k = (a - 0.7) / 0.3;
                g.setColor(new Color(170, 180, 110, (int) (200 * (1 - k))));
                rect(g, x - 3 - k * 4, y, 1, 1);
                rect(g, x + 2 + k * 4, y, 1, 1);
                rect(g, x, y - 2 - k * 4, 1, 1);
            }
        }
    }

    private void drawAsh(Graphics2D g) {
        for (int i = 0; i < 80; i++) {
            double a = frac(t / (T / 14) + hash(i + 7000));
            double x = hash(i + 7100) * W * 0.75 + Math.sin(TAU * (a * 2 + hash(i))) * 6 + a * 24;
            double y = a * (H + 10) - 5;
            g.setColor(i % 3 == 0 ? new Color(58, 56, 52, 170) : new Color(156, 146, 128, 150));
            rect(g, x, y, i % 5 == 0 ? 1.5 : 1, 1);
        }
    }

    private void drawSmogWisps(Graphics2D g) {
        for (int i = 0; i < wispSprites.length; i++) {
            double a = frac(t / (T / 2) + hash(i + 8000));
            double x = -160 + a * (W * 0.75 + 220);
            double y = 140 + hash(i + 8010) * 150;
            blitSprite(wispSprites[i], x, y, 1.0);
        }
    }

    // =====================================================================
    // One-time painting
    // =====================================================================

    private interface Painter {
        void paint(Graphics2D g, Random r);
    }

    private Strip strip(int y0, int y1, double depth, int shift, Painter painter, Color haze, boolean blur, boolean dirty) {
        BufferedImage base = new BufferedImage(SW, y1 + 4, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = base.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        painter.paint(g, new Random(0xEC0L + y0 * 31L + y1 * 7L + shift));
        g.setComposite(AlphaComposite.SrcAtop);
        if (haze != null) {
            g.setColor(haze);
            g.fillRect(0, 0, SW, y1 + 4);
        }
        if (dirty) { // smog colour grade, baked in once instead of filled every frame
            g.setColor(GRADE_DIRTY);
            g.fillRect(0, 0, SW, y1 + 4);
        }
        g.dispose();
        int hh = y1 - y0;
        BufferedImage scaled = new BufferedImage(SW * S, hh * S, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D sg = scaled.createGraphics();
        sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        sg.drawImage(base, 0, 0, SW * S, hh * S, 0, y0, SW, y1, null);
        sg.dispose();
        if (blur) {
            float[] k = new float[25];
            Arrays.fill(k, 1f / 25f);
            BufferedImage out = new BufferedImage(SW * S, hh * S, BufferedImage.TYPE_INT_ARGB_PRE);
            new ConvolveOp(new Kernel(5, 5, k), ConvolveOp.EDGE_NO_OP, null).filter(scaled, out);
            scaled = out;
        }
        return new Strip(noAccel(scaled), y0, depth, shift);
    }

}