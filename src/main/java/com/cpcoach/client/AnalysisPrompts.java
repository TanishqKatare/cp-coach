package com.cpcoach.client;

import com.cpcoach.model.Language;
import com.cpcoach.model.Problem;
import com.cpcoach.model.Verdict;

/**
 * Prompt templates for submission failure analysis.
 * Populated fully in Stage 3 — stub present so Stage 1 compiles.
 */
public final class AnalysisPrompts {

    private AnalysisPrompts() {}

    public static final String SYSTEM = "// Stage 3 placeholder";

    public static String build(Problem problem,
                               String sourceCode,
                               Language language,
                               Verdict verdict,
                               String failingTest) {
        return "// Stage 3 placeholder";
    }
}
