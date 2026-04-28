package com.cpcoach.exception;

/** 409 — CF handle already linked to another account in our DB. */
public class CodeforcesHandleTakenException extends RuntimeException {
    public CodeforcesHandleTakenException(String handle) {
        super("Codeforces handle '" + handle + "' is already linked to another account");
    }
}
