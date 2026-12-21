package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.enums.ObjectionStatus;
import com.automation.core.demandnotice.model.DemandNoticeObjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DemandNoticeObjectionRepository extends JpaRepository<DemandNoticeObjection, Long> {

    List<DemandNoticeObjection> findByNoticeIdOrderByIdDesc(Long noticeId);

    boolean existsByNoticeIdAndStatusIn(Long noticeId, Collection<ObjectionStatus> statuses);

    Page<DemandNoticeObjection> findByStatusOrderByRecordedAtAsc(ObjectionStatus status, Pageable pageable);
}
