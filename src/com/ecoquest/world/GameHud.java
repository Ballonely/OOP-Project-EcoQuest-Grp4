package com.ecoquest.world;

import com.ecoquest.world.boss.TrashBoss;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

/**
 * The in-level heads-up display and the trash guide overlay. It only draws: every value comes
 * from the {@link GamePanel} through its package-private, read-only queries, so the game rules
 * stay in GamePanel and the layout stays here.
 */
final class GameHud {

    private static final int HUD_MARGIN = 12, CHIP_H = 30, LEVEL_BANNER_SECONDS = 4;
    /** HUD text size: 1.5x the pixel font, so the text stays small but crisp. */
    private static final double TXT = 1.5;

    private final GamePanel game;
    /** The menu button's screen rectangle, laid out each frame; GamePanel tests clicks against it. */
    private final Rectangle menuButton = new Rectangle();
    /** Bottom of the top-left stat chips, so the developer guide can sit under them. */
    private int statsBottom = 70;

    /**
     * The HUD groups along the screen edges. The map fills the whole window, so a group turns
     * half see-through while litter lies under it (with a ring marking each piece) and almost
     * clear while the player is under or next to it.
     */
    private enum Zone { TOP_LEFT, TOP_CENTER, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }
    /** Opacity of a group while the player is under it. */
    private static final float FADED = 0.22f;
    /** Opacity of a group while litter lies under it: the litter shows through, the text stays readable. */
    private static final float OVER_LITTER = 0.55f;
    /** Below this opacity a group no longer hides litter, so its rings are skipped. */
    private static final float SOLID = 0.4f;
    /** How far around the player (screen pixels) a group starts to fade. */
    private static final int FADE_REACH = 18;
    private final Rectangle[] zoneBounds = new Rectangle[Zone.values().length];   // last frame's footprint
    private final float[] zoneAlpha = new float[Zone.values().length];
    private Rectangle drawingBounds;     // footprint of the group being drawn now
    private long lastFadeNanos;
    /** Right edge of the bag (and its potion pouch is on the left), so the key hints can wrap clear of it. */
    private int hotbarRight;

    GameHud(GamePanel game) {
        this.game = game;
        java.util.Arrays.fill(zoneAlpha, 1f);
    }

    Rectangle menuButton() {
        return menuButton;
    }

    int statsBottom() {
        return statsBottom;
    }

    private void drawTrashBossBar(Graphics2D g, int W, int py) {
        TrashBoss boss = game.trashBoss();
        if (boss == null || boss.isGone()) return;
        boolean waves = game.isWaveBossLevel();
        int pw = Math.min(waves ? 360 : 300, W - 40), px = (W - pw) / 2;
        chip(g, px, py, pw, 50);
        g.setFont(new Font(Font.DIALOG, Font.BOLD, 14));
        g.setColor(new Color(255, 112, 103));
        g.drawString(boss.bossName(), px + 14, py + 20);
        String phase = boss.isDying() ? "DEFEATED" : boss.isEmerging() ? "AWAKENING" : "PHASE " + boss.getPhase();
        if (waves) phase = "WAVE " + game.trashWave() + "/" + game.level().trashBossWaves() + "  " + phase;
        g.setColor(boss.getPhase() == 3 && !boss.isDying() ? new Color(255, 80, 70) : new Color(230, 230, 230));
        g.setFont(new Font(Font.DIALOG, Font.BOLD, 12));
        g.drawString(phase, px + pw - 14 - g.getFontMetrics().stringWidth(phase), py + 20);

        // health bar: HP = trash left, drawn against the most it has had this fight
        int hp = boss.getHp(), peak = Math.max(1, boss.getPeakHp());
        int barX = px + 14, barY = py + 28, barW = pw - 28;
        g.setColor(new Color(55, 40, 40));
        g.fillRect(barX, barY, barW, 12);
        boolean hitFlash = boss.getHitFlash() > 0 && ((int) (boss.getHitFlash() * 20)) % 2 == 0;
        boolean healFlash = boss.getHealFlash() > 0 && ((int) (boss.getHealFlash() * 20)) % 2 == 0;
        g.setColor(hitFlash ? Color.WHITE : healFlash ? new Color(255, 120, 90)
                : boss.getPhase() == 3 ? new Color(220, 60, 50)
                : boss.getPhase() == 2 ? new Color(230, 150, 50) : new Color(120, 200, 80));
        g.fillRect(barX, barY, barW * Math.min(hp, peak) / peak, 12);
        g.setFont(new Font(Font.DIALOG, Font.BOLD, 11));
        String label = "HP " + hp + "  (trash left)";
        g.setColor(new Color(0, 0, 0, 160));
        g.drawString(label, barX + (barW - g.getFontMetrics().stringWidth(label)) / 2 + 1, barY + 11);
        g.setColor(Color.WHITE);
        g.drawString(label, barX + (barW - g.getFontMetrics().stringWidth(label)) / 2, barY + 10);
    }


