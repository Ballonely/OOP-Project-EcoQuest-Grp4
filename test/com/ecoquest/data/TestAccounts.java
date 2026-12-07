package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;

import java.nio.file.Path;

/** Creates real saved accounts in a temporary folder, so tests never touch the player's own files. */
final class TestAccounts {
    static final char[] PASSWORD = "litterpicker1".toCharArray();

    private TestAccounts() {
    }

    static Account register(Path folder, String username) throws Exception {
        UserDatabase database = new UserDatabase(folder.resolve("accounts.db"));
        return database.register(username, username + "@example.com", PASSWORD.clone(), CleanerRole.VOLUNTEER);
    }
}
