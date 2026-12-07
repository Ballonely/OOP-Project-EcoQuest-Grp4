package com.ecoquest.world;

import com.ecoquest.core.InputHandler;
import com.ecoquest.data.CleanerRole;
import com.ecoquest.ui.ShopManager;
import com.ecoquest.ui.SoundFx;
import com.ecoquest.ui.SoundFx.Sound;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import com.ecoquest.levels.beach.CoastalMorphling;
import com.ecoquest.levels.beach.MorphlingSkills;
import com.ecoquest.levels.residential.Level1Residential;
import com.ecoquest.world.boss.BossEvolution;
import com.ecoquest.world.boss.TideBossArena;
import com.ecoquest.world.boss.TrashBoss;

import static com.ecoquest.world.Config.*;

/** Level 1 world, interaction rules and HUD, driven by the main game loop. */
public class GamePanel {
    private static final double BIN_RANGE = 17;

    // Level 4 (beach) boss: intro cinematic phases, in seconds
    private static final double BOSS_WARNING_PHASE = 1.55;
    private static final double BOSS_ZOOM_IN_PHASE = 1.4;
    private static final double BOSS_SPLASH_PHASE = 2.35;
    private static final double BOSS_ZOOM_OUT_PHASE = 1.2;
    private static final double BOSS_CINEMATIC_DURATION = 7.45;
    private static final int BOSS_WAVES = 3;
    private static final double BOSS_TIME_LIMIT = 300;
    /** Seconds added to the wave clock (Level 4 beach, Level 5 city) each time a non-final wave is cleared. */
    private static final int WAVE_CLEAR_BONUS = 30;
    private static final double BOSS_ATTACK_INTERVAL = 5.5;
    private static final double BOSS_VICTORY_DURATION = 2.4;

    private final BufferedImage frame = new BufferedImage(WORLD_W, WORLD_H, BufferedImage.TYPE_INT_ARGB);

    private Level level;
    /** The level's tide-boss arena (the beach), or null: the Morphling fight only runs when there is one. */
    private TideBossArena tideArena;
    private Player player;
    private Garbage nearGarbage;
    private TrashBin nearBin;
    private final CoastalMorphling morphling = new CoastalMorphling();
    /** The Morphling's Tide Surge (waves 2-3) and Sludgelings (wave 3); its geyser volley lives here. */
    private final MorphlingSkills morphlingSkills = new MorphlingSkills();
    /** In-game menu (guide + settings), opened by the HUD menu button or Esc. */
    private final PauseMenu menu = new PauseMenu();
    private final GameHud hud = new GameHud(this);
    private boolean quitRequested;
    private int viewW = com.ecoquest.util.Constants.WINDOW_WIDTH, viewH = com.ecoquest.util.Constants.WINDOW_HEIGHT;
    private InputHandler lastInput;

    // level bosses with the Level 1 rules (Trash Monster, Litter Beast, Waste King): life = trash left
    private static final double STREET_BOSS_HIT_COOLDOWN = 1.6;
    private TrashBoss trashBoss;
    private boolean trashBossDefeated;
    /**
     * Wave fights ({@link Level#trashBossWaves()} above 1, e.g. Level 5): the current wave (= the
     * boss's phase form), whether the shared clock has started, whether it is paused between waves,
     * and a next-wave boss that could not rise yet.
     */
    private int trashWave = 1;
    private boolean waveClockStarted, waveClockPaused, waveBossPending;
    /** Transformation cinematic between waves: clock (-1 = none) and the camera's focus. */
    private double morphTime = -1, morphFocusX, morphFocusY;
    private boolean morphBurstPlayed;
    /**
     * What is evolving: a wave boss beaten at the end of its wave (Level 5), a level boss reaching a
     * new phase (Levels 1-3), or the beach Morphling between waves (Level 4); the form it becomes,
     * the cinematic's timing (seconds) and its captions.
     */
    private enum MorphKind { WAVE, PHASE, BEACH }
    private MorphKind morphKind = MorphKind.WAVE;
    private int morphForm;
    private double morphTotal, morphBurst;
    private TrashBoss.Intro morphIntro;
    private String morphOpenTitle, morphOpenDetail;
    private static final double MORPH_ZOOM = 2.0, MORPH_ZOOM_IN = 0.6, MORPH_ZOOM_OUT = 0.6;
    // intro cinematic for those bosses: warning, zoom in, the boss rises, zoom out
    private static final double INTRO_WARN = 1.2, INTRO_ZOOM_IN = 1.1, INTRO_REVEAL = 2.4, INTRO_ZOOM_OUT = 0.9;
    private static final double INTRO_TOTAL = INTRO_WARN + INTRO_ZOOM_IN + INTRO_REVEAL + INTRO_ZOOM_OUT;
    private static final double INTRO_ZOOM = 2.2;
    /** The boss waiting for its entrance (created, not yet on the field), and the cinematic clock (-1 = none). */
    private TrashBoss introBoss;
    private double introTime = -1, introFocusX, introFocusY;
    // developer account tools, see enableDevTools() / enableDevBossMode()
    private boolean devTools, devAutoBoss, devGuideVisible = true;
    /** Dev boss test: every restart (R, the pause menu, F9) goes straight back to the boss. */
    private boolean devStartAtBoss;
    /** Dev boss test: the boss phase (trash bosses) or wave (beach) each boss fight starts at, 1-3. */
    private int devStartStage = 1;
    /** Phase to jump the trash boss to once its intro ends, and the beach wave to open on (0 = none). */
    private int devPendingPhase, devPendingWave;
    /** Seconds until a beaten boss is brought back in auto-respawn mode (-1 = not pending). */
    private double devRespawnTimer = -1;
    /** A dev summon that had to wait (the player stood on the boss's spot). */
    private boolean devBossPending;
    private static final double DEV_RESPAWN_DELAY = 3.5;
    private double shakeTime, shakeStrength;

    // beach boss state
    private boolean bossStarted, bossFailed, bossDefeated, showBossWarning, bossVictorySequence;
    private int bossWave, bossWaveRemaining, bossAttackPattern;
    private double bossWarningTime, bossTimeLeft, bossVictoryTime, bossAttackCooldown, bossAttackAnimation;
    private final List<double[]> bossAttackTargets = new ArrayList<>();

    // timed levels
    private double timeLeft;
    private boolean timedOut;
    private double stageTime;
    /**
     * Pickup and correct-sort streaks: each one done within {@link #STREAK_GAP} seconds of the
     * last plays its sound one step higher on a major scale, so cleaning up quickly sounds rewarding.
     */
    private int pickupStreak, sortStreak;
    private double lastPickupTime = -99, lastSortTime = -99;
    private static final double STREAK_GAP = 2.0;
    private static final int[] STREAK_SEMITONES = {0, 2, 4, 5, 7, 9, 11, 12};
    /** Litter pickup / bin toss animations (sparkles, flying items, coins). */
    private final PickupFx pickupFx = new PickupFx();

    private boolean cleared;
    private boolean gameOver;
    private double bossDamageCooldown;
    private String toast = "";
    private double toastTime;
    private final int startingMoney;
    private final int capacityBonus;
    private final int shoesLevel;    // shop upgrade levels, 0-5
    private final int glovesLevel;
    private final ShopManager shopManager;
    private final Level initialLevel;
    private final CleanerRole role;

    // Scanner: Litter Picker's free Scanner Lite (once per level attempt) plus charges bought in
    // the shop. Each scan marks nearby litter for a while.
    private static final double SCAN_RADIUS = 6 * TILE;
    private static final double SCAN_SECONDS = 10;
    private static final double SCAN_WAVE_SECONDS = 0.7;
    private final Set<Garbage> scannedGarbage = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean scannerUsed;

    // trash guide: this level's litter sorted by bin; opens on a level's first start, G reopens it
    private boolean guideOpen;
    private List<Garbage> guideItems = new ArrayList<>();
    /** The level the guide last opened by itself for, so a restart (R) does not show it again. */
    private Class<?> guideSeenFor;
    private double scanTimeLeft;
    private double scanOriginX, scanOriginY;

    public GamePanel() {
        this(0, 0, 0, 0, null);
    }

    public GamePanel(int startingMoney, int capacityBonus, int shoesLevel,
            int glovesLevel, ShopManager shopManager) {
        this(startingMoney, capacityBonus, shoesLevel, glovesLevel, shopManager, null);
    }

    public GamePanel(int startingMoney, int capacityBonus, int shoesLevel,
            int glovesLevel, ShopManager shopManager, Level initialLevel) {
        this(startingMoney, capacityBonus, shoesLevel, glovesLevel, shopManager, initialLevel,
                CleanerRole.LITTER_PICKER, false);
    }

    /**
     * Full constructor; {@code role} perks apply only when {@code applyRole} is true.
     * {@code shoesLevel} and {@code glovesLevel} are the shop upgrade levels (0-5).
     */
    public GamePanel(int startingMoney, int capacityBonus, int shoesLevel,
            int glovesLevel, ShopManager shopManager, Level initialLevel,
            CleanerRole role, boolean applyRole) {
        this.role = applyRole && role != null ? role : null;
        this.startingMoney = Math.max(0, startingMoney);
        this.capacityBonus = Math.max(0, capacityBonus);
        this.shoesLevel = Math.max(0, shoesLevel);
        this.glovesLevel = Math.max(0, glovesLevel);
        this.shopManager = shopManager;
        this.initialLevel = initialLevel;
        startLevel();
    }

    public boolean isFinished() { return cleared || gameOver; }

