package com.ecoquest.ui;

import com.ecoquest.core.InputHandler;
import com.ecoquest.util.Constants;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * The "Settings &amp; Audio" screen opened from the main menu. It shares the main menu's look:
 * the animated eco backdrop, the two-tone pixel title, a cream tagline ribbon and navy panels.
 * <ul>
 *   <li><b>Audio</b>: master, music and sound-effect volume sliders, a sound on/off switch and a
 *       test sound.</li>
 *   <li><b>Gameplay</b>: screen shake and key hints (shared with the in-game pause menu), plus a
 *       controls reference.</li>
 *   <li><b>Developer</b> (developer account only): the Boss Lab, a shortcut that launches any
 *       level's boss fight at the chosen phase (or, on the beach, the chosen wave).</li>
 * </ul>
 * Mouse: click tabs, switches and buttons; click or drag sliders. Keyboard: Q/E switch tabs,
 * W/S (arrows) pick a row, A/D (arrows) adjust it, Enter activates, Esc goes back.
 */
public class SettingsManager {

    /** Callback surface the owning {@code Game} implements. */
    public interface SettingsListener {
        void onBackToMenu();

        /**
         * Developer shortcut: starts {@code levelName}'s boss fight at {@code stage} (boss phase
         * 1-3, or beach wave 1-3); {@code autoRespawn} brings a beaten boss back.
         */
        void onDevBossLaunch(String levelName, int stage, boolean autoRespawn);
    }

    // ------------------------------------------------------------------ model

    private enum Tab {
        AUDIO("♪ AUDIO"), GAMEPLAY("GAMEPLAY"), DEVELOPER("DEVELOPER");

        final String label;

        Tab(String label) { this.label = label; }
    }

    private enum Kind { SLIDER, TOGGLE, BUTTON, LEVEL, STAGE }

    private enum Row {
        MASTER(Kind.SLIDER, "MASTER VOLUME", "OVERALL LOUDNESS"),
        MUSIC(Kind.SLIDER, "MUSIC", "MENU, LEVEL AND BOSS THEMES"),
        SFX(Kind.SLIDER, "SOUND EFFECTS", "PICKUPS, MENUS, BOSS ATTACKS"),
        SOUND(Kind.TOGGLE, "SOUND", "MUTE OR UNMUTE EVERYTHING"),
        TEST(Kind.BUTTON, "TEST SOUND", "HEAR THE EFFECTS VOLUME"),
        SHAKE(Kind.TOGGLE, "SCREEN SHAKE", "SHAKE ON BIG BOSS HITS"),
        HINTS(Kind.TOGGLE, "KEY HINTS", "CONTROL REMINDER IN THE HUD"),
        DEV_LEVEL(Kind.LEVEL, "LEVEL", ""),
        DEV_STAGE(Kind.STAGE, "START AT", ""),
        DEV_RESPAWN(Kind.TOGGLE, "AUTO-RESPAWN", "BEATEN BOSSES COME BACK"),
        DEV_LAUNCH(Kind.BUTTON, "LAUNCH", "R OR F9 IN GAME RETURNS HERE");

        final Kind kind;
        final String label;
        final String desc;

        Row(Kind kind, String label, String desc) {
            this.kind = kind;
            this.label = label;
            this.desc = desc;
        }
    }

    private static final Row[] AUDIO_ROWS = {Row.MASTER, Row.MUSIC, Row.SFX, Row.SOUND, Row.TEST};
    private static final Row[] GAMEPLAY_ROWS = {Row.SHAKE, Row.HINTS};
    private static final Row[] DEV_ROWS = {Row.DEV_LEVEL, Row.DEV_STAGE, Row.DEV_RESPAWN, Row.DEV_LAUNCH};

    /** Boss Lab data, index = level. */
    private static final String[] LEVEL_KEYS = {
        "Residential", "Public Park", "Town Market", "Coastal Beach", "City Center"
    };
    private static final String[] LEVEL_TITLES = {
        "RESIDENTIAL", "PUBLIC PARK", "TOWN MARKET", "COASTAL BEACH", "CITY CENTER"
    };
    private static final String[] BOSS_NAMES = {
        "TRASH MONSTER", "LITTER BEAST", "WASTE KING", "SEWAGE MORPHLING", "GRIDLOCK GOLEM"
    };
    /** The beach boss is fought in waves; every other boss changes phase as its HP drops. */
    private static final int WAVE_LEVEL = 3;
    private static final String[][] STAGE_NOTES = {
        {"BAG TOSSES AND BODY STOMPS", "FASTER, STOMPS MORE OFTEN", "ENRAGED: TOXIC SLIME TRAIL"},
        {"SPIKE VOLLEYS AND JUMPS", "+ LEAF BURROW AMBUSH", "FRENZY: DOUBLE JUMPS"},
        {"ROTTEN PRODUCE BARRAGE", "+ CAN SOLDIERS, SHOCKWAVES", "WARP + CROWN BOOMERANG"},
        {"GEYSERS BURST FROM RED RINGS", "+ TIDE SURGE FOAM LINE", "+ SLUDGELINGS CRAWL TO BINS"},
        {"CHARGES, HONKS, OIL SLICKS", "+ SMOG CLOUDS CHASE YOU", "GRIDLOCK: DOUBLE CHARGES"},
    };
    private static final Color[] STAGE_COLORS = {
        new Color(120, 200, 80), new Color(230, 150, 50), new Color(220, 60, 50)
    };

    // Boss Lab choices last for the session.
    private static int devLevel;
    private static int devStage = 1;
    private static boolean devAutoRespawn = true;

    // ------------------------------------------------------------------ layout (logical pixels)

