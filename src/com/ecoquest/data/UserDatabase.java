package com.ecoquest.data;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Local account store for EcoQuest. Passwords are stored only as salted hashes. */
public final class UserDatabase implements AccountStore {
    private static final int HASH_BITS = AccountRules.HASH_BITS;
    private static final int SALT_BYTES = AccountRules.SALT_BYTES;
    /** Coins granted to every newly registered cleaner. */
    public static final int STARTER_BONUS = AccountRules.STARTER_BONUS;
    public static final int CLEANLINESS_BASE = AccountRules.CLEANLINESS_BASE;
    public static final int POINTS_PER_CLEANLINESS_PERCENT = AccountRules.POINTS_PER_CLEANLINESS_PERCENT;

    /**
     * Built-in developer login, available on every machine without registering. Only a salted
     * hash of its password is kept here. The account is never written to disk (like a guest),
     * and it turns on the in-game developer tools (F1 shows the key guide).
     * Remove or change it before a public release.
     */
    public static final String DEV_USERNAME = AccountRules.DEV_USERNAME;
    private static final byte[] DEV_SALT = Base64.getDecoder().decode("X+kKo9tZPZ+3INdDhNtx8w==");
    private static final byte[] DEV_HASH = Base64.getDecoder().decode("LbB4jISXTcXuGmTO1MNtoVDODRpq6oKNoyL3M096DhQ=");
    /** Coins the developer account starts with, enough to test every shop item. */
    public static final int DEV_MONEY = 99_999;

    private static final String FILE_NAME = "account database";

    private final Path databaseFile;
    private final SecureRandom random = new SecureRandom();

    public UserDatabase() {
        this(Paths.get(System.getProperty("user.home"), ".ecoquest", "accounts.db"));
    }

    public UserDatabase(Path databaseFile) {
        this.databaseFile = databaseFile.toAbsolutePath();
    }

    public synchronized Account register(String username, String email, char[] password,
            CleanerRole role) throws AccountValidationException, IOException, GeneralSecurityException {
        validateUsername(username);
        if (DEV_USERNAME.equalsIgnoreCase(username)) {
            throw new AccountValidationException("That username is reserved.");
        }
        String cleanEmail = email == null ? "" : email.trim();
        validateEmail(cleanEmail);
        validateNewPassword(password);
        if (role == null) role = CleanerRole.LITTER_PICKER;

        Map<String, Account> accounts = readAccounts();
        String key = username.toLowerCase(Locale.ROOT);
        if (accounts.containsKey(key)) {
            throw new AccountValidationException("That username is already registered.");
        }
        if (findByEmail(accounts, cleanEmail) != null) {
            throw new AccountValidationException("That email is already registered.");
        }

        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        byte[] passwordHash = hashPassword(password, salt);
        Account account = new Account(username, salt, passwordHash, 0, STARTER_BONUS,
                cleanEmail, role, false);
        accounts.put(key, account);
        writeAccounts(accounts);
        return account;
    }

    /** Logs in with either a cleaner ID (username) or the email registered to it. */
    public synchronized Account login(String usernameOrEmail, char[] password)
            throws AccountException, IOException, GeneralSecurityException {
        String identifier = usernameOrEmail == null ? "" : usernameOrEmail.trim();
        boolean byEmail = identifier.indexOf('@') >= 0;
        if (!byEmail) validateUsername(identifier);
        if (password == null || password.length == 0) {
            throw new AccountValidationException("Enter your password.");
        }
        Account developer = developerLogin(identifier, password);
        if (developer != null) return developer;

        Map<String, Account> accounts = readAccounts();
        Account account = byEmail ? findByEmail(accounts, identifier)
                : accounts.get(identifier.toLowerCase(Locale.ROOT));
        if (account == null || !MessageDigest.isEqual(
                account.passwordHash, hashPassword(password, account.salt))) {
            throw new AuthenticationException("Invalid username or password.");
        }
        return account;
    }

    /**
     * Sets a new password when the cleaner ID and its registered email both match.
     * Accounts created before emails were collected cannot be recovered this way.
     */
    public synchronized Account resetPassword(String username, String email, char[] newPassword)
            throws AccountException, IOException, GeneralSecurityException {
        validateUsername(username == null ? "" : username.trim());
        String cleanEmail = email == null ? "" : email.trim();
        validateEmail(cleanEmail);
        validateNewPassword(newPassword);

        Map<String, Account> accounts = readAccounts();
        String key = username.trim().toLowerCase(Locale.ROOT);
        Account existing = accounts.get(key);
        if (existing == null || existing.email.isEmpty()
                || !existing.email.equalsIgnoreCase(cleanEmail)) {
            throw new AuthenticationException("No cleaner matches that ID and email.");
        }
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        Account updated = new Account(existing.username, salt, hashPassword(newPassword, salt),
                existing.score, existing.money, existing.email, existing.role, false);
        accounts.put(key, updated);
        writeAccounts(accounts);
        return updated;
    }

