package com.ecoquest.ui.account;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Recessed pixel input: slate ring that turns green on focus, inner shadow, placeholder. */
final class InputBox extends JPanel {
    private static final int RING = 3;
    private final JTextField field;
    private final String placeholder;

    InputBox(JTextField field, String placeholder, JComponent trailing, boolean compact) {
        super(new BorderLayout(8, 0));
        this.field = field;
        this.placeholder = placeholder;
        int padY = compact ? 5 : 9;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(RING + padY, RING + 12, RING + padY, RING + 10));
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder());
        field.setFont(INPUT_FONT);
        field.setForeground(WHITE);
        field.setCaretColor(GREEN_LIGHT);
        field.setSelectionColor(GREEN_DARK);
        field.setSelectedTextColor(WHITE);
        field.setPreferredSize(new Dimension(120, 26));
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { repaint(); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });
        add(field, BorderLayout.CENTER);
        if (trailing != null) add(trailing, BorderLayout.EAST);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        int x = RING, y = RING, w = getWidth() - 2 * RING, h = getHeight() - 2 * RING;
        ring(g2, x, y, w, h, RING, field.isFocusOwner() ? GREEN : SLATE_700);
        g2.setColor(SLATE_900);
        g2.fillRect(x, y, w, h);
        g2.setColor(SLATE_950);
        g2.fillRect(x, y, w, RING);
        g2.fillRect(x, y, RING, h);
        if (field.getDocument().getLength() == 0 && placeholder != null) {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(INPUT_FONT);
            g2.setColor(SLATE_600);
            FontMetrics fm = g2.getFontMetrics();
            int ty = field.getY() + (field.getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(placeholder, field.getX() + 2, ty);
        }
        g2.dispose();
    }
}
