package com.ecoquest.ui;

import com.ecoquest.core.InputHandler;
import com.ecoquest.data.LevelProgress;
import com.ecoquest.data.AccountStore;
import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.data.UserDatabase.LeaderboardEntry;
import com.ecoquest.util.Constants;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * The "Top Cleaners" leaderboard opened from the main menu. It ranks every cleaner registered on
 * this computer by total score (ties: more level stars, then name) and shares the main menu's look:
 * the animated eco backdrop, the two-tone pixel title, a cream tagline ribbon and a navy panel.
 * The top three get gold, silver and bronze rank badges; the signed-in cleaner's row is
 * highlighted, and a bar under the list always shows their own rank. Guests and the developer
 * account are never ranked.
 * <p>
 * Keyboard: W/S (arrows) scroll, Page Up/Down jump a page, Home/End go to the top/bottom,
 * Enter jumps to your own row, Esc goes back. Mouse: wheel scrolls, click Back.
 */
public class LeaderboardManager {

    /** Callback surface the owning {@code Game} implements. */
    public interface LeaderboardListener {
        void onBackToMenu();
    }

    // ------------------------------------------------------------------ layout (logical pixels)

    private static final int PANEL_W = 900, PANEL_Y = 160, PANEL_H = 480;
    private static final int ROW_H = 44, VISIBLE_ROWS = 8, LIST_TOP = 52;
    private static final int COL_RANK = 28, COL_NAME = 120, COL_ROLE = 430, COL_STARS = 650;
    private static final int SCORE_RIGHT = 40;   // score column is right-aligned this far from the panel edge
    private static final int WHEEL_ROWS = 2;     // rows scrolled per wheel click

    // ------------------------------------------------------------------ palette & type

    private static final Color NAVY = Constants.COLOR_PANEL_NAVY;
    private static final Color BORDER = Constants.COLOR_PANEL_BORDER;
    private static final Color TEAL = Constants.COLOR_TEAL;
    private static final Color TEAL_DARK = Constants.COLOR_TEAL_DARK;
    private static final Color SHADOW = new Color(10, 16, 26);
    private static final Color[] MEDALS = {
        new Color(255, 204, 40), new Color(200, 212, 226), new Color(214, 136, 64)
    };
    private static final Color[] MEDAL_EDGES = {
        new Color(176, 112, 10), new Color(110, 124, 144), new Color(120, 64, 22)
    };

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
    private static final PixelFont.Style WHITE = flat(new Color(236, 240, 228), false);
    private static final PixelFont.Style WHITE_BOLD = flat(new Color(236, 240, 228), true);
    private static final PixelFont.Style GOLD = flat(Constants.COLOR_GOLD, true);
    private static final PixelFont.Style TEAL_TEXT = flat(TEAL, true);
    private static final PixelFont.Style ORANGE = flat(new Color(255, 170, 60), true);
    private static final PixelFont.Style DARK = new PixelFont.Style(
            new Color(24, 32, 44), new Color(24, 32, 44), null, null, 0, null, true);

    private static PixelFont.Style flat(Color c, boolean bold) {
        return new PixelFont.Style(c, c, null, SHADOW, 1, null, bold);
    }

    // ------------------------------------------------------------------ state

    private final LeaderboardListener listener;
    private final AccountStore database;
    private final EcoLoopBackground background;
    private List<LeaderboardEntry> entries = List.of();
    private String error = "";
    private Account viewer;
    private int viewerIndex = -1;   // the signed-in cleaner's row, or -1 when not ranked
    private int scroll;
    private int lastMouseX = -1, lastMouseY = -1;

    // layout, rebuilt every frame for the current canvas size
    private int width = Constants.WINDOW_WIDTH, height = Constants.WINDOW_HEIGHT;
    private int px, py, pw, ph;
    private final Rectangle backButton = new Rectangle();

