package com.ecoquest.ui.account;

import com.ecoquest.ui.PixelFont;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared palette, pixel icons and pixel-drawing helpers for the account screen widgets.
 */
final class AccountTheme {

    static final Color SLATE_950 = new Color(2, 6, 23);
    static final Color SLATE_900 = new Color(15, 23, 42);
    static final Color SLATE_800 = new Color(30, 41, 59);
    static final Color SLATE_700 = new Color(51, 65, 85);
    static final Color SLATE_600 = new Color(71, 85, 105);
    static final Color SLATE_500 = new Color(100, 116, 139);
    static final Color SLATE_400 = new Color(148, 163, 184);
    static final Color SLATE_300 = new Color(203, 213, 225);
    static final Color WHITE = new Color(248, 250, 252);
    static final Color GREEN = new Color(34, 197, 94);
    static final Color GREEN_LIGHT = new Color(74, 222, 128);
    static final Color GREEN_PALE = new Color(134, 239, 172);
    static final Color GREEN_DARK = new Color(21, 128, 61);
    static final Color GREEN_INK = new Color(5, 46, 22);
    static final Color EMERALD_300 = new Color(110, 231, 183);
    static final Color EMERALD_400 = new Color(52, 211, 153);
    static final Color EMERALD_500 = new Color(16, 185, 129);
    static final Color EMERALD_600 = new Color(5, 150, 105);
    static final Color EMERALD_900 = new Color(6, 78, 59);
    static final Color YELLOW = new Color(234, 179, 8);
    static final Color YELLOW_300 = new Color(253, 224, 71);
    static final Color YELLOW_400 = new Color(250, 204, 21);
    static final Color YELLOW_PALE = new Color(254, 240, 138);
    static final Color YELLOW_INK = new Color(66, 32, 6);
    static final Color AMBER_400 = new Color(251, 191, 36);
    static final Color AMBER_600 = new Color(217, 119, 6);
    static final Color RED_400 = new Color(248, 113, 113);
    static final Color RED_500 = new Color(239, 68, 68);
    static final Color RED_600 = new Color(220, 38, 38);
    static final Color CYAN_400 = new Color(34, 211, 238);
    static final Color SKY_300 = new Color(125, 211, 252);
    static final Color SKY_400 = new Color(56, 189, 248);
    static final Color SKY_600 = new Color(2, 132, 199);

    static final Font INPUT_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 18);
    static final int CARD_WIDTH = 600;
    static final int MODAL_WIDTH = 470;
    static final int CARD_RING = 4;
    static final int CARD_PAD = 24;

    // Pixel icons ('#' = filled pixel).
    static final String[] ICON_ID = {
            "#######", "#.....#", "#.##..#", "#.##.##", "#.....#", "#...###", "#######"};
    static final String[] ICON_KEY = {
            "..###..", ".#...#.", ".#...#.", "..###..", "...#...", "...##..", "...#...", "...##.."};
    static final String[] ICON_USER = {
            "..###..", "..###..", "..###..", "...#...", ".#####.", "#######", "#######"};
    static final String[] ICON_MAIL = {
            "#######", "##...##", "#.#.#.#", "#..#..#", "#.....#", "#######"};
    static final String[] ICON_LOCK = {
            "..###..", ".#...#.", ".#...#.", "#######", "###.###", "###.###", "#######"};
    static final String[] ICON_CHECK = {
            "......#", ".....##", "#...##.", "##.##..", ".###...", "..#....", "......."};
    static final String[] ICON_EYE = {
            "...###...", ".##...##.", "#...#...#", "#..###..#", "#...#...#", ".##...##.", "...###..."};
    static final String[] ICON_EYE_SLASH = {
            "...###.#.", ".##...#..", "#...##..#", "#..##...#", "#..#....#", ".##...##.", "#..###..."};
    static final String[] ICON_TICK = {
            ".....#", "....##", "#..##.", "####..", ".##..."};
    static final String[] ICON_SPARKLE = {
            "...#...", "...#...", "..###..", "#######", "..###..", "...#...", "...#..."};
    static final String[] ICON_BOLT = {
            "...##", "..##.", ".##..", "#####", "..##.", ".##..", "##..."};
    static final String[] ICON_SPEAKER_ON = {
            "...#....", "..##..#.", "####...#", "####.#.#", "####...#", "..##..#.", "...#...."};
    static final String[] ICON_SPEAKER_OFF = {
            "...#....", "..##....", "####.#.#", "####..#.", "####.#.#", "..##....", "...#...."};
    static final String[] ICON_PAD = {
            ".#####.", "#.....#", "#.#..##", "###...#", "#.#.#.#", "#.....#", ".#####."};
    static final String[] ICON_PLUS = {
            "..#..", "..#..", "#####", "..#..", "..#.."};

    static final Map<Color, PixelFont.Style> STYLES = new HashMap<>();


    static PixelFont.Style style(Color color) {
        return STYLES.computeIfAbsent(color, c -> new PixelFont.Style(c, c, null, null, 0, null));
    }

    static void text(Graphics2D g, String s, int x, int y, int scale, Color color) {
        PixelFont.draw(g, s, x, y, scale, style(color));
    }

    static void pixels(Graphics2D g, String[] rows, int x, int y, int scale, Color color) {
        g.setColor(color);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                if (rows[r].charAt(c) == '#') g.fillRect(x + c * scale, y + r * scale, scale, scale);
            }
        }
    }

    /** Draws {x, y, w, h, rgb} rectangles on a small grid (SVG-style pixel sprites). */
    static void sprite(Graphics2D g, int[][] rects, int x, int y, int scale) {
        for (int[] r : rects) {
            g.setColor(new Color(r[4]));
            g.fillRect(x + r[0] * scale, y + r[1] * scale, r[2] * scale, r[3] * scale);
        }
    }

    /** Pixel "border" ring around a rect with notched corners, like stacked CSS box-shadows. */
    static void ring(Graphics2D g, int x, int y, int w, int h, int t, Color color) {
        g.setColor(color);
        g.fillRect(x - t, y, t, h);
        g.fillRect(x + w, y, t, h);
        g.fillRect(x, y - t, w, t);
        g.fillRect(x, y + h, w, t);
    }

    static Color lighten(Color c, double k) {
        return new Color((int) (c.getRed() + (255 - c.getRed()) * k),
                (int) (c.getGreen() + (255 - c.getGreen()) * k),
                (int) (c.getBlue() + (255 - c.getBlue()) * k));
    }

    static List<String> wrap(String message, int scale, int maxWidth) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : message.trim().split("\\s+")) {
            if (word.isEmpty()) continue;
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (PixelFont.width(candidate, scale) > maxWidth && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private AccountTheme() {
    }
}
