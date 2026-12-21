package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.model.DemandNoticeDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DemandNoticeDocumentRepository extends JpaRepository<DemandNoticeDocument, Long> {

    Optional<DemandNoticeDocument> findByNoticeId(Long noticeId);
}