    /**
     * The trash guide: every kind of litter in this level, in four columns by bin, each with its
     * sprite and name. Opens on a level's first start and with G; any key or click closes it.
     */
    void drawTrashGuide(Graphics2D g, int W, int H) {
        Graphics2D c = (Graphics2D) g.create();
        c.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        c.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        c.setColor(new Color(6, 10, 18, 170));
        c.fillRect(0, 0, W, H);

        GarbageType[] types = GarbageType.values();
        List<List<Garbage>> columns = new ArrayList<>();
        int rows = 0;
        for (GarbageType type : types) {
            List<Garbage> col = new ArrayList<>();
            for (Garbage item : game.guideItems()) if (item.getType() == type) col.add(item);
            columns.add(col);
            rows = Math.max(rows, col.size());
        }

        final int icon = 22, rowH = 28, gap = 14, pad = 26;
        int panelW = Math.min(W - 40, 1240), colW = (panelW - pad * 2 - gap * (types.length - 1)) / types.length;
        // names use the HUD size, or the 1x font if the longest one would not fit its column (half sizes round to 1.5)
        double scale = TXT;
        for (Garbage item : game.guideItems())
            if (HudArt.width(guideName(item), TXT, HudArt.WHITE) > colW - icon - 18) scale = 1;
        int headerH = 34, top = 74, footer = 46;
        int panelH = top + headerH + 10 + rows * rowH + footer;
        int px = (W - panelW) / 2, py = Math.max(10, (H - panelH) / 2);
        HudArt.plate(c, px, py, panelW, panelH, false);

        String title = "Trash Guide";
        HudArt.text(c, title, px + (panelW - HudArt.width(title, 3, HudArt.TITLE)) / 2, py + 16, 3, HudArt.TITLE);
        String sub = game.level().getName() + "  -  the litter you will find here, and the bin it goes in";
        HudArt.text(c, sub, px + (panelW - HudArt.width(sub, TXT, HudArt.LIGHT)) / 2, py + 50, TXT, HudArt.LIGHT);

        for (int i = 0; i < types.length; i++) {
            int cx = px + pad + i * (colW + gap), cy = py + top;
            Color bin = new Color(types[i].getColor());
            c.setColor(new Color(10, 16, 26));
            c.fillRect(cx + 2, cy + 2, colW, headerH);
            c.setColor(bin);
            c.fillRect(cx, cy, colW, headerH);
            c.setColor(new Color(255, 255, 255, 60));
            c.fillRect(cx + 3, cy + 3, colW - 6, 4);
            String label = types[i].getLabel() + " (" + columns.get(i).size() + ")";
            HudArt.text(c, label, cx + (colW - HudArt.width(label, TXT, HudArt.WHITE)) / 2,
                    cy + (headerH - HudArt.textH(TXT)) / 2 + 1, TXT, HudArt.WHITE);

            int ry = cy + headerH + 10;
            for (Garbage item : columns.get(i)) {
                c.setColor(new Color(bin.getRed(), bin.getGreen(), bin.getBlue(), 40));
                c.fillRect(cx, ry, colW, rowH - 4);
                item.drawIcon(c, cx + 6, ry + (rowH - 4 - icon) / 2, icon);
                HudArt.text(c, guideName(item), cx + icon + 14, ry + (rowH - 4 - HudArt.textH(scale)) / 2,
                        scale, HudArt.WHITE);
                ry += rowH;
            }
        }

        int fy = py + panelH - footer + 14, fx = px + pad;
        fx += HudArt.key(c, "G", fx, fy, TXT) + 6;
        HudArt.text(c, "Open this guide any time", fx, fy + 4, TXT, HudArt.DIM);
        String go = "Press E or click to continue";
        HudArt.text(c, go, px + panelW - pad - HudArt.width(go, TXT, HudArt.GOLD_TEXT), fy + 4, TXT, HudArt.GOLD_TEXT);
        c.dispose();
    }

