package com.ecoquest.ui.account;

import com.ecoquest.ui.SoundFx;
import com.ecoquest.ui.SoundFx.Sound;

import javax.swing.JComponent;
import javax.swing.JPasswordField;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Pixel eye button that shows or hides a password field. */
final class EyeToggle extends JComponent {
    private final JPasswordField field;
    private final char echo;
    private boolean hover;

    EyeToggle(JPasswordField field) {
        this.field = field;
        this.echo = field.getEchoChar();
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Show / hide passcode");
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { toggle(); }
            @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
            @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
        });
    }

    private void toggle() {
        SoundFx.play(Sound.BLIP);
        field.setEchoChar(field.getEchoChar() == 0 ? echo : (char) 0);
        field.requestFocusInWindow();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(18, 14);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        String[] icon = field.getEchoChar() == 0 ? ICON_EYE_SLASH : ICON_EYE;
        pixels(g2, icon, 0, (getHeight() - 14) / 2, 2, hover ? WHITE : SLATE_400);
        g2.dispose();
    }
}
