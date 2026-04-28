package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Records that a specific user triggered a submission analysis.
 *
 * Cache semantics mirror UserHintAccess:
 *   - Cache MISS  → one Submission row created + one UserSubmissionAccess row.
 *   - Cache HIT   → only a UserSubmissionAccess row (Submission row already exists).
 *
 * The Submission dedup key is (source_hash, problem_id, verdict).
 * If two users paste the same failing code for the same problem and verdict,
 * they share one Submission row but each gets their own UserSubmissionAccess,
 * so both see the event in their personal history.
 *
 * Indexed on user_id for the /users/me/submissions history query.
 */
@Entity
@Table(
    name = "user_submission_accesses",
    indexes = @Index(name = "idx_usa_user_id", columnList = "user_id")
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSubmissionAccess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @Column(name = "accessed_at", nullable = false, updatable = false)
    private LocalDateTime accessedAt;

    @PrePersist
    private void prePersist() {
        if (accessedAt == null) {
            accessedAt = LocalDateTime.now();
        }
    }
}
