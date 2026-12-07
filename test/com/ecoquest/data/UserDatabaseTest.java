package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserDatabaseTest {

    @TempDir
    Path folder;
    private Path file;
    private UserDatabase database;

    @BeforeEach
    void setUp() {
        file = folder.resolve("accounts.db");
        database = new UserDatabase(file);
    }

    private static char[] pw(String s) {
        return s.toCharArray();
    }

    @Test
    void registerGivesStarterBonusAndKeepsRole() throws Exception {
        Account account = database.register("Tala_01", "tala@example.com", pw("recycle123"), CleanerRole.WASTE_COLLECTOR);
        assertEquals("Tala_01", account.getUsername());
        assertEquals(UserDatabase.STARTER_BONUS, account.getMoney());
        assertEquals(0, account.getScore());
        assertEquals(CleanerRole.WASTE_COLLECTOR, account.getRole());
        assertFalse(account.isGuest());
    }

    @Test
    void passwordIsNotStoredInPlainText() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        String saved = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(saved.contains("recycle123"));
    }

    @Test
    void loginWorksWithCleanerIdOrEmailInAnyCase() throws Exception {
        database.register("tala", "Tala@Example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        assertEquals("tala", database.login("TALA", pw("recycle123")).getUsername());
        assertEquals("tala", database.login("tala@example.com", pw("recycle123")).getUsername());
    }

    @Test
    void wrongPasswordOrUnknownUserIsAnAuthenticationError() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        assertThrows(AuthenticationException.class, () -> database.login("tala", pw("wrongpass1")));
        assertThrows(AuthenticationException.class, () -> database.login("nobody", pw("recycle123")));
    }

    @Test
    void emptyPasswordIsAValidationError() {
        assertThrows(AccountValidationException.class, () -> database.login("tala", new char[0]));
    }

    @Test
    void duplicateUsernameOrEmailIsRejected() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        assertThrows(AccountValidationException.class,
                () -> database.register("TALA", "other@example.com", pw("recycle123"), null));
        assertThrows(AccountValidationException.class,
                () -> database.register("bayani", "TALA@example.com", pw("recycle123"), null));
    }

    @Test
    void badInputIsRejectedBeforeAnythingIsSaved() {
        assertThrows(AccountValidationException.class, () -> database.register("ab", "a@example.com", pw("recycle123"), null));
        assertThrows(AccountValidationException.class, () -> database.register("has space", "a@example.com", pw("recycle123"), null));
        assertThrows(AccountValidationException.class, () -> database.register("tala", "not-an-email", pw("recycle123"), null));
        assertThrows(AccountValidationException.class, () -> database.register("tala", "a@example.com", pw("short"), null));
        assertThrows(AccountValidationException.class,
                () -> database.register(UserDatabase.DEV_USERNAME, "a@example.com", pw("recycle123"), null));
        assertFalse(Files.exists(file));
    }

    @Test
    void missingRoleDefaultsToLitterPicker() throws Exception {
        assertEquals(CleanerRole.LITTER_PICKER,
                database.register("tala", "tala@example.com", pw("recycle123"), null).getRole());
    }

    @Test
    void resetPasswordNeedsMatchingIdAndEmail() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        assertThrows(AuthenticationException.class,
                () -> database.resetPassword("tala", "wrong@example.com", pw("newpass123")));

        database.resetPassword("tala", "tala@example.com", pw("newpass123"));
        assertThrows(AuthenticationException.class, () -> database.login("tala", pw("recycle123")));
        assertEquals("tala", database.login("tala", pw("newpass123")).getUsername());
    }

    @Test
    void progressIsAddedAndSurvivesReopening() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        database.updateProgress("tala", 300, 75);
        database.updateProgress("TALA", 200, 90);

        Account reopened = new UserDatabase(file).login("tala", pw("recycle123"));
        assertEquals(500, reopened.getScore());
        assertEquals(90, reopened.getMoney());
    }

    @Test
    void negativeScoreOrMoneyIsAProgrammingError() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        assertThrows(IllegalArgumentException.class, () -> database.updateProgress("tala", -1, 0));
        assertThrows(IllegalArgumentException.class, () -> database.updateBalance("tala", -5));
    }

    @Test
    void updatingAMissingAccountIsReported() {
        AccountNotFoundException e = assertThrows(AccountNotFoundException.class,
                () -> database.updateBalance("ghost", 10));
        assertTrue(e.getMessage().contains("ghost"));
    }

    @Test
    void communityCleanlinessGrowsWithTotalScore() throws Exception {
        assertEquals(UserDatabase.CLEANLINESS_BASE, database.getCleanliness());
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        database.updateProgress("tala", UserDatabase.POINTS_PER_CLEANLINESS_PERCENT * 3, 0);
        assertEquals(UserDatabase.CLEANLINESS_BASE + 3, database.getCleanliness());
    }

    @Test
    void damagedFileReportsTheBadLine() throws Exception {
        database.register("tala", "tala@example.com", pw("recycle123"), CleanerRole.VOLUNTEER);
        Files.writeString(file, Files.readString(file) + "garbage-line\n");
        CorruptDataException e = assertThrows(CorruptDataException.class, () -> database.login("tala", pw("recycle123")));
        assertEquals(2, e.getLineNumber());
    }
}
