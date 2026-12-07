package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Pixel-font caption with an optional yellow icon. */
final class PixelLabel extends JComponent {
    private final String label;
    private final Color color;
    private final String[] icon;

    PixelLabel(String label, Color color, String[] icon) {
        this.label = label;
        this.color = color;
        this.icon = icon;
    }

    @Override
    public Dimension getPreferredSize() {
        int iconW = icon == null ? 0 : icon[0].length() * 2 + 8;
        int iconH = icon == null ? 0 : icon.length * 2;
        return new Dimension(iconW + PixelFont.width(label, 2), Math.max(iconH, PixelFont.GLYPH_H * 2));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int h = getPreferredSize().height;
        int x = 0;
        if (icon != null) {
            pixels(g2, icon, 0, (h - icon.length * 2) / 2, 2, YELLOW_400);
            x = icon[0].length() * 2 + 8;
        }
        text(g2, label, x, (h - PixelFont.GLYPH_H * 2) / 2, 2, color);
        g2.dispose();
    }
}