    /** "banana peel" -> "Banana peel". */
    private static String guideName(Garbage item) {
        String name = item.getItemName();
        return name.isEmpty() ? name : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** A HUD plate (pixel style, same as the main menu). */
    static void panel(Graphics2D g, int x, int y, int w, int h) {
        HudArt.plate(g, x, y, w, h, false);
    }


    /**
     * The HUD is split into small chips along the edges so the middle of the map stays clear:
     * lives and coins top-left, cleanliness top-centre, litter count and the menu button top-right,
     * the bag bottom-centre, key hints bottom-right.
     */
    void draw(Graphics2D g, int W, int H) {
        Graphics2D hud = (Graphics2D) g.create();
        hud.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        updateFades(W, H);
        Graphics2D z = beginZone(hud, Zone.TOP_LEFT);
        statsBottom = drawLivesAndCoins(z);
        endZone(z, Zone.TOP_LEFT);
        z = beginZone(hud, Zone.TOP_RIGHT);
        drawTopRight(z, W);
        endZone(z, Zone.TOP_RIGHT);
        z = beginZone(hud, Zone.TOP_CENTER);
        int centerBottom = drawTopCenter(z, W);
        endZone(z, Zone.TOP_CENTER);
        z = beginZone(hud, Zone.BOTTOM_CENTER);
        int hotbarTop = drawHotbar(z, W, H);
        endZone(z, Zone.BOTTOM_CENTER);
        z = beginZone(hud, Zone.BOTTOM_LEFT);
        drawStatusPill(z, H);
        endZone(z, Zone.BOTTOM_LEFT);
        z = beginZone(hud, Zone.BOTTOM_RIGHT);
        drawKeyHints(z, W, H);
        endZone(z, Zone.BOTTOM_RIGHT);
        drawHiddenLitter(hud, W, H);
        game.drawDevGuide(hud);

        if (game.nearBin() != null && !game.player().bagEmpty())
            drawActionHint(hud, "P", "Throw " + game.player().getBag().get(game.player().getSelectedIndex()).getItemName()
                    + " in " + game.nearBin().getType().getLabel() + "  (or right click)", W, hotbarTop - 34);
        else if (game.nearGarbage() != null)
            drawActionHint(hud, "O", "Pick up " + game.nearGarbage().getItemName() + "  (or left click)", W, hotbarTop - 34);

        int toastY = centerBottom + 8;
        if (game.stageTime() < LEVEL_BANNER_SECONDS && !game.introPlaying()) toastY = drawLevelBanner(hud, W, toastY) + 8;
        if (game.toastTime() > 0) drawToast(hud, game.toast(), W, toastY);
        hud.dispose();
    }

    // ------------------------------------------------------------------ see-through edges

    /**
     * Eases each group toward its opacity: {@link #FADED} while the player overlaps it,
     * {@link #OVER_LITTER} while litter lies under it, otherwise solid.
     */
    private void updateFades(int W, int H) {
        long now = System.nanoTime();
        double dt = lastFadeNanos == 0 ? 0 : Math.min(0.1, (now - lastFadeNanos) / 1e9);
        lastFadeNanos = now;
        Rectangle player = toScreen(game.player(), W, H);
        player.grow(FADE_REACH, FADE_REACH);
        boolean[] litterUnder = new boolean[Zone.values().length];
        for (Garbage item : game.level().getGarbage()) {
            Rectangle r = toScreen(item, W, H);
            for (Zone zone : Zone.values()) {
                Rectangle b = zoneBounds[zone.ordinal()];
                if (b != null && b.intersects(r)) litterUnder[zone.ordinal()] = true;
            }
        }
        for (Zone zone : Zone.values()) {
            Rectangle b = zoneBounds[zone.ordinal()];
            float target = b != null && b.intersects(player) ? FADED : litterUnder[zone.ordinal()] ? OVER_LITTER : 1f;
            float a = zoneAlpha[zone.ordinal()];
            zoneAlpha[zone.ordinal()] = (float) (a + (target - a) * Math.min(1, dt * 12));
        }
    }

    private Graphics2D beginZone(Graphics2D g, Zone zone) {
        drawingBounds = null;
        Graphics2D z = (Graphics2D) g.create();
        z.setComposite(AlphaComposite.SrcOver.derive(zoneAlpha[zone.ordinal()]));
        return z;
    }

    private void endZone(Graphics2D z, Zone zone) {
        zoneBounds[zone.ordinal()] = drawingBounds;
        z.dispose();
    }

    /** Adds a rectangle to the footprint of the group being drawn. */
    private void mark(int x, int y, int w, int h) {
        Rectangle r = new Rectangle(x, y, w, h);
        if (drawingBounds == null) drawingBounds = r;
        else drawingBounds.add(r);
    }

    /** A HUD plate that belongs to the group being drawn. */
    private void chip(Graphics2D g, int x, int y, int w, int h) {
        mark(x, y, w, h);
        panel(g, x, y, w, h);
    }

    private static Rectangle toScreen(Entity e, int W, int H) {
        int x = (int) Math.floor(e.getX() * W / Config.WORLD_W), y = (int) Math.floor(e.getY() * H / Config.WORLD_H);
        int w = (int) Math.ceil(e.getWidth() * (double) W / Config.WORLD_W);
        int h = (int) Math.ceil(e.getHeight() * (double) H / Config.WORLD_H);
        return new Rectangle(x, y, w, h);
    }

    /** Litter under a HUD group: a pulsing ring around it, drawn over the HUD so it is easy to spot. */
    private void drawHiddenLitter(Graphics2D g, int W, int H) {
        float pulse = (float) (0.5 + 0.5 * Math.sin(game.stageTime() * 6));
        g.setStroke(new BasicStroke(2));
        for (Garbage item : game.level().getGarbage()) {
            Rectangle r = toScreen(item, W, H);
            if (!underSolidZone(r)) continue;
            int cx = r.x + r.width / 2, cy = r.y + r.height / 2;
            int ring = Math.max(10, Math.max(r.width, r.height) / 2 + 4) + Math.round(pulse * 2);
            g.setColor(new Color(10, 16, 26, 150));
            g.drawOval(cx - ring - 1, cy - ring - 1, ring * 2 + 2, ring * 2 + 2);
            g.setColor(new Color(255, 225, 90, (int) (150 + 100 * pulse)));
            g.drawOval(cx - ring, cy - ring, ring * 2, ring * 2);
        }
        g.setStroke(new BasicStroke(1));
    }

    private boolean underSolidZone(Rectangle r) {
        for (Zone zone : Zone.values()) {
            Rectangle b = zoneBounds[zone.ordinal()];
            if (b != null && zoneAlpha[zone.ordinal()] > SOLID && b.intersects(r)) return true;
        }
        return false;
    }

    /** Top-left: coin and score chips, with the lives chip under them. Returns the bottom. */
    private int drawLivesAndCoins(Graphics2D g) {
        int x = HUD_MARGIN, y = HUD_MARGIN;
        String money = String.valueOf(game.player().getMoney());
        int mw = 34 + HudArt.width(money, TXT, HudArt.GOLD_TEXT);
        chip(g, x, y, mw, 26);
        HudArt.coin(g, x + 9, y + 7, 2);
        HudArt.text(g, money, x + 24, y + 8, TXT, HudArt.GOLD_TEXT);

        String score = String.valueOf(game.player().getScore());
        int sx = x + mw + 6, sw = 34 + HudArt.width(score, TXT, HudArt.WHITE);
        chip(g, sx, y, sw, 26);
        HudArt.star(g, sx + 9, y + 8, 2);
        HudArt.text(g, score, sx + 24, y + 8, TXT, HudArt.WHITE);

        int row = y + 26 + 6, hearts = game.player().getMaxHealth();
        int w = 14 + hearts * 18 - 4;
        chip(g, x, row, w, 26);
        for (int i = 0; i < hearts; i++) HudArt.heart(g, x + 7 + i * 18, row + 6, 2, i < game.player().getHealth());
        return drawStamina(g, x, row + 26 + 6);
    }

    /** Stamina bar under the lives chip: drains while running (Shift), red while exhausted. */
    private int drawStamina(Graphics2D g, int x, int y) {
        String label = "Run";
        int lw = HudArt.width(label, TXT, HudArt.WHITE);
        // the bar grows a little with the water bottle upgrade, so the extra stamina shows
        int barW = (int) Math.round(45 + 45 * game.player().getMaxStamina() / Player.BASE_STAMINA);   // 90 px at base
        int w = 12 + lw + 8 + barW + 10;
        chip(g, x, y, w, 22);
        HudArt.text(g, label, x + 10, y + 7, TXT, game.player().isExhausted() ? HudArt.RED_TEXT : HudArt.WHITE);
        int bx = x + 10 + lw + 8, by = y + 6;
        g.setColor(new Color(10, 16, 26));
        g.fillRect(bx, by, barW, 10);
        double share = game.player().getStamina() / game.player().getMaxStamina();
        int fill = (int) Math.round((barW - 4) * share);
        if (fill > 0) {
            boolean low = game.player().isExhausted();
            g.setColor(low ? new Color(200, 70, 60) : game.player().isRunning() ? new Color(240, 196, 60) : new Color(70, 170, 220));
            g.fillRect(bx + 2, by + 2, fill, 6);
            g.setColor(low ? new Color(250, 140, 120) : game.player().isRunning() ? new Color(255, 236, 140) : new Color(160, 220, 250));
            g.fillRect(bx + 2, by + 2, fill, 2);
        }
        return y + 22;
    }

    /** Top-right: the menu button, the litter count, and the timer / scanner chips under it. */
    private void drawTopRight(Graphics2D g, int W) {
        int size = 34, bx = W - HUD_MARGIN - size, by = HUD_MARGIN;
        menuButton.setBounds(bx, by, size, size);
        mark(bx, by, size, size);
        boolean hover = game.lastInput() != null && menuButton.contains(game.lastInput().getMouseX(), game.lastInput().getMouseY());
        HudArt.plate(g, bx, by, size, size, hover);
        for (int i = 0; i < 3; i++) {
            g.setColor(new Color(10, 16, 26));
            g.fillRect(bx + 9, by + 10 + i * 6 + 1, 16, 3);
            g.setColor(hover ? new Color(255, 255, 240) : new Color(226, 232, 240));
            g.fillRect(bx + 9, by + 10 + i * 6, 16, 3);
        }

        boolean bossActive = game.tideFightActive();
        String value = bossActive ? String.valueOf(game.tideWaveRemaining())
                : game.level().sortTarget() > 0 ? game.level().getSortedCorrect() + "/" + game.level().sortTarget()
                : String.valueOf(game.level().garbageLeft());
        String label = game.level().sortTarget() > 0 && !bossActive ? "Sorted" : "Litter";   // boss waves count litter too
        int vw = HudArt.width(value, 2, HudArt.WHITE), lw = HudArt.width(label, TXT, HudArt.DIM);
        int cw = 32 + vw + 8 + lw, cx = bx - 6 - cw;
        chip(g, cx, by, cw, size);
        HudArt.trash(g, cx + 9, by + 11, 2);
        HudArt.text(g, value, cx + 26, by + 10, 2, HudArt.WHITE);
        HudArt.text(g, label, cx + 26 + vw + 8, by + 13, TXT, HudArt.DIM);

        int y = by + size + 6;
        if (game.timeLeft() > 0 && !game.isWaveBossLevel()) {      // wave fights show their clock under the boss bar
            String time = String.format("%d:%02d", (int) game.timeLeft() / 60, (int) game.timeLeft() % 60);
            int tw = 20 + HudArt.width("Time " + time, TXT, HudArt.WHITE);
            chip(g, W - HUD_MARGIN - tw, y, tw, 24);
            HudArt.text(g, "Time " + time, W - HUD_MARGIN - tw + 10, y + 7, TXT,
                    game.timeLeft() <= 30 ? HudArt.RED_TEXT : HudArt.GOLD_TEXT);
            y += 30;
        }
        if (game.hasScannerLite() || game.scansReady() > 0 || game.scanTimeLeft() > 0) {   // Scanner Lite / bought scanners
            int ready = game.scansReady();
            String status = game.scanTimeLeft() > 0 ? "Scanning " + (int) Math.ceil(game.scanTimeLeft()) + "s"
                    : ready == 0 ? "Scanner used"
                    : game.scannerCharges() > 0 ? "Scanner [F] x" + ready : "Scanner [F]";
            int sw = 20 + HudArt.width(status, TXT, HudArt.WHITE);
            chip(g, W - HUD_MARGIN - sw, y, sw, 24);
            HudArt.text(g, status, W - HUD_MARGIN - sw + 10, y + 7, TXT,
                    ready == 0 && game.scanTimeLeft() <= 0 ? HudArt.DIM : HudArt.TEAL_TEXT);
        }
    }

    /** Top-centre: the cleanliness meter, then the beach wave banner or a boss bar. Returns the bottom. */
    private int drawTopCenter(Graphics2D g, int W) {
        int w = 250, x = (W - w) / 2, y = HUD_MARGIN;
        int pct = game.level().cleanliness();
        chip(g, x, y, w, CHIP_H);
        HudArt.leaf(g, x + 10, y + 10, 2);
        HudArt.text(g, "Clean", x + 30, y + 11, TXT, HudArt.WHITE);
        String pctText = pct + "%";
        int pw = HudArt.width(pctText, TXT, HudArt.WHITE);
        HudArt.text(g, pctText, x + w - 10 - pw, y + 11, TXT, HudArt.WHITE);
        int barX = x + 30 + HudArt.width("Clean", TXT, HudArt.WHITE) + 10, barW = x + w - 18 - pw - barX, barY = y + 10;
        g.setColor(new Color(10, 16, 26));
        g.fillRect(barX, barY, barW, 11);
        int fill = (barW - 4) * pct / 100;
        if (fill > 0) {
            g.setColor(pct < 50 ? new Color(214, 140, 50) : new Color(64, 170, 100));
            g.fillRect(barX + 2, barY + 2, fill, 7);
            g.setColor(pct < 50 ? new Color(250, 196, 100) : new Color(150, 230, 160));
            g.fillRect(barX + 2, barY + 2, fill, 2);
        }
        int bottom = y + CHIP_H;

        if (game.tideFightActive()) {
            int seconds = (int) Math.ceil(game.tideTimeLeft());
            String wave = "Wave " + Math.max(1, game.tideWave()) + "/" + game.tideWaves();
            String rest = game.tideWaveRemaining() + " left  " + (seconds / 60) + ":" + String.format("%02d", seconds % 60);
            int ww = HudArt.width(wave, TXT, HudArt.RED_TEXT), rw = HudArt.width(rest, TXT, HudArt.WHITE);
            int bw = ww + rw + 36, bx = (W - bw) / 2, by = bottom + 6;
            chip(g, bx, by, bw, 24);
            HudArt.text(g, wave, bx + 12, by + 7, TXT, HudArt.RED_TEXT);
            HudArt.text(g, rest, bx + 24 + ww, by + 7, TXT, seconds <= 30 ? HudArt.RED_TEXT : HudArt.WHITE);
            bottom = by + 24;
        } else if (game.trashBoss() != null && !game.trashBoss().isGone()) {
            drawTrashBossBar(g, W, bottom + 6);
            bottom += 6 + 50;
        }
        if (game.isWaveBossLevel() && game.waveClockStarted() && game.timeLeft() > 0) {   // wave fights: the clock, under the bar
            int seconds = (int) Math.ceil(game.timeLeft());
            String wave = "Wave " + game.trashWave() + "/" + game.level().trashBossWaves();
            String rest = (seconds / 60) + ":" + String.format("%02d", seconds % 60) + (game.waveClockPaused() ? "  paused" : "");
            int ww = HudArt.width(wave, TXT, HudArt.RED_TEXT), rw = HudArt.width(rest, TXT, HudArt.WHITE);
            int bw = ww + rw + 36, bx = (W - bw) / 2, by = bottom + 6;
            chip(g, bx, by, bw, 24);
            HudArt.text(g, wave, bx + 12, by + 7, TXT, HudArt.RED_TEXT);
            HudArt.text(g, rest, bx + 24 + ww, by + 7, TXT, seconds <= 30 ? HudArt.RED_TEXT : HudArt.WHITE);
            bottom = by + 24;
        }
        return bottom;
    }

    /** The level's name on a cream plate (like the main menu tagline) for the first seconds. */
    private int drawLevelBanner(Graphics2D g, int W, int y) {
        String name = game.level().getName();
        int w = HudArt.width(name, TXT, HudArt.TAGLINE) + 50, x = (W - w) / 2;
        float fade = (float) Math.min(1, (LEVEL_BANNER_SECONDS - game.stageTime()) / 0.6);
        Graphics2D b = (Graphics2D) g.create();
        b.setComposite(AlphaComposite.SrcOver.derive(Math.max(0, fade)));
        HudArt.creamPlate(b, x, y, w, 24);
        HudArt.leaf(b, x + 10, y + 6, 2);
        HudArt.text(b, name, x + 32, y + 7, TXT, HudArt.TAGLINE);
        b.dispose();
        return y + 24;
    }

    /** Bottom-centre: the bag slots, with the potion pouch to its left. Returns the bag's top. */
    private int drawHotbar(Graphics2D g, int W, int H) {
        int cap = game.player().getCapacity(), slot = 38, gap = 5, pad = 8;
        int w = Math.max(200, pad * 2 + cap * slot + (cap - 1) * gap), h = slot + 28;
        int x = (W - w) / 2, y = H - HUD_MARGIN - h;
        hotbarRight = x + w;
        chip(g, x, y, w, h);
        String count = "Bag " + game.player().getBag().size() + "/" + cap;
        HudArt.text(g, count, x + pad, y + 8, TXT, HudArt.TEAL_TEXT);
        if (!game.player().bagEmpty()) {
            String name = game.player().getBag().get(game.player().getSelectedIndex()).getItemName();
            int room = w - pad * 2 - HudArt.width(count, TXT, HudArt.TEAL_TEXT) - 12;
            while (name.length() > 3 && HudArt.width(name, TXT, HudArt.LIGHT) > room) name = name.substring(0, name.length() - 1);
            HudArt.text(g, name, x + w - pad - HudArt.width(name, TXT, HudArt.LIGHT), y + 8, TXT, HudArt.LIGHT);
        }
        for (int i = 0; i < cap; i++) {
            int sx = x + (w - (cap * slot + (cap - 1) * gap)) / 2 + i * (slot + gap), sy = y + 22;
            Garbage item = i < game.player().getBag().size() ? game.player().getBag().get(i) : null;
            boolean sel = item != null && i == game.player().getSelectedIndex();
            g.setColor(new Color(10, 16, 26));
            g.fillRect(sx, sy, slot, slot);
            if (item != null) {
                Color type = new Color(item.getType().getColor());
                g.setColor(new Color(type.getRed(), type.getGreen(), type.getBlue(), 70));
                g.fillRect(sx + 2, sy + 2, slot - 4, slot - 4);
                item.drawIcon(g, sx + 8, sy + 6, slot - 16);
                g.setColor(type);
                g.fillRect(sx + 2, sy + slot - 6, slot - 4, 4);
            }
            g.setStroke(new BasicStroke(2));
            g.setColor(sel ? HudArt.TEAL : HudArt.BORDER);
            g.drawRect(sx, sy, slot, slot);
            g.setStroke(new BasicStroke(1));
            if (sel) {
                g.setColor(HudArt.TEAL);
                g.fillRect(sx + slot / 2 - 4, sy - 4, 8, 3);
            }
        }
        if (game.shop() != null) {                            // potion pouch [H]
            int max = game.shop().getMaxPotions(), pw = 34 + max * 15, px = x - 8 - pw, py = y + h - 34;
            chip(g, px, py, pw, 34);
            HudArt.key(g, "H", px + 8, py + 9, TXT);
            for (int i = 0; i < max; i++) HudArt.flask(g, px + 30 + i * 15, py + 11, 2, i < game.potionCount());
        }
        return y;
    }

    /** Bottom-left: stunned / slowed timer. */
    private void drawStatusPill(Graphics2D g, int H) {
        if (game.player().getSlowTimer() <= 0 && !game.player().isStunned()) return;
        String text = game.player().isStunned() ? "Stunned!" : "Slowed " + (int) Math.ceil(game.player().getSlowTimer()) + "s";
        int w = 22 + HudArt.width(text, TXT, HudArt.RED_TEXT), y = H - HUD_MARGIN - 26;
        chip(g, HUD_MARGIN, y, w, 26);
        HudArt.text(g, text, HUD_MARGIN + 11, y + 8, TXT, game.player().isStunned() ? HudArt.GOLD_TEXT : HudArt.RED_TEXT);
    }

    /** Bottom-right: a short control reminder (can be turned off in Settings). */
    private void drawKeyHints(Graphics2D g, int W, int H) {
        if (!PauseMenu.keyHints()) return;
        String[][] keys = game.player().isOnBoat()
                ? new String[][] {{"W/S", "Go"}, {"A/D", "Steer"}, {"Esc", "Menu"}}
                : game.level().hasTrashGuide()
                ? new String[][] {{"Shift", "Run"}, {"O", "Get"}, {"P", "Throw"}, {"Q", "Switch"}, {"G", "Guide"}, {"Esc", "Menu"}}
                : new String[][] {{"Shift", "Run"}, {"O", "Get"}, {"P", "Throw"}, {"Q", "Switch"}, {"Esc", "Menu"}};
        // Right-aligned, from the last key leftwards; a key that would run into the bag starts a
        // new row above, so the hints never cover the bag slots.
        int left = hotbarRight + 12, right = W - HUD_MARGIN, rowH = 22;
        int x = right, y = H - HUD_MARGIN - 18;
        for (int i = keys.length - 1; i >= 0; i--) {
            int itemW = HudArt.keyWidth(keys[i][0], TXT) + 5 + HudArt.width(keys[i][1], TXT, HudArt.LIGHT);
            if (x - itemW < left && x != right) {
                x = right;
                y -= rowH;
            }
            x -= HudArt.width(keys[i][1], TXT, HudArt.LIGHT);
            HudArt.text(g, keys[i][1], x, y + 4, TXT, HudArt.LIGHT);
            x -= HudArt.keyWidth(keys[i][0], TXT) + 5;
            HudArt.key(g, keys[i][0], x, y, TXT);
            mark(x, y, itemW, 18);
            x -= 12;
        }
    }

    /** "[O] Pick up plastic water bottle" above the bag. */
    private void drawActionHint(Graphics2D g, String key, String text, int W, int y) {
        int tw = HudArt.width(text, TXT, HudArt.WHITE), w = tw + 44, x = (W - w) / 2;
        panel(g, x, y, w, 26);
        HudArt.key(g, key, x + 7, y + 5, TXT);
        HudArt.text(g, text, x + 32, y + 8, TXT, HudArt.WHITE);
    }

    /** Messages, centred under the top chips and wrapped to fit. */
    private void drawToast(Graphics2D g, String text, int W, int y) {
        int maxW = 560;
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            String tryLine = line.length() == 0 ? word : line + " " + word;
            if (HudArt.width(tryLine, TXT, HudArt.WHITE) > maxW - 28 && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else line = new StringBuilder(tryLine);
        }
        if (line.length() > 0) lines.add(line.toString());
        int w = 0;
        for (String l : lines) w = Math.max(w, HudArt.width(l, TXT, HudArt.WHITE));
        w += 28;
        int h = 14 + lines.size() * 15, x = (W - w) / 2;
        Graphics2D t = (Graphics2D) g.create();
        t.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, game.toastTime() / 0.3)));
        panel(t, x, y, w, h);
        for (int i = 0; i < lines.size(); i++)
            HudArt.text(t, lines.get(i), x + (w - HudArt.width(lines.get(i), TXT, HudArt.WHITE)) / 2, y + 9 + i * 15, TXT, HudArt.WHITE);
        t.dispose();
    }
}
