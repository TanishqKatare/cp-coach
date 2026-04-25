package com.cpcoach.model;

/**
 * The three progressive hint levels CP Coach can provide.
 *
 * NUDGE        — a guiding question, no algorithm names revealed
 * APPROACH     — names the algorithm/data structure, still no code
 * NEAR_SOLUTION — pseudocode-level walkthrough, not a full Java solution
 */
public enum HintLevel {
    NUDGE,
    APPROACH,
    NEAR_SOLUTION
}
