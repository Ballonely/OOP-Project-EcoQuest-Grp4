package com.ecoquest.data;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.util.regex.Pattern;

/**
 * Account rules shared by the local account file and the EcoQuest server: what a valid cleaner
 * ID, email and passcode look like, and how passcodes are hashed. Keeping them in one place
 * means the game shows the same messages the server would send back.
 */
public final class AccountRules {
    public static final int HASH_ITERATIONS = 120_000;
    public static final int HASH_BITS = 256;
    public static final int SALT_BYTES = 16;
    /** Coins granted to every newly registered cleaner. */
    public static final int STARTER_BONUS = 50;
    /** Community cleanliness starts here and rises 1% per {@link #POINTS_PER_CLEANLINESS_PERCENT} points. */
    public static final int CLEANLINESS_BASE = 0;
    public static final int POINTS_PER_CLEANLINESS_PERCENT = 200;
    /** Reserved for the built-in developer login; nobody can register it. */
    public static final String DEV_USERNAME = "developer";

    private static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9_]{3,24}");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@]{1,64}@[^\\s@]+\\.[^\\s@]{2,}");

    private AccountRules() { }

    public static boolean isValidUsername(String username) {
        return username != null && USERNAME_PATTERN.matcher(username).matches();
    }

    public static void validateUsername(String username) throws AccountValidationException {
        if (!isValidUsername(username)) {
            throw new AccountValidationException(
                    "Username must be 3-24 characters using letters, numbers, or underscores.");
        }
    }

    public static void validateEmail(String email) throws AccountValidationException {
        if (email == null || email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new AccountValidationException("Enter a valid email address.");
        }
    }

    public static void validateNewPassword(char[] password) throws AccountValidationException {
        if (password == null || password.length < 8 || password.length > 128) {
            throw new AccountValidationException("Password must be between 8 and 128 characters.");
        }
    }

    /** PBKDF2-HMAC-SHA256 of the passcode with the given salt. */
    public static byte[] hashPassword(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, HASH_ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
