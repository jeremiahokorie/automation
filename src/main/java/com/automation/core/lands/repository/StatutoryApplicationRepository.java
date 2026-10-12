package com.automation.core.lands.repository;

import com.automation.core.lands.model.StatutoryAllocationApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StatutoryApplicationRepository extends JpaRepository<StatutoryAllocationApplication, Long> {
    List<StatutoryAllocationApplication> findByEmail(String email);
}