    /** True once after the player picks "Main menu" in the in-game menu. */
    public boolean consumeQuitRequest() {
        boolean quit = quitRequested;
        quitRequested = false;
        return quit;
    }
    public boolean didWin() { return cleared; }
    public int getScore() { return player.getScore(); }
    public int getMoney() { return player.getMoney(); }
    public int getCleanliness() { return level.cleanliness(); }
    /** Coins paid for clearing the level: the standard clear reward plus any level bonus (e.g. a boss). */
    public int getLevelBonus() { return cleared ? level.clearReward() + level.clearBonus() : 0; }
    public String getFailureMessage() {
        if (bossFailed) return "The five beach-cleaning waves were not cleared in time.";
        if (timedOut) return level.timeUpMessage();
        return "You ran out of health!";
    }
    public boolean isBossWarningActive() { return bossStarted && showBossWarning && !bossFailed; }
    public boolean isBossBattleActive() {
        return bossStarted && !showBossWarning && !bossDefeated && !bossFailed && !gameOver;
    }
    /** True while any boss is on the field (beach Morphling, Trash Monster, Litter Beast, Waste King). */
    public boolean isBossMusicActive() {
        if (gameOver || cleared) return false;
        if (bossStarted && !bossDefeated && !bossFailed) return true;
        return introTime >= 0 || (trashBoss != null && !trashBoss.isDying());
    }

    private void startLevel() {
        int carriedMoney = player == null ? startingMoney : player.getMoney();
        level = (initialLevel == null ? new Level1Residential() : initialLevel).load();
        tideArena = level.tideBossArena();
        player = new Player(level.getSpawnX(), level.getSpawnY(),
                role != null ? role.getSpriteSheet() : null);
        player.setMoney(carriedMoney);
        Player carrier = player;
        level.setCarriedTrash(() -> carrier.getBag().size());   // trash in the bag is not clean yet
        player.addCapacity(capacityBonus);
        player.addMaxHealth(level.bonusHearts());   // Level 3: 6 hearts, Level 4: 7, Level 5: 8
        if (shoesLevel > 0) player.increaseSpeed(ShopManager.shoeSpeedMultiplier(shoesLevel));
        if (glovesLevel > 0) player.setPickupRange(player.getPickupRange() + ShopManager.gloveRangeBonus(glovesLevel));
        if (shopManager != null) player.addMaxStamina(ShopManager.staminaBonus(shopManager.getStaminaLevel()));
        if (role != null) {
            player.increaseSpeed(role.getSpeedMultiplier());
            player.setHealthMultiplier(role.getHealthMultiplier());
            player.addCapacity(role.getBagBonus());
            player.addMaxHealth(role.getBonusHearts());
        }
        scannerUsed = false;
        scanTimeLeft = 0;
        scannedGarbage.clear();
        trashBoss = null;
        trashBossDefeated = false;
        trashWave = 1;
        waveClockStarted = waveClockPaused = waveBossPending = false;
        morphTime = -1;
        introBoss = null;
        introTime = -1;
        shakeTime = shakeStrength = 0;
        bossDamageCooldown = 0;
        cleared = false;
        devRespawnTimer = -1;
        devBossPending = false;
        devPendingPhase = devPendingWave = 0;
        gameOver = false;
        bossStarted = bossFailed = bossDefeated = showBossWarning = bossVictorySequence = false;
        bossWave = bossWaveRemaining = bossAttackPattern = 0;
        bossWarningTime = bossTimeLeft = bossVictoryTime = bossAttackCooldown = bossAttackAnimation = 0;
        bossAttackTargets.clear();
        morphlingSkills.reset();
        morphling.reset();
        timeLeft = level.timeLimit();
        timedOut = false;
        stageTime = 0;
        pickupStreak = sortStreak = 0;
        lastPickupTime = lastSortTime = -99;
        pickupFx.clear();
        String intro = level.introMessage();
        showToast(intro.isBlank() ? "Clean up! Sort the litter into the matching bins." : intro, 4);
        guideItems = level.trashGuide();
        guideOpen = level.hasTrashGuide() && level.getClass() != guideSeenFor;
        guideSeenFor = level.getClass();
    }

    // ------------------------------------------------------------ update
    public void updateFrame(double dt, InputHandler input) {
        lastInput = input;
        Point click = input.consumeMouseClick();
        if (guideOpen) {                            // the level is frozen while the guide is open
            if (click != null || input.isKeyJustPressed(KeyEvent.VK_G) || input.isKeyJustPressed(KeyEvent.VK_ESCAPE)
                    || input.isKeyJustPressed(KeyEvent.VK_E) || input.isKeyJustPressed(KeyEvent.VK_SPACE)
                    || input.isKeyJustPressed(KeyEvent.VK_ENTER)) {
                guideOpen = false;
                SoundFx.play(Sound.TAB);
            }
            return;
        }
        if (!cleared && !gameOver) {
            if (!menu.isOpen() && (input.isKeyJustPressed(KeyEvent.VK_ESCAPE)
                    || (click != null && hud.menuButton().contains(click)))) {
                menu.open();
                return;
            }
            if (menu.isOpen()) {                    // the level is frozen while the menu is open
                switch (menu.update(dt, input, click, viewW, viewH)) {
                    case RESTART -> {
                        startLevel();
                        if (devStartAtBoss) devSkipToBoss();
                    }
                    case QUIT -> quitRequested = true;
                    default -> { }
                }
                return;
            }
        }
        stageTime += dt;
        toastTime = Math.max(0, toastTime - dt);
        shakeTime = Math.max(0, shakeTime - dt);
        if (input.isKeyJustPressed(KeyEvent.VK_R)) {
            startLevel();
            if (devStartAtBoss) devSkipToBoss();
            return;
        }
        if (cleared || gameOver) return;
        if (introTime >= 0) {           // boss intro cinematic: the world waits
            updateBossIntro(dt, input);
            return;
        }
        if (morphTime >= 0) {           // wave boss transforming: the world (and the clock) waits
            updateBossMorph(dt);
            return;
        }
        if (input.isKeyJustPressed(KeyEvent.VK_G) && !showBossWarning && level.hasTrashGuide()) {
            guideOpen = true;
            SoundFx.play(Sound.TAB);
            return;
        }
        if (devPendingPhase > 1 && trashBoss != null) {   // dev boss test: open on the chosen phase
            devJumpToPhase(devPendingPhase);
            devPendingPhase = 0;
        }
        if (devRespawnTimer >= 0) {     // auto-respawn: bring the beaten boss back
            devRespawnTimer -= dt;
            if (devRespawnTimer <= 0) {
                devRestartAtBoss();
                return;
            }
        } else if (devAutoBoss && devBossBeaten()) {
            devRespawnTimer = DEV_RESPAWN_DELAY;
            showToast("DEV: Boss beaten - respawning in " + (int) DEV_RESPAWN_DELAY + "s  (F8 = auto-respawn off)", 3);
        }
        handleDevKeys(input);
        if (gameOver) return;
        bossDamageCooldown = Math.max(0, bossDamageCooldown - dt);
        scanTimeLeft = Math.max(0, scanTimeLeft - dt);

        if (timeLeft > 0 && !waveClockPaused) {
            timeLeft = Math.max(0, timeLeft - dt);
            if (timeLeft == 0) {
                timedOut = true;
                gameOver = true;
                showToast(level.timeUpMessage(), 4);
                return;
            }
        }
        level.updateTemporaryProps(dt);
        if (level.applyTemporaryEffects(player)) {
            playBoss(Sound.BOSS_SPLAT);
            addShake(0.2, 1.5);
            showToast("A geyser launched you! Stunned.", 1.8);
        }
        if (showBossWarning) {          // intro cinematic: the world is frozen
            updateCoastalBoss(dt);
            return;
        }

        int dx = (isDown(input, KeyEvent.VK_D, KeyEvent.VK_RIGHT) ? 1 : 0)
                - (isDown(input, KeyEvent.VK_A, KeyEvent.VK_LEFT) ? 1 : 0);
        int dy = (isDown(input, KeyEvent.VK_S, KeyEvent.VK_DOWN) ? 1 : 0)
                - (isDown(input, KeyEvent.VK_W, KeyEvent.VK_UP) ? 1 : 0);
        boolean coastalWater = level.isWaterAt(player.centerX(), player.centerY());
        player.setOnBoat(coastalWater);
        if (player.isOnBoat()) {
            int throttle = isDown(input, KeyEvent.VK_W, KeyEvent.VK_UP) ? 1
                    : isDown(input, KeyEvent.VK_S, KeyEvent.VK_DOWN) ? -1 : 0;
            int turn = isDown(input, KeyEvent.VK_D, KeyEvent.VK_RIGHT) ? 1
                    : isDown(input, KeyEvent.VK_A, KeyEvent.VK_LEFT) ? -1 : 0;
            player.updateBoat(dt, throttle, turn, level);
        } else player.update(dt, dx, dy, level, input.isKeyDown(KeyEvent.VK_SHIFT));   // hold Shift to run
        level.update(dt, player);
        String announcement = level.consumeAnnouncement();
        if (announcement != null) showToast(announcement, 2);
        int bonusMoney = level.consumeBonusMoney();
        if (bonusMoney > 0) player.addMoney(bonusMoney);
        if (player.isDead()) {
            gameOver = true;
            showToast("Player health depleted!", 3);
            return;
        }

        nearGarbage = level.nearestGarbage(player.centerX(), player.centerY(), player.getPickupRange());
        nearBin = level.nearestBin(player.centerX(), player.centerY(), BIN_RANGE);
        for (Garbage g : level.getGarbage()) g.setHighlighted(g == nearGarbage);
        for (TrashBin b : level.getBins()) {
            b.setHighlighted(b == nearBin && !player.bagEmpty());
            b.update(dt);
        }
        pickupFx.update(dt);

        if (input.isKeyJustPressed(KeyEvent.VK_Q) || input.isKeyJustPressed(KeyEvent.VK_TAB)) {
            player.cycleSelected();
        }
        if (input.isKeyJustPressed(KeyEvent.VK_H)) useHealingPotion();
        if (input.isKeyJustPressed(KeyEvent.VK_F)) useScanner();
        if (input.isKeyJustPressed(KeyEvent.VK_ENTER)) level.onConfirm();   // tutorial: "press Enter to continue"

        // O or left click picks up litter, P or right click throws the selected item in the bin;
        // Space still does whichever fits.
        int button = click != null ? input.getConsumedClickButton() : MouseEvent.NOBUTTON;
        boolean get = input.isKeyJustPressed(KeyEvent.VK_O) || button == MouseEvent.BUTTON1;
        boolean toss = input.isKeyJustPressed(KeyEvent.VK_P) || button == MouseEvent.BUTTON3;
        if (toss && nearBin != null && !player.bagEmpty()) throwInBin(nearBin);
        else if (get && nearGarbage != null) pickUp(nearGarbage);
        else if (input.isKeyJustPressed(KeyEvent.VK_SPACE)) {
            if (nearBin != null && !player.bagEmpty()) throwInBin(nearBin);
            else if (nearGarbage != null) pickUp(nearGarbage);
        }

        if (devBossPending && !bossPresent()) {
            spawnTrashBoss();
            if (bossPresent()) devBossPending = false;
        }
        if (waveBossPending && !bossPresent()) {    // next-wave boss waiting for its spot to clear
            spawnTrashBoss();
            if (bossPresent()) waveBossPending = false;
        }
        if (level.hasTrashBoss()) {
            // safety net: the boss always shows up before the level can be finished
            if (!bossPresent() && !trashBossDefeated && level.garbageLeft() == 0 && player.bagEmpty())
                spawnTrashBoss();
            if (trashBoss != null) {
                updateTrashBoss(dt);
                if (gameOver) return;
            }
        }

        if (tideArena != null) {
            updateCoastalBoss(dt);
            if (gameOver) return;
        }

        boolean bossGatePassed = !level.hasTrashBoss() || trashBossDefeated;
        if (tideArena != null) bossGatePassed = bossDefeated && !bossVictorySequence;
        boolean goalReached = level.sortTarget() > 0
                ? level.getSortedCorrect() >= level.sortTarget()
                : level.garbageLeft() == 0 && player.bagEmpty() && bossGatePassed;
        if (goalReached && level.canFinish()) finishLevel();
    }

