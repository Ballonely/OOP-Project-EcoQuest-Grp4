package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelProgressTest {

    @TempDir
    Path folder;

    private Path progressFile() {
        return folder.resolve("progress.db");
    }

    @Test
    void starsFollowTheCleanlinessThresholds() {
        assertEquals(1, LevelProgress.starsFor(0));
        assertEquals(1, LevelProgress.starsFor(LevelProgress.TWO_STAR_CLEANLINESS - 1));
        assertEquals(2, LevelProgress.starsFor(LevelProgress.TWO_STAR_CLEANLINESS));
        assertEquals(2, LevelProgress.starsFor(LevelProgress.THREE_STAR_CLEANLINESS - 1));
        assertEquals(3, LevelProgress.starsFor(LevelProgress.THREE_STAR_CLEANLINESS));
        assertEquals(3, LevelProgress.starsFor(100));
    }

    @Test
    void aLossRecordsTheBestCleanlinessButNoStars() {
        LevelProgress progress = LevelProgress.load(Account.guest());
        progress.record(0, false, 80);
        assertEquals(0, progress.stars(0));
        assertEquals(80, progress.best(0));
        assertFalse(progress.cleared(0));
    }

    @Test
    void aWorseRunNeverLowersStarsOrBest() {
        LevelProgress progress = LevelProgress.load(Account.guest());
        progress.record(2, true, 97);
        progress.record(2, true, 60);
        assertEquals(3, progress.stars(2));
        assertEquals(97, progress.best(2));
    }

    @Test
    void cleanlinessIsClampedAndBadLevelsAreIgnored() {
        LevelProgress progress = LevelProgress.load(Account.guest());
        progress.record(1, true, 250);
        progress.record(-1, true, 100);
        progress.record(LevelProgress.LEVELS, true, 100);
        assertEquals(100, progress.best(1));
        assertEquals(3, progress.totalStars());
    }

    @Test
    void allClearedNeedsEveryLevel() {
        LevelProgress progress = LevelProgress.load(Account.guest());
        for (int i = 0; i < LevelProgress.LEVELS - 1; i++) progress.record(i, true, 50);
        assertFalse(progress.allCleared());
        progress.record(LevelProgress.LEVELS - 1, true, 50);
        assertTrue(progress.allCleared());
    }

    @Test
    void guestProgressIsNeverWritten() {
        LevelProgress.load(Account.guest(), progressFile()).record(0, true, 100);
        assertFalse(Files.exists(progressFile()));
    }

    @Test
    void savedProgressComesBackForTheSameAccountOnly() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        Account bayani = TestAccounts.register(folder, "bayani");
        LevelProgress.load(tala, progressFile()).record(3, true, 80);

        LevelProgress again = LevelProgress.load(tala, progressFile());
        assertEquals(2, again.stars(3));
        assertEquals(80, again.best(3));
        assertEquals(0, LevelProgress.load(bayani, progressFile()).stars(3));
    }

    @Test
    void tutorialAndStoryFlagsAreSaved() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress progress = LevelProgress.load(tala, progressFile());
        assertTrue(progress.shouldOfferTutorial());
        progress.markTutorialCompleted();
        progress.markOpeningSeen();
        progress.markBriefingSeen(2);
        progress.markFinaleSeen();

        LevelProgress again = LevelProgress.load(tala, progressFile());
        assertTrue(again.tutorialCompleted());
        assertFalse(again.shouldOfferTutorial());
        assertTrue(again.openingSeen());
        assertTrue(again.briefingSeen(2));
        assertFalse(again.briefingSeen(1));
        assertTrue(again.finaleSeen());
    }

    @Test
    void eachLevelUnlocksOnlyAfterThePreviousOneIsCleared() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress progress = LevelProgress.load(tala, progressFile());
        assertTrue(progress.unlocked(0), "level 1 is always open");
        for (int level = 1; level < LevelProgress.LEVELS; level++) assertFalse(progress.unlocked(level));

        progress.record(0, false, 90);
        assertFalse(progress.unlocked(1), "losing level 1 does not open level 2");
        progress.record(0, true, 50);
        assertTrue(progress.unlocked(1));
        assertFalse(progress.unlocked(2), "only the next level opens");

        LevelProgress nextLogin = LevelProgress.load(tala, progressFile());
        assertTrue(nextLogin.unlocked(1), "unlocks are saved");
        assertFalse(nextLogin.unlocked(2));
    }

    @Test
    void theTutorialRewardIsDueOnlyOnceAcrossLogins() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress progress = LevelProgress.load(tala, progressFile());
        assertTrue(progress.markTutorialCompleted(), "first completion pays the reward");
        assertFalse(progress.markTutorialCompleted(), "a replay in the same session pays nothing");

        LevelProgress nextLogin = LevelProgress.load(tala, progressFile());
        assertFalse(nextLogin.shouldOfferTutorial(), "the offer does not open again");
        assertFalse(nextLogin.markTutorialCompleted(), "a replay after logging in again pays nothing");
    }

    @Test
    void aSkippedTutorialIsNotOfferedAgainButStillPaysOnceWhenFinished() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress.load(tala, progressFile()).markTutorialSkipped();

        LevelProgress nextLogin = LevelProgress.load(tala, progressFile());
        assertFalse(nextLogin.shouldOfferTutorial());
        assertTrue(nextLogin.markTutorialCompleted(), "finishing it later from the map still pays once");
        assertFalse(LevelProgress.load(tala, progressFile()).markTutorialCompleted());
    }

    @Test
    void recordingALevelKeepsTheStoryFlags() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress progress = LevelProgress.load(tala, progressFile());
        progress.markOpeningSeen();
        progress.record(0, true, 90);
        assertTrue(LevelProgress.load(tala, progressFile()).openingSeen());
    }

    @Test
    void leaderboardTotalsCountStarsAndClearedLevels() throws Exception {
        Account tala = TestAccounts.register(folder, "tala");
        LevelProgress progress = LevelProgress.load(tala, progressFile());
        progress.record(0, true, 100);
        progress.record(1, true, 80);
        progress.record(2, false, 40);

        Map<String, int[]> totals = LevelProgress.loadAllStars(progressFile());
        assertArrayEquals(new int[] {5, 2}, totals.get("tala"));
    }
}
