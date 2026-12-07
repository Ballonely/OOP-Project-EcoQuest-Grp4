package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Four-segment "health bar" password strength meter. */
final class StrengthMeter extends JComponent {
    private String status = "NO CODE";
    private Color statusColor = SLATE_500;
    private int filled;
    private Color segmentColor = SLATE_800;

    void set(String status, Color statusColor, int filled, Color segmentColor) {
        this.status = status;
        this.statusColor = statusColor;
        this.filled = filled;
        this.segmentColor = segmentColor;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(200, 2 + 7 + 14 + 6 + 12 + 7 + 2);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int w = getWidth(), h = getHeight();
        g2.setColor(SLATE_800);
        g2.fillRect(0, 0, w, h);
        g2.setColor(SLATE_950);
        g2.fillRect(2, 2, w - 4, h - 4);
        text(g2, "SECURITY RATING:", 10, 9, 2, SLATE_400);
        text(g2, status, w - 10 - PixelFont.width(status, 2), 9, 2, statusColor);

        int bx = 10, by = 29, bw = w - 20, bh = 12;
        g2.setColor(SLATE_800);
        g2.fillRect(bx, by, bw, bh);
        g2.setColor(SLATE_900);
        g2.fillRect(bx + 1, by + 1, bw - 2, bh - 2);
        int gap = 4;
        int segW = (bw - 6 - gap * 3) / 4;
        for (int i = 0; i < 4; i++) {
            g2.setColor(i < filled ? segmentColor : SLATE_800);
            g2.fillRect(bx + 3 + i * (segW + gap), by + 3, segW, bh - 6);
        }
        g2.dispose();
    }
}
