package com.cpcoach.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Cached Claude-generated weekly coaching summary for one user + ISO week.
 *
 * Cache key: (user_id, iso_year_week). Unique constraint prevents duplicates.
 * On ?regenerate=true the existing row is updated in place (upsert semantics) —
 * one row per user per week, history of regenerations is not kept.
 *
 * contextSnapshotJson: the full WeeklySummaryContext serialised as JSON,
 * stored for debugging. Answers "what data did Claude see when it wrote this?".
 * Not returned to the client.
 *
 * userId is stored as a plain Long rather than a @ManyToOne — the summary
 * never needs to navigate to the User entity, and the simpler column avoids
 * eager-loading overhead on every cache lookup.
 */
@Entity
@Table(
    name = "weekly_summaries",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_weekly_summary_user_week",
        columnNames = {"user_id", "iso_year_week"}
    )
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeeklySummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** FK to users.id — stored as plain column for simplicity, no navigation needed. */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /**
     * ISO 8601 week identifier, e.g. "2026-W18".
     * Formatted as: year + "-W" + zero-padded week number (01-53).
     * Uses ISO week rules (week starts Monday, week 1 contains the first Thursday).
     */
    @Column(name = "iso_year_week", nullable = false, length = 8)
    private String isoYearWeek;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String greeting;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String observations;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String suggestion;

    @Column(name = "data_confidence", nullable = false, length = 10)
    private String dataConfidence;

    /** Serialised WeeklySummaryContext — for debugging, not returned to clients. */
    @Column(name = "context_snapshot_json", columnDefinition = "TEXT")
    private String contextSnapshotJson;
}
