package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.dto.request.AdjustmentRequest;
import com.automation.core.demandnotice.dto.request.ObjectionRequest;
import com.automation.core.demandnotice.dto.response.AdjustmentResponse;
import com.automation.core.demandnotice.dto.response.DemandNoticeResponse;
import com.automation.core.demandnotice.dto.response.ObjectionResponse;
import com.automation.core.demandnotice.enums.*;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.model.DemandNoticeAdjustment;
import com.automation.core.demandnotice.model.DemandNoticeLine;
import com.automation.core.demandnotice.model.DemandNoticeObjection;
import com.automation.core.demandnotice.repository.DemandNoticeAdjustmentRepository;
import com.automation.core.demandnotice.repository.DemandNoticeObjectionRepository;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Waivers, concessions and cancellations (staff request, a super admin or global admin decides, never on their own
 * request), and the payer's objections (a super admin or global admin decides).
 */
@Service
@RequiredArgsConstructor
public class DemandNoticeAdjustmentService {

    private final DemandNoticeAdjustmentRepository adjustmentRepository;
    private final DemandNoticeObjectionRepository objectionRepository;
    private final DemandNoticeRepository noticeRepository;
    private final DemandNoticeRules rules;
    private final DemandNoticeSupport support;
    private final DemandNoticeNotifier notifier;
    private final DemandNoticeService noticeService;

    // --- waivers, concessions and cancellations ---