    private void finishLevel() {
        if (devAutoBoss) {              // auto-respawn mode: the level never ends, the boss comes back
            if (devRespawnTimer < 0) {
                devRespawnTimer = 1.0;
                showToast("DEV: Boss beaten - respawning...  (F8 = auto-respawn off)", 2);
            }
            return;
        }
        cleared = true;
        int reward = level.clearReward() + level.clearBonus();
        player.addMoney(reward);
        String done = level.clearMessage();
        showToast(reward > 0 ? done + " +\u20B1" + reward : done, 6);
    }

    // ------------------------------------------------------------ beach boss
    private void updateCoastalBoss(double dt) {
        if (!bossStarted && (level.cleanliness() >= level.bossSpawnCleanliness()
                || (level.garbageLeft() == 0 && player.bagEmpty()))) {
            bossStarted = true;
            showBossWarning = true;
            bossWarningTime = BOSS_CINEMATIC_DURATION;
            showToast("WARNING! A sewage morphling is washing trash ashore!", 4);
        }
        if (!bossStarted || bossFailed || gameOver || cleared) return;
        if (bossVictorySequence) {
            bossVictoryTime = Math.max(0, bossVictoryTime - dt);
            if (bossVictoryTime == 0) bossVictorySequence = false;
            return;
        }
        if (bossDefeated) return;
        if (showBossWarning) {
            bossWarningTime = Math.max(0, bossWarningTime - dt);
            if (bossWarningTime == 0) {
                showBossWarning = false;
                bossTimeLeft = BOSS_TIME_LIMIT;
                bossAttackCooldown = BOSS_ATTACK_INTERVAL;
                tideArena.setBossArena(true);
                if (devPendingWave > 1) {       // dev: skip waves (it starts in that wave's form)
                    bossWave = Math.min(BOSS_WAVES, devPendingWave) - 1;
                    morphling.setForm(bossWave + 1);
                }
                devPendingWave = 0;
                startBeachWave();
            }
            return;
        }
        bossAttackAnimation = Math.max(0, bossAttackAnimation - dt);
        if (bossAttackAnimation == 0) bossAttackTargets.clear();
        bossTimeLeft = Math.max(0, bossTimeLeft - dt);
        if (bossTimeLeft <= 0) {
            bossFailed = true;
            gameOver = true;
            showToast("The tide overwhelmed the beach. Try again!", 4);
            return;
        }
        if (morphling.touches(player.centerX(), player.centerY(), stageTime, 30)) player.applySlow(6);
        morphling.update(dt, stageTime);
        double morphShake = morphling.consumeShake();
        if (morphShake > 0) addShake(0.35, morphShake);
        if (morphling.consumeEmerged()) {                 // burst out of the sand: slows, no damage
            double ex = morphling.emergeX(), ey = morphling.emergeY();
            tideArena.setBossSpot(ex, ey - 30);
            double dx = (player.centerX() - ex) / 32, dy = (player.getY() + Player.H - 2 - ey) / 20;
            if (!player.isOnBoat() && dx * dx + dy * dy <= 1) {
                player.applyHeavySlow(4.5);                // crawl at a quarter speed
                playBoss(Sound.BOSS_SPLAT);
                showToast("The Morphling burst out under you! Heavily slowed.", 2);
            }
        }
        // Each wave adds a skill: wave 1 = geysers, wave 2 = + tide surge, wave 3 = + sludgelings
        int morphPhase = Math.max(1, Math.min(3, bossWave));
        // One skill at a time, so every attack gets its own wind-up animation.
        morphlingSkills.update(dt, morphPhase, player, level, morphling.mouthX(stageTime),
                morphling.mouthY(stageTime), bossAttackAnimation > 0 || morphling.isCasting());
        CoastalMorphling.Cast skillCast = morphlingSkills.consumeCast();
        TideBossArena beachLevel = tideArena;
        double feetY = player.getY() + Player.H - 2;
        if (skillCast == CoastalMorphling.Cast.BURROW) {   // tunnels straight at the player
            double[] spot = beachLevel.burrowSpotAt(player.centerX(), feetY);
            if (spot == null) spot = beachLevel.getBurrowTarget(player.centerX(), feetY,
                    morphling.x(stageTime), morphling.y(stageTime));
            morphling.startBurrow(spot[0], spot[1]);
        } else if (skillCast != null) morphling.startCast(skillCast);
        if (morphling.isTrackingTarget()) {               // keeps homing in until the ring locks
            double[] spot = beachLevel.burrowSpotAt(player.centerX(), feetY);
            if (spot != null) morphling.retarget(spot[0], spot[1]);
        }
        String skillNote = morphlingSkills.consumeMessage();
        if (skillNote != null) showToast(skillNote, 2);
        if (morphlingSkills.consumePlayerHit()) {          // the tide surge hits for 1 life
            playBoss(Sound.BOSS_SMACK);
            player.flashRed();
            addShake(0.3, 2.5);
            if (player.isDead()) {
                gameOver = true;
                showToast("Player health depleted!", 3);
                return;
            }
        }
        bossAttackCooldown -= dt;
        if (bossAttackCooldown <= 0 && !morphling.isCasting()) {
            TideBossArena beach = tideArena;
            morphling.startCast(CoastalMorphling.Cast.SPLASH);
            playBoss(Sound.BOSS_TOSS);
            bossAttackTargets.clear();
            bossAttackTargets.addAll(beach.getBossAttackPattern(bossAttackPattern++));
            for (double[] target : bossAttackTargets) level.addTemporaryProp(new WaterImpact(target[0], target[1]));
            bossAttackAnimation = WaterImpact.WARNING_SECONDS;
            bossAttackCooldown = BOSS_ATTACK_INTERVAL;
        }
        if (bossWave > 0 && bossWaveRemaining == 0 && level.garbageLeft() == 0 && player.bagEmpty()) {
            if (bossWave >= BOSS_WAVES) {
                bossDefeated = true;
                morphlingSkills.clear();
                bossVictorySequence = true;
                bossVictoryTime = BOSS_VICTORY_DURATION;
                playBoss(Sound.BOSS_DEFEAT);
                showToast("The " + morphling.name() + " is defeated!", 3);
            } else {
                bossTimeLeft += WAVE_CLEAR_BONUS;   // reward for clearing the wave
                if (!startBeachMorph()) startBeachWave();
            }
        }
    }

    private void startBeachWave() {
        TideBossArena beach = tideArena;
        int waveCount = 10 + bossWave * 3;
        int added = beach.scatterBossWaveTrash(waveCount);
        for (int retry = 0; added < waveCount && retry < 3; retry++)
            added += beach.scatterBossWaveTrash(waveCount - added);
        if (bossWave == 0) added += leftoverBeachLitter();   // litter left from before the boss counts in wave 1
        bossWave++;
        bossWaveRemaining = added;
        morphling.startCast(CoastalMorphling.Cast.ROAR);
        playBoss(bossWave == 1 ? Sound.BOSS_ROAR : Sound.BOSS_ENRAGE);   // it already roared while evolving
        String skill = bossWave == 1 ? "  GEYSERS burst from the red circles - step out before they blow!"
                : bossWave == 2 ? "  It now calls the TIDE - get out of the foam line!"
                : "  SLUDGELINGS will crawl to the bins - pop them!";
        showToast("Wave " + bossWave + " of " + BOSS_WAVES + "! " + added + " pieces washed ashore." + skill, 4);
    }

