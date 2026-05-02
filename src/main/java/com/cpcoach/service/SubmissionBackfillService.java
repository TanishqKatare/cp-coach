package com.cpcoach.service;

import com.cpcoach.model.SubtletyLevel;
import com.cpcoach.model.Submission;
import com.cpcoach.repository.SubmissionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * One-time startup job that back-populates {@code subtlety_level} on Submission
 * rows that were inserted before Weekend 4 added the typed column.
 *
 * Why ApplicationReadyEvent (not @PostConstruct)?
 *   - @PostConstruct fires during bean creation, before Hibernate has finished
 *     executing ddl-auto:update. The subtlety_level column may not exist yet.
 *   - ApplicationReadyEvent fires after the full Spring context — including the
 *     Hibernate session factory and all DDL updates — is complete. Safe to write.
 *
 * The backfill is idempotent: it only touches rows with subtlety_level IS NULL.
 * On the second startup (after all rows are filled) findAllBySubtletyLevelIsNull()
 * returns an empty list and the method returns immediately.
 *
 * Source of truth: the raw {@code analysis} JSON column already present on every
 * Submission. Claude always emits a "subtletyLevel" key; we fall back to MODERATE
 * if the key is missing or unrecognisable (should never happen for clean data).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionBackfillService {

    private final SubmissionRepository submissionRepository;
    private final ObjectMapper         objectMapper;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void backfillSubtletyLevels() {
        List<Submission> unset = submissionRepository.findAllBySubtletyLevelIsNull();
        if (unset.isEmpty()) {
            log.debug("SubtletyLevel backfill: nothing to do — all rows already populated.");
            return;
        }

        log.info("SubtletyLevel backfill: {} submission(s) need subtlety_level populated.", unset.size());

        int filled   = 0;
        int defaulted = 0;
        for (Submission s : unset) {
            SubtletyLevel level = parseSubtletyLevel(s.getAnalysis(), s.getId());
            s.setSubtletyLevel(level);
            if (level == SubtletyLevel.MODERATE) {
                // Could be a genuine MODERATE, or a fallback from a parse error —
                // the warn inside parseSubtletyLevel distinguishes them.
                defaulted++;
            }
            filled++;
        }
        // No explicit save — entities are managed in @Transactional; dirty-check flushes them.

        log.info("SubtletyLevel backfill complete: {} row(s) filled ({} set to MODERATE).",
                filled, defaulted);
    }

    /**
     * Extract subtletyLevel from the raw JSON stored in {@code Submission.analysis}.
     * Falls back to MODERATE if parsing fails so the row is never left as NULL
     * after backfill runs.
     */
    private SubtletyLevel parseSubtletyLevel(String analysisJson, Long submissionId) {
        try {
            JsonNode node = objectMapper.readTree(analysisJson);
            JsonNode levelNode = node.get("subtletyLevel");
            if (levelNode == null || levelNode.isNull()) {
                log.warn("SubtletyLevel backfill: submission {} has no subtletyLevel in analysis JSON — defaulting to MODERATE", submissionId);
                return SubtletyLevel.MODERATE;
            }
            String raw = levelNode.asText().toUpperCase().trim();
            return SubtletyLevel.valueOf(raw);
        } catch (IllegalArgumentException e) {
            log.warn("SubtletyLevel backfill: submission {} has unrecognised value in subtletyLevel — defaulting to MODERATE", submissionId);
            return SubtletyLevel.MODERATE;
        } catch (Exception e) {
            log.warn("SubtletyLevel backfill: submission {} — failed to parse analysis JSON: {} — defaulting to MODERATE",
                    submissionId, e.getMessage());
            return SubtletyLevel.MODERATE;
        }
    }
}
