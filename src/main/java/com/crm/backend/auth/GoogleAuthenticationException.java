package com.crm.backend.auth;

/**
 * Raised when Google sign-in cannot complete: the server is not configured,
 * the ID token is missing, malformed, expired, or issued for another client,
 * or the account email is not verified. Mapped to a 401 with the message the
 * user should see (never a stack trace or generic 500).
 */
public class GoogleAuthenticationException extends RuntimeException {

    public GoogleAuthenticationException(String message) {
        super(message);
    }
}