    /** True while a beach boss wave is being fought. */
    private boolean beachWaveRunning() {
        return bossStarted && bossWave > 0 && !bossDefeated && !bossFailed;
    }

    /** Regular (not boss-wave) litter still on the beach or in the bag. */
    private int leftoverBeachLitter() {
        int n = 0;
        for (Garbage g : level.getGarbage()) if (!g.isBossWaveLitter()) n++;
        for (Garbage g : player.getBag()) if (!g.isBossWaveLitter()) n++;
        return n;
    }

    private void pickUp(Garbage g) {
        if (player.bagFull()) { showToast("Bag is full! Empty it in a bin.", 2); return; }
        g.setHighlighted(false);
        boolean paid = player.pickUp(g);
        level.removeGarbage(g);
        player.playGrab();
        pickupStreak = stageTime - lastPickupTime <= STREAK_GAP ? pickupStreak + 1 : 0;
        lastPickupTime = stageTime;
        SoundFx.play(Sound.PICKUP, streakPitch(pickupStreak));
        pickupFx.pickup(g, player, paid);
        showToast("Picked up " + g.getItemName() + (paid ? " +\u20B1" + PICKUP_REWARD : ""), 1.5);
    }

    /** Litter Picker's free once-per-level Scanner Lite. */
    boolean hasScannerLite() {
        return role != null && role.hasScanner();
    }

    int scannerCharges() {
        return shopManager == null ? 0 : shopManager.getScannerCount();
    }

    /** Scans still available: the unused Scanner Lite plus the bought charges. */
    int scansReady() {
        return (hasScannerLite() && !scannerUsed ? 1 : 0) + scannerCharges();
    }

    /**
     * Marks every piece of litter within SCAN_RADIUS of the player. Uses the free Scanner Lite
     * first (Litter Picker, once per level), then one scanner charge bought in the shop.
     */
    private void useScanner() {
        if (scanTimeLeft > 0) {
            showToast("Scan still active.", 1.2);
            return;
        }
        String name;
        if (hasScannerLite() && !scannerUsed) {
            scannerUsed = true;
            name = "Scanner Lite";
        } else if (shopManager != null && shopManager.consumeScanner()) {
            name = "Scanner (" + scannerCharges() + " left)";
        } else {
            showToast(hasScannerLite() ? "Scanner Lite already used. Buy scanners in the shop."
                    : "No scanners left. Buy one in the shop.", 2);
            return;
        }
        scanTimeLeft = SCAN_SECONDS;
        scanOriginX = player.centerX();
        scanOriginY = player.centerY();
        scannedGarbage.clear();
        for (Garbage g : level.getGarbage()) {
            if (Math.hypot(g.centerX() - scanOriginX, g.centerY() - scanOriginY) <= SCAN_RADIUS) {
                scannedGarbage.add(g);
            }
        }
        showToast(scannedGarbage.isEmpty() ? name + ": no litter nearby."
                : name + ": " + scannedGarbage.size() + " litter found nearby!", 2.5);
    }

    /** World-space scan wave plus a bin-coloured marker on each scanned item. */
    private void drawScanner(Graphics2D g) {
        if (scanTimeLeft <= 0) return;
        double elapsed = SCAN_SECONDS - scanTimeLeft;
        if (elapsed < SCAN_WAVE_SECONDS) {
            double k = elapsed / SCAN_WAVE_SECONDS;
            int r = (int) Math.round(SCAN_RADIUS * k);
            g.setColor(new Color(120, 230, 255, (int) (210 * (1 - k))));
            g.setStroke(new BasicStroke(1.5f));
            g.drawOval((int) scanOriginX - r, (int) scanOriginY - r, r * 2, r * 2);
            g.setStroke(new BasicStroke(1f));
        }
        // Markers blink during the last 3 seconds as a warning that the scan is ending.
        if (scanTimeLeft < 3 && ((int) (scanTimeLeft * 6)) % 2 == 0) return;
        int bob = (int) Math.round(Math.sin(stageTime * 6) * 1.5);
        for (Garbage item : level.getGarbage()) {
            if (!scannedGarbage.contains(item)) continue;
            int x = (int) item.getX(), y = (int) item.getY();
            g.setColor(new Color(item.getType().getColor()).brighter());
            // corner brackets around the item
            int l = x - 2, t = y - 2, rr = x + Garbage.SIZE + 1, b = y + Garbage.SIZE + 1;
            g.fillRect(l, t, 3, 1); g.fillRect(l, t, 1, 3);
            g.fillRect(rr - 2, t, 3, 1); g.fillRect(rr, t, 1, 3);
            g.fillRect(l, b, 3, 1); g.fillRect(l, b - 2, 1, 3);
            g.fillRect(rr - 2, b, 3, 1); g.fillRect(rr, b - 2, 1, 3);
            // bobbing arrow above
            int ax = x + Garbage.SIZE / 2, ay = y - 6 + bob;
            g.fillRect(ax - 2, ay, 5, 1);
            g.fillRect(ax - 1, ay + 1, 3, 1);
            g.fillRect(ax, ay + 2, 1, 1);
        }
    }

    private void useHealingPotion() {
        if (player.getHealth() >= player.getMaxHealth()) {
            showToast("Health is already full.", 1.5);
        } else if (shopManager == null || !shopManager.consumePotion()) {
            showToast("No healing potions available. Buy one in the shop.", 2);
        } else {
            player.heal(1);
            showToast("Used a healing potion. +1 heart (" + potionCount() + " left)", 1.5);
        }
    }

    private void throwInBin(TrashBin bin) {
        if (tideArena != null && morphlingSkills.isClogged(bin)) {
            showToast("That bin is clogged with sludge! Wait for it to clear.", 1.5);
            return;
        }
        Garbage carried = player.removeSelectedGarbage();
        GarbageType item = carried.getType();
        player.playToss();
        if (item == bin.getType()) {
            sortStreak = stageTime - lastSortTime <= STREAK_GAP ? sortStreak + 1 : 0;
            lastSortTime = stageTime;
            SoundFx.play(Sound.THROW, streakPitch(sortStreak));
        } else {
            sortStreak = 0;
            lastSortTime = -99;
            SoundFx.play(Sound.THROW_WRONG);
        }
        if (item == bin.getType()) {
            pickupFx.toss(carried, player, bin);
            int reward = item == GarbageType.HAZARDOUS ? HAZARDOUS_SORT_REWARD : SORT_REWARD;
            player.addMoney(reward);
            player.addScore(10);
            level.registerTrashCleared();
            boolean beachBossLitter = carried.isBossWaveLitter() && tideArena != null;
            if (tideArena != null && (beachBossLitter || beachWaveRunning())) {
                bossWaveRemaining = Math.max(0, bossWaveRemaining - 1);
                morphling.flinch();
                playBoss(Sound.BOSS_HIT);
            }
            if (!beachBossLitter) level.registerCorrectSort();
            if (trashBoss != null && !trashBoss.isDying() && !trashBoss.isEmerging())   // its HP = trash left
                showToast("Correct! " + bossTitle() + " -1 HP  +\u20B1" + reward, 1.5);
            else showToast("Correct! +\u20B1" + reward + "  +10 pts", 1.5);
            spawnBossWhenCleanlinessReachesThreshold();
        } else {
            player.addScore(-5);
            player.hurt(1);
            pickupFx.reject(bin);
            level.dropGarbage(carried, player.centerX(), player.centerY());
            level.onWrongSort(carried, player);
            String tip = carried.getTip();
            if (tip.isBlank()) showToast("Wrong bin! " + item.getLabel() + " goes elsewhere.  -1 HP", 2);
            else showToast("Wrong bin! " + carried.getItemName() + " is " + item.getLabel() + ". " + tip
                    + "  -1 HP", 3.5);
            if (player.isDead()) {
                gameOver = true;
                showToast("Player health depleted!", 3);
            }
        }
    }

    private void spawnBossWhenCleanlinessReachesThreshold() {
        if (level.hasTrashBoss()
                && !bossPresent() && !trashBossDefeated && level.cleanliness() >= level.bossSpawnCleanliness())
            spawnTrashBoss();
    }

    // ------------------------------------------------------------ street (Level 1) boss
    // ------------------------------------------------------------ developer tools
    /** Turns on the developer hotkeys and the on-screen key guide (developer account only). */
    public void enableDevTools() { devTools = true; }

    /**
     * Developer boss-test mode (launched with {@code boss.bat} / {@code --boss}): dev tools and
     * auto-respawn on, and the level skips straight to its boss. R goes straight back into the fight.
     */
    public void enableDevBossMode() {
        enableDevBossMode(1, true);
    }

    /**
     * Developer boss-test mode with a chosen starting point (Settings, Developer tab, or
     * {@code boss.bat <level> <stage>}): {@code stage} is the boss phase (1-3) for the trash bosses,
     * or the wave (1-3) for the beach's Sewage Morphling. {@code autoRespawn} brings a beaten boss back.
     */
    public void enableDevBossMode(int stage, boolean autoRespawn) {
        devTools = true;
        devStartAtBoss = true;
        devAutoBoss = autoRespawn;
        devStartStage = Math.max(1, Math.min(3, stage));
        devSkipToBoss();
    }

    /** Trash-boss levels: the litter is cut down to what is left at the boss's cleanliness (its HP), then it rises. */
    private void startDevBossFight() {
        List<Garbage> litter = level.getGarbage();
        int keep = (int) Math.ceil(litter.size() * (100 - level.bossSpawnCleanliness()) / 100.0);
        level.devAddCleared(Math.max(0, litter.size() - keep));
        while (litter.size() > keep) litter.remove(litter.size() - 1);
        devSummonTrashBoss();
    }

