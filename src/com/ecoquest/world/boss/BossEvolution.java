package com.ecoquest.world.boss;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.SpriteSheet;

/**
 * The shared timeline of a boss evolving into its next form on the spot (phase 2 and phase 3 of the
 * level bosses, waves 2 and 3 on the beach). Every boss plays the same four beats, each with its
 * own art:
 * <ol>
 *   <li><b>Break</b> (0 - {@value #BREAK} s): it shudders and sags, bits flying off.</li>
 *   <li><b>Reform</b> ({@value #BREAK} - {@value #BURST} s): debris spirals back in and the body heats
 *       up toward its new form's colour; at {@value #SWAP} s, hidden under the glow, the new form
 *       takes shape.</li>
 *   <li><b>Burst</b> ({@value #BURST} s): flash, shockwave ring, particles.</li>
 *   <li><b>Roar</b> (until {@value #TIME} s): it shows off its new form, then fights again.</li>
 * </ol>
 * The boss owns one of these, advances it while it is active (and does nothing else), and asks it
 * how much to sag, glow and roar. The game panel freezes the world and zooms in meanwhile.
 */
public final class BossEvolution {
    public static final double BREAK = 0.7, SWAP = 1.6, BURST = 2.0, TIME = 3.3;
    /** Bits returned by {@link #update}. */
    public static final int SWAPPED = 1, BURST_NOW = 2, DONE = 4;
    private static final double RING_SECONDS = 0.55;

    private double t = -1;
    private int target;
    private boolean swapped, burst;

    /** Starts evolving into form {@code target}. */
    public void start(int target) {
        this.target = target;
        t = 0;
        swapped = burst = false;
    }

    /** Stops it at once (restarting a level). */
    public void cancel() { t = -1; }

    public boolean active() { return t >= 0; }
    public double time() { return t; }
    /** The form it is turning into. */
    public int target() { return target; }

    /** Advances the clock; returns {@link #SWAPPED}, {@link #BURST_NOW} and / or {@link #DONE} as they happen. */
    public int update(double dt) {
        if (t < 0) return 0;
        t += dt;
        int events = 0;
        if (!swapped && t >= SWAP) { swapped = true; events |= SWAPPED; }
        if (!burst && t >= BURST) { burst = true; events |= BURST_NOW; }
        if (t >= TIME) { t = -1; events |= DONE; }
        return events;
    }

    /** 0..1: sags during the break, rises back up while it reforms. */
    public double sag() {
        if (t < 0) return 0;
        if (t < BREAK) return ease(t / BREAK);
        return 1 - ease((t - BREAK) / (BURST - BREAK));
    }

    /** 0..1: how hot it glows while reforming (peaks as the new form takes shape). */
    public double glow() {
        if (t < 0) return 0;
        return ease((t - BREAK) / (SWAP - BREAK)) * (1 - ease((t - BURST) / 0.35));
    }

    /** 0..1: arms up, mouth open, during the roar after the burst. */
    public double roar() {
        if (t < BURST) return 0;
        double r = (t - BURST) / (TIME - BURST);
        return ease(r / 0.15) * (1 - ease((r - 0.85) / 0.15));
    }

    public boolean breaking() { return t >= 0 && t < BREAK; }
    public boolean reforming() { return t >= BREAK && t < BURST; }
    public boolean roaring() { return t >= BURST; }

    /** Horizontal jitter in px: trembles harder as it reforms, shakes while it roars. */
    public double shake(double clock) {
        if (t < 0) return 0;
        double amt = t < BREAK ? 1.2 * (1 - 0.5 * sag()) : t < BURST ? 0.4 + 1.2 * (1 - sag()) : 0.9 * roar();
        return Math.sin(clock * 70) * amt;
    }

    /** Glow amount with a quick flicker, as used by {@link #tint} and {@link #tinted}. */
    private double tintAmount(double clock) {
        return glow() * (0.7 + 0.15 * Math.sin(clock * 18));
    }

