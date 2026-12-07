package com.ecoquest.server;

/**
 * A request the server refuses, sent back as {@code {"error": message, "kind": kind}}. The
 * message is shown to the player as-is. The game reads {@code kind} to pick its reaction:
 * validation, rate_limited, auth, session, not_found or bad_request.
 */
final class ApiException extends Exception {
    private static final long serialVersionUID = 1L;
    final int status;
    final String kind;

    ApiException(int status, String kind, String message) {
        super(message);
        this.status = status;
        this.kind = kind;
    }

    static ApiException validation(String message) {
        return new ApiException(400, "validation", message);
    }

    static ApiException badRequest(String message) {
        return new ApiException(400, "bad_request", message);
    }
}