    private static final int PANEL_W = 880, PANEL_Y = 210, PANEL_H = 444, ROW_H = 80;
    private static final int TAB_W = 220, TAB_H = 46, TAB_GAP = 8;
    private static final int CTRL_H = 34, VOLUME_STEP = 5, SEGMENTS = 20, SEG_W = 10, SEG_GAP = 2;
    private static final int BAR_W = SEGMENTS * (SEG_W + SEG_GAP) - SEG_GAP;
    private static final int DEV_HEADER = 64;

    // ------------------------------------------------------------------ palette & type

    private static final Color NAVY = Constants.COLOR_PANEL_NAVY;
    private static final Color NAVY_DEEP = new Color(15, 23, 32, 235);
    private static final Color BORDER = Constants.COLOR_PANEL_BORDER;
    private static final Color TEAL = Constants.COLOR_TEAL;
    private static final Color TEAL_DARK = Constants.COLOR_TEAL_DARK;
    private static final Color SHADOW = new Color(10, 16, 26);
    private static final Color DEV_ORANGE = new Color(255, 170, 60);
    private static final Color DEV_BROWN = new Color(64, 42, 14, 225);
    private static final Color LEAF_DARK = new Color(36, 148, 82);
    private static final Color LEAF_LIGHT = new Color(178, 244, 120);
    private static final Color SEG_EMPTY = new Color(20, 30, 44);

    private static final PixelFont.Style TITLE_ECO = new PixelFont.Style(
            new Color(178, 244, 120), new Color(36, 148, 82), new Color(220, 255, 170),
            new Color(22, 84, 52), 2, new Color(10, 28, 18), true);
    private static final PixelFont.Style TITLE_GOLD = new PixelFont.Style(
            new Color(255, 238, 118), new Color(244, 146, 36), new Color(255, 252, 200),
            new Color(140, 72, 22), 2, new Color(40, 20, 8), true);
    private static final PixelFont.Style TAGLINE = new PixelFont.Style(
            new Color(52, 96, 40), new Color(40, 74, 30), null, new Color(196, 182, 130), 1, null);
    private static final PixelFont.Style LABEL = new PixelFont.Style(
            new Color(236, 240, 228), new Color(196, 214, 200), null, SHADOW, 1, null, true);
    private static final PixelFont.Style LABEL_SELECTED = new PixelFont.Style(
            new Color(255, 255, 240), new Color(214, 255, 196), null, new Color(8, 60, 44), 1, null, true);
    private static final PixelFont.Style DIM = flat(Constants.COLOR_TEXT_DIM, false);
    private static final PixelFont.Style LIGHT = flat(Constants.COLOR_TEXT_LIGHT, false);
    private static final PixelFont.Style WHITE = flat(new Color(236, 240, 228), true);
    private static final PixelFont.Style GOLD = flat(Constants.COLOR_GOLD, true);
    private static final PixelFont.Style TEAL_TEXT = flat(TEAL, true);
    private static final PixelFont.Style ORANGE = flat(DEV_ORANGE, true);
    private static final PixelFont.Style DARK = new PixelFont.Style(
            new Color(24, 32, 44), new Color(24, 32, 44), null, null, 0, null, true);
    private static final PixelFont.Style LAUNCH_TEXT = new PixelFont.Style(
            new Color(60, 30, 6), new Color(40, 20, 4), null, new Color(255, 236, 160), 1, null, true);

    private static PixelFont.Style flat(Color c, boolean bold) {
        return new PixelFont.Style(c, c, null, SHADOW, 1, null, bold);
    }

    // ------------------------------------------------------------------ state

    private final SettingsListener listener;
    private final EcoLoopBackground background;
    private final List<Tab> tabs = new ArrayList<>();
    private Tab tab = Tab.AUDIO;
    private int selected;
    private int dragRow = -1;
    private int lastMouseX = -1, lastMouseY = -1;
    private int heldKey;
    private long heldSince, lastRepeat;
    private String flash = "";
    private double flashUntil;

    // layout, rebuilt every frame for the current canvas size
    private int width = Constants.WINDOW_WIDTH, height = Constants.WINDOW_HEIGHT;
    private int px, py, pw, ph;
    private final Rectangle backButton = new Rectangle();
    private final Rectangle resetButton = new Rectangle();
    private final List<Rectangle> tabRects = new ArrayList<>();

    /**
     * @param background the main menu's animated backdrop (shared, it is costly to build)
     * @param developer  true for the developer account: adds the Developer tab
     */
    public SettingsManager(SettingsListener listener, EcoLoopBackground background, boolean developer) {
        this.listener = listener;
        this.background = background;
        tabs.add(Tab.AUDIO);
        tabs.add(Tab.GAMEPLAY);
        if (developer) tabs.add(Tab.DEVELOPER);
    }

    /** Called when the screen opens: starts on the Audio tab. */
    public void open() {
        tab = Tab.AUDIO;
        selected = 0;
        dragRow = -1;
        flash = "";
    }

    private Row[] rows() {
        return switch (tab) {
            case AUDIO -> AUDIO_ROWS;
            case GAMEPLAY -> GAMEPLAY_ROWS;
            case DEVELOPER -> DEV_ROWS;
        };
    }

    // ------------------------------------------------------------------ input

