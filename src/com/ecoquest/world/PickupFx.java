package com.ecoquest.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * World-space effects for handling litter: an item hopping from the ground into the player's bag,
 * an item tossed in an arc into a bin, sparkle bursts and little coins rising. Purely visual: the
 * game rules (bag, money, score) are applied before an effect starts.
 */
final class PickupFx {
    private static final double PICKUP_SECONDS = 0.3, TOSS_SECONDS = 0.34, COIN_SECONDS = 0.8;
    private static final double GRAVITY = 110;

    /** One item flying either into the player's bag ({@code bin == null}) or into a bin. */
    private static final class Flight {
        final Garbage item;
        final double startX, startY, groundStartY, arc, duration, spin;
        final Player player;
        final TrashBin bin;
        double t;

        Flight(Garbage item, double startX, double startY, double groundStartY, Player player, TrashBin bin,
               double duration, double arc, double spin) {
            this.item = item;
            this.startX = startX;
            this.startY = startY;
            this.groundStartY = groundStartY;
            this.player = player;
            this.bin = bin;
            this.duration = duration;
            this.arc = arc;
            this.spin = spin;
        }

        double targetX() { return bin != null ? bin.mouthX() : player.centerX(); }
        double targetY() { return bin != null ? bin.mouthY() - 1 : player.getY() + 6; }
        double groundTargetY() { return bin != null ? bin.getY() + 14 : player.getY() + Player.H - 1; }
    }

    private static final class Spark {
        double x, y, vx, vy, life;
        final double maxLife;
        final int rgb;
        final boolean star;