    /**
     * The built-in developer account when {@code identifier} names it and the password matches,
     * or null for any other identifier. Checked on this PC only, so it works in online mode too
     * and is never sent to the server.
     */
    static Account developerLogin(String identifier, char[] password)
            throws AuthenticationException, GeneralSecurityException {
        if (!DEV_USERNAME.equalsIgnoreCase(identifier)) return null;
        if (!MessageDigest.isEqual(DEV_HASH, AccountRules.hashPassword(password, DEV_SALT))) {
            throw new AuthenticationException("Invalid username or password.");
        }
        return Account.developer();
    }

    @Override
    public LevelProgress loadProgress(Account account) {
        return LevelProgress.load(account);
    }

    @Override
    public ShopInventory loadInventory(Account account) {
        return ShopInventory.load(account);
    }

    @Override
    public boolean isOnline() {
        return false;
    }

    /**
     * Community cleanliness shown on the title screen: starts at {@value #CLEANLINESS_BASE}%
     * and rises 1% for every {@value #POINTS_PER_CLEANLINESS_PERCENT} points scored by all cleaners.
     */
    public synchronized int getCleanliness() throws IOException {
        long total = 0;
        for (Account account : readAccounts().values()) total += account.score;
        return (int) Math.min(100, CLEANLINESS_BASE + total / POINTS_PER_CLEANLINESS_PERCENT);
    }