    /** Fast-forwards the current, freshly started level to its boss fight. */
    private void devSkipToBoss() {
        if (level.hasTrashBoss()) {
            if (isWaveBossLevel()) trashWave = Math.min(level.trashBossWaves(), devStartStage);   // wave = phase
            else devPendingPhase = devStartStage;
            startDevBossFight();
            return;
        }
        if (tideArena != null) devPendingWave = devStartStage;
        String boss = level.devSkipToBoss();
        if (boss == null) {
            showToast("DEV: This level has no boss.", 2);
            return;
        }
        showToast("DEV: " + boss + " incoming!" + (devAutoBoss ? "  [auto-respawn ON]" : "")
                + "  (F1 = developer key guide)", 3);
    }

    /** F9 / auto-respawn: restarts the level (full health, fresh boss) and jumps to the boss. */
    private void devRestartAtBoss() {
        // keep the player where they stand instead of sending them back to the spawn point
        double keepX = player.getX(), keepY = player.getY();
        startLevel();
        if (!level.isBlocked(new java.awt.geom.Rectangle2D.Double(keepX + 3, keepY + Player.H - 5, Player.W - 6, 5))) {
            player.setPosition(keepX, keepY);
        }
        devSkipToBoss();
    }

    /** True once the current level's boss has been beaten (bosses that fall before the level ends). */
    private boolean devBossBeaten() {
        if (level.hasTrashBoss()) return trashBossDefeated;
        if (tideArena != null) return bossDefeated && !bossVictorySequence;
        return false;   // the rest are caught when the level would finish
    }

    private void handleDevKeys(InputHandler input) {
        if (!devTools) return;
        if (input.isKeyJustPressed(KeyEvent.VK_F1)) devGuideVisible = !devGuideVisible;
        if (input.isKeyJustPressed(KeyEvent.VK_F2)) {
            player.heal(player.getMaxHealth());
            showToast("DEV: Health refilled.", 1.5);
        }
        if (input.isKeyJustPressed(KeyEvent.VK_F3)) {
            level.getGarbage().clear();
            bossWaveRemaining = 0;
            showToast("DEV: All litter on the map cleared.", 1.5);
        }
        if (input.isKeyJustPressed(KeyEvent.VK_F6)) devNextStage();
        if (input.isKeyJustPressed(KeyEvent.VK_F8)) {
            devAutoBoss = !devAutoBoss;
            if (!devAutoBoss) devRespawnTimer = -1;
            showToast(devAutoBoss ? "DEV: Auto-respawn ON - beaten bosses come back, the level never ends."
                    : "DEV: Auto-respawn OFF.", 3);
        }
        if (input.isKeyJustPressed(KeyEvent.VK_F9)) devRestartAtBoss();
        if (input.isKeyJustPressed(KeyEvent.VK_F10)) {   // the boss's HP is the trash left, so this hits it
            List<Garbage> litter = level.getGarbage();
            if (litter.isEmpty()) showToast("DEV: No litter on the map to remove.", 1.5);
            else {
                litter.remove(litter.size() - 1);
                showToast("DEV: Removed 1 piece of litter.", 1.5);
            }
        }
    }

    /**
     * F6: pushes the boss fight forward one step - the trash boss to its next phase, or the beach
     * to its next wave.
     */
    private void devNextStage() {
        if (trashBoss != null && isWaveBossLevel()) {    // wave fights: clear this wave, the next form rises
            if (trashBoss.isDying()) showToast("DEV: This wave's boss is already beaten.", 1.5);
            else {
                level.getGarbage().clear();
                showToast(player.bagEmpty() ? "DEV: Wave " + trashWave + " cleared."
                        : "DEV: Litter cleared - sort the trash in your bag to finish wave " + trashWave + ".", 2.5);
            }
            return;
        }
        if (trashBoss != null) {
            int phase = trashBoss.getPhase();
            if (trashBoss.isDying()) showToast("DEV: The boss is already beaten.", 1.5);
            else if (phase >= 3) showToast("DEV: Already in the final phase - F3 or F10 finishes it.", 2);
            else if (!devJumpToPhase(phase + 1))
                showToast("DEV: Not enough litter left to reach phase " + (phase + 1) + ".", 2);
            return;
        }
        if (tideArena != null && bossStarted && !bossDefeated && !bossFailed) {
            if (showBossWarning) {              // still in the intro: open on a later wave
                devPendingWave = Math.min(BOSS_WAVES, Math.max(1, devPendingWave) + 1);
                showToast("DEV: The fight will open on wave " + devPendingWave + ".", 2);
            } else if (bossWave >= BOSS_WAVES) {
                showToast("DEV: Already on the last wave - F3 clears it.", 2);
            } else {
                level.getGarbage().clear();     // the wave is cleared, so the next one rolls in
                bossWaveRemaining = 0;
                showToast(player.bagEmpty() ? "DEV: Skipping to wave " + (bossWave + 1) + "."
                        : "DEV: Wave cleared - sort the trash in your bag to start wave " + (bossWave + 1) + ".", 2.5);
            }
            return;
        }
        showToast("DEV: No boss fight right now - F9 jumps to this level's boss.", 2);
    }

    /**
     * Removes litter from the map until the trash boss's HP (= trash left) drops into the
     * {@code target} phase. Phases only go up. Returns false when that is not possible.
     */
    private boolean devJumpToPhase(int target) {
        TrashBoss boss = trashBoss;
        if (boss == null || boss.isDying() || boss.getPhase() >= target) return false;
        int want = Math.max(1, boss.hpForPhase(Math.min(3, target)));
        List<Garbage> litter = level.getGarbage();
        int inBag = player.getBag().size();
        if (litter.isEmpty() || inBag >= want + litter.size()) return false;
        while (!litter.isEmpty() && litter.size() + inBag > want) litter.remove(litter.size() - 1);
        return true;
    }

    /** (Re)summons the level's trash boss with full health. */
    private void devSummonTrashBoss() {
        if (trashBoss != null) level.removeNpc(trashBoss.entity());
        trashBoss = null;
        introBoss = null;
        introTime = -1;
        trashBossDefeated = false;
        spawnTrashBoss();
        if (!bossPresent()) {
            devBossPending = true;          // retried every frame until it can rise
            showToast("DEV: The boss can't rise yet - step off its spot.", 3);
            return;
        }
        showToast("DEV: " + titleCase(introBoss.bossName()) + " summoned." + (devAutoBoss ? "  [auto-respawn ON]" : "")
                + "  (F1 = developer key guide)", 3);
    }

    private static final String[][] DEV_KEYS = {
        { "F1", "Show / hide this guide" },
        { "F2", "Refill health" },
        { "F3", "Clear all litter on the map" },
        { "F6", "Next boss phase / beach wave" },
        { "F8", "Auto-respawn boss on / off" },
        { "F9", "Restart at this level's boss" },
        { "F10", "Remove 1 litter (boss -1 HP)" },
        { "R", "Restart the level" },
        { "P", "Pause" },
    };

    void drawDevGuide(Graphics2D g) {
        if (!devTools) return;
        int x = 14, y = hud.statsBottom() + 10;
        if (!devGuideVisible) {
            GameHud.panel(g, x, y, 132, 26);
            g.setFont(new Font(Font.DIALOG, Font.BOLD, 12));
            g.setColor(new Color(255, 170, 60));
            g.drawString("DEV  [F1] guide", x + 12, y + 18);
            return;
        }
        int lineH = 17, w = 262, h = 34 + DEV_KEYS.length * lineH;
        GameHud.panel(g, x, y, w, h);
        g.setFont(new Font(Font.DIALOG, Font.BOLD, 13));
        g.setColor(new Color(255, 170, 60));
        g.drawString(devAutoBoss ? "DEVELOPER TOOLS  - AUTO BOSS" : "DEVELOPER TOOLS", x + 12, y + 20);
        for (int i = 0; i < DEV_KEYS.length; i++) {
            int ly = y + 40 + i * lineH;
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            g.setColor(new Color(255, 225, 120));
            g.drawString(DEV_KEYS[i][0], x + 14, ly);
            g.setFont(new Font(Font.DIALOG, Font.PLAIN, 12));
            g.setColor(Color.WHITE);
            g.drawString(DEV_KEYS[i][1], x + 54, ly);
        }
    }

    /**
     * The level's boss rises (the level decides where). Its life is the trash still left: it
     * rises at the level's boss cleanliness, so the remaining litter is its HP. Nothing happens when the level
     * puts it off for a frame.
     */
    private void spawnTrashBoss() {
        TrashBoss boss = level.createTrashBoss(player, trashWave);
        if (boss == null) return;
        introBoss = boss;                   // it rises during the intro cinematic
        introTime = 0;
        Entity e = boss.entity();
        introFocusX = e.centerX();
        introFocusY = e.centerY() - 6;
    }

    private boolean bossPresent() { return trashBoss != null || introBoss != null; }

    /**
     * Runs the boss intro: warning, the camera zooms in on its spot, the boss rises (only it moves),
     * the camera zooms out and the fight starts. E, Space or Enter skips it.
     */
    private void updateBossIntro(double dt, InputHandler input) {
        introTime += dt;
        boolean skip = input.isKeyJustPressed(KeyEvent.VK_E) || input.isKeyJustPressed(KeyEvent.VK_SPACE)
                || input.isKeyJustPressed(KeyEvent.VK_ENTER);
        if (trashBoss == null && (introTime >= INTRO_WARN + INTRO_ZOOM_IN || skip)) revealIntroBoss();
        TrashBoss boss = trashBoss != null ? trashBoss : introBoss;
        boss.syncHp(level.garbageLeft() + player.getBag().size());       // its life is the trash left, from the start
        if (trashBoss != null) trashBoss.update(dt, player, level);   // its entrance animation plays
        if (skip || introTime >= INTRO_TOTAL) {
            introTime = -1;
            introBoss = null;
            if (isWaveBossLevel()) startTrashWave();
            else showToast(trashBoss.introMessage(), 5);
        }
    }