        Spark(double x, double y, double vx, double vy, double life, int rgb, boolean star) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.life = this.maxLife = life;
            this.rgb = rgb;
            this.star = star;
        }
    }

    private static final class Coin {
        final double x, y;
        double t;

        Coin(double x, double y) { this.x = x; this.y = y; }
    }

    private final List<Flight> flights = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final List<Coin> coins = new ArrayList<>();
    private final Random rng = new Random();

    void clear() {
        flights.clear();
        sparks.clear();
        coins.clear();
    }

    /** The item jumps from where it lay into the player's bag; a coin rises only if the pickup paid one. */
    void pickup(Garbage item, Player player, boolean paid) {
        double spin = (rng.nextBoolean() ? 1 : -1) * Math.PI * (1 + rng.nextDouble());
        flights.add(new Flight(item, item.centerX(), item.centerY(), item.getY() + Garbage.SIZE, player, null,
                PICKUP_SECONDS, 10, spin));
        burst(item.centerX(), item.centerY(), item.getType().getColor(), 6, 32, false);
        burst(item.centerX(), item.centerY(), 0xFFFFFF, 3, 24, true);
        if (paid) coins.add(new Coin(item.centerX(), item.getY() - 2));
    }

    /** The item is tossed from the player into a bin; the bin opens and catches it. */
    void toss(Garbage item, Player player, TrashBin bin) {
        bin.expectDeposit();
        double spin = (bin.mouthX() < player.centerX() ? -1 : 1) * Math.PI * 2;
        flights.add(new Flight(item, player.centerX(), player.getY() + 5, player.getY() + Player.H - 1, null, bin,
                TOSS_SECONDS, 16, spin));
    }

    /** Wrong bin: a red puff from the bin's mouth. */
    void reject(TrashBin bin) {
        bin.reject();
        burst(bin.mouthX(), bin.mouthY(), 0xE04848, 8, 40, false);
        burst(bin.mouthX(), bin.mouthY(), 0x3A3A3A, 4, 26, false);
    }

    private void burst(double x, double y, int rgb, int count, double speed, boolean star) {
        for (int i = 0; i < count; i++) {
            double a = -Math.PI / 2 + (rng.nextDouble() - 0.5) * Math.PI * 1.4;   // mostly upward
            double v = speed * (0.5 + rng.nextDouble() * 0.7);
            sparks.add(new Spark(x, y, Math.cos(a) * v, Math.sin(a) * v, 0.35 + rng.nextDouble() * 0.3, rgb, star));
        }
    }

    void update(double dt) {
        for (Iterator<Flight> it = flights.iterator(); it.hasNext(); ) {
            Flight f = it.next();
            f.t += dt;
            if (f.t < f.duration) continue;
            it.remove();
            if (f.bin != null) {          // landed in the bin
                f.bin.onDeposit();
                int c = f.bin.getType().getColor();
                burst(f.bin.mouthX(), f.bin.mouthY(), c, 9, 46, false);
                burst(f.bin.mouthX(), f.bin.mouthY(), 0xFFF4B0, 5, 38, true);
                coins.add(new Coin(f.bin.mouthX(), f.bin.getY() - 6));
            } else {                      // landed in the bag
                burst(f.targetX(), f.targetY(), 0xFFFFFF, 3, 18, true);
            }
        }
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.life -= dt;
            if (s.life <= 0) { it.remove(); continue; }
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.vy += GRAVITY * dt;
            s.vx *= 1 - 2.5 * dt;
        }
        for (Iterator<Coin> it = coins.iterator(); it.hasNext(); ) {
            Coin c = it.next();
            c.t += dt;
            if (c.t >= COIN_SECONDS) it.remove();
        }
    }

    void draw(Graphics2D g) {
        for (Flight f : flights) drawFlight(g, f);
        for (Spark s : sparks) {
            int alpha = (int) (255 * Math.min(1, s.life / s.maxLife * 1.6));
            g.setColor(new Color((s.rgb >> 16) & 255, (s.rgb >> 8) & 255, s.rgb & 255, alpha));
            int px = (int) Math.round(s.x), py = (int) Math.round(s.y);
            if (s.star && s.life > s.maxLife * 0.4) {
                g.fillRect(px - 1, py, 3, 1);
                g.fillRect(px, py - 1, 1, 3);
            } else {
                g.fillRect(px, py, 1, 1);
            }
        }
        for (Coin c : coins) drawCoin(g, c);
    }

    private static double easeOut(double k) { return 1 - (1 - k) * (1 - k); }

    private void drawFlight(Graphics2D g, Flight f) {
        double k = Math.min(1, f.t / f.duration);
        double e = f.bin != null ? k : easeOut(k);
        double px = f.startX + (f.targetX() - f.startX) * e;
        double py = f.startY + (f.targetY() - f.startY) * e - Math.sin(k * Math.PI) * f.arc;
        double groundY = f.groundStartY + (f.groundTargetY() - f.groundStartY) * e;

        // shadow on the ground under the flying item
        double height = groundY - py;
        int sw = Math.max(2, 6 - (int) (height / 6));
        g.setColor(new Color(0, 0, 0, Math.max(25, 70 - (int) height * 2)));
        g.fillOval((int) Math.round(px - sw / 2.0), (int) Math.round(groundY - 1), sw, 2);

        double scale = f.bin != null ? 1 - 0.3 * k : 1 - 0.6 * k;
        int size = Math.max(2, (int) Math.round(Garbage.SIZE * scale));
        Graphics2D ig = (Graphics2D) g.create();
        ig.translate(px, py);
        ig.rotate(f.spin * k);
        f.item.drawIcon(ig, -size / 2, -size / 2, size);
        ig.dispose();
    }

    /** A little gold coin floating up and fading: the litter's reward. */
    private void drawCoin(Graphics2D g, Coin c) {
        double k = c.t / COIN_SECONDS;
        int alpha = (int) (255 * Math.min(1, (1 - k) * 2.2));
        int x = (int) Math.round(c.x) - 2, y = (int) Math.round(c.y - easeOut(k) * 12);
        boolean edgeOn = ((int) (c.t * 10)) % 4 == 2;   // the coin spins
        g.setColor(new Color(0x1E, 0x1A, 0x17, alpha));
        if (edgeOn) g.fillRect(x + 1, y - 1, 3, 6);
        else g.fillRect(x - 1, y - 1, 6, 6);
        g.setColor(new Color(0xF2, 0xC2, 0x30, alpha));
        if (edgeOn) g.fillRect(x + 2, y, 1, 4);
        else g.fillRect(x, y, 4, 4);
        if (!edgeOn) {
            g.setColor(new Color(0xFF, 0xF0, 0xA0, alpha));
            g.fillRect(x, y, 2, 1);
            g.fillRect(x, y, 1, 2);
            g.setColor(new Color(0xB8, 0x86, 0x18, alpha));
            g.fillRect(x + 2, y + 1, 1, 2);
        }
    }
}
