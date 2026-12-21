package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.enums.DecisionStatus;
import com.automation.core.demandnotice.model.DemandNoticeAdjustment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandNoticeAdjustmentRepository extends JpaRepository<DemandNoticeAdjustment, Long> {

    List<DemandNoticeAdjustment> findByNoticeIdOrderByIdDesc(Long noticeId);

    boolean existsByNoticeIdAndStatus(Long noticeId, DecisionStatus status);

    /** The approval queue. */
    Page<DemandNoticeAdjustment> findByStatusOrderByRequestedAtAsc(DecisionStatus status, Pageable pageable);
}
