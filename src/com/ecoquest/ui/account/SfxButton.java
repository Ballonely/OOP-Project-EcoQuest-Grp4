package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;
import com.ecoquest.ui.SoundFx;

import javax.swing.JButton;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Speaker toggle button for menu sound effects. */
final class SfxButton extends JButton {
    SfxButton() {
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName("Toggle sound effects");
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(2 + 12 + 16 + 8 + PixelFont.width("SFX: OFF", 2) + 12 + 2, 38);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int w = getWidth(), h = getHeight();
        boolean on = SoundFx.isEnabled();
        g2.setColor(isFocusOwner() ? SLATE_400 : SLATE_700);
        g2.fillRect(0, 0, w, h);
        g2.setColor(getModel().isRollover() ? SLATE_800 : SLATE_900);
        g2.fillRect(2, 2, w - 4, h - 4);
        pixels(g2, on ? ICON_SPEAKER_ON : ICON_SPEAKER_OFF, 14, (h - 14) / 2, 2,
                on ? YELLOW_400 : SLATE_500);
        text(g2, on ? "SFX: ON" : "SFX: OFF", 14 + 16 + 8, (h - 14) / 2, 2, EMERALD_400);
        g2.dispose();
    }
}
