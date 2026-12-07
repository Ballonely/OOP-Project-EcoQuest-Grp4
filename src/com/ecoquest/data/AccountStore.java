package com.ecoquest.data;

import com.ecoquest.data.UserDatabase.Account;
import com.ecoquest.data.UserDatabase.LeaderboardEntry;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

/**
 * Where cleaner accounts, level progress and shop inventories are kept. {@link UserDatabase}
 * keeps them in files on this PC; {@link OnlineAccountStore} keeps them on the EcoQuest server
 * so players can log in from any device and share one leaderboard.
 */
public interface AccountStore {
    Account register(String username, String email, char[] password, CleanerRole role)
            throws AccountException, IOException, GeneralSecurityException;

    /** Logs in with either a cleaner ID (username) or the email registered to it. */
    Account login(String usernameOrEmail, char[] password)
            throws AccountException, IOException, GeneralSecurityException;

    /** Sets a new password when the cleaner ID and its registered email both match. */
    Account resetPassword(String username, String email, char[] newPassword)
            throws AccountException, IOException, GeneralSecurityException;

    /** Community cleanliness percentage, from the total score of every cleaner. */
    int getCleanliness() throws IOException;

    /** Every registered cleaner, best first. */
    List<LeaderboardEntry> getLeaderboard() throws IOException;

    /** Adds a finished run's score and sets the coin balance. */
    Account updateProgress(String username, int scoreEarned, int money)
            throws AccountNotFoundException, IOException;

    /** Sets the coin balance, e.g. after a shop purchase. */
    Account updateBalance(String username, int money) throws AccountNotFoundException, IOException;

    /** The account's level progress; changes to it are saved by this store. */
    LevelProgress loadProgress(Account account);

    /** The account's shop inventory; changes to it are saved by this store. */
    ShopInventory loadInventory(Account account);

    /** True when accounts live on the EcoQuest server rather than on this PC. */
    boolean isOnline();
}
