package com.ecoquest.core;

import com.ecoquest.data.AccountNotFoundException;
import com.ecoquest.data.AccountStore;
import com.ecoquest.data.LevelProgress;
import com.ecoquest.data.ShopInventory;
import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.levels.beach.Level4Beach;
import com.ecoquest.levels.city.Level5City;
import com.ecoquest.levels.market.Level3Market;
import com.ecoquest.levels.park.Level2Park;
import com.ecoquest.levels.residential.Level1Residential;
import com.ecoquest.levels.tutorial.TutorialLevel;
import com.ecoquest.ui.LeaderboardManager;
import com.ecoquest.ui.LevelSelectManager;
import com.ecoquest.ui.MenuManager;
import com.ecoquest.ui.MusicPlayer;
import com.ecoquest.ui.SettingsManager;
import com.ecoquest.ui.ShopManager;
import com.ecoquest.ui.StoryManager;
import com.ecoquest.ui.UIManager;
import com.ecoquest.util.Constants;
import com.ecoquest.world.GamePanel;

import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.io.IOException;

/**
 * Core game controller. Owns the rendering surface, the dedicated
 * fixed-timestep game loop thread (60 FPS), and top-level transitions
 * between menu / playing / paused / game-over states. update() and
 * render() are fully decoupled passes.
 */