    public void handleInput(InputHandler input, int w, int h) {
        layout(w, h);
        Row[] rows = rows();

        if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE) || input.isKeyJustPressed(KeyEvent.VK_BACK_SPACE)) {
            back();
            return;
        }
        if (input.isKeyJustPressed(KeyEvent.VK_Q) || input.isKeyJustPressed(KeyEvent.VK_PAGE_UP)) switchTab(-1);
        if (input.isKeyJustPressed(KeyEvent.VK_E) || input.isKeyJustPressed(KeyEvent.VK_PAGE_DOWN)) switchTab(1);
        rows = rows();

        if (input.isKeyJustPressed(KeyEvent.VK_UP) || input.isKeyJustPressed(KeyEvent.VK_W)) moveSelection(-1, rows);
        if (input.isKeyJustPressed(KeyEvent.VK_DOWN) || input.isKeyJustPressed(KeyEvent.VK_S)) moveSelection(1, rows);
        int step = adjustStep(input);
        if (step != 0) adjust(rows[selected], step);
        if (input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE)) {
            activate(rows[selected]);
        }

        // hovering a row selects it, like the main menu
        int mx = input.getMouseX(), my = input.getMouseY();
        if (mx != lastMouseX || my != lastMouseY) {
            lastMouseX = mx;
            lastMouseY = my;
            int hover = rowAt(mx, my, rows);
            if (hover >= 0 && dragRow < 0) selected = hover;
        }

        // dragging a volume slider
        if (dragRow >= 0) {
            if (input.isMousePressed() && dragRow < rows.length) {
                setVolume(rows[dragRow], volumeAt(mx, rowTop(dragRow)));
            } else {
                if (dragRow < rows.length && rows[dragRow] != Row.MUSIC) SoundFx.play(SoundFx.Sound.BLIP);
                dragRow = -1;
            }
        }

        Point click = input.consumeMouseClick();
        if (click != null) handleClick(click, rows);
    }

    private void handleClick(Point c, Row[] rows) {
        for (int i = 0; i < tabRects.size(); i++) {
            if (tabRects.get(i).contains(c)) {
                if (tabs.get(i) != tab) {
                    tab = tabs.get(i);
                    selected = 0;
                    SoundFx.play(SoundFx.Sound.TAB);
                }
                return;
            }
        }
        if (backButton.contains(c)) {
            back();
            return;
        }
        if (resetButton.contains(c)) {
            resetDefaults();
            return;
        }
        for (int i = 0; i < rows.length; i++) {
            int top = rowTop(i);
            Row row = rows[i];
            switch (row.kind) {
                case SLIDER -> {
                    if (minusRect(top).contains(c)) { selected = i; adjust(row, -1); return; }
                    if (plusRect(top).contains(c)) { selected = i; adjust(row, 1); return; }
                    Rectangle bar = barRect(top);
                    bar.grow(6, 8);
                    if (bar.contains(c)) {
                        selected = i;
                        dragRow = i;
                        setVolume(row, volumeAt(c.x, top));
                        return;
                    }
                }
                case TOGGLE -> {
                    if (toggleRect(top).contains(c)) { selected = i; activate(row); return; }
                }
                case BUTTON -> {
                    if (buttonRect(row, top).contains(c)) { selected = i; activate(row); return; }
                }
                case LEVEL -> {
                    if (prevRect(top).contains(c)) { selected = i; adjust(row, -1); return; }
                    if (nextRect(top).contains(c) || levelBox(top).contains(c)) { selected = i; adjust(row, 1); return; }
                }
                case STAGE -> {
                    for (int s = 0; s < 3; s++) {
                        if (chipRect(top, s).contains(c)) {
                            selected = i;
                            if (devStage != s + 1) {
                                devStage = s + 1;
                                SoundFx.play(SoundFx.Sound.BLIP);
                            }
                            return;
                        }
                    }
                }
            }
        }
    }

    /** -1 / +1 for A/D or the arrows, repeating while held. */
    private int adjustStep(InputHandler input) {
        long now = System.nanoTime();
        int[][] keys = {{KeyEvent.VK_LEFT, -1}, {KeyEvent.VK_A, -1}, {KeyEvent.VK_RIGHT, 1}, {KeyEvent.VK_D, 1}};
        for (int[] k : keys) {
            if (input.isKeyJustPressed(k[0])) {
                heldKey = k[0];
                heldSince = lastRepeat = now;
                return k[1];
            }
        }
        if (heldKey != 0 && !input.isKeyDown(heldKey)) heldKey = 0;
        if (heldKey != 0 && rows()[selected].kind == Kind.SLIDER
                && now - heldSince > 350_000_000L && now - lastRepeat > 70_000_000L) {
            lastRepeat = now;
            return heldKey == KeyEvent.VK_LEFT || heldKey == KeyEvent.VK_A ? -1 : 1;
        }
        return 0;
    }

    private void moveSelection(int step, Row[] rows) {
        selected = Math.floorMod(selected + step, rows.length);
        SoundFx.play(SoundFx.Sound.BLIP);
    }

    private void switchTab(int step) {
        int i = Math.floorMod(tabs.indexOf(tab) + step, tabs.size());
        if (tabs.get(i) == tab) return;
        tab = tabs.get(i);
        selected = 0;
        dragRow = -1;
        SoundFx.play(SoundFx.Sound.TAB);
    }

    private void back() {
        SoundFx.play(SoundFx.Sound.TAB);
        listener.onBackToMenu();
    }

    /** Left / right on a row. */
    private void adjust(Row row, int step) {
        switch (row.kind) {
            case SLIDER -> {
                int before = volume(row);
                setVolume(row, before + step * VOLUME_STEP);
                if (volume(row) != before && row != Row.MUSIC) SoundFx.play(SoundFx.Sound.BLIP);
            }
            case TOGGLE -> {
                boolean on = step > 0;
                if (toggleValue(row) != on) activate(row);
            }
            case LEVEL -> {
                devLevel = Math.floorMod(devLevel + step, LEVEL_KEYS.length);
                SoundFx.play(SoundFx.Sound.BLIP);
            }
            case STAGE -> {
                int next = Math.max(1, Math.min(3, devStage + step));
                if (next != devStage) {
                    devStage = next;
                    SoundFx.play(SoundFx.Sound.BLIP);
                }
            }
            case BUTTON -> { }
        }
    }

    /** Enter / click on a row. */
    private void activate(Row row) {
        switch (row) {
            case SOUND -> {
                SoundFx.setEnabled(!SoundFx.isEnabled());
                SoundFx.play(SoundFx.Sound.BLIP);   // silent when it was just muted
            }
            case SHAKE -> {
                GameSettings.setScreenShake(!GameSettings.screenShake());
                SoundFx.play(SoundFx.Sound.BLIP);
            }
            case HINTS -> {
                GameSettings.setKeyHints(!GameSettings.keyHints());
                SoundFx.play(SoundFx.Sound.BLIP);
            }
            case DEV_RESPAWN -> {
                devAutoRespawn = !devAutoRespawn;
                SoundFx.play(SoundFx.Sound.BLIP);
            }
            case TEST -> {
                if (!SoundFx.isEnabled()) showFlash("SOUND IS OFF - TURN IT ON ABOVE");
                else if (SoundFx.getSfxVolume() == 0 || SoundFx.getMasterVolume() == 0) showFlash("VOLUME IS AT 0%");
                SoundFx.play(SoundFx.Sound.COIN);
            }
            case DEV_LAUNCH -> {
                SoundFx.play(SoundFx.Sound.FANFARE);
                listener.onDevBossLaunch(LEVEL_KEYS[devLevel], devStage, devAutoRespawn);
            }
            case DEV_LEVEL -> adjust(row, 1);
            case DEV_STAGE -> adjust(row, devStage >= 3 ? -2 : 1);
            default -> { }
        }
    }

    private void resetDefaults() {
        SoundFx.setMasterVolume(SoundFx.DEFAULT_VOLUME);
        SoundFx.setMusicVolume(SoundFx.DEFAULT_VOLUME);
        SoundFx.setSfxVolume(SoundFx.DEFAULT_VOLUME);
        if (!SoundFx.isEnabled()) SoundFx.setEnabled(true);
        GameSettings.setScreenShake(true);
        GameSettings.setKeyHints(true);
        SoundFx.play(SoundFx.Sound.TAB);
        showFlash("AUDIO AND GAMEPLAY RESET TO DEFAULTS");
    }

    private void showFlash(String message) {
        flash = message;
        flashUntil = seconds() + 2.5;
    }

    private static int volume(Row row) {
        return switch (row) {
            case MASTER -> SoundFx.getMasterVolume();
            case MUSIC -> SoundFx.getMusicVolume();
            default -> SoundFx.getSfxVolume();
        };
    }

    private static void setVolume(Row row, int percent) {
        switch (row) {
            case MASTER -> SoundFx.setMasterVolume(percent);
            case MUSIC -> SoundFx.setMusicVolume(percent);
            case SFX -> SoundFx.setSfxVolume(percent);
            default -> { }
        }
    }

    private static boolean toggleValue(Row row) {
        return switch (row) {
            case SOUND -> SoundFx.isEnabled();
            case SHAKE -> GameSettings.screenShake();
            case HINTS -> GameSettings.keyHints();
            case DEV_RESPAWN -> devAutoRespawn;
            default -> false;
        };
    }

    /** Slider value under mouse x, snapped to the volume step. */
    private int volumeAt(int x, int top) {
        Rectangle bar = barRect(top);
        double k = (x - bar.x) / (double) bar.width;
        int v = (int) Math.round(Math.max(0, Math.min(1, k)) * 100 / VOLUME_STEP) * VOLUME_STEP;
        return Math.max(0, Math.min(100, v));
    }

    private int rowAt(int x, int y, Row[] rows) {
        if (x < px || x > px + pw) return -1;
        for (int i = 0; i < rows.length; i++) {
            int top = rowTop(i);
            if (y >= top && y < top + ROW_H) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ geometry

    private void layout(int w, int h) {
        width = w;
        height = h;
        pw = Math.min(PANEL_W, w - 40);
        px = (w - pw) / 2;
        int extra = Math.max(0, (h - Constants.WINDOW_HEIGHT) / 2);   // centre on tall canvases
        py = PANEL_Y + extra;
        ph = PANEL_H;
        tabRects.clear();
        for (int i = 0; i < tabs.size(); i++) {
            tabRects.add(new Rectangle(px + 24 + i * (TAB_W + TAB_GAP), py - TAB_H + 2, TAB_W, TAB_H));
        }
        int by = py + ph + 18;
        int backW = 220, resetW = 300, gap = 20;
        int bx = (w - backW - gap - resetW) / 2;
        resetButton.setBounds(bx, by, resetW, 48);
        backButton.setBounds(bx + resetW + gap, by, backW, 48);
    }

    private int rowTop(int i) {
        return py + (tab == Tab.DEVELOPER ? DEV_HEADER + 6 : 22) + i * ROW_H;
    }

    private int controlRight() { return px + pw - 36; }

    private int controlY(int top) { return top + (ROW_H - CTRL_H) / 2; }

    private Rectangle plusRect(int top) {
        return new Rectangle(controlRight() - 70 - CTRL_H, controlY(top), CTRL_H, CTRL_H);
    }

    private Rectangle barRect(int top) {
        Rectangle plus = plusRect(top);
        return new Rectangle(plus.x - 12 - BAR_W, top + (ROW_H - 22) / 2, BAR_W, 22);
    }

    private Rectangle minusRect(int top) {
        return new Rectangle(barRect(top).x - 12 - CTRL_H, controlY(top), CTRL_H, CTRL_H);
    }

    private Rectangle toggleRect(int top) {
        return new Rectangle(controlRight() - 112, controlY(top), 112, CTRL_H);
    }

    private Rectangle buttonRect(Row row, int top) {
        int w = row == Row.DEV_LAUNCH ? 330 : 170;
        int h = row == Row.DEV_LAUNCH ? 46 : 40;
        return new Rectangle(controlRight() - w, top + (ROW_H - h) / 2, w, h);
    }

    private Rectangle nextRect(int top) {
        return new Rectangle(controlRight() - CTRL_H, controlY(top), CTRL_H, CTRL_H);
    }

    private Rectangle levelBox(int top) {
        return new Rectangle(nextRect(top).x - 8 - 290, controlY(top), 290, CTRL_H);
    }

    private Rectangle prevRect(int top) {
        return new Rectangle(levelBox(top).x - 8 - CTRL_H, controlY(top), CTRL_H, CTRL_H);
    }

    private Rectangle chipRect(int top, int index) {
        int chipW = 70, gap = 10;
        int x = controlRight() - (3 - index) * chipW - (2 - index) * gap;
        return new Rectangle(x, controlY(top), chipW, CTRL_H);
    }

    // ------------------------------------------------------------------ render

    public void render(Graphics2D g, int w, int h) {
        layout(w, h);
        background.render(g, w, h);
        g.setColor(new Color(6, 12, 18, 120));     // veil so the panel reads over the busy scene
        g.fillRect(0, 0, w, h);

        int extra = py - PANEL_Y;
        drawTitle(g, extra);
        drawTagline(g, extra);
        drawPanel(g, px, py, pw, ph, tab == Tab.DEVELOPER ? DEV_ORANGE : TEAL);
        drawTabs(g);

        Point mouse = new Point(lastMouseX, lastMouseY);
        Row[] rows = rows();
        if (tab == Tab.DEVELOPER) drawDevHeader(g);
        for (int i = 0; i < rows.length; i++) drawRow(g, rows[i], i, mouse);
        if (tab == Tab.GAMEPLAY) drawControls(g);
        if (tab == Tab.DEVELOPER) drawDevKeys(g);

        drawBottom(g, mouse);
    }

    private void drawTitle(Graphics2D g, int extra) {
        int scale = 6;
        String a = "SETTINGS", b = "& AUDIO";
        int gap = 4 * scale;
        int aw = PixelFont.width(a, scale, true), bw = PixelFont.width(b, scale, true);
        int x = (width - aw - gap - bw) / 2, y = 30 + extra;
        PixelFont.draw(g, a, x, y, scale, TITLE_ECO);
        PixelFont.draw(g, b, x + aw + gap, y, scale, TITLE_GOLD);

        // a music note bobbing beside the title, and a sprout swaying on the first letter
        double t = seconds();
        int bob = (int) Math.round(Math.sin(t * 3.0) * 3);
        PixelFont.draw(g, "♪", x + aw + gap + bw + 14, y + 4 + bob, 4, TITLE_GOLD);
        int sway = (int) Math.round(Math.sin(t * 2.2) * 2);
        PixelFont.drawIcon(g, PixelFont.SPROUT, x + 2 + sway, y - 7 * 4 + 4, 4);
    }

    private void drawTagline(Graphics2D g, int extra) {
        String tagline = "TUNE YOUR ECO ADVENTURE";
        int scale = 2;
        int textW = PixelFont.width(tagline, scale);
        int leafW = PixelFont.LEAF.w() * scale;
        int gap = 10;
        int tw = textW + 2 * (leafW + gap) + 32;
        int tx = (width - tw) / 2, ty = 106 + extra, th = 32;
        g.setColor(Constants.COLOR_CREAM);
        g.fillRoundRect(tx, ty, tw, th, 4, 4);
        g.setColor(new Color(214, 204, 160));
        g.fillRect(tx + 2, ty + th - 5, tw - 4, 3);
        g.setColor(TEAL_DARK);
        g.drawRoundRect(tx, ty, tw, th, 4, 4);
        int leafY = ty + (th - PixelFont.LEAF.h() * scale) / 2;
        PixelFont.drawIcon(g, PixelFont.LEAF, tx + 16, leafY, scale);
        PixelFont.draw(g, tagline, tx + 16 + leafW + gap, ty + (th - PixelFont.GLYPH_H * scale) / 2 - 1, scale, TAGLINE);
        Graphics2D m = (Graphics2D) g.create();
        m.translate(tx + tw - 16, 0);
        m.scale(-1, 1);
        PixelFont.drawIcon(m, PixelFont.LEAF, 0, leafY, scale);
        m.dispose();
    }

    private void drawTabs(Graphics2D g) {
        Point mouse = new Point(lastMouseX, lastMouseY);
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            Rectangle r = tabRects.get(i);
            boolean active = t == tab;
            boolean hover = r.contains(mouse);
            boolean dev = t == Tab.DEVELOPER;
            Color fill = active ? (dev ? DEV_BROWN : TEAL_DARK) : hover ? new Color(40, 54, 76, 240) : NAVY_DEEP;
            Color edge = active ? (dev ? DEV_ORANGE : TEAL) : BORDER;
            int lift = active ? 0 : 6;
            // only the part above the panel shows; the active tab opens into the panel
            Graphics2D c = (Graphics2D) g.create();
            c.clipRect(r.x - 2, r.y - 2, r.width + 6, py - r.y + 1);
            c.setColor(SHADOW);
            c.fillRoundRect(r.x + 2, r.y + lift + 2, r.width, r.height + 12, 8, 8);
            c.setColor(fill);
            c.fillRoundRect(r.x, r.y + lift, r.width, r.height + 12, 8, 8);
            c.setColor(edge);
            c.setStroke(new BasicStroke(2));
            c.drawRoundRect(r.x, r.y + lift, r.width, r.height + 12, 8, 8);
            c.dispose();
            if (active) {
                g.setColor(fill);
                g.fillRect(r.x + 1, py - 1, r.width - 1, 3);
            }
            PixelFont.Style st = active ? (dev ? ORANGE : LABEL_SELECTED) : dev ? ORANGE : LABEL;
            int tw = PixelFont.width(t.label, 3, true);
            int ty = r.y + lift + (r.height - lift - PixelFont.GLYPH_H * 3) / 2 + 1;
            PixelFont.draw(g, t.label, r.x + (r.width - tw) / 2, ty, 3, st);
        }
        if (tabs.size() > 1) {
            Rectangle last = tabRects.get(tabs.size() - 1);
            PixelFont.draw(g, "Q / E", last.x + last.width + 16, last.y + 20, 2, DIM);
        }
    }

    private void drawRow(Graphics2D g, Row row, int index, Point mouse) {
        int top = rowTop(index);
        boolean sel = index == selected;
        if (index > 0) {
            g.setColor(new Color(BORDER.getRed(), BORDER.getGreen(), BORDER.getBlue(), 140));
            g.fillRect(px + 30, top - 1, pw - 60, 2);
        }
        if (sel) {
            Color accent = tab == Tab.DEVELOPER ? DEV_ORANGE : TEAL;
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 34));
            g.fillRoundRect(px + 10, top + 5, pw - 20, ROW_H - 10, 8, 8);
            g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 110));
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(px + 10, top + 5, pw - 20, ROW_H - 10, 8, 8);
            int sway = (int) Math.round(Math.sin(seconds() * 4) * 1.5);
            PixelFont.drawIcon(g, PixelFont.SPROUT, px + 20 + sway, top + 16, 3);
        }

        String label = row.label, desc = row.desc;
        if (row == Row.DEV_LEVEL) desc = "BOSS: " + BOSS_NAMES[devLevel];
        if (row == Row.DEV_STAGE) {
            label = devLevel == WAVE_LEVEL ? "START AT WAVE" : "START AT PHASE";
            desc = STAGE_NOTES[devLevel][devStage - 1];
        }
        int lx = px + 56;
        PixelFont.draw(g, label, lx, top + 16, 3, sel ? LABEL_SELECTED : LABEL);
        PixelFont.draw(g, desc, lx, top + 46, 2, row == Row.DEV_STAGE ? GOLD : DIM);

        switch (row.kind) {
            case SLIDER -> drawSlider(g, row, top, mouse);
            case TOGGLE -> drawToggle(g, toggleRect(top), toggleValue(row), mouse);
            case BUTTON -> drawButton(g, row, top, mouse);
            case LEVEL -> drawLevelSelector(g, top, mouse);
            case STAGE -> drawStageChips(g, top, mouse);
        }
    }

    private void drawSlider(Graphics2D g, Row row, int top, Point mouse) {
        int value = volume(row);
        boolean muted = !SoundFx.isEnabled();
        drawSmallButton(g, minusRect(top), "-", mouse);
        drawSmallButton(g, plusRect(top), "+", mouse);

        Rectangle bar = barRect(top);
        g.setColor(SHADOW);
        g.fillRect(bar.x - 3, bar.y - 3, bar.width + 6, bar.height + 6);
        g.setColor(BORDER);
        g.drawRect(bar.x - 3, bar.y - 3, bar.width + 5, bar.height + 5);
        int filled = (int) Math.round(value / 100.0 * SEGMENTS);
        for (int s = 0; s < SEGMENTS; s++) {
            int sx = bar.x + s * (SEG_W + SEG_GAP);
            if (s < filled) {
                Color c = mix(LEAF_DARK, LEAF_LIGHT, s / (double) (SEGMENTS - 1));
                if (muted) c = mix(c, new Color(90, 100, 110), 0.75);
                g.setColor(c);
                g.fillRect(sx, bar.y, SEG_W, bar.height);
                g.setColor(new Color(255, 255, 255, muted ? 30 : 70));
                g.fillRect(sx, bar.y, SEG_W, 4);
                g.setColor(new Color(0, 0, 0, 50));
                g.fillRect(sx, bar.y + bar.height - 4, SEG_W, 4);
            } else {
                g.setColor(SEG_EMPTY);
                g.fillRect(sx, bar.y, SEG_W, bar.height);
            }
        }
        // handle: a cream knob riding on the fill
        int kx = bar.x + (int) Math.round(value / 100.0 * bar.width) - 4;
        g.setColor(SHADOW);
        g.fillRect(kx + 1, bar.y - 6, 10, bar.height + 14);
        g.setColor(muted ? new Color(170, 170, 160) : Constants.COLOR_CREAM);
        g.fillRect(kx, bar.y - 7, 8, bar.height + 14);
        g.setColor(TEAL_DARK);
        g.fillRect(kx + 2, bar.y + bar.height / 2 - 4, 4, 8);

        String text = muted ? "MUTED" : value + "%";
        PixelFont.Style st = muted ? DIM : value == 0 ? DIM : GOLD;
        int tw = PixelFont.width(text, 2, st == GOLD);
        PixelFont.draw(g, text, controlRight() - tw, top + (ROW_H - PixelFont.GLYPH_H * 2) / 2, 2, st);
    }

    private void drawToggle(Graphics2D g, Rectangle r, boolean on, Point mouse) {
        boolean hover = r.contains(mouse);
        g.setColor(SHADOW);
        g.fillRoundRect(r.x + 2, r.y + 2, r.width, r.height, 10, 10);
        g.setColor(on ? TEAL_DARK : NAVY_DEEP);
        g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g.setColor(on ? TEAL : BORDER);
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        if (hover) {
            g.setColor(new Color(255, 255, 255, 28));
            g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        }
        int knob = r.height - 10;
        int kx = on ? r.x + r.width - knob - 5 : r.x + 5;
        g.setColor(SHADOW);
        g.fillRect(kx + 1, r.y + 6, knob, knob);
        g.setColor(on ? Constants.COLOR_CREAM : new Color(120, 134, 152));
        g.fillRect(kx, r.y + 5, knob, knob);
        if (on) PixelFont.drawIcon(g, PixelFont.LEAF, kx + (knob - PixelFont.LEAF.w() * 2) / 2,
                r.y + 5 + (knob - PixelFont.LEAF.h() * 2) / 2, 2);
        String label = on ? "ON" : "OFF";
        PixelFont.Style st = on ? LABEL_SELECTED : DIM;
        int area = r.width - knob - 10;
        int ax = on ? r.x + 5 : r.x + knob + 10;
        int tw = PixelFont.width(label, 3, on);
        PixelFont.draw(g, label, ax + (area - tw) / 2, r.y + (r.height - PixelFont.GLYPH_H * 3) / 2, 3, st);
    }

    private void drawButton(Graphics2D g, Row row, int top, Point mouse) {
        Rectangle r = buttonRect(row, top);
        boolean hover = r.contains(mouse) || rows()[selected] == row;
        if (row == Row.DEV_LAUNCH) {
            double pulse = 0.5 + 0.5 * Math.sin(seconds() * 4);
            g.setColor(SHADOW);
            g.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 8, 8);
            g.setColor(hover ? mix(new Color(255, 214, 90), new Color(255, 236, 150), pulse) : new Color(244, 176, 50));
            g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
            g.setColor(new Color(255, 248, 210, 120));
            g.fillRect(r.x + 4, r.y + 4, r.width - 8, 4);
            g.setColor(new Color(140, 72, 22));
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
            String label = "▶ START FIGHT";
            int tw = PixelFont.width(label, 3, true);
            PixelFont.draw(g, label, r.x + (r.width - tw) / 2, r.y + (r.height - PixelFont.GLYPH_H * 3) / 2, 3, LAUNCH_TEXT);
            return;
        }
        drawPlate(g, r, hover);
        String label = "▶ PLAY";
        int tw = PixelFont.width(label, 3, true);
        PixelFont.draw(g, label, r.x + (r.width - tw) / 2, r.y + (r.height - PixelFont.GLYPH_H * 3) / 2, 3,
                hover ? LABEL_SELECTED : LABEL);
    }

    private void drawLevelSelector(Graphics2D g, int top, Point mouse) {
        drawSmallButton(g, prevRect(top), "<", mouse);
        drawSmallButton(g, nextRect(top), ">", mouse);
        Rectangle box = levelBox(top);
        g.setColor(SHADOW);
        g.fillRoundRect(box.x + 2, box.y + 2, box.width, box.height, 6, 6);
        g.setColor(NAVY_DEEP);
        g.fillRoundRect(box.x, box.y, box.width, box.height, 6, 6);
        g.setColor(DEV_ORANGE);
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(box.x, box.y, box.width, box.height, 6, 6);
        String num = "LV " + (devLevel + 1);
        String name = LEVEL_TITLES[devLevel];
        int nw = PixelFont.width(num, 2, true), gap = 12, tw = nw + gap + PixelFont.width(name, 2, true);
        int tx = box.x + (box.width - tw) / 2, ty = box.y + (box.height - PixelFont.GLYPH_H * 2) / 2;
        PixelFont.draw(g, num, tx, ty, 2, ORANGE);
        PixelFont.draw(g, name, tx + nw + gap, ty, 2, WHITE);
    }

    private void drawStageChips(Graphics2D g, int top, Point mouse) {
        for (int s = 0; s < 3; s++) {
            Rectangle r = chipRect(top, s);
            boolean on = devStage == s + 1;
            boolean hover = r.contains(mouse);
            Color c = STAGE_COLORS[s];
            g.setColor(SHADOW);
            g.fillRoundRect(r.x + 2, r.y + 2, r.width, r.height, 6, 6);
            g.setColor(on ? c.darker() : NAVY_DEEP);
            g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
            g.setColor(on ? c : hover ? Constants.COLOR_TEXT_DIM : BORDER);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6);
            // a colour strip along the bottom: green, orange, red as the fight heats up
            g.setColor(on ? Constants.COLOR_CREAM : c);
            g.fillRect(r.x + 8, r.y + r.height - 7, r.width - 16, 3);
            String label = String.valueOf(s + 1);
            int tw = PixelFont.width(label, 3, true);
            PixelFont.draw(g, label, r.x + (r.width - tw) / 2, r.y + (r.height - 7 - PixelFont.GLYPH_H * 3) / 2, 3,
                    on ? LABEL_SELECTED : DIM);
        }
    }

    private void drawControls(Graphics2D g) {
        int top = rowTop(GAMEPLAY_ROWS.length) + 12;
        int left = px + 36, right = px + pw / 2 + 20;
        g.setColor(new Color(BORDER.getRed(), BORDER.getGreen(), BORDER.getBlue(), 140));
        g.fillRect(px + 30, top - 13, pw - 60, 2);
        PixelFont.draw(g, "CONTROLS", left, top, 3, TEAL_TEXT);
        String[][] a = {{"WASD", "MOVE"}, {"O", "PICK UP (L-CLICK)"}, {"P", "THROW (R-CLICK)"}, {"Q", "SWITCH ITEM"},
                {"H", "DRINK POTION"}};
        String[][] b = {{"F", "SCANNER"}, {"R", "RESTART LEVEL"}, {"ESC", "PAUSE MENU"}, {"F11", "FULL SCREEN"},
                {"SPACE", "GET OR THROW"}};
        int y = top + 38;
        for (int i = 0; i < a.length; i++) {
            int ry = y + i * 42;
            int kw = keycap(g, a[i][0], left, ry);
            PixelFont.draw(g, a[i][1], left + Math.max(kw, 64) + 14, ry + 6, 2, LIGHT);
            kw = keycap(g, b[i][0], right, ry);
            PixelFont.draw(g, b[i][1], right + Math.max(kw, 64) + 14, ry + 6, 2, LIGHT);
        }
    }

    private void drawDevHeader(Graphics2D g) {
        int x = px + 16, y = py + 14, w = pw - 32, h = 44;
        g.setColor(DEV_BROWN);
        g.fillRoundRect(x, y, w, h, 6, 6);
        g.setColor(new Color(DEV_ORANGE.getRed(), DEV_ORANGE.getGreen(), DEV_ORANGE.getBlue(), 160));
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(x, y, w, h, 6, 6);
        PixelFont.drawIcon(g, PixelFont.STAR, x + 14, y + (h - PixelFont.STAR.h() * 3) / 2, 3);
        int tx = x + 14 + PixelFont.STAR.w() * 3 + 12;
        PixelFont.draw(g, "BOSS LAB", tx, y + (h - PixelFont.GLYPH_H * 3) / 2, 3, GOLD);
        String sub = "ANY BOSS, ANY PHASE OR WAVE";
        int sw = PixelFont.width(sub, 2, true);
        PixelFont.draw(g, sub, x + w - 16 - sw, y + (h - PixelFont.GLYPH_H * 2) / 2, 2, ORANGE);
    }

    private void drawDevKeys(Graphics2D g) {
        String[][] keys = {{"F6", "NEXT PHASE/WAVE"}, {"F9", "BACK TO BOSS"}, {"F1", "KEY GUIDE"}};
        String lead = "IN GAME:";
        int gap = 22;
        int total = PixelFont.width(lead, 2) + gap;
        for (String[] k : keys) total += keycapWidth(k[0]) + 8 + PixelFont.width(k[1], 2) + gap;
        total -= gap;
        int x = px + (pw - total) / 2, y = py + ph - 44;
        PixelFont.draw(g, lead, x, y + 6, 2, DIM);
        x += PixelFont.width(lead, 2) + gap;
        for (String[] k : keys) {
            x += keycap(g, k[0], x, y) + 8;
            PixelFont.draw(g, k[1], x, y + 6, 2, LIGHT);
            x += PixelFont.width(k[1], 2) + gap;
        }
    }

    private void drawBottom(Graphics2D g, Point mouse) {
        boolean backHover = backButton.contains(mouse);
        drawPlate(g, backButton, backHover);
        String back = "BACK";
        PixelFont.draw(g, back, backButton.x + (backButton.width - PixelFont.width(back, 3, true)) / 2,
                backButton.y + (backButton.height - PixelFont.GLYPH_H * 3) / 2, 3, backHover ? LABEL_SELECTED : LABEL);
        boolean resetHover = resetButton.contains(mouse);
        drawPlate(g, resetButton, resetHover);
        String reset = "RESET DEFAULTS";
        PixelFont.draw(g, reset, resetButton.x + (resetButton.width - PixelFont.width(reset, 3, true)) / 2,
                resetButton.y + (resetButton.height - PixelFont.GLYPH_H * 3) / 2, 3, resetHover ? LABEL_SELECTED : LABEL);

        boolean showFlash = !flash.isEmpty() && seconds() < flashUntil;
        String hint = showFlash ? flash
                : "W/S: SELECT  •  A/D: ADJUST  •  ENTER: OK  •  Q/E: TAB  •  ESC: BACK";
        PixelFont.Style st = showFlash ? GOLD : DIM;
        int hw = PixelFont.width(hint, 2, st == GOLD);
        int hy = Math.min(height - 22, backButton.y + backButton.height + 16);
        g.setColor(new Color(6, 12, 18, 170));      // dark strip so the hint reads over the grass
        g.fillRoundRect((width - hw) / 2 - 14, hy - 6, hw + 28, PixelFont.GLYPH_H * 2 + 12, 6, 6);
        PixelFont.draw(g, hint, (width - hw) / 2, hy, 2, st);
    }

    // ------------------------------------------------------------------ primitives

    private static void drawPanel(Graphics2D g, int x, int y, int w, int h, Color accent) {
        g.setColor(SHADOW);
        g.fillRoundRect(x + 4, y + 4, w, h, 10, 10);
        g.setColor(NAVY);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 180));
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(x, y, w, h, 10, 10);
        g.setColor(new Color(255, 255, 255, 14));
        g.fillRect(x + 4, y + 4, w - 8, 3);
    }

    private static void drawPlate(Graphics2D g, Rectangle r, boolean highlighted) {
        g.setColor(SHADOW);
        g.fillRoundRect(r.x + 2, r.y + 2, r.width, r.height, 6, 6);
        g.setColor(highlighted ? TEAL_DARK : NAVY);
        g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
        g.setColor(highlighted ? TEAL : BORDER);
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6);
    }

    private static void drawSmallButton(Graphics2D g, Rectangle r, String label, Point mouse) {
        drawPlate(g, r, r.contains(mouse));
        int tw = PixelFont.width(label, 3, true);
        PixelFont.draw(g, label, r.x + (r.width - tw) / 2, r.y + (r.height - PixelFont.GLYPH_H * 3) / 2, 3, WHITE);
    }

    private static int keycapWidth(String key) {
        return Math.max(26, PixelFont.width(key, 2, true) + 14);
    }

    /** A pale key cap, like the in-game guide's. Returns its width. */
    private static int keycap(Graphics2D g, String key, int x, int y) {
        int w = keycapWidth(key), h = 24;
        g.setColor(new Color(12, 18, 28));
        g.fillRect(x, y + 2, w, h);
        g.setColor(new Color(214, 224, 234));
        g.fillRect(x, y, w, h - 1);
        g.setColor(new Color(160, 174, 192));
        g.fillRect(x, y + h - 5, w, 4);
        PixelFont.draw(g, key, x + (w - PixelFont.width(key, 2, true)) / 2, y + 4, 2, DARK);
        return w;
    }

    private static Color mix(Color a, Color b, double k) {
        k = Math.max(0, Math.min(1, k));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    private static double seconds() {
        return System.nanoTime() / 1e9;
    }
}
