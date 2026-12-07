package com.ecoquest.ui;

import com.ecoquest.core.InputHandler;
import com.ecoquest.util.Constants;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders and drives the Main Menu screen. Layout, proportions and text
 * placement are reverse-engineered from the reference mockup: a top HUD
 * strip (hi-score / online-world / version badges), a two-tone
 * polluted-to-restored backdrop, an outlined two-color title lockup, a
 * cream tagline ribbon, five stacked navy menu buttons, and
 * a bottom status bar (cleanliness meter, control hints, BGM status).
 */
public class MenuManager {

    /** Callback surface the owning {@code Game} implements to react to menu choices. */
    public interface MenuListener {
        void onStartGame();
        void onOpenShop();
        void onOpenLeaderboard();
        void onOpenSettings();
        void onQuit();

        /** Answer to the first-time tutorial offer shown by {@link #showTutorialPrompt()}. */
        void onTutorialChoice(boolean playTutorial);
    }

    private static final class MenuItem {
        final String label;

        MenuItem(String label) {
            this.label = label;
        }
    }

    private static final int BTN_WIDTH = 390;
    private static final int BTN_HEIGHT = 56;
    private static final int BTN_GAP = 14;
    private static final int MENU_START_Y = 300;

    private final List<MenuItem> items = new ArrayList<>();
    private final MenuListener listener;
    private int hiScore;
    private int selectedIndex = 0;
    private final EcoLoopBackground background = new EcoLoopBackground();

    public MenuManager(MenuListener listener, int hiScore) {
        this.listener = listener;
        this.hiScore = hiScore;
        items.add(new MenuItem("START GAME"));
        items.add(new MenuItem("SHOP"));
        items.add(new MenuItem("LEADERBOARD"));
        items.add(new MenuItem("SETTINGS & AUDIO"));
        items.add(new MenuItem("QUIT TO DESKTOP"));
    }

    public void setHiScore(int score) {
        hiScore = Math.max(0, score);
    }

    /**
     * Opens the first-time tutorial offer over the menu: "Play tutorial" or "Skip for now".
     * The answer goes to {@link MenuListener#onTutorialChoice(boolean)}; Esc closes it unanswered.
     */
    public void showTutorialPrompt() {
        promptOpen = true;
        promptSelection = 0;
    }

    /** Polls the shared InputHandler for keyboard/mouse menu navigation. */
    public void handleInput(InputHandler input, int panelWidth) {
        if (promptOpen) {
            handlePromptInput(input, panelWidth);
            return;
        }
        if (input.isKeyJustPressed(KeyEvent.VK_DOWN)) {
            selectedIndex = (selectedIndex + 1) % items.size();
        }
        if (input.isKeyJustPressed(KeyEvent.VK_UP)) {
            selectedIndex = (selectedIndex - 1 + items.size()) % items.size();
        }
        if (input.isKeyJustPressed(KeyEvent.VK_SPACE) || input.isKeyJustPressed(KeyEvent.VK_ENTER)) {
            activate(selectedIndex);
        }
        Point click = input.consumeMouseClick();
        if (click != null) {
            int startX = (panelWidth - BTN_WIDTH) / 2;
            int mx = click.x;
            int my = click.y;
            for (int i = 0; i < items.size(); i++) {
                int by = MENU_START_Y + i * (BTN_HEIGHT + BTN_GAP);
                if (mx >= startX && mx <= startX + BTN_WIDTH && my >= by && my <= by + BTN_HEIGHT) {
                    selectedIndex = i;
                    activate(i);
                }
            }
        }
    }

    private void activate(int index) {
        switch (index) {
            case 0 -> listener.onStartGame();
            case 1 -> listener.onOpenShop();
            case 2 -> listener.onOpenLeaderboard();
            case 3 -> listener.onOpenSettings();
            case 4 -> listener.onQuit();
            default -> { /* no-op */ }
        }
    }

    public void render(Graphics2D g, int panelWidth, int panelHeight) {
        drawBackdrop(g, panelWidth, panelHeight);
        drawTopHud(g, panelWidth);
        drawTitle(g, panelWidth);
        drawTagline(g, panelWidth);
        drawMenuButtons(g, panelWidth);
        if (promptOpen) drawTutorialPrompt(g, panelWidth, panelHeight);
    }

    // ------------------------------------------------------------------ tutorial offer

    private static final int PROMPT_W = 640, PROMPT_H = 330, PROMPT_Y = 210;
    private static final int PROMPT_BTN_W = 290, PROMPT_BTN_H = 56, PROMPT_BTN_GAP = 20;
    private static final String[] PROMPT_BUTTONS = {"PLAY TUTORIAL", "SKIP FOR NOW"};

    private boolean promptOpen;
    private int promptSelection;