    /**
     * Every registered cleaner for the leaderboard, best first: highest total score, then the
     * most level stars, then alphabetical. Guests and the developer account are never listed.
     */
    public synchronized List<LeaderboardEntry> getLeaderboard() throws IOException {
        Map<String, int[]> stars = LevelProgress.loadAllStars();
        List<LeaderboardEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Account> e : readAccounts().entrySet()) {
            Account a = e.getValue();
            int[] s = stars.getOrDefault(e.getKey(), new int[2]);
            entries.add(new LeaderboardEntry(a.username, a.role, a.score, s[0], s[1]));
        }
        entries.sort(Comparator.comparingInt(LeaderboardEntry::score).reversed()
                .thenComparing(Comparator.comparingInt(LeaderboardEntry::stars).reversed())
                .thenComparing(entry -> entry.username().toLowerCase(Locale.ROOT)));
        return entries;
    }

    /** One leaderboard row: a cleaner's total score, level stars earned and levels cleared. */
    public record LeaderboardEntry(String username, CleanerRole role, int score, int stars, int cleared) { }

    private static Account findByEmail(Map<String, Account> accounts, String email) {
        for (Account account : accounts.values()) {
            if (!account.email.isEmpty() && account.email.equalsIgnoreCase(email)) return account;
        }
        return null;
    }

    public synchronized Account updateProgress(String username, int scoreEarned, int money)
            throws AccountNotFoundException, IOException {
        if (scoreEarned < 0 || money < 0) {
            throw new IllegalArgumentException("Score and money must not be negative.");
        }
        Map<String, Account> accounts = readAccounts();
        String key = username.toLowerCase(Locale.ROOT);
        Account existing = requireAccount(accounts, key);
        if (scoreEarned > Integer.MAX_VALUE - existing.score) {
            throw new IOException("Total score exceeds the supported range.");
        }
        Account updated = existing.withProgress(existing.score + scoreEarned, money);
        accounts.put(key, updated);
        writeAccounts(accounts);
        return updated;
    }

    public synchronized Account updateBalance(String username, int money)
            throws AccountNotFoundException, IOException {
        if (money < 0) {
            throw new IllegalArgumentException("Money must not be negative.");
        }
        Map<String, Account> accounts = readAccounts();
        String key = username.toLowerCase(Locale.ROOT);
        Account existing = requireAccount(accounts, key);
        Account updated = existing.withProgress(existing.score, money);
        accounts.put(key, updated);
        writeAccounts(accounts);
        return updated;
    }

    private Account requireAccount(Map<String, Account> accounts, String key)
            throws AccountNotFoundException {
        Account account = accounts.get(key);
        if (account == null) {
            throw new AccountNotFoundException(key);
        }
        return account;
    }

    private static boolean isValidUsername(String username) {
        return AccountRules.isValidUsername(username);
    }

    private void validateUsername(String username) throws AccountValidationException {
        AccountRules.validateUsername(username);
    }

    private void validateEmail(String email) throws AccountValidationException {
        AccountRules.validateEmail(email);
    }

    private void validateNewPassword(char[] password) throws AccountValidationException {
        AccountRules.validateNewPassword(password);
    }

    private byte[] hashPassword(char[] password, byte[] salt) throws GeneralSecurityException {
        return AccountRules.hashPassword(password, salt);
    }

    private Map<String, Account> readAccounts() throws IOException {
        Map<String, Account> accounts = new LinkedHashMap<>();
        if (!Files.exists(databaseFile)) {
            return accounts;
        }

        try (BufferedReader reader = Files.newBufferedReader(databaseFile, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String[] fields = line.split("\t", -1);
                // 5 fields = accounts saved before emails/roles existed; 7 = current format.
                if (fields.length != 5 && fields.length != 7) throw new CorruptDataException(FILE_NAME, lineNumber);
                try {
                    String username = new String(Base64.getDecoder().decode(fields[0]), StandardCharsets.UTF_8);
                    if (!isValidUsername(username)) throw new CorruptDataException(FILE_NAME, lineNumber);
                    byte[] salt = Base64.getDecoder().decode(fields[1]);
                    byte[] passwordHash = Base64.getDecoder().decode(fields[2]);
                    int score = Integer.parseInt(fields[3]);
                    int money = Integer.parseInt(fields[4]);
                    if (salt.length != SALT_BYTES || passwordHash.length != HASH_BITS / 8
                            || score < 0 || money < 0) {
                        throw new CorruptDataException(FILE_NAME, lineNumber);
                    }
                    String email = fields.length == 7
                            ? new String(Base64.getDecoder().decode(fields[5]), StandardCharsets.UTF_8) : "";
                    CleanerRole role = fields.length == 7 ? CleanerRole.parse(fields[6]) : CleanerRole.LITTER_PICKER;
                    String key = username.toLowerCase(Locale.ROOT);
                    if (accounts.putIfAbsent(key, new Account(username, salt, passwordHash,
                            score, money, email, role, false)) != null) {
                        throw new CorruptDataException(FILE_NAME, lineNumber);   // duplicate cleaner ID
                    }
                } catch (IllegalArgumentException e) {   // bad Base64, number or role name
                    throw new CorruptDataException(FILE_NAME, lineNumber, e);
                }
            }
        }
        return accounts;
    }

    private void writeAccounts(Map<String, Account> accounts) throws IOException {
        Path parent = databaseFile.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporaryFile = Files.createTempFile(parent, "accounts-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                for (Account account : accounts.values()) {
                    writer.write(Base64.getEncoder().encodeToString(
                            account.username.getBytes(StandardCharsets.UTF_8)));
                    writer.write('\t');
                    writer.write(Base64.getEncoder().encodeToString(account.salt));
                    writer.write('\t');
                    writer.write(Base64.getEncoder().encodeToString(account.passwordHash));
                    writer.write('\t');
                    writer.write(Integer.toString(account.score));
                    writer.write('\t');
                    writer.write(Integer.toString(account.money));
                    writer.write('\t');
                    writer.write(Base64.getEncoder().encodeToString(
                            account.email.getBytes(StandardCharsets.UTF_8)));
                    writer.write('\t');
                    writer.write(account.role.name());
                    writer.newLine();
                }
            }
            try {
                Files.move(temporaryFile, databaseFile, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaryFile, databaseFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    public static final class Account {
        private final String username;
        private final byte[] salt;
        private final byte[] passwordHash;
        private final int score;
        private final int money;
        private final String email;
        private final CleanerRole role;
        private final boolean guest;
        private final boolean developer;

        private Account(String username, byte[] salt, byte[] passwordHash, int score, int money,
                String email, CleanerRole role, boolean guest) {
            this(username, salt, passwordHash, score, money, email, role, guest, false);
        }

        private Account(String username, byte[] salt, byte[] passwordHash, int score, int money,
                String email, CleanerRole role, boolean guest, boolean developer) {
            this.developer = developer;
            this.username = username;
            this.salt = salt.clone();
            this.passwordHash = passwordHash.clone();
            this.score = score;
            this.money = money;
            this.email = email == null ? "" : email;
            this.role = role == null ? CleanerRole.LITTER_PICKER : role;
            this.guest = guest;
        }

        /** Temporary account for a guest patrol; nothing about it is ever saved. */
        public static Account guest() {
            return new Account("Guest Cleaner", new byte[0], new byte[0], 0, 0, "",
                    CleanerRole.LITTER_PICKER, true);
        }

        /** Built-in developer account: kept in memory only (like a guest), with dev tools on. */
        public static Account developer() {
            return new Account(DEV_USERNAME, new byte[0], new byte[0], 0, DEV_MONEY, "",
                    CleanerRole.LITTER_PICKER, true, true);
        }

        /** An account loaded from the EcoQuest server; its passcode hash stays on the server. */
        static Account online(String username, int score, int money, String email, CleanerRole role) {
            return new Account(username, new byte[0], new byte[0], score, money, email, role, false);
        }

        private Account withProgress(int score, int money) {
            return new Account(username, salt, passwordHash, score, money, email, role, guest, developer);
        }

        /** In-memory progress update for a guest account, which is never written to disk. */
        public Account withGuestProgress(int score, int money) {
            if (!guest) throw new IllegalStateException("Only guest progress is kept in memory.");
            return withProgress(Math.max(0, score), Math.max(0, money));
        }

        public String getUsername() { return username; }
        public int getScore() { return score; }
        public int getMoney() { return money; }
        public String getEmail() { return email; }
        public CleanerRole getRole() { return role; }
        public boolean isGuest() { return guest; }
        /** True for the built-in developer login: enables the in-game developer tools. */
        public boolean isDeveloper() { return developer; }
    }
}
