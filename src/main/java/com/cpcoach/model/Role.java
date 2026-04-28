package com.cpcoach.model;

/**
 * Application-level roles.
 *
 * USER  — every registered account, assigned at registration.
 * ADMIN — reserved for future administrative operations; no behaviour
 *         is gated behind it yet, but wiring it up now costs nothing.
 *
 * Stored as a String (@Enumerated(EnumType.STRING)) in the user_roles
 * join table so schema diffs are human-readable.
 */
public enum Role {
    USER,
    ADMIN
}
