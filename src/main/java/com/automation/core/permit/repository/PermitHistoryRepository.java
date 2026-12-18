package com.automation.core.permit.repository;

import com.automation.core.permit.model.PermitHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PermitHistoryRepository extends JpaRepository<PermitHistory, Long> {

    List<PermitHistory> findByTrackingIdOrderByPerformedAtDescIdDesc(Long trackingId);
}
