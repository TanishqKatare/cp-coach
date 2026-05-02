package com.cpcoach.repository.projection;

import com.cpcoach.model.Verdict;

/**
 * JPQL interface projection — one row per Verdict in the user's submission history.
 */
public interface VerdictCount {
    Verdict getVerdict();
    long    getCount();
}
