package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JButton;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Text-only pixel link ("FORGOT CODE?", modal close "X"); underlines on hover/focus. */
final class LinkButton extends JButton {
    private final String label;
    private final Color color;

    LinkButton(String label, Color color) {
        this.label = label;
        this.color = color;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName("X".equals(label) ? "Close" : label);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(PixelFont.width(label, 2) + 4, PixelFont.GLYPH_H * 2 + 6);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        boolean active = getModel().isRollover() || isFocusOwner();
        Color c = active && color == SLATE_400 ? WHITE : color;
        int ty = (getHeight() - PixelFont.GLYPH_H * 2 - 4) / 2;
        text(g2, label, 2, ty, 2, c);
        if (active && color != SLATE_400) {
            g2.setColor(c);
            g2.fillRect(2, ty + PixelFont.GLYPH_H * 2 + 2, PixelFont.width(label, 2), 2);
        }
        g2.dispose();
    }
}
