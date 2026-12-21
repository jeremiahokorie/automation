package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.model.DemandNoticeSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface DemandNoticeSequenceRepository extends JpaRepository<DemandNoticeSequence, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM DemandNoticeSequence s WHERE s.series = :series")
    Optional<DemandNoticeSequence> findForUpdate(String series);
}
