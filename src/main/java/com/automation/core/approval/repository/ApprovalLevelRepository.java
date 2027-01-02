package com.automation.core.approval.repository;

import com.automation.core.approval.model.ApprovalLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApprovalLevelRepository extends JpaRepository<ApprovalLevel, Long> {

    List<ApprovalLevel> findByServiceTypeOrderByLevelNoAsc(String serviceType);

    /** Runs at once, so the replacement rows do not collide with the old ones. */
    @Modifying(flushAutomatically = true)
    @Query("delete from ApprovalLevel l where l.serviceType = :serviceType")
    void deleteChain(@Param("serviceType") String serviceType);
}
