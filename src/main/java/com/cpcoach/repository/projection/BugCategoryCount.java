package com.cpcoach.repository.projection;

import com.cpcoach.model.BugCategory;

/**
 * JPQL interface projection — one row per BugCategory in the user's submission history.
 * Column aliases in the query ("category", "count") must match these getter names exactly.
 */
public interface BugCategoryCount {
    BugCategory getCategory();
    long        getCount();
}
