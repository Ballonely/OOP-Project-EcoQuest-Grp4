package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JButton;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Chunky arcade button: coloured face, dark ring, highlight strip and hard shadow. */
final class PixelButton extends JButton {
    private static final int RING = 4;
    private static final int DROP = 2;
    private final String label;
    private final String[] icon;
    private Color fill = SLATE_800;
    private Color ringColor = SLATE_700;
    private Color shine = SLATE_700;
    private Color ink = SLATE_400;
    private Color arrow;
    private boolean flat = true;
    private int padY = 10;

    PixelButton(String label, String[] icon) {
        this.label = label;
        this.icon = icon;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(label.replace("▶", "").trim());
    }

    void setTheme(Color fill, Color ringColor, Color shine, Color ink, Color arrow) {
        this.fill = fill;
        this.ringColor = ringColor;
        this.shine = shine;
        this.ink = ink;
        this.arrow = arrow;
        this.flat = false;
        repaint();
    }

    void setFlat() {
        flat = true;
        arrow = null;
        repaint();
    }

    void setTextPadding(int padY) {
        this.padY = padY;
    }

    private int iconWidth() {
        return icon == null ? 0 : icon[0].length() * 2 + 10;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(PixelFont.width("▶ " + label, 2) + iconWidth() + 32 + 2 * RING,
                PixelFont.GLYPH_H * 2 + 2 * padY + 2 * RING + DROP);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        boolean pressed = getModel().isArmed() && getModel().isPressed();
        boolean hover = getModel().isRollover();
        int x = RING, y = RING + (pressed ? DROP : 0);
        int w = getWidth() - 2 * RING, h = getHeight() - 2 * RING - DROP;
        Color textColor;
        if (flat) {
            g2.setColor(SLATE_700);
            g2.fillRect(x - 2, y - 2, w + 4, h + 4);
            g2.setColor(SLATE_800);
            g2.fillRect(x, y, w, h);
            textColor = hover ? WHITE : SLATE_400;
        } else {
            if (!pressed) {
                g2.setColor(Color.BLACK);
                g2.fillRect(x, y + h + RING, w, DROP);
            }
            ring(g2, x, y, w, h, RING, ringColor);
            g2.setColor(hover && !pressed ? lighten(fill, 0.12) : fill);
            g2.fillRect(x, y, w, h);
            g2.setColor(pressed ? ringColor : shine);
            g2.fillRect(x, y, w, pressed ? 2 : 4);
            textColor = ink;
        }
        if (isFocusOwner()) {
            g2.setColor(flat ? SLATE_400 : ink);
            for (int i = x + 4; i < x + w - 4; i += 4) {
                g2.fillRect(i, y + h - 5, 2, 1);
            }
        }
        String prefix = arrow != null ? "▶ " : "";
        int tw = iconWidth() + PixelFont.width(prefix + label, 2);
        int tx = x + (w - tw) / 2;
        int ty = y + (h - PixelFont.GLYPH_H * 2) / 2 + 1;
        if (icon != null) {
            pixels(g2, icon, tx, y + (h - icon.length * 2) / 2 + 1, 2, textColor);
            tx += iconWidth();
        }
        if (arrow != null) {
            text(g2, "▶", tx, ty, 2, arrow);
            tx += PixelFont.width(prefix, 2) + 2;
        }
        text(g2, label, tx, ty, 2, textColor);
        g2.dispose();
    }
}
