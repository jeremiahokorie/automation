package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.model.DemandNoticePayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandNoticePaymentRepository extends JpaRepository<DemandNoticePayment, Long> {

    List<DemandNoticePayment> findByNoticeIdOrderByReceivedAtAscIdAsc(Long noticeId);

    boolean existsByPaymentId(Long paymentId);
}
