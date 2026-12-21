package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.model.DemandNoticeEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandNoticeEventRepository extends JpaRepository<DemandNoticeEvent, Long> {

    List<DemandNoticeEvent> findByNoticeIdOrderByPerformedAtDescIdDesc(Long noticeId);
}
