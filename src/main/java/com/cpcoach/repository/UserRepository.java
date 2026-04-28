package com.cpcoach.repository;

import com.cpcoach.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Primary lookup for login and uniqueness checks.
     * IgnoreCase is a safety net — usernames are always stored lowercase,
     * but this guards against any future inconsistency.
     */
    Optional<User> findByUsernameIgnoreCase(String username);

    /** Used by CF handle validation to guard uniqueness before persisting. */
    Optional<User> findByCodeforcesHandle(String handle);

    /** Fast existence check at registration — avoids loading the full entity. */
    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByCodeforcesHandle(String handle);
}