public class Game extends JPanel implements Runnable, MenuManager.MenuListener,
        LevelSelectManager.LevelSelectListener, ShopManager.ShopListener, SettingsManager.SettingsListener,
        LeaderboardManager.LeaderboardListener {

    private static final String[] LEVEL_NAMES = {
        "Residential", "Public Park", "Town Market", "Coastal Beach", "City Center"
    };
    /** Run name of the Training Yard tutorial (not one of the five levels). */
    private static final String TUTORIAL = "Tutorial";
    /** Healing potions paid the first time the tutorial is completed. */
    private static final int TUTORIAL_POTIONS = 2;

    private Thread gameThread;
    private volatile boolean running = false;
    /** The last game-loop error and how often it repeated, so one bug does not flood the console at 60 FPS. */
    private String lastFrameError;
    private int frameErrorRepeats;

    private final InputHandler input = new InputHandler();
    private final UIManager uiManager = new UIManager();
    private final MenuManager menuManager;
    private final LevelSelectManager levelSelectManager;
    private final ShopManager shopManager;
    private final SettingsManager settingsManager;
    private final LeaderboardManager leaderboardManager;
    private final AccountStore database;
    private Account account;
    private final LevelProgress progress;
    /** Story cutscenes ("Time Loop Cleaner") and what happens when the current one ends. */
    private final StoryManager story;
    private Runnable afterStory;
    /** A won run earned stars: {level, stars before, stars after}. Its timeline shift plays after the results screen. */
    private int[] pendingShift;

    private GameState state = GameState.MAIN_MENU;
    private boolean devBossMode;
    /** Developer boss test: boss phase / beach wave to start at (1-3), and whether beaten bosses respawn. */
    private int devBossStage = 1;
    private boolean devAutoRespawn = true;

    private GamePanel     level1Game;
    private String currentLevelName;
    private boolean runWon;
    private int resultSelection;
    private int runMoneyEarned;
    private int runLevelBonus;
    private int runCleanliness;
    private int runStartMoney;
    private String runFailureMessage = "You ran out of health!";
    private int tutorialPotionsGiven;
    private boolean tutorialAlreadyClaimed;

    public Game(AccountStore database, Account account) {
        this.database = database;
        this.account = account;
        setPreferredSize(new Dimension(Constants.WINDOW_WIDTH, Constants.WINDOW_HEIGHT));
        setBackground(Constants.COLOR_BG_DARK);
        setFocusable(true);
        addKeyListener(input);
        addMouseListener(input);
        addMouseMotionListener(input);
        addMouseWheelListener(input);
        menuManager = new MenuManager(this, account.getScore());
        progress = database.loadProgress(account);
        levelSelectManager = new LevelSelectManager(this, progress, account.isDeveloper());
        shopManager = new ShopManager(this, database.loadInventory(account));
        shopManager.setMoney(account.getMoney());
        settingsManager = new SettingsManager(this, menuManager.getBackground(), account.isDeveloper());
        leaderboardManager = new LeaderboardManager(this, database, menuManager.getBackground());
        story = new StoryManager(account.getRole() == null ? null : account.getRole().getSpriteSheet());
    }

    /**
     * Developer shortcut (launch with {@code boss.bat [level]} or {@code --boss [level]}): skips the
     * menus and drops straight into a level's boss fight, with auto-respawn on. Every run in this
     * session (retry included) starts at the boss. {@code levelKey}: 1-5 or street, park, market,
     * beach, city (anything else means Level 1). Call before {@link #start()}.
     */
    public void startDevBossFight(String levelKey) {
        startDevBossFight(levelKey, 1);
    }

    /**
     * Same as {@link #startDevBossFight(String)}, starting the boss at {@code stage}: its phase
     * (1-3), or the wave (1-3) for the beach's Sewage Morphling.
     */
    public void startDevBossFight(String levelKey, int stage) {
        launchDevBoss(devLevelName(levelKey), stage, true);
    }

    private void launchDevBoss(String levelName, int stage, boolean autoRespawn) {
        devBossMode = true;
        devBossStage = Math.max(1, Math.min(3, stage));
        devAutoRespawn = autoRespawn;
        beginNewRun(levelName);
    }

    /** Maps a boss.bat level argument to the level's name. */
    public static String devLevelName(String key) {
        if (key == null) return "Residential";
        return switch (key.trim().toLowerCase()) {
            case "2", "park", "publicpark", "public park" -> "Public Park";
            case "3", "market", "townmarket", "town market" -> "Town Market";
            case "4", "beach", "coastal", "coastalbeach", "coastal beach" -> "Coastal Beach";
            case "5", "city", "citycenter", "city center" -> "City Center";
            default -> "Residential";
        };
    }

    /** Starts the dedicated game-loop thread. Safe to call once. */
    public void start() {
        if (running) return;
        running = true;
        gameThread = new Thread(this, "GameLoopThread");
        gameThread.start();
    }

    public void stop() {
        running = false;
    }

    /**
     * A bug in one tick should not freeze the whole game, so the loop logs it and keeps going.
     * Only runtime exceptions are caught: an Error (out of memory, stack overflow) still ends the
     * loop, because the game cannot recover from it. The full stack trace is printed the first
     * time; repeats of the same error are only counted.
     */
    private void reportFrameError(String phase, RuntimeException e) {
        String key = phase + ": " + e;
        if (key.equals(lastFrameError)) {
            frameErrorRepeats++;
            if (frameErrorRepeats % 600 == 0)
                System.err.println("Game loop " + key + " (repeated " + frameErrorRepeats + " times)");
            return;
        }
        lastFrameError = key;
        frameErrorRepeats = 0;
        System.err.println("Game loop error during " + phase + ":");
        e.printStackTrace();
    }

    @Override
    public void run() {
        final double nsPerUpdate = 1_000_000_000.0 / Constants.FPS;
        long previousTime = System.nanoTime();
        double lag = 0;

        while (running) {
            long currentTime = System.nanoTime();
            lag += (currentTime - previousTime);
            previousTime = currentTime;

            // Fixed-timestep update: catch up on however many ticks elapsed.
            while (lag >= nsPerUpdate) {
                try {
                    update(nsPerUpdate / 1_000_000_000.0);
                } catch (RuntimeException e) {
                    reportFrameError("update", e);
                }
                lag -= nsPerUpdate;
            }

            try {
                repaint();
            } catch (RuntimeException e) {
                reportFrameError("repaint", e);
            }

            long frameTime = System.nanoTime() - currentTime;
            long sleepMs = (long) ((nsPerUpdate - frameTime) / 1_000_000.0);
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Update pass
    // ------------------------------------------------------------------
    private void update(double dt) {
        MusicPlayer.play(musicFor(state));
        switch (state) {
            case MAIN_MENU -> menuManager.handleInput(input, viewWidth());
            case LEVEL_SELECT -> levelSelectManager.handleInput(input, viewWidth(), viewHeight());
            case SHOP -> shopManager.handleInput(input, viewWidth(), viewHeight());
            case SETTINGS -> settingsManager.handleInput(input, viewWidth(), viewHeight());
            case LEADERBOARD -> leaderboardManager.handleInput(input, viewWidth(), viewHeight());
            case STORY -> updateStory(dt);
            case PLAYING -> updateGameplay(dt);
            case PAUSED -> updatePaused();
            case GAME_OVER -> updateGameOver();
        }
        input.endFrame();
    }

    /** Menu screens get light background music; each level plays its own theme, bosses their own. */
    private MusicPlayer.Track musicFor(GameState state) {
        return switch (state) {
            case MAIN_MENU, LEVEL_SELECT, SETTINGS, LEADERBOARD -> MusicPlayer.Track.HOME;
            case SHOP -> MusicPlayer.Track.SHOP;
            case STORY -> story.music();
            case PLAYING, PAUSED -> levelMusic();
            default -> null;
        };
    }

    private MusicPlayer.Track levelMusic() {
        if (level1Game != null && level1Game.isBossMusicActive()) {
            // every boss has its own fight theme
            if (currentLevelName == null) return MusicPlayer.Track.BOSS;
            return switch (currentLevelName) {
                case "Residential" -> MusicPlayer.Track.TRASH_MONSTER;
                case "Public Park" -> MusicPlayer.Track.LITTER_BEAST;
                case "Town Market" -> MusicPlayer.Track.WASTE_KING;
                case "Coastal Beach" -> MusicPlayer.Track.MORPHLING;
                case "City Center" -> MusicPlayer.Track.GOLEM;
                default -> MusicPlayer.Track.BOSS;
            };
        }
        if (currentLevelName == null) return null;
        return switch (currentLevelName) {
            case "Public Park" -> MusicPlayer.Track.PARK;
            case "Town Market" -> MusicPlayer.Track.MARKET;
            case "Coastal Beach" -> MusicPlayer.Track.BEACH;
            case "City Center" -> MusicPlayer.Track.CITY;
            default -> MusicPlayer.Track.RESIDENTIAL;
        };
    }

    // ------------------------------------------------------------------
    // Story
    // ------------------------------------------------------------------
    /** Starts a cutscene with {@code play}; {@code then} runs when it ends or is skipped. */
    private void playStory(Runnable play, Runnable then) {
        play.run();
        afterStory = then;
        state = GameState.STORY;
    }

    private void updateStory(double dt) {
        story.update(dt, input);
        if (!story.isFinished()) return;
        Runnable then = afterStory;
        afterStory = null;
        if (then != null) then.run();
        else state = GameState.MAIN_MENU;
    }

    private int[] allStars() {
        int[] stars = new int[LEVEL_NAMES.length];
        for (int i = 0; i < stars.length; i++) stars[i] = progress.stars(i);
        return stars;
    }

    /** Index (0-4) of one of the five story levels, or -1 (tutorial, other runs). */
    private static int storyLevel(String levelName) {
        for (int i = 0; i < LEVEL_NAMES.length; i++) if (LEVEL_NAMES[i].equals(levelName)) return i;
        return -1;
    }

    /**
     * Leaving the results screen: when the run earned stars, its "timeline shifted" scene plays
     * first (and the finale, the first time every district is cleared), then {@code action}.
     */
    private void leaveResults(Runnable action) {
        if (pendingShift == null) {
            action.run();
            return;
        }
        int[] shift = pendingShift;
        int clean = runCleanliness;
        pendingShift = null;
        playStory(() -> story.playShift(shift[0], shift[1], shift[2], clean, allStars()), () -> afterTimelineShift(action));
    }

    private void afterTimelineShift(Runnable action) {
        if (progress.allCleared() && !progress.finaleSeen()) {
            progress.markFinaleSeen();
            playStory(() -> story.playFinale(allStars()), action);
        } else {
            action.run();
        }
    }

    private void updatePaused() {
        if (input.isKeyJustPressed(KeyEvent.VK_P)) state = GameState.PLAYING;
        if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)) state = GameState.MAIN_MENU;
    }

    private boolean isTutorialRun() { return TUTORIAL.equals(currentLevelName); }

    private void updateGameOver() {
        if (isTutorialRun()) {
            updateTutorialComplete();
            return;
        }
        int actionCount = runWon ? 3 : 2;
        if (input.isKeyJustPressed(KeyEvent.VK_LEFT) || input.isKeyJustPressed(KeyEvent.VK_UP)) {
            resultSelection = (resultSelection + actionCount - 1) % actionCount;
        } else if (input.isKeyJustPressed(KeyEvent.VK_RIGHT) || input.isKeyJustPressed(KeyEvent.VK_DOWN)) {
            resultSelection = (resultSelection + 1) % actionCount;
        } else if (input.isKeyJustPressed(KeyEvent.VK_R)) {
            leaveResults(() -> beginNewRun(currentLevelName));
        } else if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)) {
            leaveResults(() -> state = GameState.MAIN_MENU);
        } else if (input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE)) {
            leaveResults(this::selectResultAction);
        }
    }

    /** Tutorial end screen: Play Level 1 or Menu; R replays the tutorial. */
    private void updateTutorialComplete() {
        if (input.isKeyJustPressed(KeyEvent.VK_LEFT) || input.isKeyJustPressed(KeyEvent.VK_UP)
                || input.isKeyJustPressed(KeyEvent.VK_RIGHT) || input.isKeyJustPressed(KeyEvent.VK_DOWN)) {
            resultSelection = 1 - resultSelection;
        } else if (input.isKeyJustPressed(KeyEvent.VK_R)) {
            beginNewRun(TUTORIAL);
        } else if (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)) {
            state = GameState.MAIN_MENU;
        } else if (input.isKeyJustPressed(KeyEvent.VK_ENTER) || input.isKeyJustPressed(KeyEvent.VK_SPACE)) {
            if (resultSelection == 0) beginNewRun(LEVEL_NAMES[0]);
            else state = GameState.MAIN_MENU;
        }
    }

    /**
     * The tutorial ended. The first completion pays {@value #TUTORIAL_POTIONS} healing potions
     * (as many as fit in the pouch); replays pay nothing. Coins and score from the practice run
     * are not kept, and it does not count as level progress.
     */
    private void finishTutorial() {
        if (!level1Game.didWin()) {          // the tutorial can't really be lost; start it over
            beginNewRun(TUTORIAL);
            return;
        }
        // Save the completion before paying, so the potions can never be paid twice.
        tutorialAlreadyClaimed = !progress.markTutorialCompleted();
        tutorialPotionsGiven = tutorialAlreadyClaimed ? 0 : shopManager.addPotions(TUTORIAL_POTIONS);
        runWon = true;
        resultSelection = 0;
        state = GameState.GAME_OVER;
    }

    private void selectResultAction() {
        if (runWon && resultSelection == 0) {
            int currentIndex = levelIndex(currentLevelName);
            if (currentIndex + 1 < LEVEL_NAMES.length) beginNewRun(LEVEL_NAMES[currentIndex + 1]);
            else state = GameState.MAIN_MENU;
            return;
        }

        int retryAction = runWon ? 1 : 0;
        if (resultSelection == retryAction) {
            beginNewRun(currentLevelName);
        } else {
            state = GameState.MAIN_MENU;
        }
    }

    private int levelIndex(String levelName) {
        for (int i = 0; i < LEVEL_NAMES.length; i++) {
            if (LEVEL_NAMES[i].equals(levelName)) return i;
        }
        return 0;
    }

    private void updateGameplay(double dt) {
        // P is the throw key in a level now; Esc opens the in-game pause menu.
        if (level1Game != null) {
            level1Game.updateFrame(dt, input);
            if (level1Game.consumeQuitRequest()) {      // "Main menu" in the in-game menu
                state = GameState.MAIN_MENU;
                return;
            }
            if (level1Game.isFinished() && isTutorialRun()) {
                finishTutorial();
                return;
            }
            if (level1Game.isFinished()) {
                int endMoney = withRoleCoinBonus(level1Game.getMoney());
                shopManager.setMoney(endMoney);
                persistCompletedRun(level1Game.getScore(), endMoney);
                runWon = level1Game.didWin();
                runMoneyEarned = Math.max(0, endMoney - runStartMoney);   // coins kept from this run
                runLevelBonus = runWon ? level1Game.getLevelBonus() : 0;
                runCleanliness = level1Game.getCleanliness();
                int level = levelIndex(currentLevelName);
                int starsBefore = progress.stars(level);
                progress.record(level, runWon, runCleanliness);
                int starsAfter = progress.stars(level);
                runFailureMessage = level1Game.getFailureMessage();
                resultSelection = 0;
                // the 2050 district gets cleaner: the results show first, the timeline shift after them
                pendingShift = runWon && starsAfter > starsBefore && !devBossMode
                        ? new int[] {level, starsBefore, starsAfter} : null;
                state = GameState.GAME_OVER;
            }
            return;
        }
    }

    private void persistCompletedRun(int scoreEarned, int money) {
        if (account.isGuest()) {
            account = account.withGuestProgress(
                    (int) Math.min(Integer.MAX_VALUE, (long) account.getScore() + scoreEarned), money);
            menuManager.setHiScore(account.getScore());
            return;
        }
        try {
            account = database.updateProgress(account.getUsername(), scoreEarned, money);
            menuManager.setHiScore(account.getScore());
        } catch (IOException | AccountNotFoundException e) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this,
                    "Your run could not be saved.\n"
                            + e.getMessage(),
                    "Save Error", JOptionPane.ERROR_MESSAGE));
        }
    }

    private boolean persistBalance(int money) {
        if (account.isGuest()) {
            account = account.withGuestProgress(account.getScore(), money);
            return true;
        }
        try {
            account = database.updateBalance(account.getUsername(), money);
            return true;
        } catch (IOException | AccountNotFoundException e) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this,
                    "The purchase was cancelled because your balance could not be saved.\n"
                            + e.getMessage(),
                    "Save Error", JOptionPane.ERROR_MESSAGE));
            return false;
        }
    }

    /** Builds a GamePanel level with shop upgrades and the cleaner's starter-role perks. */
    private GamePanel newLevelPanel(com.ecoquest.world.Level level) {
        GamePanel panel = new GamePanel(shopManager.getMoney(), shopManager.getCapacityBonus(),
                shopManager.getShoesLevel(), shopManager.getGlovesLevel(), shopManager, level,
                account.getRole(), true);
        if (account.isDeveloper()) panel.enableDevTools();   // F1 key guide, F8/F9 boss...
        if (devBossMode) panel.enableDevBossMode(devBossStage, devAutoRespawn);   // boss.bat / Boss Lab: start every run at the boss
        return panel;
    }

    /** Applies the role coin bonus to coins earned since the run started. */
    private int withRoleCoinBonus(int endMoney) {
        return runStartMoney + account.getRole().applyCoinBonus(endMoney - runStartMoney);
    }

    private void beginNewRun(String levelName) {
        pendingShift = null;
        int storyIndex = storyLevel(levelName);
        if (storyIndex >= 0 && !devBossMode && !progress.briefingSeen(storyIndex)) {   // Dr. Tala's briefing first
            progress.markBriefingSeen(storyIndex);
            playStory(() -> story.playBriefing(storyIndex, allStars()), () -> beginNewRun(levelName));
            return;
        }
        currentLevelName = levelName;
        runWon = false;
        resultSelection = 0;
        level1Game = null;
        runStartMoney = shopManager.getMoney();

        level1Game = newLevelPanel(createLevel(levelName));
        state = GameState.PLAYING;
    }

    /** The level behind a run name. Every level is a {@link com.ecoquest.world.Level} subclass. */
    private static com.ecoquest.world.Level createLevel(String levelName) {
        return switch (levelName) {
            case TUTORIAL -> new TutorialLevel();
            case "Residential" -> new Level1Residential();
            case "Public Park" -> new Level2Park();
            case "Town Market" -> new Level3Market();
            case "Coastal Beach" -> new Level4Beach();
            case "City Center" -> new Level5City();
            default -> throw new IllegalArgumentException("Unknown level: " + levelName);
        };
    }

    // ------------------------------------------------------------------
    // Render pass
    // ------------------------------------------------------------------
    /**
     * Logical canvas width. The canvas is at least WINDOW_WIDTH x WINDOW_HEIGHT and grows along
     * one side to match the window's shape, so a maximized or full-screen window is filled edge to
     * edge (no black bars); every screen lays out against this size, not the window's pixels.
     */
    private int viewWidth() {
        int pw = getWidth(), ph = getHeight();
        if (pw <= 0 || ph <= 0) return Constants.WINDOW_WIDTH;
        return Math.max(Constants.WINDOW_WIDTH, (int) Math.round(Constants.WINDOW_HEIGHT * pw / (double) ph));
    }

    /** Logical canvas height (see {@link #viewWidth()}). */
    private int viewHeight() {
        int pw = getWidth(), ph = getHeight();
        if (pw <= 0 || ph <= 0) return Constants.WINDOW_HEIGHT;
        return Math.max(Constants.WINDOW_HEIGHT, (int) Math.round(Constants.WINDOW_WIDTH * ph / (double) pw));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            // Scale the logical canvas to the window. Its shape follows the window's
            // (see viewWidth), so it fills the window with no letterbox bars.
            int panelW = super.getWidth();
            int panelH = super.getHeight();
            double scale = Math.min(panelW / (double) viewWidth(), panelH / (double) viewHeight());
            if (scale <= 0) return;
            double offsetX = (panelW - viewWidth() * scale) / 2.0;
            double offsetY = (panelH - viewHeight() * scale) / 2.0;
            input.setViewTransform(scale, offsetX, offsetY);

            g2.setColor(Color.BLACK);
            g2.fillRect(0, 0, panelW, panelH);
            g2.translate(offsetX, offsetY);
            g2.scale(scale, scale);
            g2.clipRect(0, 0, viewWidth(), viewHeight());
            g2.setColor(getBackground());
            g2.fillRect(0, 0, viewWidth(), viewHeight());
            renderScreen(g2);
        } finally {
            g2.dispose();
        }
    }

    private void renderScreen(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        switch (state) {
            case MAIN_MENU -> menuManager.render(g2, viewWidth(), viewHeight());
            case LEVEL_SELECT -> levelSelectManager.render(g2, viewWidth(), viewHeight());
            case SHOP -> shopManager.render(g2, viewWidth(), viewHeight());
            case SETTINGS -> settingsManager.render(g2, viewWidth(), viewHeight());
            case LEADERBOARD -> leaderboardManager.render(g2, viewWidth(), viewHeight());
            case STORY -> story.render(g2, viewWidth(), viewHeight());
            case PLAYING -> renderGameplay(g2);
            case PAUSED -> {
                renderGameplay(g2);
                uiManager.renderPauseOverlay(g2, viewWidth(), viewHeight());
            }
            case GAME_OVER -> {
                renderGameplay(g2);
                if (isTutorialRun()) {
                    uiManager.renderTutorialComplete(g2, viewWidth(), viewHeight(), tutorialPotionsGiven,
                            tutorialAlreadyClaimed, resultSelection);
                    return;
                }
                int finalScore = level1Game != null ? level1Game.getScore() : 0;
                uiManager.renderOutcome(g2, viewWidth(), viewHeight(), runWon,
                        displayLevelName(currentLevelName), finalScore, runMoneyEarned,
                        runLevelBonus, runCleanliness, runFailureMessage, resultSelection, pendingShift != null);
            }
        }
    }

    private String displayLevelName(String levelName) {
        int index = levelIndex(levelName);
        return "Lv " + (index + 1) + ": " + (index == 0 ? "Residential Street" : levelName);
    }

    private void renderGameplay(Graphics2D g2) {
        if (level1Game != null) level1Game.renderFrame(g2, viewWidth(), viewHeight());
    }

    // ------------------------------------------------------------------
    // MenuManager.MenuListener callbacks
    // ------------------------------------------------------------------
    /** Start: first-time players are offered the tutorial; everyone else goes to the level map. */
    @Override
    public void onStartGame() {
        if (!progress.openingSeen()) {          // first Start: the opening animation
            progress.markOpeningSeen();
            playStory(story::playOpening, this::continueStart);
            return;
        }
        continueStart();
    }

    private void continueStart() {
        if (progress.shouldOfferTutorial()) {
            state = GameState.MAIN_MENU;
            menuManager.showTutorialPrompt();
        } else {
            state = GameState.LEVEL_SELECT;
        }
    }

    /** The Story button (or V) on the level map replays the opening. */
    @Override
    public void onReplayStory() {
        playStory(story::playOpening, () -> state = GameState.LEVEL_SELECT);
    }

    @Override
    public void onTutorialChoice(boolean playTutorial) {
        if (playTutorial) {
            onStartTutorial();
        } else {
            progress.markTutorialSkipped();     // not offered again; still on the level map (T)
            state = GameState.LEVEL_SELECT;
        }
    }

    @Override
    public void onStartTutorial() {
        devBossMode = false;
        beginNewRun(TUTORIAL);
    }

    @Override
    public void onBackToMenu() { state = GameState.MAIN_MENU; }

    @Override
    public boolean onMoneyChanged(int money) { return persistBalance(money); }

    @Override
    public void onStartLevel(String levelName) {
        // Levels 2-5 open one at a time, each once the level before it is cleared (developer: all open).
        if (!account.isDeveloper() && !progress.unlocked(storyLevel(levelName))) return;
        devBossMode = false;        // picked from the level map: a normal run, even after a dev boss test
        beginNewRun(levelName);
    }

    @Override
    public void onOpenShop() {
        state = GameState.SHOP;
    }

    @Override
    public void onOpenLeaderboard() {
        leaderboardManager.open(account, input);
        state = GameState.LEADERBOARD;
    }

    @Override
    public void onOpenSettings() {
        settingsManager.open();
        state = GameState.SETTINGS;
    }

    // ------------------------------------------------------------------
    // SettingsManager.SettingsListener callbacks
    // ------------------------------------------------------------------
    @Override
    public void onDevBossLaunch(String levelName, int stage, boolean autoRespawn) {
        if (!account.isDeveloper()) return;     // the Boss Lab is for the developer account only
        launchDevBoss(levelName, stage, autoRespawn);
    }

    @Override
    public void onQuit() {
        System.exit(0);
    }
}