    /** True on levels whose trash boss is fought in timed waves (Level 5). */
    boolean isWaveBossLevel() { return level.hasTrashBoss() && level.trashBossWaves() > 1; }

    /** A wave boss just finished rising: the clock starts (or resumes) and the wave is announced. */
    private void startTrashWave() {
        if (!waveClockStarted) {
            waveClockStarted = true;
            timeLeft = level.trashBossTimeLimit();
        }
        waveClockPaused = false;
        int waves = level.trashBossWaves();
        if (trashWave == 1) {
            int secs = (int) Math.ceil(timeLeft);
            showToast("WAVE 1 of " + waves + "! " + trashBoss.introMessage() + "  Beat all " + waves
                    + " waves in " + secs / 60 + ":" + String.format("%02d", secs % 60) + "!", 5);
        } else {
            addShake(0.7, 3);
            playBoss(Sound.BOSS_ENRAGE);
            showToast("WAVE " + trashWave + " of " + waves + "! " + trashBoss.introMessage() + "  "
                    + trashBoss.phaseMessage(trashWave), 5);
        }
    }

    /**
     * The wave boss was just beaten: it rebuilds itself on the spot into its next phase form while
     * the camera closes in, and the next wave of litter hits the streets. False when it cannot.
     */
    private boolean startBossMorph(TrashBoss boss) {
        if (!boss.transformTo(trashWave + 1)) return false;
        trashWave++;
        level.addWaveLitter(level.trashBossWaveLitter(trashWave));
        beginMorph(MorphKind.WAVE, trashWave, boss.transformTime(), boss.transformBurstTime(), boss.formIntro(trashWave),
                "WAVE " + (trashWave - 1) + " CLEARED! +" + WAVE_CLEAR_BONUS + "s", "...but the scrap is still moving.",
                boss.entity().centerX(), boss.entity().centerY() - 10);
        return true;
    }

    /**
     * Levels 1-3: the boss just reached {@code phase}; it evolves into that form on the spot while
     * the world waits. False when it cannot (it already had that form), so the phase change plays
     * as usual.
     */
    private boolean startPhaseEvolution(TrashBoss boss, int phase) {
        if (!boss.transformTo(phase)) return false;
        beginMorph(MorphKind.PHASE, phase, boss.transformTime(), boss.transformBurstTime(), boss.formIntro(phase),
                "IT'S EVOLVING!", "The " + bossTitle() + " is changing into something worse...",
                boss.entity().centerX(), boss.entity().centerY() - 6);
        return true;
    }

    /** Level 4: a wave was cleared; the Morphling evolves into the next wave's form before it starts. */
    private boolean startBeachMorph() {
        int next = bossWave + 1;
        if (!morphling.startEvolution(next)) return false;
        morphlingSkills.clear();
        bossAttackTargets.clear();
        bossAttackAnimation = 0;
        beginMorph(MorphKind.BEACH, next, BossEvolution.TIME, BossEvolution.BURST, morphling.formIntro(next),
                "WAVE " + bossWave + " CLEARED! +" + WAVE_CLEAR_BONUS + "s", "...but the tide is turning black.",
                morphling.x(stageTime) + 40, morphling.y(stageTime) + 36);
        return true;
    }

    private void updateBeachMorph(double dt) {
        morphling.update(dt, stageTime);
        double shake = morphling.consumeShake();
        if (shake > 0) addShake(0.35, shake);
        if (!morphling.isEvolving()) {
            morphTime = -1;
            startBeachWave();
        }
    }

    private void beginMorph(MorphKind kind, int form, double total, double burst, TrashBoss.Intro intro,
            String openTitle, String openDetail, double focusX, double focusY) {
        morphKind = kind;
        morphForm = form;
        morphTotal = total;
        morphBurst = burst;
        morphIntro = intro;
        morphOpenTitle = openTitle;
        morphOpenDetail = openDetail;
        morphFocusX = focusX;
        morphFocusY = focusY;
        morphTime = 0;
        morphBurstPlayed = false;
        SoundFx.playBossEvolve(bossVoice(), burst);   // charges up until the new form bursts out
        bossDamageCooldown = Math.max(bossDamageCooldown, 1.0);   // a moment's grace when the fight resumes
    }

    private void updateBossMorph(double dt) {
        morphTime += dt;
        if (!morphBurstPlayed && morphTime >= morphBurst) {
            morphBurstPlayed = true;
            playBoss(Sound.BOSS_EVOLVE_BURST);
            addShake(1.2, 3);
        }
        if (morphKind == MorphKind.BEACH) {
            updateBeachMorph(dt);
            return;
        }
        TrashBoss boss = trashBoss;
        boss.update(dt, player, level);
        boss.syncHp(level.garbageLeft() + player.getBag().size());   // HP comes back once it bursts out
        boss.consumeHpChange();
        boss.consumePhaseChange();
        boss.consumeStrikes();
        if (!boss.isTransforming()) {
            morphTime = -1;
            if (morphKind == MorphKind.WAVE) startTrashWave();
            else {
                playBoss(Sound.BOSS_ENRAGE);
                addShake(0.7, 3);
                showToast(boss.phaseMessage(morphForm), 3.5);
            }
        }
    }

    /** The wave boss is gone: dump the next wave of litter and bring it back in its next phase form. */
    private void startNextTrashWave() {
        trashWave++;
        int added = level.addWaveLitter(level.trashBossWaveLitter(trashWave));
        showToast("WAVE " + trashWave + " INCOMING! " + added + " pieces of trash hit the streets!", 3);
        spawnTrashBoss();
        if (!bossPresent()) waveBossPending = true;
    }

    private void revealIntroBoss() {
        trashBoss = introBoss;
        level.addNpc(trashBoss.entity());
        addShake(1.6, 2.5);
        playBoss(Sound.BOSS_ROAR);
    }

    /** "TRASH MONSTER" as "Trash Monster", for toasts. */
    private String bossTitle() {
        return trashBoss == null ? "The boss" : titleCase(trashBoss.bossName());
    }

