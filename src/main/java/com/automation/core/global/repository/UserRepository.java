package com.automation.core.global.repository;

import com.automation.core.global.model.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Page<User> findAll(Pageable pageable);
    Optional<User> findByEmail(String email);
    Optional<User> findByAbsin(String absin);
    User findByemail(String email);
    List<User> findAllByOrderByCreatedAtDesc();

    @Query("select u from User u where u.roles is empty and u.role is null")
    List<User> findWithoutRole();
}
