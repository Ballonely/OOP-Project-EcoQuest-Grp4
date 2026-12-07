package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Square pixel checkbox with a caption; toggles on click or space. */
final class RememberToggle extends JComponent {
    private final String label;
    private boolean checked;

    RememberToggle(String label) {
        this.label = label;
        setFocusable(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                requestFocusInWindow();
                setChecked(!checked);
            }
        });
        getInputMap().put(KeyStroke.getKeyStroke("SPACE"), "toggle");
        getActionMap().put("toggle", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { setChecked(!checked); }
        });
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { repaint(); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });
    }

    boolean isChecked() {
        return checked;
    }

    void setChecked(boolean checked) {
        this.checked = checked;
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(16 + 10 + PixelFont.width(label, 2), 18);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int y = (getHeight() - 16) / 2;
        g2.setColor(checked ? EMERALD_500 : SLATE_600);
        g2.fillRect(0, y, 16, 16);
        g2.setColor(checked ? EMERALD_500 : SLATE_900);
        g2.fillRect(2, y + 2, 12, 12);
        if (checked) pixels(g2, ICON_TICK, 2, y + 3, 2, WHITE);
        text(g2, label, 26, (getHeight() - PixelFont.GLYPH_H * 2) / 2, 2,
                isFocusOwner() ? WHITE : SLATE_300);
        g2.dispose();
    }
}
