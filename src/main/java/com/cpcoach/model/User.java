package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * A registered CP Coach user.
 *
 * Username rules:
 *   - Stored lowercase — the service layer calls .toLowerCase().trim() before
 *     persisting. Lookups use findByUsernameIgnoreCase as a safety net.
 *   - Unique constraint enforced at DB level (uk_user_username).
 *
 * Codeforces handle:
 *   - Nullable — users may register without one and add it later.
 *   - Unique when non-null (PostgreSQL UNIQUE allows multiple NULLs).
 *   - Validated against the CF user.info API before being persisted.
 *
 * Roles:
 *   - Stored in a join table (user_roles) as strings.
 *   - Default is {USER}; @Builder.Default ensures Lombok's builder
 *     initialises the set rather than leaving it null.
 *   - Fetched EAGER — Spring Security needs them when loading UserDetails.
 */
@Entity
@Table(
    name = "users",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_username",   columnNames = {"username"}),
        @UniqueConstraint(name = "uk_user_cf_handle",  columnNames = {"codeforces_handle"})
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Always stored lowercase. Max 30, min 3 validated in RegisterRequest DTO. */
    @Column(nullable = false, length = 30)
    private String username;

    /** BCrypt hash (always 60 chars). Raw password never stored. */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /**
     * Codeforces handle — nullable. Length mirrors CF's own rules (3–24 chars).
     * Validated to exist on the CF platform before being persisted.
     */
    @Column(name = "codeforces_handle", length = 24)
    private String codeforcesHandle;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Updated on every successful login. Null for accounts that have never logged in after registration. */
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id")
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    @Builder.Default
    private Set<Role> roles = new HashSet<>(Set.of(Role.USER));

    @PrePersist
    private void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
