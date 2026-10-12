package com.automation.core.lands.repository;

import com.automation.core.global.model.User;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandApplication;
import com.automation.util.enums.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CustomaryAllocationRepository extends JpaRepository<CustomaryAllocationApplication, Long> {
    long countByStatus(Status status);
    List<CustomaryAllocationApplication> findByCreatedByOrderByCreatedAtDesc(User user);
    List<CustomaryAllocationApplication> findByEmailIgnoreCase(String email);

}
