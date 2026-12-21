package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.enums.DecisionStatus;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.EnforcementStage;
import com.automation.core.demandnotice.enums.ObjectionStatus;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.repository.DemandNoticeAdjustmentRepository;
import com.automation.core.demandnotice.repository.DemandNoticeObjectionRepository;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * The due-process conditions, in one place: they decide both whether an action is allowed and which actions the
 * portal offers.
 */
@Component
@RequiredArgsConstructor
public class DemandNoticeRules {

    public static final String WRITE = "DN_W";

    private final DemandNoticeRepository noticeRepository;
    private final DemandNoticeAdjustmentRepository adjustmentRepository;
    private final DemandNoticeObjectionRepository objectionRepository;

    public boolean hasPendingAdjustment(DemandNotice notice) {
        return adjustmentRepository.existsByNoticeIdAndStatus(notice.getId(), DecisionStatus.PENDING);
    }

    public boolean hasPendingObjection(DemandNotice notice) {
        return objectionRepository.existsByNoticeIdAndStatusIn(notice.getId(), EnumSet.of(ObjectionStatus.PENDING));
    }

    public boolean hasOpenRevision(DemandNotice notice) {
        return !noticeRepository.findOpenRevisions(notice.getId(), DemandNoticeSupport.OPEN_REVISION).isEmpty();
    }

    /**
     * Why enforcement steps cannot be taken today, or null if they can: the notice must have been served, still be
     * owed, both the payment and objection periods must have passed, no objection may be pending or upheld, and no
     * waiver, concession, cancellation or revision may be in progress.
     */
    public String enforcementBlocker(DemandNotice notice) {
        if (!DemandNoticeSupport.LIVE.contains(notice.getStatus()) || notice.balance().signum() <= 0) {
            return "Only a notice that is still owed can be enforced";
        }
        if (notice.getServedAt() == null) {
            return "Record service of the notice first. Nothing can be enforced before the payer has been served";
        }
        LocalDate from = DemandNoticeMapper.enforceableFrom(notice);
        if (LocalDate.now().isBefore(from)) {
            return "The payment and objection periods have not ended. Enforcement steps are possible from " + from;
        }
        if (objectionRepository.existsByNoticeIdAndStatusIn(notice.getId(), EnumSet.of(ObjectionStatus.PENDING, ObjectionStatus.UPHELD))) {
            return "The payer's objection must be decided, and an upheld objection settled by a revision or cancellation, first";
        }
        if (hasPendingAdjustment(notice)) {
            return "A waiver, concession or cancellation is waiting for a decision";
        }
        if (hasOpenRevision(notice)) {
            return "A revision of this notice is in progress";
        }
        return null;
    }

    public void requireEnforceable(DemandNotice notice) {
        String blocker = enforcementBlocker(notice);
        if (blocker != null) {
            throw new ApiException(HttpStatus.CONFLICT, blocker);
        }
    }

    public void requireRevisable(DemandNotice notice) {
        if (!(DemandNoticeSupport.LIVE.contains(notice.getStatus()) || notice.getStatus() == DemandNoticeStatus.SETTLED)) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an issued notice can be revised. Edit a draft directly");
        }
        if (hasOpenRevision(notice)) {
            throw new ApiException(HttpStatus.CONFLICT, "A revision of this notice is already in progress");
        }
    }

    /** Checked when a revision is issued: what it replaces must still be issued, with nothing left undecided. */
    public void requireReplaceable(DemandNotice replaced) {
        if (!(DemandNoticeSupport.LIVE.contains(replaced.getStatus()) || replaced.getStatus() == DemandNoticeStatus.SETTLED)) {
            throw new ApiException(HttpStatus.CONFLICT, "The notice this revises is " + replaced.getStatus()
                    + " and can no longer be replaced");
        }
        if (hasPendingAdjustment(replaced)) {
            throw new ApiException(HttpStatus.CONFLICT, "Decide the pending waiver, concession or cancellation on "
                    + replaced.getNoticeNumber() + " first");
        }
        if (hasPendingObjection(replaced)) {
            throw new ApiException(HttpStatus.CONFLICT, "Decide the pending objection on " + replaced.getNoticeNumber() + " first");
        }
    }

    /** What the signed-in staff member or super admin may do next. */
    public List<String> staffActions(DemandNotice n) {
        List<String> actions = new ArrayList<>();
        boolean writer = SecurityUtils.isSuperAdmin() || hasAuthority(WRITE);
        boolean decider = SecurityUtils.isSuperAdmin();
        DemandNoticeStatus s = n.getStatus();
        boolean live = DemandNoticeSupport.LIVE.contains(s);
        if (writer && s.isEditable()) {
            actions.add("EDIT");
            actions.add("SUBMIT");
        }
        if (decider && s == DemandNoticeStatus.PENDING_APPROVAL) {
            actions.add("APPROVE");
            actions.add("REJECT");
        }
        if (writer && s == DemandNoticeStatus.APPROVED) {
            actions.add("ISSUE");
        }
        if (writer && live && n.getServedAt() == null) {
            actions.add("RECORD_SERVICE");
        }
        boolean adjustable = !hasPendingAdjustment(n);
        if (writer && (live || s == DemandNoticeStatus.SETTLED) && !hasOpenRevision(n)) {
            actions.add("REVISE");
        }
        if (writer && live && adjustable && n.balance().signum() > 0) {
            if (n.getLines().stream().anyMatch(l -> l.waivable().signum() > 0)) {
                actions.add("REQUEST_WAIVER");
            }
            actions.add("REQUEST_CONCESSION");
        }
        if (writer && (live || s == DemandNoticeStatus.APPROVED) && adjustable && n.paid().signum() == 0) {
            actions.add("REQUEST_CANCELLATION");
        }
        if (writer && live && !hasPendingObjection(n)) {
            actions.add("RECORD_OBJECTION");
        }
        if (writer && enforcementBlocker(n) == null) {
            if (n.getEnforcementStage() != EnforcementStage.ENFORCEMENT) {
                actions.add("SEND_REMINDER");
            }
            if (n.getEnforcementStage() == null || n.getEnforcementStage() == EnforcementStage.REMINDER) {
                actions.add("SEND_FINAL_NOTICE");
            }
        }
        if (decider && n.getEnforcementStage() == EnforcementStage.FINAL_NOTICE && n.getFinalNoticeDeadline() != null
                && LocalDate.now().isAfter(n.getFinalNoticeDeadline()) && enforcementBlocker(n) == null) {
            actions.add("AUTHORISE_ENFORCEMENT");
        }
        return actions;
    }

    /** What the payer may do on the portal. */
    public List<String> payerActions(DemandNotice n) {
        List<String> actions = new ArrayList<>();
        if (DemandNoticeSupport.LIVE.contains(n.getStatus()) && n.balance().signum() > 0) {
            actions.add("PAY");
            boolean inTime = n.getObjectionDeadline() == null || !LocalDate.now().isAfter(n.getObjectionDeadline());
            if (inTime && !hasPendingObjection(n)) {
                actions.add("OBJECT");
            }
        }
        return actions;
    }

    private static boolean hasAuthority(String authority) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }
}
