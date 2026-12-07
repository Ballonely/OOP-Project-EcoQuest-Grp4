package com.ecoquest.data;

/** The cleaner ID / email and passcode do not match a saved account. */
public final class AuthenticationException extends AccountException {
    private static final long serialVersionUID = 1L;

    public AuthenticationException(String message) {
        super(message);
    }
}
