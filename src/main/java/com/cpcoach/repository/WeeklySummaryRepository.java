package com.cpcoach.repository;

import com.cpcoach.model.WeeklySummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WeeklySummaryRepository extends JpaRepository<WeeklySummary, Long> {

    /**
     * Cache lookup: does a summary for this user + ISO week already exist?
     * Returns the stored summary if present; empty if this is a first-time
     * generation or if ?regenerate=true bypasses the cache.
     */
    Optional<WeeklySummary> findByUserIdAndIsoYearWeek(Long userId, String isoYearWeek);
}
