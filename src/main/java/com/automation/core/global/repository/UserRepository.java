package com.automation.core.global.repository;

import com.automation.core.global.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Page<User> findAll(Pageable pageable);
    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from User x where lower(x.email) = lower(:email)")
    Optional<User> findByEmail(@Param("email") String email);
    Optional<User> findByAbsin(String absin);

    /** Payer lookup for demand notices: part of the name or email, or the exact ABSIN, phone number or NIN. */
    @Query("""
            SELECT u FROM User u
            WHERE LOWER(u.email) LIKE :pattern
               OR LOWER(CONCAT(COALESCE(u.firstName, ''), ' ', COALESCE(u.lastName, ''))) LIKE :pattern
               OR u.absin = :exact OR u.phoneNumber = :exact OR u.nin = :exact
            ORDER BY u.firstName, u.lastName
            """)
    List<User> searchPayers(String pattern, String exact, org.springframework.data.domain.Pageable pageable);
    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from User x where lower(x.email) = lower(:email)")
    User findByemail(@Param("email") String email);
    List<User> findAllByOrderByCreatedAtDesc();

    @Query("select u from User u where u.roles is empty and u.role is null")
    List<User> findWithoutRole();

    /**
     * Loads a user and locks their row until the transaction ends, so changes to one user's roles happen one at a
     * time. Hibernate rewrites the whole role list when a role is removed, so overlapping changes would otherwise
     * undo each other or insert a role twice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    long countDistinctByRoles_Value(String value);
}
