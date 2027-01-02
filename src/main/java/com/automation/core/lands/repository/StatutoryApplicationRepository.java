package com.automation.core.lands.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.automation.core.lands.model.StatutoryAllocationApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StatutoryApplicationRepository extends JpaRepository<StatutoryAllocationApplication, Long> {
    /** Ignores case on every database: MySQL does so by itself, PostgreSQL does not. */
    @Query("select x from StatutoryAllocationApplication x where lower(x.email) = lower(:email) order by x.id desc")
    List<StatutoryAllocationApplication> findByEmail(@Param("email") String email);
}
