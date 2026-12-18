package com.automation.core.permit.repository;

import com.automation.core.permit.model.PermitFlag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface PermitFlagRepository extends JpaRepository<PermitFlag, Long> {

    /** Open flags of the given permits, newest first. */
    @Query("""
            SELECT f FROM PermitFlag f
            WHERE f.tracking.id IN :trackingIds AND f.dismissedAt IS NULL AND f.resolvedByAction IS NULL
            ORDER BY f.flaggedAt DESC, f.id DESC
            """)
    List<PermitFlag> findOpenByTrackingIds(Collection<Long> trackingIds);
}
