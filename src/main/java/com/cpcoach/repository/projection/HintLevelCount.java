package com.cpcoach.repository.projection;

import com.cpcoach.model.HintLevel;

/**
 * JPQL interface projection — one row per HintLevel in the user's hint history.
 */
public interface HintLevelCount {
    HintLevel getLevel();
    long      getCount();
}
