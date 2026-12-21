package com.automation.core.demandnotice.repository;

import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.model.DemandNotice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DemandNoticeRepository extends JpaRepository<DemandNotice, Long> {

    /** For every change of state, so approvals, payments and enforcement on one notice happen one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM DemandNotice n WHERE n.id = :id")
    Optional<DemandNotice> findForUpdate(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT n FROM DemandNotice n WHERE n.noticeNumber = :noticeNumber")
    Optional<DemandNotice> findByNumberForUpdate(String noticeNumber);

    Optional<DemandNotice> findByNoticeNumber(String noticeNumber);

    /**
     * Staff list. search: notice number, payer name, email or ABSIN. overdue: served, still owed and past the due date.
     * mdaId: notices with at least one line for that MDA.
     */
    @Query(value = """
            SELECT n FROM DemandNotice n
            WHERE (:status IS NULL OR n.status = :status)
              AND (:type IS NULL OR n.type = :type)
              AND (:payerId IS NULL OR n.payer.id = :payerId)
              AND (:mdaId IS NULL OR EXISTS (SELECT 1 FROM DemandNoticeLine l WHERE l.notice = n AND l.mda.id = :mdaId))
              AND (:overdue = false OR (n.status IN :live AND n.dueDate < :today))
              AND (:pattern IS NULL OR LOWER(n.noticeNumber) LIKE :pattern OR LOWER(n.payerName) LIKE :pattern
                   OR LOWER(n.payerEmail) LIKE :pattern OR LOWER(n.payerAbsin) LIKE :pattern)
            ORDER BY n.id DESC
            """)
    Page<DemandNotice> search(DemandNoticeStatus status, DemandNoticeType type, Long payerId, Long mdaId, boolean overdue,
                              Collection<DemandNoticeStatus> live, LocalDate today, String pattern, Pageable pageable);

    /** A payer's notices that have been issued, newest first. Drafts and refused notices are never shown to payers. */
    @Query("SELECT n FROM DemandNotice n WHERE n.payer.id = :payerId AND n.noticeNumber IS NOT NULL ORDER BY n.issuedAt DESC, n.id DESC")
    Page<DemandNotice> findIssuedToPayer(Long payerId, Pageable pageable);

    /** Open revision of a notice (not yet issued or refused). */
    @Query("SELECT n FROM DemandNotice n WHERE n.revisionOf.id = :noticeId AND n.status IN :open")
    List<DemandNotice> findOpenRevisions(Long noticeId, Collection<DemandNoticeStatus> open);

    /**
     * Lines on other notices that bill the same payer for the same revenue item over an overlapping period: billing
     * twice for one liability is refused. Each row: notice number or id, revenue item name, period from, period to.
     */
    @Query("""
            SELECT COALESCE(n.noticeNumber, CONCAT('draft #', n.id)), l.revenueHeadName, l.periodFrom, l.periodTo
            FROM DemandNoticeLine l JOIN l.notice n
            WHERE n.payer.id = :payerId AND n.id NOT IN :exclude AND n.status IN :counted
              AND l.revenueHead.id = :revenueHeadId AND l.periodFrom <= :periodTo AND l.periodTo >= :periodFrom
            """)
    List<Object[]> findOverlaps(Long payerId, Collection<Long> exclude, Collection<DemandNoticeStatus> counted,
                                Long revenueHeadId, LocalDate periodFrom, LocalDate periodTo);

    /** Per MDA: amount billed, reduced, paid and outstanding on notices in the given states. */
    @Query("""
            SELECT l.mda.id, l.mdaName, COUNT(DISTINCT n.id),
                   SUM(l.principal + l.penalty + l.interest), SUM(l.waived + l.conceded), SUM(l.paid)
            FROM DemandNoticeLine l JOIN l.notice n
            WHERE n.status IN :counted
            GROUP BY l.mda.id, l.mdaName
            ORDER BY l.mdaName
            """)
    List<Object[]> totalsByMda(Collection<DemandNoticeStatus> counted);

    @Query("SELECT n.status, COUNT(n) FROM DemandNotice n GROUP BY n.status")
    List<Object[]> countByStatus();

    @Query("SELECT COUNT(n) FROM DemandNotice n WHERE n.status IN :live AND n.dueDate < :today")
    long countOverdue(Collection<DemandNoticeStatus> live, LocalDate today);
}
