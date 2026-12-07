package com.ecoquest.data;

/** A cleaner ID, email or passcode that breaks the rules, or that another cleaner already uses. */
public final class AccountValidationException extends AccountException {
    private static final long serialVersionUID = 1L;

    public AccountValidationException(String message) {
        super(message);
    }
}