    /** Heats a procedural sprite toward {@code hot} (white-hot at the peak). */
    public void tint(PixelCanvas c, int hot, double clock) {
        double g = glow();
        if (g <= 0) return;
        c.tint(hot, tintAmount(clock));
        if (g > 0.8) c.tint(0xFFF6E0, (g - 0.8) / 0.2 * 0.35);
    }

    /** A heated copy of a cached frame (or the frame itself when it is not glowing). */
    public BufferedImage tinted(BufferedImage src, int hot, double clock) {
        double g = glow();
        if (g <= 0) return src;
        BufferedImage out = SpriteSheet.tint(src, (hot >> 16) & 0xFF, (hot >> 8) & 0xFF, hot & 0xFF, tintAmount(clock));
        if (g > 0.8) out = SpriteSheet.tint(out, 0xFF, 0xF6, 0xE0, (g - 0.8) / 0.2 * 0.35);
        return out;
    }

    /**
     * Debris spiralling in to (cx, cy) while it reforms, over a pulsing ring of heat at its feet
     * (ground y {@code gy}); {@code radius} is how far out the pieces start.
     */
    public void drawVortex(Graphics2D g, double cx, double cy, double gy, double radius, int[] colors, int hot, double clock) {
        if (t < BREAK * 0.6 || t > BURST) return;
        double k = Math.max(0, Math.min(1, (t - BREAK * 0.6) / (BURST - BREAK * 0.6)));
        Graphics2D gg = (Graphics2D) g.create();
        gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int rr = (int) Math.round(radius * (0.3 + 0.4 * k) + Math.sin(clock * 20) * 1.5);
        gg.setColor(withAlpha(hot, (int) (60 + 90 * k)));
        gg.setStroke(new BasicStroke(1.2f));
        gg.drawOval((int) Math.round(cx - rr), (int) Math.round(gy - rr * 0.32), rr * 2, (int) Math.round(rr * 0.64));
        gg.dispose();
        for (int i = 0; i < 14; i++) {
            double start = radius * (0.75 + (i * 37 % 23) / 46.0);
            double r = start * (1 - ease(Math.min(1, k * 1.15 + (i % 3) * 0.05)));
            if (r < 2) continue;
            double a = i * 2.39 + clock * (3 + 6 * k);
            int sx = (int) Math.round(cx + Math.cos(a) * r), sy = (int) Math.round(cy + Math.sin(a) * r * 0.45);
            int size = i % 4 == 0 ? 3 : 2;
            g.setColor(new Color(0x14100C));
            g.fillRect(sx - 1, sy - 1, size + 1, size + 1);
            g.setColor(new Color(colors[i % colors.length]));
            g.fillRect(sx, sy, size - 1, size - 1);
            if (k > 0.5) {                                   // heating up as it nears the core
                g.setColor(withAlpha(hot, (int) (200 * (k - 0.5) * 2)));
                g.fillRect(sx, sy, size - 1, size - 1);
            }
        }
    }

    /** The shockwave ring spreading from its feet just after the burst. */
    public void drawShockwave(Graphics2D g, double cx, double gy, double radius) {
        if (t < BURST || t > BURST + RING_SECONDS) return;
        Graphics2D gg = (Graphics2D) g.create();
        gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double age = t - BURST;
        for (int i = 0; i < 3; i++) {
            double k = Math.min(1, age / RING_SECONDS * (1 - i * 0.18));
            int r = (int) (radius * (1 - Math.pow(1 - k, 3)));
            gg.setStroke(new BasicStroke(2f - i * 0.5f));
            gg.setColor(new Color(255, 245, 210, (int) (220 * (1 - k))));
            gg.drawOval((int) Math.round(cx - r), (int) Math.round(gy - r / 2.0), r * 2, r);
        }
        gg.dispose();
    }

    private static Color withAlpha(int rgb, int a) {
        return new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, Math.max(0, Math.min(255, a)));
    }

    private static double ease(double v) {
        double x = Math.max(0, Math.min(1, v));
        return x * x * (3 - 2 * x);
    }
}