    private Rectangle promptButton(int index, int w) {
        int total = PROMPT_BTN_W * 2 + PROMPT_BTN_GAP;
        int x = (w - total) / 2 + index * (PROMPT_BTN_W + PROMPT_BTN_GAP);
        return new Rectangle(x, PROMPT_Y + 220, PROMPT_BTN_W, PROMPT_BTN_H);
    }

    private void handlePromptInput(InputHandler input, int w) {
        if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)) {
            promptOpen = false;
            return;
        }
        if (input.isKeyJustPressed(KeyEvent.VK_LEFT) || input.isKeyJustPressed(KeyEvent.VK_RIGHT)
                || input.isKeyJustPressed(KeyEvent.VK_UP) || input.isKeyJustPressed(KeyEvent.VK_DOWN)
                || input.isKeyJustPressed(KeyEvent.VK_TAB)) {
            promptSelection = 1 - promptSelection;
        }
        for (int i = 0; i < 2; i++) {
            if (promptButton(i, w).contains(input.getMouseX(), input.getMouseY())) promptSelection = i;
        }
        if (input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE)) {
            answerPrompt(promptSelection == 0);
            return;
        }
        Point click = input.consumeMouseClick();
        if (click == null) return;
        for (int i = 0; i < 2; i++) {
            if (promptButton(i, w).contains(click)) {
                answerPrompt(i == 0);
                return;
            }
        }
    }

    private void answerPrompt(boolean play) {
        promptOpen = false;
        listener.onTutorialChoice(play);
    }

    private void drawTutorialPrompt(Graphics2D g, int w, int h) {
        g.setColor(new Color(6, 12, 18, 170));                     // dim the menu behind
        g.fillRect(0, 0, w, h);
        int px = (w - PROMPT_W) / 2, py = PROMPT_Y;
        g.setColor(HUD_SHADOW);
        g.fillRoundRect(px + 5, py + 5, PROMPT_W, PROMPT_H, 10, 10);
        g.setColor(new Color(22, 31, 46));
        g.fillRoundRect(px, py, PROMPT_W, PROMPT_H, 10, 10);
        g.setStroke(new BasicStroke(3));
        g.setColor(Constants.COLOR_TEAL);
        g.drawRoundRect(px, py, PROMPT_W, PROMPT_H, 10, 10);
        g.setStroke(new BasicStroke(1));

        // title: "NEW CLEANER?"
        int scale = 5, gap = 4 * scale;
        String a = "NEW", b = "CLEANER?";
        int aw = PixelFont.width(a, scale, true), bw = PixelFont.width(b, scale, true);
        int tx = (w - aw - gap - bw) / 2, ty = py + 30;
        PixelFont.draw(g, a, tx, ty, scale, TITLE_ECO);
        PixelFont.draw(g, b, tx + aw + gap, ty, scale, TITLE_QUEST);

        String[] body = {"TAKE A QUICK TRAINING PATROL TO LEARN THE", "CONTROLS, THE 4 BINS AND HOW LEVELS WORK."};
        int y = py + 100;
        for (String line : body) {
            PixelFont.draw(g, line, (w - PixelFont.width(line, SMALL_SCALE)) / 2, y, SMALL_SCALE, HUD_LIGHT);
            y += TEXT_H + 10;
        }

        // reward ribbon with two potions
        String reward = "FINISH IT TO EARN 2 HEALING POTIONS";
        int iconW = PixelFont.POTION.w() * 3, rw = PixelFont.width(reward, SMALL_SCALE) + 2 * iconW + 6 + 16 + 32;
        int rx = (w - rw) / 2, ry = py + 158, rh = 40;
        g.setColor(Constants.COLOR_CREAM);
        g.fillRoundRect(rx, ry, rw, rh, 4, 4);
        g.setColor(new Color(214, 204, 160));
        g.fillRect(rx + 2, ry + rh - 5, rw - 4, 3);
        g.setColor(Constants.COLOR_TEAL_DARK);
        g.drawRoundRect(rx, ry, rw, rh, 4, 4);
        int iy = ry + (rh - PixelFont.POTION.h() * 3) / 2 - 1;
        PixelFont.drawIcon(g, PixelFont.POTION, rx + 16, iy, 3);
        PixelFont.drawIcon(g, PixelFont.POTION, rx + 16 + iconW + 6, iy, 3);
        PixelFont.draw(g, reward, rx + 16 + 2 * iconW + 6 + 16, ry + (rh - TEXT_H) / 2 - 1, SMALL_SCALE, TAGLINE);

        for (int i = 0; i < 2; i++) {
            Rectangle r = promptButton(i, w);
            boolean sel = i == promptSelection;
            g.setColor(sel ? Constants.COLOR_TEAL_DARK : Constants.COLOR_PANEL_NAVY);
            g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
            g.setColor(sel ? Constants.COLOR_TEAL : Constants.COLOR_PANEL_BORDER);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6);
            g.setStroke(new BasicStroke(1));
            String label = PROMPT_BUTTONS[i];
            int lw = PixelFont.width(label, LABEL_SCALE);
            if (sel) PixelFont.drawIcon(g, PixelFont.SPROUT, r.x + 10, r.y + (r.height - 7 * 2) / 2, 2);
            PixelFont.draw(g, label, r.x + 16 + (r.width - 16 - lw) / 2,
                    r.y + (r.height - PixelFont.GLYPH_H * LABEL_SCALE) / 2 - 1, LABEL_SCALE, sel ? LABEL_SELECTED : LABEL);
        }

        String hint = "YOU CAN ALSO PLAY IT LATER FROM THE LEVEL MAP  \u2022  ESC: BACK";
        PixelFont.draw(g, hint, (w - PixelFont.width(hint, SMALL_SCALE)) / 2, py + PROMPT_H + 14, SMALL_SCALE, HUD_LIGHT);
    }

    private void drawBackdrop(Graphics2D g, int w, int h) {
        if (background.isLoaded()) {
            background.render(g, w, h);
        } else {
            // Left half: smog-choked industrial skyline. Right half: restored green world.
            g.setPaint(new GradientPaint(0, 0, new Color(60, 60, 65), 0, h, new Color(20, 40, 35)));
            g.fillRect(0, 0, w / 2, h);
            g.setPaint(new GradientPaint(w / 2f, 0, Constants.COLOR_SKY_BLUE, w / 2f, h, new Color(120, 200, 120)));
            g.fillRect(w / 2, 0, w / 2, h);
        }
    }

    private void drawTopHud(Graphics2D g, int w) {
        String label = "HIGH SCORE";
        String score = String.format("%03d,%03d", hiScore / 1000, hiScore % 1000);
        int labelW = PixelFont.width(label, SMALL_SCALE, true);
        int scoreW = PixelFont.width(score, SMALL_SCALE, true);
        int textY = 20 + (40 - TEXT_H) / 2;
        drawPanel(g, 40, 20, 16 + labelW + 16 + scoreW + 16, 40);
        PixelFont.draw(g, label, 56, textY, SMALL_SCALE, HUD_GOLD);
        PixelFont.draw(g, score, 56 + labelW + 16, textY, SMALL_SCALE, HUD_WHITE);
    }

    // ------------------------------------------------------------------ themed pixel type

    private static final int TITLE_SCALE = 8;
    private static final int LABEL_SCALE = 3;
    private static final int SMALL_SCALE = 2;

    /** "ECO": leafy green, fresh lime on top fading to forest green, with mossy depth. */
    private static final PixelFont.Style TITLE_ECO = new PixelFont.Style(
            new Color(178, 244, 120), new Color(36, 148, 82), new Color(220, 255, 170),
            new Color(22, 84, 52), 2, new Color(10, 28, 18), true);
    /** "QUEST": sun gold, warm yellow fading to orange, with earthy depth. */
    private static final PixelFont.Style TITLE_QUEST = new PixelFont.Style(
            new Color(255, 238, 118), new Color(244, 146, 36), new Color(255, 252, 200),
            new Color(140, 72, 22), 2, new Color(40, 20, 8), true);
    private static final PixelFont.Style TAGLINE = new PixelFont.Style(
            new Color(52, 96, 40), new Color(40, 74, 30), null, new Color(196, 182, 130), 1, null);
    private static final PixelFont.Style LABEL = new PixelFont.Style(
            new Color(236, 240, 228), new Color(196, 214, 200), null, new Color(10, 16, 26), 1, null);
    private static final PixelFont.Style LABEL_SELECTED = new PixelFont.Style(
            new Color(255, 255, 240), new Color(214, 255, 196), null, new Color(8, 60, 44), 1, null);

    /** Flat HUD text in the menu's pixel font, with the same one-pixel dark drop as the buttons. */
    private static final int TEXT_H = PixelFont.GLYPH_H * SMALL_SCALE;
    private static final Color HUD_SHADOW = new Color(10, 16, 26);
    private static final PixelFont.Style HUD_GOLD = hudStyle(Constants.COLOR_GOLD, true);
    private static final PixelFont.Style HUD_WHITE = hudStyle(Color.WHITE, true);
    private static final PixelFont.Style HUD_LIGHT = hudStyle(Constants.COLOR_TEXT_LIGHT, false);

    private static PixelFont.Style hudStyle(Color c, boolean bold) {
        return new PixelFont.Style(c, c, null, HUD_SHADOW, 1, null, bold);
    }

    private static double seconds() {
        return System.nanoTime() / 1e9;
    }

    private void drawTitle(Graphics2D g, int w) {
        String eco = "ECO";
        String quest = "QUEST";
        int space = 5 * TITLE_SCALE;
        int totalWidth = PixelFont.width(eco, TITLE_SCALE, true) + space + PixelFont.width(quest, TITLE_SCALE, true);
        int startX = (w - totalWidth) / 2;
        int top = 140;
        int questX = startX + PixelFont.width(eco, TITLE_SCALE, true) + space;

        PixelFont.draw(g, eco, startX, top, TITLE_SCALE, TITLE_ECO);
        PixelFont.draw(g, quest, questX, top, TITLE_SCALE, TITLE_QUEST);

        double t = seconds();
        // a sprout growing out of the "O", swaying gently
        int oX = startX + 2 * 7 * TITLE_SCALE;              // third glyph
        int sway = (int) Math.round(Math.sin(t * 2.2) * 2);
        int sproutScale = 5;
        PixelFont.drawIcon(g, PixelFont.SPROUT,
                oX + (6 * TITLE_SCALE - 7 * sproutScale) / 2 + sway,
                top - 6 * sproutScale, sproutScale);
        // a sun glint twinkling on the "Q"
        double tw = 0.5 + 0.5 * Math.sin(t * 3.1);
        if (tw > 0.25) {
            int sc = tw > 0.7 ? 3 : 2;
            PixelFont.drawIcon(g, PixelFont.SPARKLE, questX - 2 * sc, top - 2 * sc, sc);
        }
    }

    private void drawTagline(Graphics2D g, int w) {
        String tagline = "RESTORE THE ENVIRONMENTAL ODYSSEY";
        int textW = PixelFont.width(tagline, SMALL_SCALE);
        int leafW = PixelFont.LEAF.w() * SMALL_SCALE;
        int gap = 10;
        int tw = textW + 2 * (leafW + gap) + 32;
        int tx = (w - tw) / 2;
        int ty = 225;
        int th = 32;
        g.setColor(Constants.COLOR_CREAM);
        g.fillRoundRect(tx, ty, tw, th, 4, 4);
        g.setColor(new Color(214, 204, 160));
        g.fillRect(tx + 2, ty + th - 5, tw - 4, 3);
        g.setColor(Constants.COLOR_TEAL_DARK);
        g.drawRoundRect(tx, ty, tw, th, 4, 4);
        int textY = ty + (th - PixelFont.GLYPH_H * SMALL_SCALE) / 2 - 1;
        int leafY = ty + (th - PixelFont.LEAF.h() * SMALL_SCALE) / 2;
        PixelFont.drawIcon(g, PixelFont.LEAF, tx + 16, leafY, SMALL_SCALE);
        PixelFont.draw(g, tagline, tx + 16 + leafW + gap, textY, SMALL_SCALE, TAGLINE);
        // mirrored leaf on the right
        Graphics2D m = (Graphics2D) g.create();
        int rx = tx + tw - 16;
        m.translate(rx, 0);
        m.scale(-1, 1);
        PixelFont.drawIcon(m, PixelFont.LEAF, 0, leafY, SMALL_SCALE);
        m.dispose();
    }

    private void drawMenuButtons(Graphics2D g, int w) {
        int startX = (w - BTN_WIDTH) / 2;

        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            int by = MENU_START_Y + i * (BTN_HEIGHT + BTN_GAP);
            boolean selected = i == selectedIndex;

            g.setColor(selected ? Constants.COLOR_TEAL_DARK : Constants.COLOR_PANEL_NAVY);
            g.fillRoundRect(startX, by, BTN_WIDTH, BTN_HEIGHT, 6, 6);
            g.setColor(selected ? Constants.COLOR_TEAL : Constants.COLOR_PANEL_BORDER);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(startX, by, BTN_WIDTH, BTN_HEIGHT, 6, 6);

            int labelY = by + (BTN_HEIGHT - PixelFont.GLYPH_H * LABEL_SCALE) / 2 - 1;
            if (selected) { // sprout bullet marks the chosen option
                PixelFont.drawIcon(g, PixelFont.SPROUT, startX + 14,
                        by + (BTN_HEIGHT - 7 * LABEL_SCALE) / 2, LABEL_SCALE);
            }
            PixelFont.draw(g, item.label, startX + 46, labelY, LABEL_SCALE, selected ? LABEL_SELECTED : LABEL);
        }
    }

    private void drawPanel(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(Constants.COLOR_PANEL_NAVY);
        g.fillRoundRect(x, y, w, h, 4, 4);
        g.setColor(Constants.COLOR_PANEL_BORDER);
        g.drawRoundRect(x, y, w, h, 4, 4);
    }

    public int getSelectedIndex() { return selectedIndex; }

    /** The animated backdrop, shared with the Settings screen (it is costly to build). */
    public EcoLoopBackground getBackground() { return background; }
}
