package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Floating pixel globe emblem, ECO QUEST title and subtitle. Compact mode hides the emblem. */
final class Branding extends JComponent {
    private static final String TITLE = "ECO QUEST";
    private static final String SUBTITLE =
            "★ RECYCLE • CLEAN THE CITY • DEFEAT POLLUTION ★";
    private static final int TITLE_SCALE = 5;
    // x, y, w, h, rgb in a 16x16 grid.
    private static final int[][] GLOBE = {
            {4, 1, 8, 1, 0x0284c7}, {2, 2, 12, 2, 0x38bdf8}, {1, 4, 14, 8, 0x0284c7},
            {2, 12, 12, 2, 0x38bdf8}, {4, 14, 8, 1, 0x0284c7}, {4, 3, 4, 3, 0x22c55e},
            {9, 5, 5, 4, 0x15803d}, {3, 8, 6, 4, 0x22c55e}, {10, 2, 2, 2, 0x4ade80},
            {6, 6, 4, 4, 0xfde047}, {7, 5, 2, 1, 0xeab308}, {7, 10, 2, 1, 0xeab308}};
    private static final int EMBLEM = 48 + 16 + 8;
    private boolean compact;

    void setCompact(boolean compact) {
        if (this.compact == compact) return;
        this.compact = compact;
        revalidate();
        repaint();
    }

    private int emblemSpace() {
        return compact ? 0 : 6 + EMBLEM + 12;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(CARD_WIDTH, emblemSpace() + PixelFont.GLYPH_H * TITLE_SCALE + 4
                + 10 + PixelFont.GLYPH_H * 2 + 2);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int cx = getWidth() / 2;

        if (!compact) {
            // steps(4) float: 0 -> -6px -> 0 over 2.5s.
            double t = (System.currentTimeMillis() % 2500) / 2500.0;
            double step = Math.floor(((t % 0.5) / 0.5) * 4) / 4;
            int bob = (int) Math.round(t < 0.5 ? -6 * step : -6 + 6 * step);
            int ex = cx - EMBLEM / 2, ey = 6 + bob;
            g2.setColor(new Color(0, 0, 0, 90));
            g2.fillRect(ex + 4, ey + 8, EMBLEM, EMBLEM);
            g2.setColor(EMERALD_500);
            g2.fillRect(ex, ey, EMBLEM, EMBLEM);
            g2.setColor(new Color(15, 23, 42, 235));
            g2.fillRect(ex + 4, ey + 4, EMBLEM - 8, EMBLEM - 8);
            sprite(g2, GLOBE, ex + 12, ey + 12, 3);
        }

        int ty = emblemSpace();
        int tw = PixelFont.width(TITLE, TITLE_SCALE);
        text(g2, TITLE, cx - tw / 2 + 4, ty + 4, TITLE_SCALE, Color.BLACK);
        text(g2, TITLE, cx - tw / 2, ty, TITLE_SCALE, EMERALD_400);

        int sy = ty + PixelFont.GLYPH_H * TITLE_SCALE + 4 + 10;
        int sw = PixelFont.width(SUBTITLE, 2);
        text(g2, SUBTITLE, cx - sw / 2 + 2, sy + 2, 2, Color.BLACK);
        text(g2, SUBTITLE, cx - sw / 2, sy, 2, YELLOW_300);
        g2.dispose();
    }
}
