package com.cpcoach.repository;

import com.cpcoach.model.UserSubmissionAccess;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserSubmissionAccessRepository extends JpaRepository<UserSubmissionAccess, Long> {

    @EntityGraph(attributePaths = {"submission", "submission.problem"})
    Page<UserSubmissionAccess> findByUserId(Long userId, Pageable pageable);

    @Query("SELECT COUNT(DISTINCT usa.submission.problem.id) FROM UserSubmissionAccess usa WHERE usa.user.id = :userId")
    long countDistinctProblemsByUserId(@Param("userId") Long userId);

    long countByUserId(Long userId);
}
