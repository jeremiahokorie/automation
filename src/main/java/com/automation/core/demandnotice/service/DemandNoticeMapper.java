package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.dto.response.*;
import com.automation.core.demandnotice.model.*;

import java.time.LocalDate;
import java.util.List;

/** Entity to response. Payer views leave out internal notes, staff names that are not printed, and the hash. */
public final class DemandNoticeMapper {

    private DemandNoticeMapper() {
    }

    public static DemandNoticeSummary summary(DemandNotice n) {
        return new DemandNoticeSummary(n.getId(), n.getNoticeNumber(), n.getType(), n.getStatus(), n.getRevisionNumber(),
                n.getPayerName(), n.getPayerEmail(), n.getLines().stream().map(DemandNoticeLine::getMdaName).distinct().toList(),
                n.total(), n.reduced(), n.paid(), n.balance(), n.getCurrency(), n.getCreatedAt(), n.getIssuedAt(),
                n.getServedAt(), n.getDueDate(), isOverdue(n), n.getEnforcementStage());
    }

    public static DemandNoticeResponse detail(DemandNotice n, boolean staffView, String documentSha256,
                                              List<DemandNoticeAdjustment> adjustments, List<DemandNoticeObjection> objections,
                                              List<DemandNoticePayment> payments, List<String> actions) {
        return DemandNoticeResponse.builder()
                .id(n.getId()).noticeNumber(n.getNoticeNumber()).type(n.getType()).status(n.getStatus())
                .payerId(n.getPayer().getId()).payerName(n.getPayerName()).payerAddress(n.getPayerAddress())
                .payerEmail(n.getPayerEmail()).payerPhone(n.getPayerPhone()).payerAbsin(n.getPayerAbsin())
                .businessId(n.getBusiness() == null ? null : n.getBusiness().getId())
                .businessName(n.getBusiness() == null ? null : n.getBusiness().getBusinessName())
                .revisionNumber(n.getRevisionNumber()).revisionOf(ref(n.getRevisionOf())).revisionReason(n.getRevisionReason())
                .supersededBy(ref(n.getSupersededBy()))
                .lines(n.getLines().stream().map(DemandNoticeMapper::line).toList())
                .total(n.total()).reduced(n.reduced()).paid(n.paid()).balance(n.balance()).currency(n.getCurrency())
                .notes(staffView ? n.getNotes() : null)
                .createdBy(staffView ? n.getCreatedByName() : null).createdAt(staffView ? n.getCreatedAt() : null)
                .submittedAt(staffView ? n.getSubmittedAt() : null)
                .decidedBy(n.getDecidedByName()).decidedAt(n.getDecidedAt())
                .decisionNote(staffView ? n.getDecisionNote() : null)
                .issuedBy(n.getIssuedByName()).issuedAt(n.getIssuedAt())
                .service(n.getServedAt() == null ? null : new ServiceDetails(n.getServedAt(), n.getServiceMethod(),
                        n.getServedTo(), n.getServedBy(), staffView ? n.getServiceProof() : null,
                        staffView ? n.getServiceRecordedBy() : null))
                .dueDate(n.getDueDate()).objectionDeadline(n.getObjectionDeadline()).enforceableFrom(enforceableFrom(n))
                .overdue(isOverdue(n)).enforcementStage(n.getEnforcementStage()).finalNoticeDeadline(n.getFinalNoticeDeadline())
                .closedAt(n.getClosedAt()).closedReason(n.getClosedReason())
                .documentSha256(staffView ? documentSha256 : null)
                .adjustments(adjustments.stream().map(a -> adjustment(a, staffView)).toList())
                .objections(objections.stream().map(o -> objection(o, staffView)).toList())
                .payments(payments.stream().map(p -> new NoticePaymentResponse(p.getSource(), p.getReference(),
                        p.getAmount(), p.getExcess(), p.getReceivedAt())).toList())
                .actions(actions)
                .build();
    }

    public static DemandNoticeLineResponse line(DemandNoticeLine l) {
        return new DemandNoticeLineResponse(l.getLineNo(), l.getMda().getId(), l.getMdaName(), l.getRevenueHead().getId(),
                l.getRevenueHeadCode(), l.getRevenueHeadName(), l.getDescription(), l.getLegalBasis(), l.getPeriodFrom(),
                l.getPeriodTo(), l.getPrincipal(), l.getPenalty(), l.getInterest(), l.total(), l.getWaived(),
                l.getConceded(), l.getPaid(), l.balance());
    }

    public static AdjustmentResponse adjustment(DemandNoticeAdjustment a, boolean staffView) {
        DemandNotice n = a.getNotice();
        return new AdjustmentResponse(a.getId(), n.getId(), n.getNoticeNumber(), n.getPayerName(), a.getType(), a.getStatus(),
                a.getAmount(), a.getLineNo(), staffView ? a.getReason() : null, a.getLegalBasis(),
                staffView ? a.getRequestedByName() : null, a.getRequestedAt(), staffView ? a.getDecidedByName() : null,
                a.getDecidedAt(), staffView ? a.getDecisionNote() : null);
    }

    public static ObjectionResponse objection(DemandNoticeObjection o, boolean staffView) {
        DemandNotice n = o.getNotice();
        return new ObjectionResponse(o.getId(), n.getId(), n.getNoticeNumber(), n.getPayerName(), o.getStatus(), o.getGrounds(),
                o.getReceivedOn(), o.isFiledByPayer(), staffView ? o.getRecordedByName() : null, o.getRecordedAt(),
                o.getDecidedByName(), o.getDecidedAt(), o.getDecisionNote());
    }

    public static DemandNoticeEventResponse event(DemandNoticeEvent e) {
        return new DemandNoticeEventResponse(e.getAction(), e.getFromStatus(), e.getToStatus(), e.getDetails(),
                e.getPerformedBy(), e.getPerformedAt());
    }

    static NoticeRef ref(DemandNotice n) {
        return n == null ? null : new NoticeRef(n.getId(), n.getNoticeNumber());
    }

    /** The first day enforcement steps may be taken: after both the payment and the objection periods. */
    public static LocalDate enforceableFrom(DemandNotice n) {
        if (n.getDueDate() == null || n.getObjectionDeadline() == null) {
            return null;
        }
        LocalDate last = n.getDueDate().isAfter(n.getObjectionDeadline()) ? n.getDueDate() : n.getObjectionDeadline();
        return last.plusDays(1);
    }

    public static boolean isOverdue(DemandNotice n) {
        return DemandNoticeSupport.LIVE.contains(n.getStatus()) && n.getDueDate() != null
                && n.getDueDate().isBefore(LocalDate.now()) && n.balance().signum() > 0;
    }
}
