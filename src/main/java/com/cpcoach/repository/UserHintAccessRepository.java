package com.cpcoach.repository;

import com.cpcoach.model.UserHintAccess;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserHintAccessRepository extends JpaRepository<UserHintAccess, Long> {

    Page<UserHintAccess> findByUserId(Long userId, Pageable pageable);

    @Query("SELECT COUNT(DISTINCT uha.hint.problem.id) FROM UserHintAccess uha WHERE uha.user.id = :userId")
    long countDistinctProblemsByUserId(@Param("userId") Long userId);

    long countByUserId(Long userId);
}