    @Transactional
    public DemandNoticeResponse request(Long noticeId, AdjustmentRequest request) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        if (rules.hasPendingAdjustment(notice)) {
            throw new ApiException(HttpStatus.CONFLICT, "Another waiver, concession or cancellation on this notice is waiting for a decision");
        }
        String legalBasis = DemandNoticeSupport.optional(request.legalBasis());
        if (request.type() == AdjustmentType.CANCELLATION) {
            if (request.amount() != null || request.lineNo() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "A cancellation applies to the whole notice; leave out amount and lineNo");
            }
        } else {
            if (request.amount() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Give the amount of the " + label(request.type()));
            }
            if (legalBasis == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Give the law or approval that allows this " + label(request.type()));
            }
        }
        check(notice, request.type(), request.amount(), request.lineNo());

        DemandNoticeAdjustment adjustment = adjustmentRepository.save(DemandNoticeAdjustment.builder().notice(notice)
                .type(request.type()).status(DecisionStatus.PENDING).amount(request.amount()).lineNo(request.lineNo())
                .reason(request.reason().trim()).legalBasis(legalBasis).requestedById(by.getId())
                .requestedByName(DemandNoticeSupport.displayName(by)).requestedAt(LocalDateTime.now()).build());
        support.record(notice, DemandNoticeAction.ADJUSTMENT_REQUESTED, notice.getStatus(), describe(adjustment), by);
        return noticeService.staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse approve(Long noticeId, Long adjustmentId, String note) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        DemandNoticeAdjustment adjustment = pending(notice, adjustmentId);
        DemandNoticeSupport.requireDifferentPerson(by, adjustment.getRequestedById());
        // Payments may have come in since the request, so the limits are checked again
        check(notice, adjustment.getType(), adjustment.getAmount(), adjustment.getLineNo());

        DemandNoticeStatus from = notice.getStatus();
        decide(adjustment, DecisionStatus.APPROVED, DemandNoticeSupport.optional(note), by);
        support.record(notice, DemandNoticeAction.ADJUSTMENT_APPROVED, from, describe(adjustment), by);
        switch (adjustment.getType()) {
            case CANCELLATION -> {
                notice.setStatus(DemandNoticeStatus.CANCELLED);
                notice.setClosedAt(LocalDateTime.now());
                notice.setClosedReason(adjustment.getReason());
                support.record(notice, DemandNoticeAction.CANCELLED, from, adjustment.getReason(), by);
            }
            case WAIVER -> apply(notice, adjustment, DemandNoticeLine::waivable, (l, part) -> l.setWaived(l.getWaived().add(part)));
            case CONCESSION -> apply(notice, adjustment, DemandNoticeLine::balance, (l, part) -> l.setConceded(l.getConceded().add(part)));
        }
        support.refreshStatus(notice, by);

        if (notice.getNoticeNumber() != null) {
            String message = adjustment.getType() == AdjustmentType.CANCELLATION
                    ? "Demand notice " + notice.getNoticeNumber() + " has been cancelled. You do not need to pay it."
                    : "A " + label(adjustment.getType()) + " of " + DemandNoticeNotifier.money(adjustment.getAmount(), notice.getCurrency())
                    + " has been granted on demand notice " + notice.getNoticeNumber() + ".";
            notifier.send(notice, adjustment.getType() == AdjustmentType.CANCELLATION ? "Your demand notice has been cancelled"
                    : "Your demand notice has been reduced", message, notice.getStatus().name(), "#2F855A", adjustment.getReason());
        }
        return noticeService.staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse reject(Long noticeId, Long adjustmentId, String note) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        DemandNoticeAdjustment adjustment = pending(notice, adjustmentId);
        DemandNoticeSupport.requireDifferentPerson(by, adjustment.getRequestedById());
        decide(adjustment, DecisionStatus.REJECTED, DemandNoticeSupport.reason(note, 10, 500, "The reason for rejecting"), by);
        support.record(notice, DemandNoticeAction.ADJUSTMENT_REJECTED, notice.getStatus(),
                describe(adjustment) + ". " + adjustment.getDecisionNote(), by);
        return noticeService.staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse withdraw(Long noticeId, Long adjustmentId) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        DemandNoticeAdjustment adjustment = pending(notice, adjustmentId);
        adjustment.setStatus(DecisionStatus.WITHDRAWN);
        adjustment.setDecidedByName(DemandNoticeSupport.displayName(by));
        adjustment.setDecidedAt(LocalDateTime.now());
        support.record(notice, DemandNoticeAction.ADJUSTMENT_WITHDRAWN, notice.getStatus(), describe(adjustment), by);
        return noticeService.staffView(notice);
    }

    @Transactional(readOnly = true)
    public Page<AdjustmentResponse> pendingAdjustments(Pageable pageable) {
        return adjustmentRepository.findByStatusOrderByRequestedAtAsc(DecisionStatus.PENDING, pageable)
                .map(a -> DemandNoticeMapper.adjustment(a, true));
    }

    // --- objections ---

    /** The payer objects on the portal; it counts as received today. */
    @Transactional
    public ObjectionResponse objectAsPayer(String noticeNumber, ObjectionRequest request) {
        User me = support.requireCurrentUser();
        DemandNotice found = noticeRepository.findByNoticeNumber(noticeNumber)
                .filter(n -> n.getPayer().getId().equals(me.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, DemandNoticeSupport.NOT_FOUND));
        return DemandNoticeMapper.objection(file(support.lock(found.getId()), request.grounds(), LocalDate.now(), true, me), false);
    }

    /** Staff record a written objection received at the office, on the day it was received. */
    @Transactional
    public DemandNoticeResponse recordObjection(Long noticeId, ObjectionRequest request) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        LocalDate received = request.receivedOn() == null ? LocalDate.now() : request.receivedOn();
        if (received.isAfter(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "receivedOn cannot be in the future");
        }
        if (notice.getIssuedAt() != null && received.isBefore(notice.getIssuedAt().toLocalDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "receivedOn cannot be before the notice was issued");
        }
        file(notice, request.grounds(), received, false, by);
        return noticeService.staffView(notice);
    }

    /** UPHELD stops enforcement until the notice is revised or cancelled; DISMISSED lets it go ahead. */
    @Transactional
    public DemandNoticeResponse decideObjection(Long noticeId, Long objectionId, ObjectionStatus decision, String note) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        if (decision != ObjectionStatus.UPHELD && decision != ObjectionStatus.DISMISSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "decision must be UPHELD or DISMISSED");
        }
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        DemandNoticeObjection objection = objectionRepository.findById(objectionId)
                .filter(o -> o.getNotice().getId().equals(notice.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Objection not found"));
        if (objection.getStatus() != ObjectionStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This objection has already been decided");
        }
        String reasons = DemandNoticeSupport.reason(note, 10, 1000, "The reasons for the decision");
        objection.setStatus(decision);
        objection.setDecidedByName(DemandNoticeSupport.displayName(by));
        objection.setDecidedAt(LocalDateTime.now());
        objection.setDecisionNote(reasons);
        support.record(notice, decision == ObjectionStatus.UPHELD ? DemandNoticeAction.OBJECTION_UPHELD
                : DemandNoticeAction.OBJECTION_DISMISSED, notice.getStatus(), reasons, by);
        notifier.send(notice, "Decision on your objection",
                "Your objection to demand notice " + notice.getNoticeNumber() + " has been "
                        + (decision == ObjectionStatus.UPHELD ? "upheld. The notice will be revised or cancelled, and it will not be enforced in the meantime."
                        : "dismissed. The amount on the notice remains due."),
                decision.name(), decision == ObjectionStatus.UPHELD ? "#2F855A" : "#C53030", reasons);
        return noticeService.staffView(notice);
    }

    @Transactional(readOnly = true)
    public Page<ObjectionResponse> pendingObjections(Pageable pageable) {
        return objectionRepository.findByStatusOrderByRecordedAtAsc(ObjectionStatus.PENDING, pageable)
                .map(o -> DemandNoticeMapper.objection(o, true));
    }

    // --- helpers ---

    private DemandNoticeObjection file(DemandNotice notice, String grounds, LocalDate received, boolean byPayer, User by) {
        if (!DemandNoticeSupport.LIVE.contains(notice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an issued notice that is still owed can be objected to");
        }
        if (rules.hasPendingObjection(notice)) {
            throw new ApiException(HttpStatus.CONFLICT, "An objection to this notice is already waiting for a decision");
        }
        if (notice.getObjectionDeadline() != null && received.isAfter(notice.getObjectionDeadline())) {
            throw new ApiException(HttpStatus.CONFLICT, "The period for objecting to this notice ended on " + notice.getObjectionDeadline());
        }
        DemandNoticeObjection objection = objectionRepository.save(DemandNoticeObjection.builder().notice(notice)
                .status(ObjectionStatus.PENDING).grounds(DemandNoticeSupport.reason(grounds, 20, 2000, "The grounds"))
                .receivedOn(received).filedByPayer(byPayer).recordedByName(DemandNoticeSupport.displayName(by))
                .recordedAt(LocalDateTime.now()).build());
        support.record(notice, DemandNoticeAction.OBJECTION_FILED, notice.getStatus(),
                (byPayer ? "Filed by the payer on the portal" : "Written objection received " + received), by);
        return objection;
    }

    /** The adjustment must fit the notice as it is now. */
    private static void check(DemandNotice notice, AdjustmentType type, BigDecimal amount, Integer lineNo) {
        DemandNoticeStatus s = notice.getStatus();
        if (type == AdjustmentType.CANCELLATION) {
            if (!(DemandNoticeSupport.LIVE.contains(s) || s == DemandNoticeStatus.APPROVED)) {
                throw new ApiException(HttpStatus.CONFLICT, "Only an approved or issued notice that is still owed can be cancelled");
            }
            if (notice.paid().signum() > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "Payments have been made on this notice. Use a concession instead of a cancellation");
            }
            return;
        }
        if (!DemandNoticeSupport.LIVE.contains(s)) {
            throw new ApiException(HttpStatus.CONFLICT, "A " + label(type) + " can only be given on an issued notice that is still owed");
        }
        Function<DemandNoticeLine, BigDecimal> cap = type == AdjustmentType.WAIVER ? DemandNoticeLine::waivable : DemandNoticeLine::balance;
        BigDecimal limit = lineNo == null
                ? notice.getLines().stream().map(cap).reduce(BigDecimal.ZERO, BigDecimal::add)
                : cap.apply(line(notice, lineNo));
        if (amount.compareTo(limit) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "The " + label(type) + " can be at most " + limit
                    + (type == AdjustmentType.WAIVER ? " (the unpaid penalty and interest)" : " (the amount still owed)"));
        }
    }

    private static void apply(DemandNotice notice, DemandNoticeAdjustment adjustment, Function<DemandNoticeLine, BigDecimal> cap,
                              BiConsumer<DemandNoticeLine, BigDecimal> add) {
        if (adjustment.getLineNo() != null) {
            add.accept(line(notice, adjustment.getLineNo()), adjustment.getAmount());
        } else {
            DemandNoticeSupport.spread(notice, adjustment.getAmount(), cap, add);
        }
    }

    private static DemandNoticeLine line(DemandNotice notice, int lineNo) {
        return notice.getLines().stream().filter(l -> l.getLineNo() == lineNo).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The notice has no liability " + lineNo));
    }

    private DemandNoticeAdjustment pending(DemandNotice notice, Long adjustmentId) {
        DemandNoticeAdjustment adjustment = adjustmentRepository.findById(adjustmentId)
                .filter(a -> a.getNotice().getId().equals(notice.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"));
        if (adjustment.getStatus() != DecisionStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This request has already been " + adjustment.getStatus().name().toLowerCase());
        }
        return adjustment;
    }

    private static void decide(DemandNoticeAdjustment adjustment, DecisionStatus status, String note, User by) {
        adjustment.setStatus(status);
        adjustment.setDecidedByName(DemandNoticeSupport.displayName(by));
        adjustment.setDecidedAt(LocalDateTime.now());
        adjustment.setDecisionNote(note);
    }

    private static String describe(DemandNoticeAdjustment a) {
        return label(a.getType()) + (a.getAmount() == null ? "" : " of " + a.getAmount())
                + (a.getLineNo() == null ? "" : " on liability " + a.getLineNo()) + ": " + a.getReason();
    }

    static String label(AdjustmentType type) {
        return switch (type) {
            case WAIVER -> "waiver";
            case CONCESSION -> "concession";
            case CANCELLATION -> "cancellation";
        };
    }
}
