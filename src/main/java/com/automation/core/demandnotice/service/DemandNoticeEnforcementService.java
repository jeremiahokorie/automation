package com.automation.core.demandnotice.service;

import com.automation.config.DemandNoticeProperties;
import com.automation.core.demandnotice.dto.response.DemandNoticeResponse;
import com.automation.core.demandnotice.enums.DemandNoticeAction;
import com.automation.core.demandnotice.enums.EnforcementStage;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Escalation of an unpaid notice, only after due process: served, both statutory periods over, no objection pending
 * or upheld, nothing else undecided. Staff send reminders and one final notice; once the final notice period has
 * passed, only a super admin or global admin can authorise enforcement.
 */
@Service
@RequiredArgsConstructor
public class DemandNoticeEnforcementService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMMM yyyy");

    private final DemandNoticeRules rules;
    private final DemandNoticeSupport support;
    private final DemandNoticeNotifier notifier;
    private final DemandNoticeProperties properties;
    private final DemandNoticeService noticeService;

    @Transactional
    public DemandNoticeResponse step(Long noticeId, EnforcementStage stage, String details) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        rules.requireEnforceable(notice);
        String text = DemandNoticeSupport.optional(details);
        switch (stage) {
            case REMINDER -> {
                if (notice.getEnforcementStage() == EnforcementStage.ENFORCEMENT) {
                    throw new ApiException(HttpStatus.CONFLICT, "Enforcement has already been authorised");
                }
                if (notice.getEnforcementStage() == null) {
                    notice.setEnforcementStage(EnforcementStage.REMINDER);
                }
                support.record(notice, DemandNoticeAction.REMINDER_SENT, notice.getStatus(), text, by);
                notifier.send(notice, "Reminder: your demand notice is overdue",
                        "Demand notice " + notice.getNoticeNumber() + " was due for payment on " + notice.getDueDate().format(DAY)
                                + " and has not been paid in full. Please pay the amount outstanding on the portal.",
                        "OVERDUE", "#B7791F", text);
            }
            case FINAL_NOTICE -> {
                if (notice.getEnforcementStage() == EnforcementStage.FINAL_NOTICE || notice.getEnforcementStage() == EnforcementStage.ENFORCEMENT) {
                    throw new ApiException(HttpStatus.CONFLICT, "A final notice has already been sent");
                }
                LocalDate deadline = LocalDate.now().plusDays(properties.getFinalNoticeDays());
                notice.setEnforcementStage(EnforcementStage.FINAL_NOTICE);
                notice.setFinalNoticeDeadline(deadline);
                support.record(notice, DemandNoticeAction.FINAL_NOTICE_SENT, notice.getStatus(),
                        "Pay by " + deadline + (text == null ? "" : ". " + text), by);
                notifier.send(notice, "Final notice before enforcement",
                        "Demand notice " + notice.getNoticeNumber() + " remains unpaid after the period allowed. Unless the "
                                + "amount outstanding is paid by " + deadline.format(DAY) + ", enforcement may be taken to recover it "
                                + "in accordance with the law cited on the notice, without further notice.",
                        "FINAL NOTICE", "#C53030", text);
            }
            case ENFORCEMENT -> throw new ApiException(HttpStatus.BAD_REQUEST, "Enforcement is authorised by a super admin on its own endpoint");
        }
        return noticeService.staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse authorise(Long noticeId, String details) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(noticeId);
        rules.requireEnforceable(notice);
        if (notice.getEnforcementStage() == EnforcementStage.ENFORCEMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "Enforcement has already been authorised");
        }
        if (notice.getEnforcementStage() != EnforcementStage.FINAL_NOTICE || notice.getFinalNoticeDeadline() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Send a final notice first");
        }
        if (!LocalDate.now().isAfter(notice.getFinalNoticeDeadline())) {
            throw new ApiException(HttpStatus.CONFLICT, "The final notice gives the payer until " + notice.getFinalNoticeDeadline()
                    + ". Enforcement can be authorised from the day after");
        }
        String text = DemandNoticeSupport.reason(details, 10, 1000, "The description of the enforcement");
        notice.setEnforcementStage(EnforcementStage.ENFORCEMENT);
        support.record(notice, DemandNoticeAction.ENFORCEMENT_AUTHORISED, notice.getStatus(), text, by);
        notifier.send(notice, "Enforcement of your demand notice",
                "Enforcement has been authorised to recover the amount outstanding on demand notice " + notice.getNoticeNumber()
                        + ". You can still pay it on the portal.", "ENFORCEMENT", "#C53030", text);
        return noticeService.staffView(notice);
    }
}