    private static String titleCase(String name) {
        StringBuilder out = new StringBuilder();
        for (String word : name.toLowerCase().split(" ")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    private void updateTrashBoss(double dt) {
        TrashBoss boss = trashBoss;
        boss.update(dt, player, level);
        if (boss.consumeToss()) playBoss(Sound.BOSS_TOSS);

        // bags, produce, shockwaves, bursts from below, collapsing minions...
        boolean splat = false;
        for (TrashBoss.Strike st : boss.consumeStrikes()) {
            if (st.radius() > 0) {
                splat = true;
                addShake(st.stun() > 0 ? 0.35 : 0.15, st.stun() > 0 ? 2.5 : 1.2);
                double feetY = player.getY() + Player.H - 3;
                double reach = Math.max(1, st.radius() - Player.HIT_SHRINK);
                if (Math.hypot(player.centerX() - st.x(), feetY - st.y()) <= reach) {
                    if (st.damage()) hurtByTrashBoss(st.message(), null);
                    else showToast(st.message(), 2);
                    if (st.slow() > 0) player.applySlow(st.slow());
                    if (st.stun() > 0) player.applyStun(st.stun());
                }
            }
            // whatever lands becomes trash that has to be picked up and sorted (+1 HP each)
            for (int i = 0; i < st.litter(); i++) level.dropLitterAt(st.x(), st.y());
            if (gameOver) return;
        }
        if (splat) playBoss(Sound.BOSS_SPLAT);

        // the monster's life is the trash still left: litter on the map + trash in the bag
        boss.syncHp(level.garbageLeft() + player.getBag().size());
        int hpChange = boss.consumeHpChange();
        if (boss.consumeDefeated()) {
            addShake(0.8, 3);
            playBoss(Sound.BOSS_DEFEAT);
            if (isWaveBossLevel()) {
                waveClockPaused = true;         // the clock waits while it transforms
                if (trashWave < level.trashBossWaves()) {
                    int cleared = trashWave;
                    timeLeft += WAVE_CLEAR_BONUS;       // reward for clearing the wave
                    if (startBossMorph(boss)) return;   // it rebuilds itself where it fell
                    showToast("WAVE " + cleared + " CLEARED! +" + WAVE_CLEAR_BONUS + "s  The scrap is pulling itself back together... something worse is coming!", 3.5);
                } else {
                    timeLeft = 0;               // final wave won: the clock is done
                    showToast(boss.defeatMessage(), 3.5);
                }
            } else showToast(boss.defeatMessage(), 3.5);
        } else if (hpChange < 0) {
            playBoss(Sound.BOSS_HIT);
        } else if (hpChange > 0) {
            playBoss(Sound.BOSS_HEAL);
        }

        int phase = boss.consumePhaseChange();
        if (phase > 0 && !isWaveBossLevel() && startPhaseEvolution(boss, phase)) return;   // it evolves on the spot
        if (phase > 0) {
            addShake(0.7, 3);
            playBoss(Sound.BOSS_ENRAGE);
            showToast(boss.phaseMessage(phase), 3.5);
        }

        if (boss.isDangerous() && boss.isTouching(player) && bossDamageCooldown <= 0) {
            hurtByTrashBoss("The " + bossTitle() + " hit you! -1 HP", boss.knockBack(player));
            if (gameOver) return;
        }
        if (bossDamageCooldown <= 0) {     // its minions and thrown objects
            TrashBoss.Contact c = boss.hazardContact(player);
            if (c != null) {
                double dx = player.centerX() - c.fromX(), dy = player.centerY() - c.fromY();
                double len = Math.max(0.001, Math.hypot(dx, dy));
                hurtByTrashBoss(c.message(), new double[] { dx / len * 14, dy / len * 14 });
                if (gameOver) return;
            }
        }

        if (boss.isGone()) {
            if (isWaveBossLevel() && trashWave < level.trashBossWaves()) {   // it comes back stronger
                level.removeNpc(boss.entity());
                trashBoss = null;
                startNextTrashWave();
                return;
            }
            if (level.garbageLeft() > 0 || !player.bagEmpty())
                showToast("The " + bossTitle() + " is gone! Finish cleaning up.", 3);
            level.removeNpc(boss.entity());
            trashBoss = null;
            trashBossDefeated = true;
        }
    }

    private void hurtByTrashBoss(String message, double[] knock) {
        if (bossDamageCooldown > 0) return;
        playBoss(Sound.BOSS_SMACK);
        player.hurt(1);
        player.flashRed();
        if (knock != null) player.knockBack(knock[0], knock[1], level);
        bossDamageCooldown = STREET_BOSS_HIT_COOLDOWN;
        addShake(0.25, 2);
        showToast(message, 2);
        if (player.isDead()) {
            gameOver = true;
            showToast("Player health depleted!", 3);
        }
    }

    /** Pitch multiplier for the {@code streak}-th quick pickup or sort in a row (tops out an octave up). */
    private static double streakPitch(int streak) {
        int semitones = STREAK_SEMITONES[Math.min(streak, STREAK_SEMITONES.length - 1)];
        return Math.pow(2, semitones / 12.0);
    }

    /** Plays a BOSS_* sound in the voice of this level's boss. */
    private void playBoss(Sound cue) {
        SoundFx.playBoss(bossVoice(), cue);
    }

    private SoundFx.BossVoice bossVoice() { return level.bossVoice(); }

    private void addShake(double seconds, double strength) {
        if (!PauseMenu.screenShake()) return;
        shakeStrength = Math.max(shakeTime > 0 ? shakeStrength : 0, strength);
        shakeTime = Math.max(shakeTime, seconds);
    }

    private void showToast(String t, double secs) { toast = t; toastTime = secs; }

    private boolean isDown(InputHandler input, int a, int b) {
        return input.isKeyDown(a) || input.isKeyDown(b);
    }

    // ------------------------------------------------------------ render
    public void renderFrame(Graphics2D g, int width, int height) {
        viewW = width;
        viewH = height;
        renderScene(g, width, height);
        if (menu.isOpen()) menu.render(g, width, height, lastInput, level.getName(), gearSummary());
    }

    private void renderScene(Graphics2D g, int width, int height) {
        Graphics2D fg = frame.createGraphics();
        level.draw(fg, player);
        drawScanner(fg);
        pickupFx.draw(fg);
        if (trashBoss != null) trashBoss.drawEffects(fg);
        if (bossStarted && tideArena != null) {
            if (!showBossWarning) morphlingSkills.draw(fg);
            if (showBossWarning) morphling.drawEntrance(fg, stageTime, bossSplashProgress());
            else if (bossVictorySequence)
                morphling.drawDefeated(fg, stageTime, 1 - bossVictoryTime / BOSS_VICTORY_DURATION);
            else if (!bossDefeated) morphling.draw(fg, stageTime, bossAttackAnimation, bossAttackTargets);
        }
        fg.dispose();

        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        if (showBossWarning) {
            drawBossCinematicWorld(g, width, height);
            drawBossOverlay(g, width, height);
            return;
        }
        if (introTime >= 0) {
            drawIntroWorld(g, width, height);
            drawIntroOverlay(g, width, height);
            return;
        }
        if (morphTime >= 0) {
            drawMorphWorld(g, width, height);
            drawMorphOverlay(g, width, height);
            return;
        }
        int shakeX = 0, shakeY = 0;
        if (shakeTime > 0 && PauseMenu.screenShake()) {
            double s = shakeStrength * Math.min(1, shakeTime / 0.25) * width / WORLD_W;
            shakeX = (int) Math.round(Math.sin(stageTime * 53) * s);
            shakeY = (int) Math.round(Math.cos(stageTime * 41) * s * 0.6);
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, width, height);
        }
        g.drawImage(frame, shakeX, shakeY, width, height, null);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        level.drawOverlay(g, width, height);
        if (!menu.isOpen()) hud.draw(g, width, height);   // the pause menu has the screen to itself
        if (guideOpen) hud.drawTrashGuide(g, width, height);
    }

    int potionCount() {
        return shopManager == null ? 0 : shopManager.getPotionCount();
    }

    private String gearSummary() {
        StringBuilder gear = new StringBuilder();
        if (capacityBonus > 0) {
            String bag = shopManager == null ? null : shopManager.getEquippedBagName();
            gear.append(bag == null ? "Bag" : bag.replace(" Trash", "")).append(" +").append(capacityBonus);
        }
        if (shoesLevel > 0) gear.append(gear.length() > 0 ? ", " : "").append("Shoes Lv").append(shoesLevel);
        if (glovesLevel > 0) gear.append(gear.length() > 0 ? ", " : "").append("Gloves Lv").append(glovesLevel);
        int bottleLevel = shopManager == null ? 0 : shopManager.getStaminaLevel();
        if (bottleLevel > 0) gear.append(gear.length() > 0 ? ", " : "").append("Bottle Lv").append(bottleLevel);
        if (shopManager != null) {
            gear.append(gear.length() > 0 ? ", " : "").append("Potions ").append(potionCount())
                    .append("/").append(shopManager.getMaxPotions());
            gear.append(", Scanners ").append(scannerCharges()).append("/").append(shopManager.getMaxScanners());
        }
        return gear.length() > 0 ? gear.toString() : "none";
    }

    // ------------------------------------------------------------ HUD queries (read-only, used by GameHud)
    Level level() { return level; }
    Player player() { return player; }
    ShopManager shop() { return shopManager; }
    InputHandler lastInput() { return lastInput; }
    TrashBin nearBin() { return nearBin; }
    Garbage nearGarbage() { return nearGarbage; }
    TrashBoss trashBoss() { return trashBoss; }
    List<Garbage> guideItems() { return Collections.unmodifiableList(guideItems); }
    double stageTime() { return stageTime; }
    boolean introPlaying() { return introTime >= 0; }
    String toast() { return toast; }
    double toastTime() { return toastTime; }
    double timeLeft() { return timeLeft; }
    double scanTimeLeft() { return scanTimeLeft; }
    boolean tideFightActive() { return bossStarted && !bossDefeated; }
    int tideWave() { return bossWave; }
    int tideWaves() { return BOSS_WAVES; }
    int tideWaveRemaining() { return bossWaveRemaining; }
    double tideTimeLeft() { return bossTimeLeft; }
    int trashWave() { return trashWave; }
    boolean waveClockStarted() { return waveClockStarted; }
    boolean waveClockPaused() { return waveClockPaused; }


    // ------------------------------------------------------------ beach boss cinematic
    private double bossCinematicElapsed() {
        return Math.max(0, BOSS_CINEMATIC_DURATION - bossWarningTime);
    }

    private double bossCameraZoom() {
        double elapsed = bossCinematicElapsed();
        double zoom = 2.35;
        if (elapsed < BOSS_WARNING_PHASE) return 1.0;
        elapsed -= BOSS_WARNING_PHASE;
        if (elapsed < BOSS_ZOOM_IN_PHASE)
            return 1.0 + (zoom - 1.0) * ease(elapsed / BOSS_ZOOM_IN_PHASE);
        elapsed -= BOSS_ZOOM_IN_PHASE + BOSS_SPLASH_PHASE;
        if (elapsed < BOSS_ZOOM_OUT_PHASE)
            return zoom - (zoom - 1.0) * ease(elapsed / BOSS_ZOOM_OUT_PHASE);
        return 1.0;
    }

    private double bossSplashProgress() {
        double elapsed = bossCinematicElapsed() - BOSS_WARNING_PHASE - BOSS_ZOOM_IN_PHASE;
        return Math.max(0, Math.min(1, elapsed / BOSS_SPLASH_PHASE));
    }

    private double ease(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private void drawBossCinematicWorld(Graphics2D g, int width, int height) {
        double splash = bossSplashProgress();
        double shake = Math.sin(splash * Math.PI) * 7 * Math.sin(stageTime * 48);
        drawZoomedWorld(g, width, height, bossCameraZoom(), morphling.x(stageTime) + 36, morphling.y(stageTime) + 30, shake, false);
    }

    /**
     * The world frame scaled up by {@code zoom} around a world point. With {@code center} the point
     * glides to the middle of the screen (never past the map edges); otherwise it stays where it was.
     */
    private void drawZoomedWorld(Graphics2D g, int width, int height, double zoom, double focusX, double focusY,
                                 double shake, boolean center) {
        int drawWidth = (int) Math.round(width * zoom);
        int drawHeight = (int) Math.round(height * zoom);
        int drawX, drawY;
        if (center) {
            drawX = (int) Math.round(Math.max(width - drawWidth, Math.min(0, width / 2.0 - focusX / WORLD_W * drawWidth)));
            drawY = (int) Math.round(Math.max(height - drawHeight, Math.min(0, height / 2.0 - focusY / WORLD_H * drawHeight)));
        } else {
            drawX = (int) Math.round(-focusX / WORLD_W * width * (zoom - 1));
            drawY = (int) Math.round(-focusY / WORLD_H * height * (zoom - 1));
        }
        Graphics2D scene = (Graphics2D) g.create();
        scene.translate(shake, -shake * 0.45);
        scene.drawImage(frame, drawX, drawY, drawWidth, drawHeight, null);
        scene.dispose();
    }

    // ------------------------------------------------------------ Level 1-3 boss intro cinematic
    private double introZoom() {
        double t = introTime - INTRO_WARN;
        if (t < 0) return 1.0;
        if (t < INTRO_ZOOM_IN) return 1.0 + (INTRO_ZOOM - 1.0) * ease(t / INTRO_ZOOM_IN);
        t -= INTRO_ZOOM_IN + INTRO_REVEAL;
        if (t < 0) return INTRO_ZOOM;
        return INTRO_ZOOM - (INTRO_ZOOM - 1.0) * ease(t / INTRO_ZOOM_OUT);
    }

    private void drawIntroWorld(Graphics2D g, int width, int height) {
        double reveal = (introTime - INTRO_WARN - INTRO_ZOOM_IN) / INTRO_REVEAL;
        double rumble = introTime < INTRO_WARN + INTRO_ZOOM_IN
                ? 1.5 * Math.min(1, introTime / INTRO_WARN)                                   // the ground trembles
                : reveal < 1 ? 7 * Math.max(0, 1 - reveal * 2.2) : 0;                         // the boss bursts out
        double shake = rumble * Math.sin(stageTime * 48 + introTime * 37);
        drawZoomedWorld(g, width, height, introZoom(), introFocusX, introFocusY, shake, true);
    }

    // ------------------------------------------------------------ wave boss transformation cinematic
    private double morphZoom() {
        double in = ease(morphTime / MORPH_ZOOM_IN), out = ease((morphTime - (morphTotal - MORPH_ZOOM_OUT)) / MORPH_ZOOM_OUT);
        return 1.0 + (MORPH_ZOOM - 1.0) * in * (1 - out);
    }

    private void drawMorphWorld(Graphics2D g, int width, int height) {
        double burst = morphBurst;
        double rumble = morphTime < burst
                ? 0.6 + 2.4 * Math.min(1, morphTime / burst)                     // the heap trembles harder and harder
                : 7 * Math.max(0, 1 - (morphTime - burst) * 2.2);                // the new form bursts out
        double shake = rumble * Math.sin(stageTime * 48 + morphTime * 37);
        drawZoomedWorld(g, width, height, morphZoom(), morphFocusX, morphFocusY, shake, true);
    }

    private void drawMorphOverlay(Graphics2D g, int width, int height) {
        TrashBoss.Intro intro = morphIntro;
        double burst = morphBurst;
        String title, detail;
        Color titleColor = new Color(255, 76, 68);
        if (morphTime < burst * 0.4) {
            title = morphOpenTitle;
            detail = morphOpenDetail;
            titleColor = morphKind == MorphKind.PHASE ? new Color(255, 190, 70) : new Color(120, 230, 140);
        } else if (morphTime < burst) {
            title = intro.stirTitle();
            detail = intro.stirDetail();
        } else {
            title = intro.name() + "  -  " + switch (morphKind) {
                case WAVE -> "WAVE " + morphForm + " / PHASE " + morphForm;
                case PHASE -> "PHASE " + morphForm;
                case BEACH -> "WAVE " + morphForm;
            };
            detail = intro.tagline();
            titleColor = new Color(intro.color());
            int flash = (int) (Math.max(0, 1 - (morphTime - burst) / 0.35) * 150);   // white flash as it bursts out
            if (flash > 0) {
                g.setColor(new Color(255, 250, 230, flash));
                g.fillRect(0, 0, width, height);
            }
        }
        drawCinematicBars(g, width, height, title, detail, titleColor, null);
    }

    private void drawIntroOverlay(Graphics2D g, int width, int height) {
        TrashBoss boss = trashBoss != null ? trashBoss : introBoss;
        TrashBoss.Intro intro = boss.intro();
        double t = introTime;
        String title, detail;
        Color titleColor = new Color(255, 76, 68);
        if (t < INTRO_WARN) {
            int pulse = (int) (45 + 55 * Math.abs(Math.sin(t * 8)));
            g.setColor(new Color(145, 8, 13, pulse));
            g.fillRect(0, 0, width, height);
            title = "!!! WARNING !!!";
            detail = intro.warning();
        } else if (t < INTRO_WARN + INTRO_ZOOM_IN) {
            title = intro.stirTitle();
            detail = intro.stirDetail();
        } else if (t < INTRO_WARN + INTRO_ZOOM_IN + INTRO_REVEAL) {
            title = intro.name();
            detail = intro.tagline();
            titleColor = new Color(intro.color());
            double k = (t - INTRO_WARN - INTRO_ZOOM_IN) / 0.35;
            int flash = (int) (Math.max(0, 1 - k) * 110);      // white flash as it bursts out
            if (flash > 0) {
                g.setColor(new Color(255, 250, 230, flash));
                g.fillRect(0, 0, width, height);
            }
        } else if (isWaveBossLevel()) {
            title = "WAVE " + trashWave + " OF " + level.trashBossWaves() + "  -  PHASE " + trashWave;
            detail = "Every correct sort damages it. Beat it before the clock runs out!";
        } else {
            title = "ITS LIFE IS THE TRASH LEFT";
            detail = "Sort every piece correctly to beat it!";
        }
        drawCinematicBars(g, width, height, title, detail, titleColor, "E / SPACE: skip");
    }

    /** Letterbox bars with a big title on top and a line of detail at the bottom. */
    private void drawCinematicBars(Graphics2D g, int width, int height, String title, String detail, Color titleColor, String hint) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        double scale = Math.max(0.65, Math.min(1.5, Math.min(width / 1024.0, height / 576.0)));
        int barHeight = Math.max(32, (int) Math.round(46 * scale));
        g.setColor(new Color(4, 10, 16, 224));
        g.fillRect(0, 0, width, barHeight);
        g.fillRect(0, height - barHeight, width, barHeight);
        g.setColor(titleColor);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, Math.max(15, (int) Math.round(24 * scale))));
        int titleWidth = g.getFontMetrics().stringWidth(title);
        g.drawString(title, (width - titleWidth) / 2, barHeight - (int) Math.round(13 * scale));
        g.setColor(new Color(245, 248, 239));
        g.setFont(new Font(Font.DIALOG, Font.BOLD, Math.max(10, (int) Math.round(13 * scale))));
        int detailWidth = g.getFontMetrics().stringWidth(detail);
        g.drawString(detail, (width - detailWidth) / 2, height - barHeight + (int) Math.round(28 * scale));
        if (hint != null) {
            g.setColor(new Color(245, 248, 239, 120));
            g.setFont(new Font(Font.DIALOG, Font.PLAIN, Math.max(9, (int) Math.round(10 * scale))));
            int hw = g.getFontMetrics().stringWidth(hint);
            g.drawString(hint, width - hw - (int) Math.round(12 * scale), height - (int) Math.round(8 * scale));
        }
    }

    private void drawBossOverlay(Graphics2D g, int width, int height) {
        double scale = Math.max(0.65, Math.min(1.5, Math.min(width / 1024.0, height / 576.0)));
        double elapsed = bossCinematicElapsed();
        int barHeight = Math.max(32, (int) Math.round(46 * scale));

        String title;
        String detail;
        if (elapsed < BOSS_WARNING_PHASE) {
            int pulse = (int) (45 + 55 * Math.abs(Math.sin(stageTime * 8)));
            g.setColor(new Color(145, 8, 13, pulse));
            g.fillRect(0, barHeight, width, height - barHeight * 2);
            title = "!!! WARNING !!!";
            detail = "A SEWAGE MORPHLING IS APPROACHING";
        } else if (elapsed < BOSS_WARNING_PHASE + BOSS_ZOOM_IN_PHASE) {
            title = "THE TIDE IS RISING";
            detail = "Something is moving beneath the surf...";
        } else if (elapsed < BOSS_WARNING_PHASE + BOSS_ZOOM_IN_PHASE + BOSS_SPLASH_PHASE) {
            title = "THE SEWAGE MORPHLING";
            detail = "IT WASHES TRASH BACK ASHORE!";
            int flash = (int) (Math.max(0, 1 - bossSplashProgress() * 5) * 80);
            if (flash > 0) {
                g.setColor(new Color(154, 247, 239, flash));
                g.fillRect(0, 0, width, height);
            }
        } else if (elapsed >= BOSS_CINEMATIC_DURATION - 0.95) {
            title = "THE BEACH IS CHANGING";
            detail = "A surge is breaking through the shoreline...";
            double flashProgress = (elapsed - (BOSS_CINEMATIC_DURATION - 0.95)) / 0.95;
            double flashAlpha = flashProgress < 0.32 ? flashProgress / 0.32 : (1 - flashProgress) / 0.68;
            g.setColor(new Color(255, 255, 255, (int) (255 * Math.max(0, Math.min(1, flashAlpha)))));
            g.fillRect(0, 0, width, height);
        } else {
            title = "THREE WAVES. FIVE MINUTES.";
            detail = "Clear every wave to save the beach.";
        }
        drawCinematicBars(g, width, height, title, detail, new Color(255, 76, 68), null);
    }

    private void centered(Graphics2D g, String text, int width, int y, int size) {
        g.setFont(new Font(Font.DIALOG, Font.BOLD, size));
        int tw = g.getFontMetrics().stringWidth(text);
        int x = (width - tw) / 2;
        g.setColor(new Color(15, 20, 25, 200));
        g.fillRoundRect(x - 12, y - size - 2, tw + 24, size + 12, 10, 10);
        g.setColor(Color.WHITE);
        g.drawString(text, x, y);
    }
}
