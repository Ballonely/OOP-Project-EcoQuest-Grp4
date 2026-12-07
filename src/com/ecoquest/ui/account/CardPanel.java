package com.ecoquest.ui.account;

import javax.swing.JPanel;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.LayoutManager;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Translucent card with green bevel, dark ring and hard drop shadow. */
final class CardPanel extends JPanel {
    private final int width;

    CardPanel(LayoutManager layout, int width) {
        super(layout);
        this.width = width;
        setOpaque(false);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(width, super.getPreferredSize().height);
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int t = CARD_RING;
        int x = t, y = t, w = getWidth() - 2 * t, h = getHeight() - 2 * t - 6;
        g2.setColor(Color.BLACK);
        g2.fillRect(x, y + h + t, w, 6);
        ring(g2, x, y, w, h, t, SLATE_900);
        g2.setColor(new Color(15, 23, 42, 225));
        g2.fillRect(x, y, w, h);
        g2.setColor(GREEN_LIGHT);
        g2.fillRect(x, y, w, t);
        g2.fillRect(x, y, t, h);
        g2.setColor(EMERALD_900);
        g2.fillRect(x, y + h - t, w, t);
        g2.fillRect(x + w - t, y, t, h);
        g2.dispose();
    }
}
