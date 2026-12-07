package com.ecoquest.data;

/** The signed-in account was removed from the account file while the game was running. */
public final class AccountNotFoundException extends AccountException {
    private static final long serialVersionUID = 1L;

    public AccountNotFoundException(String username) {
        super("Account \"" + username + "\" no longer exists.");
    }
}