    /** @param background the main menu's animated backdrop (shared, it is costly to build) */
    public LeaderboardManager(LeaderboardListener listener, AccountStore database, EcoLoopBackground background) {
        this.listener = listener;
        this.database = database;
        this.background = background;
    }

    /** Called when the screen opens: reloads the rankings and scrolls to the viewer's row. */
    public void open(Account account, InputHandler input) {
        viewer = account;
        input.consumeWheel();   // drop wheel clicks made on other screens
        entries = List.of();
        viewerIndex = -1;
        scroll = 0;
        error = "LOADING THE CLEANER RECORDS...";
        // Online rankings come over the network, so they load off the game loop.
        int request = ++loadRequest;
        Thread loader = new Thread(() -> {
            List<LeaderboardEntry> loaded;
            String failure = "";
            try {
                loaded = database.getLeaderboard();
            } catch (IOException e) {
                loaded = List.of();
                failure = database.isOnline()
                        ? "COULD NOT REACH THE ECOQUEST SERVER" : "COULD NOT READ THE CLEANER RECORDS";
            }
            pendingLoad = new LoadResult(request, loaded, failure);
        }, "LeaderboardLoader");
        loader.setDaemon(true);
        loader.start();
    }

    /** A finished leaderboard load, handed from the loader thread to the game loop. */
    private record LoadResult(int request, List<LeaderboardEntry> entries, String error) { }
    private volatile LoadResult pendingLoad;
    private int loadRequest;

