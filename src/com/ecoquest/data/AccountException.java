package com.ecoquest.data;

/**
 * An account problem the player can fix: bad input, a wrong passcode or an account that is gone.
 * The message is written for the player and is safe to show on screen. Storage failures are
 * reported separately as {@link java.io.IOException}s.
 */
public class AccountException extends Exception {
    private static final long serialVersionUID = 1L;

    public AccountException(String message) {
        super(message);
    }
}
