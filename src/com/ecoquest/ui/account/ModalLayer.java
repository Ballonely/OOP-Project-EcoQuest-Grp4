package com.ecoquest.ui.account;

import javax.swing.JPanel;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.GridBagLayout;
import java.awt.event.MouseAdapter;

import static com.ecoquest.ui.account.AccountTheme.*;

/** Full-screen dim layer that hosts the passcode recovery dialog and blocks clicks beneath. */
final class ModalLayer extends JPanel {
    ModalLayer() {
        super(new GridBagLayout());
        setOpaque(false);
        setFocusCycleRoot(true);
        addMouseListener(new MouseAdapter() { });
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(new Color(2, 6, 23, 205));
        g.fillRect(0, 0, getWidth(), getHeight());
    }
}
