package com.ecoquest.levels.market;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import com.ecoquest.world.Entity;
import com.ecoquest.world.Garbage;
import com.ecoquest.world.GarbageType;
import com.ecoquest.world.Level;
import com.ecoquest.world.PixelCanvas;
import com.ecoquest.world.Player;
import com.ecoquest.world.TrashBin;
import com.ecoquest.world.boss.BossCore;
import com.ecoquest.world.boss.BossEvolution;
import com.ecoquest.world.boss.BossParticles;
import com.ecoquest.world.boss.TrashBoss;
import com.ecoquest.world.props.Car;
import com.ecoquest.world.props.LampPost;
import com.ecoquest.world.props.Puddle;
import com.ecoquest.world.props.RottenPile;
import com.ecoquest.world.props.StaticBlock;
import com.ecoquest.world.props.Tree;
import static com.ecoquest.world.Config.*;

/**
 * A can soldier summoned by the Waste King: a crushed soda can with a bottle-cap helmet and a
 * toothpick spear, waddling after the player (1 HP on contact). After a while it falls apart
 * into a piece of litter.
 */
final class CanSoldier extends Entity {
    private static final double LIFE = 10.0, POP = 0.3, COLLAPSE = 0.35;
    private final PixelCanvas sprite = new PixelCanvas(16, 18);
    private final int body, bodyHi, bodyDk;
    private final double speed;
    /** Feet position. */
    double fx, fy;
    private double age, walk;
    private int facing = 1;
    private boolean collapsed, collapseReported, poofed;

    CanSoldier(double fx, double fy, int variant, double speed) {
        super(fx - 4, fy - 12, 8, 12);
        this.fx = fx;
        this.fy = fy;
        this.speed = speed;
        int[][] cols = {{0xCF3B30, 0xF27E6E, 0x8E2018}, {0x3B7FD0, 0x7EB2EE, 0x24508A}, {0x3E9A4A, 0x7CC88A, 0x22602A}};
        int[] c = cols[Math.floorMod(variant, cols.length)];
        body = c[0];
        bodyHi = c[1];
        bodyDk = c[2];
    }

    boolean dangerous() { return !poofed && age >= POP && age < LIFE; }
    boolean collapsedNow() {
        if (collapsed && !collapseReported && !poofed) { collapseReported = true; return true; }
        return false;
    }
    boolean finished() { return poofed ? age >= 0.3 : age >= LIFE + COLLAPSE; }
    /** The king fell: it just vanishes in a puff (no litter). */
    void poof() { if (!poofed) { poofed = true; age = 0; } }

    void update(double dt, Player player, Level level) {
        age += dt;
        if (poofed) return;
        if (age >= LIFE) { collapsed = true; return; }
        if (age < POP) return;
        double tx = player.centerX(), ty = player.getY() + Player.H - 3;
        double dx = tx - fx, dy = ty - fy, d = Math.hypot(dx, dy);
        if (d < 2) return;
        double step = speed * dt;
        double mx = dx / d * step, my = dy / d * step;
        if (!level.isBlocked(new Rectangle2D.Double(fx + mx - 3, fy - 3, 6, 3))) fx += mx;
        if (!level.isBlocked(new Rectangle2D.Double(fx - 3, fy + my - 3, 6, 3))) fy += my;
        if (Math.abs(mx) > 0.02) facing = mx > 0 ? 1 : -1;
        walk += step / 5;
        x = fx - 4;
        y = fy - 12;
    }

    @Override public int sortY() { return (int) Math.round(fy); }

    @Override public void draw(Graphics2D g) {
        if (poofed) {
            double k = Math.min(1, age / 0.3);
            g.setColor(new Color(240, 236, 228, (int) (200 * (1 - k))));
            int r = (int) (3 + 6 * k);
            g.fillOval((int) fx - r, (int) fy - 6 - r, r * 2, r * 2);
            return;
        }
        double pop = PixelCanvas.easeOutBack(age / POP);
        double squash = age >= LIFE ? 1 - PixelCanvas.ease((age - LIFE) / COLLAPSE) : 1;
        paint();
        int w = sprite.w, h = (int) Math.max(1, Math.round(sprite.h * pop * squash));
        g.setColor(new Color(0, 0, 0, 60));
        g.fillOval((int) Math.round(fx - 4), (int) Math.round(fy - 1), 8, 3);
        int left = (int) Math.round(fx - (facing > 0 ? 7 : -8));
        g.drawImage(sprite.image(), left, (int) Math.round(fy - h + 1), facing * w, h, null);
    }

    private void paint() {
        PixelCanvas c = sprite;
        c.clear();
        double bob = Math.abs(Math.sin(walk * Math.PI)) * 1;
        double base = 16, top = 5 - bob;
        // legs
        double lA = Math.sin(walk * Math.PI) * 1.5;
        c.line(6, base - 3, 6 + lA, base, 0x2A2A2A);
        c.line(9, base - 3, 9 - lA, base, 0x2A2A2A);
        // crushed can body
        for (int yy = (int) top + 2; yy <= base - 3; yy++) {
            double k = (yy - top) / (base - top);
            int inset = (k > 0.35 && k < 0.6) ? 1 : 0;          // the crushed waist
            for (int xx = 4 + inset; xx <= 11 - inset; xx++) {
                int col = xx <= 5 + inset ? bodyHi : xx >= 10 - inset ? bodyDk : body;
                c.set(xx, yy, col);
            }
        }
        c.line(5, top + 2, 10, top + 2, 0xD6D6DA);               // silver rim
        c.set(8, top + 7, 0xF4F4F4);                             // label stripe
        c.set(9, top + 7, 0xF4F4F4);
        // bottle-cap helmet
        c.oval(7.5, top + 1, 3.6, 1.6, 0xF2C230);
        c.set(6, top, 0xFFF0A0);
        // eyes
        c.set(6, top + 4, 0xFFFFFF);
        c.set(9, top + 4, 0xFFFFFF);
        c.set(7, top + 4, 0x111111);
        c.set(10, top + 4, 0x111111);
        // toothpick spear
        double sp = Math.sin(walk * Math.PI * 2) * 0.6;
        c.line(12, top + 9, 13.5, top - 2 + sp, 0xD9B070);
        c.set(13.5, top - 3 + sp, 0xEEEEEE);
        c.set(11, top + 8, 0xF4D266);                            // tiny glove
        c.outline(0x150E14);
    }
}
