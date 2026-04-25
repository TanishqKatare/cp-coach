package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A generated hint for a specific problem at a specific level.
 *
 * One hint is cached per (problem, level) pair — if a user requests the same
 * level again they get the stored version rather than a new Claude call.
 *
 * content is TEXT because Claude responses can easily exceed 255 chars.
 */
@Entity
@Table(
    name = "hints",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_hint_problem_level",
        columnNames = {"problem_id", "level"}
    )
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Hint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HintLevel level;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "generated_at", nullable = false, updatable = false)
    private LocalDateTime generatedAt;

    @PrePersist
    private void prePersist() {
        if (generatedAt == null) {
            generatedAt = LocalDateTime.now();
        }
    }
}
