package com.cpcoach.exception;

/** 409 — registration attempted with a username that already exists (case-insensitive). */
public class UsernameTakenException extends RuntimeException {
    public UsernameTakenException(String username) {
        super("Username '" + username + "' is already taken");
    }
}
