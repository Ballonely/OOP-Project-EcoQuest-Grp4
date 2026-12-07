package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Per-account level progress: best cleanliness and stars earned on each of the five levels.
 * Stored next to the account file in ~/.ecoquest/progress.db; guest progress stays in memory.
 *
 * <p>Stars are earned only by clearing a level: 1 star for a clear, 2 when the cleanliness at
 * the end is at least {@value #TWO_STAR_CLEANLINESS}%, 3 when it is at least {@value #THREE_STAR_CLEANLINESS}%.
 */
public final class LevelProgress {
    public static final int LEVELS = 5;
    public static final int MAX_STARS = 3;
    public static final int TWO_STAR_CLEANLINESS = 75;
    public static final int THREE_STAR_CLEANLINESS = 95;
    /** Best value of a level that has never been played. */
    public static final int NOT_PLAYED = -1;

    private final Path file;   // null = never saved (guest)
    private final String key;  // Base64 of the lower-case username
    private final int[] stars = new int[LEVELS];
    private final int[] best = new int[LEVELS];

    /**
     * Tutorial state, saved as a line with level {@value #TUTORIAL_LINE} (older builds skip it):
     * 0 = never answered, {@value #TUTORIAL_SKIPPED} = skipped, {@value #TUTORIAL_COMPLETED} = completed.
     */
    private static final int TUTORIAL_LINE = -1;
    public static final int TUTORIAL_SKIPPED = 1;
    public static final int TUTORIAL_COMPLETED = 2;
    private int tutorial;

    /**
     * Story scenes already seen, saved as a bit mask on a line with level {@value #STORY_LINE}
     * (older builds skip it): bit 0 the opening, bits 1-5 each level's briefing, bit 6 the finale.
     */
    private static final int STORY_LINE = -2;
    private static final int STORY_OPENING = 0, STORY_BRIEFING = 1, STORY_FINALE = 6;
    private int story;

    /** Saves progress somewhere other than the local file, e.g. the EcoQuest server. */
    interface Sink {
        void save(LevelProgress progress) throws IOException;
    }

    private final Sink sink;   // null = save to file (or nowhere for guests)

    private LevelProgress(Path file, String key) {
        this(file, key, null);
    }

    private LevelProgress(Path file, String key, Sink sink) {
        this.file = file;
        this.key = key;
        this.sink = sink;
        Arrays.fill(best, NOT_PLAYED);
    }

    /** Progress loaded from the server: values are clamped, and every change goes to {@code sink}. */
    static LevelProgress restore(int[] stars, int[] best, int tutorial, int story, Sink sink) {
        LevelProgress progress = new LevelProgress(null, null, sink);
        for (int i = 0; i < LEVELS; i++) {
            if (stars != null && i < stars.length) progress.stars[i] = Math.max(0, Math.min(MAX_STARS, stars[i]));
            if (best != null && i < best.length) progress.best[i] = Math.max(NOT_PLAYED, Math.min(100, best[i]));
        }
        progress.tutorial = Math.max(0, Math.min(TUTORIAL_COMPLETED, tutorial));
        progress.story = Math.max(0, story);
        return progress;
    }

    int[] starsSnapshot() { return stars.clone(); }
    int[] bestSnapshot() { return best.clone(); }
    int tutorialState() { return tutorial; }
    int storyMask() { return story; }

    /** Loads the account's progress; guests (and unreadable files) start empty. */
    public static LevelProgress load(Account account) {
        return load(account, Paths.get(System.getProperty("user.home"), ".ecoquest", "progress.db"));
    }

    public static LevelProgress load(Account account, Path file) {
        if (account == null || account.isGuest()) return new LevelProgress(null, null);
        String key = Base64.getEncoder().encodeToString(
                account.getUsername().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        LevelProgress progress = new LevelProgress(file.toAbsolutePath(), key);
        try {
            if (Files.exists(progress.file)) {
                for (String line : Files.readAllLines(progress.file, StandardCharsets.UTF_8)) {
                    String[] f = line.split("\t", -1);
                    if (f.length != 4 || !f[0].equals(key)) continue;
                    int level = Integer.parseInt(f[1]);
                    if (level == TUTORIAL_LINE) {
                        progress.tutorial = Math.max(0, Math.min(TUTORIAL_COMPLETED, Integer.parseInt(f[2])));
                        continue;
                    }
                    if (level == STORY_LINE) {
                        progress.story = Math.max(0, Integer.parseInt(f[2]));
                        continue;
                    }
                    if (level < 0 || level >= LEVELS) continue;
                    progress.stars[level] = Math.max(0, Math.min(MAX_STARS, Integer.parseInt(f[2])));
                    progress.best[level] = Math.max(NOT_PLAYED, Math.min(100, Integer.parseInt(f[3])));
                }
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("Could not read level progress: " + e.getMessage());
        }
        return progress;
    }

    /**
     * Stars and cleared levels of every saved account, for the leaderboard: lower-case username
     * mapped to {total stars, levels cleared}. An unreadable file gives an empty map.
     */
    public static Map<String, int[]> loadAllStars() {
        return loadAllStars(Paths.get(System.getProperty("user.home"), ".ecoquest", "progress.db"));
    }

    public static Map<String, int[]> loadAllStars(Path file) {
        Map<String, int[]> totals = new HashMap<>();
        try {
            if (!Files.exists(file)) return totals;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] f = line.split("\t", -1);
                if (f.length != 4) continue;
                try {
                    int level = Integer.parseInt(f[1]);
                    int stars = Math.max(0, Math.min(MAX_STARS, Integer.parseInt(f[2])));
                    if (level < 0 || level >= LEVELS || stars == 0) continue;
                    String user = new String(Base64.getDecoder().decode(f[0]), StandardCharsets.UTF_8);
                    int[] t = totals.computeIfAbsent(user, k -> new int[2]);
                    t[0] += stars;
                    t[1]++;
                } catch (IllegalArgumentException e) {
                    // skip a damaged line (bad number or Base64), keep the rest
                }
            }
        } catch (IOException e) {
            System.err.println("Could not read level progress: " + e.getMessage());
        }
        return totals;
    }

    public static int starsFor(int cleanliness) {
        return cleanliness >= THREE_STAR_CLEANLINESS ? 3 : cleanliness >= TWO_STAR_CLEANLINESS ? 2 : 1;
    }

    public int stars(int level) { return stars[level]; }
    /** Best cleanliness reached on the level, or {@link #NOT_PLAYED}. */
    public int best(int level) { return best[level]; }
    public boolean cleared(int level) { return stars[level] > 0; }

    /** Level 1 (index 0) is always open; every later level opens once the level before it is cleared. */
    public boolean unlocked(int level) {
        if (level <= 0) return true;
        return level < LEVELS && cleared(level - 1);
    }

    /** True until the player has either played through or skipped the tutorial offer. */
    public boolean shouldOfferTutorial() { return tutorial == 0; }
    public boolean tutorialCompleted() { return tutorial == TUTORIAL_COMPLETED; }

    /** The player turned the tutorial offer down; it stays playable from the level map. */
    public void markTutorialSkipped() {
        if (tutorial != 0) return;
        tutorial = TUTORIAL_SKIPPED;
        trySave();
    }

    /**
     * Records that the tutorial was played through and saves it, so the first-time offer never
     * opens again for this account. Returns true only the first time, when the tutorial reward is
     * due; replays (also after logging in again) return false.
     */
    public boolean markTutorialCompleted() {
        if (tutorial == TUTORIAL_COMPLETED) return false;
        tutorial = TUTORIAL_COMPLETED;
        trySave();
        return true;
    }

    // ---------- story (Time Loop Cleaner) ----------
    public boolean openingSeen() { return storySeen(STORY_OPENING); }
    public void markOpeningSeen() { markStorySeen(STORY_OPENING); }
    /** True once the briefing before {@code level} (0-4) has been shown. */
    public boolean briefingSeen(int level) { return storySeen(STORY_BRIEFING + level); }
    public void markBriefingSeen(int level) { markStorySeen(STORY_BRIEFING + level); }
    public boolean finaleSeen() { return storySeen(STORY_FINALE); }
    public void markFinaleSeen() { markStorySeen(STORY_FINALE); }

    /** True when every level has been cleared at least once. */
    public boolean allCleared() {
        for (int s : stars) if (s == 0) return false;
        return true;
    }

    private boolean storySeen(int bit) { return (story & (1 << bit)) != 0; }

    private void markStorySeen(int bit) {
        if (storySeen(bit)) return;
        story |= 1 << bit;
        trySave();
    }

    private void trySave() {
        try {
            save();
        } catch (IOException e) {
            System.err.println("Could not save level progress: " + e.getMessage());
        }
    }

    public int totalStars() {
        int total = 0;
        for (int s : stars) total += s;
        return total;
    }

    /** Records a finished run and saves it (except for guests). */
    public void record(int level, boolean won, int cleanliness) {
        if (level < 0 || level >= LEVELS) return;
        int health = Math.max(0, Math.min(100, cleanliness));
        best[level] = Math.max(best[level], health);
        if (won) stars[level] = Math.max(stars[level], starsFor(health));
        try {
            save();
        } catch (IOException e) {
            System.err.println("Could not save level progress: " + e.getMessage());
        }
    }

    private void save() throws IOException {
        if (sink != null) {
            sink.save(this);
            return;
        }
        if (file == null) return;
        List<String> lines = new ArrayList<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.startsWith(key + "\t")) lines.add(line);   // keep other accounts
            }
        }
        for (int i = 0; i < LEVELS; i++) {
            if (best[i] != NOT_PLAYED || stars[i] > 0) lines.add(key + "\t" + i + "\t" + stars[i] + "\t" + best[i]);
        }
        if (tutorial > 0) lines.add(key + "\t" + TUTORIAL_LINE + "\t" + tutorial + "\t" + NOT_PLAYED);
        if (story > 0) lines.add(key + "\t" + STORY_LINE + "\t" + story + "\t" + NOT_PLAYED);
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, "progress-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                for (String line : lines) {
                    writer.write(line);
                    writer.newLine();
                }
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
