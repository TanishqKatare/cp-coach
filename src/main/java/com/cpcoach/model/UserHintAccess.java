package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Records that a specific user was served a specific hint.
 *
 * Cache semantics:
 *   - Cache MISS  → one Hint row created + one UserHintAccess row, same transaction.
 *   - Cache HIT   → only a UserHintAccess row is inserted (Hint row already exists).
 *
 * This means the Hint table remains the dedup cache keyed by (problem_id, level),
 * while per-user history lives here. Two users hitting the same problem at the
 * same level share one Hint row but get separate UserHintAccess rows.
 *
 * Indexed on user_id for the /users/me/hints history query.
 */
@Entity
@Table(
    name = "user_hint_accesses",
    indexes = @Index(name = "idx_uha_user_id", columnList = "user_id")
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserHintAccess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hint_id", nullable = false)
    private Hint hint;

    @Column(name = "accessed_at", nullable = false, updatable = false)
    private LocalDateTime accessedAt;

    @PrePersist
    private void prePersist() {
        if (accessedAt == null) {
            accessedAt = LocalDateTime.now();
        }
    }
}
