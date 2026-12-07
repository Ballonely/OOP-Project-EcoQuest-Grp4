package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Footer row of the four waste-category badges. */
final class WasteBadges extends JComponent {
    private static final String[] NAMES = {"BIODEGRADABLE", "RECYCLABLE", "NON-RECYCLABLE", "HAZARDOUS"};
    private static final Color[] BORDERS = {EMERALD_600, SKY_600, AMBER_600, RED_600};
    private static final Color[] TEXT = {EMERALD_400, SKY_400, YELLOW_400, RED_400};
    // x, y, w, h, rgb in an 8x8 grid.
    private static final int[][][] ICONS = {
            {{3, 1, 2, 6, 0x4ade80}, {2, 2, 4, 3, 0x22c55e}},
            {{2, 1, 4, 6, 0x38bdf8}, {3, 2, 2, 4, 0x0284c7}},
            {{1, 2, 6, 5, 0xeab308}},
            {{2, 1, 4, 6, 0xef4444}, {3, 3, 2, 2, 0xfde047}}};
    private static final int BADGE_H = 26;

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(CARD_WIDTH, 2 + 10 + BADGE_H);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    private static int badgeWidth(int i) {
        return 8 + 16 + 6 + PixelFont.width(NAMES[i], 1) + 8;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(SLATE_800);
        g2.fillRect(0, 0, getWidth(), 2);

        int total = 0;
        for (int i = 0; i < NAMES.length; i++) total += badgeWidth(i);
        int space = (getWidth() - total) / NAMES.length;
        int x = space / 2;
        int y = 12;
        for (int i = 0; i < NAMES.length; i++) {
            int bw = badgeWidth(i);
            g2.setColor(BORDERS[i]);
            g2.fillRect(x, y, bw, BADGE_H);
            g2.setColor(SLATE_900);
            g2.fillRect(x + 1, y + 1, bw - 2, BADGE_H - 2);
            sprite(g2, ICONS[i], x + 8, y + 5, 2);
            text(g2, NAMES[i], x + 8 + 16 + 6, y + (BADGE_H - PixelFont.GLYPH_H) / 2, 1, TEXT[i]);
            x += bw + space;
        }
        g2.dispose();
    }
}
