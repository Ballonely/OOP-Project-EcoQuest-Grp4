package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.data.UserDatabase.LeaderboardEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the game's online account code against a real EcoQuest server. The server tests are
 * skipped unless ECOQUEST_TEST_SERVER names one, e.g. {@code http://localhost:8080} from server.bat
 * with a throwaway database. Each run registers new cleaners with random names.
 */
class OnlineAccountStoreTest {
    private String server;
    private String name;

    @BeforeEach
    void setUp() {
        server = System.getenv("ECOQUEST_TEST_SERVER");
        name = "t" + Long.toString(System.nanoTime(), 36);
        if (name.length() > 24) name = name.substring(0, 24);
    }

    @Test
    void progressInventoryAndScoreFollowTheCleanerToANewDevice() throws Exception {
        requireServer();
        OnlineAccountStore first = new OnlineAccountStore(server);
        Account account = first.register(name, name + "@example.com", "litterpicker1".toCharArray(),
                CleanerRole.WASTE_COLLECTOR);
        assertEquals(AccountRules.STARTER_BONUS, account.getMoney());

        LevelProgress progress = first.loadProgress(account);
        progress.record(0, true, 96);
        progress.markTutorialCompleted();
        ShopInventory inventory = first.loadInventory(account);
        inventory.addOwned("SMALL_BAG");
        inventory.setEquippedBag("SMALL_BAG");
        inventory.setPotions(2);
        account = first.updateProgress(account.getUsername(), 500, 120);
        assertEquals(500, account.getScore());
        first.awaitPendingSaves(30_000);

        // "Another device": a fresh store with no memory of the first one.
        OnlineAccountStore second = new OnlineAccountStore(server);
        Account again = second.login(name.toUpperCase(), "litterpicker1".toCharArray());
        assertEquals(name, again.getUsername());
        assertEquals(500, again.getScore());
        assertEquals(120, again.getMoney());
        assertEquals(CleanerRole.WASTE_COLLECTOR, again.getRole());

        LevelProgress restored = second.loadProgress(again);
        assertEquals(3, restored.stars(0));
        assertEquals(96, restored.best(0));
        assertTrue(restored.tutorialCompleted());
        ShopInventory restoredInventory = second.loadInventory(again);
        assertTrue(restoredInventory.owns("SMALL_BAG"));
        assertEquals("SMALL_BAG", restoredInventory.getEquippedBag());
        assertEquals(2, restoredInventory.getPotions());

        List<LeaderboardEntry> board = second.getLeaderboard();
        LeaderboardEntry mine = board.stream().filter(e -> e.username().equals(name)).findFirst().orElseThrow();
        assertEquals(500, mine.score());
        assertEquals(3, mine.stars());
        assertEquals(1, mine.cleared());
    }

    @Test
    void serverRulesComeBackAsTheSameAccountErrors() throws Exception {
        requireServer();
        OnlineAccountStore store = new OnlineAccountStore(server);
        store.register(name, name + "@example.com", "litterpicker1".toCharArray(), CleanerRole.VOLUNTEER);

        AccountValidationException taken = assertThrows(AccountValidationException.class, () ->
                store.register(name.toLowerCase(), "other" + name + "@example.com",
                        "litterpicker1".toCharArray(), CleanerRole.VOLUNTEER));
        assertEquals("That username is already registered.", taken.getMessage());
        assertThrows(AuthenticationException.class, () -> store.login(name, "wrongpasscode".toCharArray()));
        assertThrows(AuthenticationException.class, () ->
                store.resetPassword(name, "wrong@example.com", "newpasscode1".toCharArray()));

        store.resetPassword(name, name + "@example.com", "newpasscode1".toCharArray());
        assertEquals(name, store.login(name + "@example.com", "newpasscode1".toCharArray()).getUsername());
    }

    private void requireServer() {
        assumeTrue(server != null && !server.isBlank(), "ECOQUEST_TEST_SERVER is not set");
    }

    @Test
    void anUnreachableServerIsReportedAsAStorageProblem() {
        OnlineAccountStore store = new OnlineAccountStore("http://localhost:1");
        assertThrows(java.io.IOException.class, () -> store.login("nobody", "litterpicker1".toCharArray()));
        assertFalse(store.loadInventory(Account.guest()).owns("SMALL_BAG"));
    }

    @Test
    void refusesToSendPasscodesUnencrypted() {
        assertThrows(IllegalArgumentException.class, () -> new OnlineAccountStore("http://example.com"));
    }
}
