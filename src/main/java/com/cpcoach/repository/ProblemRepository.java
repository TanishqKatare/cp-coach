package com.cpcoach.repository;

import com.cpcoach.model.Problem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProblemRepository extends JpaRepository<Problem, Long> {

    /**
     * Look up a cached problem by its CF natural key.
     * Used by HintService before falling back to the Codeforces API.
     */
    Optional<Problem> findByContestIdAndProblemIndex(int contestId, String problemIndex);

    /**
     * Load a batch of problems with their tags eagerly.
     * Used by WeeklySummaryService to build the "problems attempted this week"
     * section of the Claude context without N+1 on the tags @ElementCollection.
     *
     * @EntityGraph issues a join/batch query for the tags collection rather than
     * one SELECT per problem. Caller should guard against empty ids (Spring Data
     * generates an IN clause which some drivers handle poorly for empty sets).
     */
    @EntityGraph(attributePaths = "tags")
    List<Problem> findByIdIn(Collection<Long> ids);
}
