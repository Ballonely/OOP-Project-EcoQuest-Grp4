package com.ecoquest.ui.account;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.util.List;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Word-wrapped block of pixel text. */
final class PixelParagraph extends JComponent {
    private final List<String> lines;
    private final Color color;

    PixelParagraph(String text, Color color, int width) {
        this.lines = wrap(text.toUpperCase(), 2, width);
        this.color = color;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(100, lines.size() * 20 - 6);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        for (int i = 0; i < lines.size(); i++) text(g2, lines.get(i), 0, i * 20, 2, color);
        g2.dispose();
    }
}