    /** Shows a finished load; called on the game loop so rendering never sees half an update. */
    private void applyPendingLoad() {
        LoadResult result = pendingLoad;
        if (result == null) return;
        pendingLoad = null;
        if (result.request() != loadRequest) return;   // an older load that finished late
        entries = result.entries();
        error = result.error();
        viewerIndex = -1;
        Account account = viewer;
        if (account != null && !account.isGuest()) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).username().equalsIgnoreCase(account.getUsername())) {
                    viewerIndex = i;
                    break;
                }
            }
        }
        scrollToViewer();
    }

    private void scrollToViewer() {
        scroll = viewerIndex < 0 ? 0 : clampScroll(viewerIndex - VISIBLE_ROWS / 2);
    }

    private int maxScroll() {
        return Math.max(0, entries.size() - VISIBLE_ROWS);
    }

    private int clampScroll(int value) {
        return Math.max(0, Math.min(maxScroll(), value));
    }

    // ------------------------------------------------------------------ input

    public void handleInput(InputHandler input, int w, int h) {
        applyPendingLoad();
        layout(w, h);
        if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE) || input.isKeyJustPressed(KeyEvent.VK_BACK_SPACE)) {
            back();
            return;
        }
        int before = scroll;
        if (input.isKeyJustPressed(KeyEvent.VK_UP) || input.isKeyJustPressed(KeyEvent.VK_W)) scroll--;
        if (input.isKeyJustPressed(KeyEvent.VK_DOWN) || input.isKeyJustPressed(KeyEvent.VK_S)) scroll++;
        if (input.isKeyJustPressed(KeyEvent.VK_PAGE_UP)) scroll -= VISIBLE_ROWS;
        if (input.isKeyJustPressed(KeyEvent.VK_PAGE_DOWN)) scroll += VISIBLE_ROWS;
        if (input.isKeyJustPressed(KeyEvent.VK_HOME)) scroll = 0;
        if (input.isKeyJustPressed(KeyEvent.VK_END)) scroll = maxScroll();
        if (input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE)) scrollToViewer();
        scroll = clampScroll(scroll + input.consumeWheel() * WHEEL_ROWS);
        if (scroll != before) SoundFx.play(SoundFx.Sound.BLIP);

        lastMouseX = input.getMouseX();
        lastMouseY = input.getMouseY();
        Point click = input.consumeMouseClick();
        if (click != null && backButton.contains(click)) back();
    }

    private void back() {
        SoundFx.play(SoundFx.Sound.TAB);
        listener.onBackToMenu();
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
        int backW = 220;
        backButton.setBounds((w - backW) / 2, py + ph + 18, backW, 48);
    }

    private int rowTop(int visibleIndex) {
        return py + LIST_TOP + visibleIndex * ROW_H;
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
        drawPanel(g, px, py, pw, ph);
        drawHeader(g);

        if (!error.isEmpty()) {
            drawCentered(g, error, py + LIST_TOP + VISIBLE_ROWS * ROW_H / 2 - 7, ORANGE);
        } else if (entries.isEmpty()) {
            drawCentered(g, "NO CLEANERS RANKED YET", py + LIST_TOP + VISIBLE_ROWS * ROW_H / 2 - 20, WHITE_BOLD);
            drawCentered(g, "REGISTER AND FINISH A PATROL TO CLAIM THE TOP SPOT!", py + LIST_TOP + VISIBLE_ROWS * ROW_H / 2 + 8, DIM);
        } else {
            for (int i = 0; i < VISIBLE_ROWS && scroll + i < entries.size(); i++) {
                drawRow(g, scroll + i, rowTop(i));
            }
            drawScrollbar(g);
        }

        drawViewerBar(g);
        drawBottom(g);
    }

    private void drawTitle(Graphics2D g, int extra) {
        int scale = 6;
        String a = "TOP", b = "CLEANERS";
        int gap = 4 * scale;
        int aw = PixelFont.width(a, scale, true), bw = PixelFont.width(b, scale, true);
        int x = (width - aw - gap - bw) / 2, y = 30 + extra;
        PixelFont.draw(g, a, x, y, scale, TITLE_ECO);
        PixelFont.draw(g, b, x + aw + gap, y, scale, TITLE_GOLD);

        // a star bobbing beside the title, and a sprout swaying on the first letter
        double t = seconds();
        int bob = (int) Math.round(Math.sin(t * 3.0) * 3);
        PixelFont.drawIcon(g, PixelFont.STAR_SHADOW, x + aw + gap + bw + 17, y + 7 + bob, 4);
        PixelFont.drawIcon(g, PixelFont.STAR, x + aw + gap + bw + 14, y + 4 + bob, 4);
        int sway = (int) Math.round(Math.sin(t * 2.2) * 2);
        PixelFont.drawIcon(g, PixelFont.SPROUT, x + 2 + sway, y - 7 * 4 + 4, 4);
    }

    private void drawTagline(Graphics2D g, int extra) {
        String tagline = "THE CLEANEST CREW IN TOWN";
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

    private void drawHeader(Graphics2D g) {
        int y = py + 20;
        PixelFont.draw(g, "RANK", px + COL_RANK, y, 2, TEAL_TEXT);
        PixelFont.draw(g, "CLEANER", px + COL_NAME, y, 2, TEAL_TEXT);
        PixelFont.draw(g, "ROLE", px + COL_ROLE, y, 2, TEAL_TEXT);
        PixelFont.draw(g, "STARS", px + COL_STARS, y, 2, TEAL_TEXT);
        String score = "SCORE";
        PixelFont.draw(g, score, px + pw - SCORE_RIGHT - PixelFont.width(score, 2, true), y, 2, TEAL_TEXT);
        g.setColor(new Color(TEAL.getRed(), TEAL.getGreen(), TEAL.getBlue(), 90));
        g.fillRect(px + 20, py + 44, pw - 40, 2);
    }

    private void drawRow(Graphics2D g, int index, int top) {
        LeaderboardEntry e = entries.get(index);
        boolean mine = index == viewerIndex;
        int rx = px + 16, rw = pw - 44;
        if (mine) {
            g.setColor(new Color(21, 128, 90, 150));
            g.fillRoundRect(rx, top + 2, rw, ROW_H - 4, 6, 6);
            g.setColor(TEAL);
            g.setStroke(new BasicStroke(2));
            g.drawRoundRect(rx, top + 2, rw, ROW_H - 4, 6, 6);
        } else if (index % 2 == 1) {
            g.setColor(new Color(255, 255, 255, 10));
            g.fillRoundRect(rx, top + 2, rw, ROW_H - 4, 6, 6);
        }

        int textY = top + (ROW_H - PixelFont.GLYPH_H * 2) / 2;
        int rank = rankOf(index);
        drawRankBadge(g, rank, px + COL_RANK, top);

        PixelFont.draw(g, e.username().toUpperCase(Locale.ROOT), px + COL_NAME, textY, 2, mine ? WHITE_BOLD : WHITE);
        PixelFont.draw(g, e.role().getDisplayName().toUpperCase(Locale.ROOT), px + COL_ROLE, textY, 2, DIM);

        int starY = top + (ROW_H - 8 * 2) / 2;
        PixelFont.drawIcon(g, e.stars() > 0 ? PixelFont.STAR : PixelFont.STAR_EMPTY, px + COL_STARS, starY, 2);
        String stars = e.stars() + "/" + LevelProgress.LEVELS * LevelProgress.MAX_STARS;
        PixelFont.draw(g, stars, px + COL_STARS + 26, textY, 2, LIGHT);

        String score = formatScore(e.score());
        PixelFont.draw(g, score, px + pw - SCORE_RIGHT - PixelFont.width(score, 2, true), textY, 2, GOLD);
    }

    /** Standard competition ranking: cleaners with the same score and stars share a rank (1, 1, 3). */
    private int rankOf(int index) {
        int i = index;
        LeaderboardEntry e = entries.get(index);
        while (i > 0 && entries.get(i - 1).score() == e.score() && entries.get(i - 1).stars() == e.stars()) i--;
        return i + 1;
    }

    private void drawRankBadge(Graphics2D g, int rank, int x, int top) {
        String label = String.valueOf(rank);   // the pixel font has no "#"
        int textY = top + (ROW_H - PixelFont.GLYPH_H * 2) / 2;
        if (rank > MEDALS.length) {
            PixelFont.draw(g, label, x + 6, textY, 2, LIGHT);
            return;
        }
        int bw = 60, bh = 28, by = top + (ROW_H - bh) / 2;
        g.setColor(SHADOW);
        g.fillRoundRect(x + 2, by + 2, bw, bh, 8, 8);
        g.setColor(MEDALS[rank - 1]);
        g.fillRoundRect(x, by, bw, bh, 8, 8);
        g.setColor(new Color(255, 255, 255, 90));
        g.fillRect(x + 4, by + 3, bw - 8, 3);
        g.setColor(MEDAL_EDGES[rank - 1]);
        g.setStroke(new BasicStroke(2));
        g.drawRoundRect(x, by, bw, bh, 8, 8);
        PixelFont.draw(g, label, x + (bw - PixelFont.width(label, 2, true)) / 2, textY, 2, DARK);
    }

    private void drawScrollbar(Graphics2D g) {
        if (entries.size() <= VISIBLE_ROWS) return;
        int x = px + pw - 20, y = rowTop(0) + 4, h = VISIBLE_ROWS * ROW_H - 8;
        g.setColor(new Color(20, 30, 44));
        g.fillRoundRect(x, y, 6, h, 6, 6);
        int thumbH = Math.max(24, h * VISIBLE_ROWS / entries.size());
        int thumbY = y + (h - thumbH) * scroll / Math.max(1, maxScroll());
        g.setColor(TEAL);
        g.fillRoundRect(x, thumbY, 6, thumbH, 6, 6);
    }

    /** The bar under the list: the signed-in cleaner's own rank, or why they are not ranked. */
    private void drawViewerBar(Graphics2D g) {
        int top = py + LIST_TOP + VISIBLE_ROWS * ROW_H + 10;
        g.setColor(new Color(TEAL.getRed(), TEAL.getGreen(), TEAL.getBlue(), 90));
        g.fillRect(px + 20, top - 6, pw - 40, 2);
        int barH = 44, textY = top + (barH - PixelFont.GLYPH_H * 2) / 2;
        g.setColor(new Color(15, 23, 32, 200));
        g.fillRoundRect(px + 16, top, pw - 32, barH, 6, 6);

        if (viewer == null || viewer.isGuest()) {
            String note = viewer != null && viewer.isDeveloper()
                    ? "THE DEVELOPER ACCOUNT IS NOT RANKED"
                    : "GUEST PATROLS ARE NOT RANKED - REGISTER A CLEANER ID TO JOIN";
            drawCentered(g, note, textY, DIM);
            return;
        }
        if (viewerIndex < 0) {
            drawCentered(g, "FINISH A PATROL TO APPEAR ON THE BOARD", textY, DIM);
            return;
        }
        LeaderboardEntry me = entries.get(viewerIndex);
        int x = px + 30;
        PixelFont.drawIcon(g, PixelFont.SPROUT, x, top + (barH - 7 * 2) / 2, 2);
        x += 26;
        PixelFont.draw(g, "YOUR RANK", x, textY, 2, DIM);
        x += PixelFont.width("YOUR RANK", 2) + 14;
        String rank = rankOf(viewerIndex) + " OF " + entries.size();
        PixelFont.draw(g, rank, x, textY, 2, WHITE_BOLD);
        x += PixelFont.width(rank, 2, true) + 30;
        String cleared = me.cleared() + "/" + LevelProgress.LEVELS + " LEVELS CLEARED";
        PixelFont.draw(g, cleared, x, textY, 2, LIGHT);

        String score = formatScore(me.score());
        int sx = px + pw - SCORE_RIGHT - PixelFont.width(score, 2, true);
        PixelFont.draw(g, score, sx, textY, 2, GOLD);
        PixelFont.draw(g, "SCORE", sx - 14 - PixelFont.width("SCORE", 2), textY, 2, DIM);
    }

    private void drawBottom(Graphics2D g) {
        Point mouse = new Point(lastMouseX, lastMouseY);
        boolean hover = backButton.contains(mouse);
        drawPlate(g, backButton, hover);
        String back = "BACK";
        PixelFont.draw(g, back, backButton.x + (backButton.width - PixelFont.width(back, 3, true)) / 2,
                backButton.y + (backButton.height - PixelFont.GLYPH_H * 3) / 2, 3, hover ? LABEL_SELECTED : LABEL);

        String hint = "W/S OR WHEEL: SCROLL  •  ENTER: FIND ME  •  ESC: BACK";
        int hw = PixelFont.width(hint, 2);
        int hy = Math.min(height - 22, backButton.y + backButton.height + 16);
        g.setColor(new Color(6, 12, 18, 170));      // dark strip so the hint reads over the grass
        g.fillRoundRect((width - hw) / 2 - 14, hy - 6, hw + 28, PixelFont.GLYPH_H * 2 + 12, 6, 6);
        PixelFont.draw(g, hint, (width - hw) / 2, hy, 2, DIM);
    }

    // ------------------------------------------------------------------ primitives

    private void drawCentered(Graphics2D g, String text, int y, PixelFont.Style style) {
        boolean bold = style == WHITE_BOLD || style == GOLD || style == ORANGE || style == TEAL_TEXT;
        PixelFont.draw(g, text, px + (pw - PixelFont.width(text, 2, bold)) / 2, y, 2, style);
    }

    private static String formatScore(int score) {
        return String.format(Locale.US, "%,d", score);
    }

    private static void drawPanel(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(SHADOW);
        g.fillRoundRect(x + 4, y + 4, w, h, 10, 10);
        g.setColor(NAVY);
        g.fillRoundRect(x, y, w, h, 10, 10);
        g.setColor(new Color(TEAL.getRed(), TEAL.getGreen(), TEAL.getBlue(), 180));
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

    private static double seconds() {
        return System.nanoTime() / 1e9;
    }
}
