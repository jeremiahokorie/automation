package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.enums.DemandNoticeAction;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.model.DemandNoticeEvent;
import com.automation.core.demandnotice.model.DemandNoticeLine;
import com.automation.core.demandnotice.repository.DemandNoticeEventRepository;
import com.automation.core.demandnotice.repository.DemandNoticeRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;

/** Shared by the demand notice services: the caller, the audit trail, locking, money allocation and status. */
@Component
@RequiredArgsConstructor
public class DemandNoticeSupport {

    public static final String NOT_FOUND = "Demand notice not found";
    public static final String DECISION_DENIED = "Only a super admin or global admin can make this decision on a demand notice";

    /** Issued and still owed. */
    public static final Set<DemandNoticeStatus> LIVE = EnumSet.of(DemandNoticeStatus.ISSUED, DemandNoticeStatus.SERVED,
            DemandNoticeStatus.PART_PAID);
    /** Notices that bill the payer, or are about to: used to refuse billing the same liability twice. */
    public static final Set<DemandNoticeStatus> BILLING = EnumSet.of(DemandNoticeStatus.PENDING_APPROVAL,
            DemandNoticeStatus.APPROVED, DemandNoticeStatus.ISSUED, DemandNoticeStatus.SERVED,
            DemandNoticeStatus.PART_PAID, DemandNoticeStatus.SETTLED);
    /** Issued notices that count in totals. Superseded ones are left out: their revision carries their payments. */
    public static final Set<DemandNoticeStatus> COUNTED = EnumSet.of(DemandNoticeStatus.ISSUED, DemandNoticeStatus.SERVED,
            DemandNoticeStatus.PART_PAID, DemandNoticeStatus.SETTLED);
    /** A revision that has not been issued or refused yet. */
    public static final Set<DemandNoticeStatus> OPEN_REVISION = EnumSet.of(DemandNoticeStatus.DRAFT,
            DemandNoticeStatus.REJECTED, DemandNoticeStatus.PENDING_APPROVAL, DemandNoticeStatus.APPROVED);

    private final DemandNoticeRepository noticeRepository;
    private final DemandNoticeEventRepository eventRepository;
    private final UserRepository userRepository;

    public User currentUser() {
        String email = SecurityUtils.getCurrentUserEmail();
        return email == null ? null : userRepository.findByEmail(email).orElse(null);
    }

    public User requireCurrentUser() {
        User user = currentUser();
        if (user == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sign in again");
        }
        return user;
    }

    public DemandNotice lock(Long id) {
        return noticeRepository.findForUpdate(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    public DemandNotice find(Long id) {
        return noticeRepository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    public void record(DemandNotice notice, DemandNoticeAction action, DemandNoticeStatus from, String details, User by) {
        eventRepository.save(DemandNoticeEvent.builder().notice(notice).action(action).fromStatus(from)
                .toStatus(notice.getStatus()).details(details)
                .performedById(by == null ? null : by.getId()).performedBy(displayName(by))
                .performedAt(LocalDateTime.now()).build());
    }

    /**
     * Applies money to the lines in order, each up to its balance.
     *
     * @return what was left over because nothing more was owed
     */
    public static BigDecimal allocatePayment(DemandNotice notice, BigDecimal amount) {
        return spread(notice, amount, DemandNoticeLine::balance, (line, part) -> line.setPaid(line.getPaid().add(part)));
    }

    /** Spreads an amount over the lines in order, each up to the cap; returns what did not fit. */
    public static BigDecimal spread(DemandNotice notice, BigDecimal amount, Function<DemandNoticeLine, BigDecimal> cap,
                                    java.util.function.BiConsumer<DemandNoticeLine, BigDecimal> apply) {
        BigDecimal remaining = amount;
        for (DemandNoticeLine line : notice.getLines()) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal part = remaining.min(cap.apply(line).max(BigDecimal.ZERO));
            if (part.signum() > 0) {
                apply.accept(line, part);
                remaining = remaining.subtract(part);
            }
        }
        return remaining;
    }

    /** Moves a live notice to SETTLED, PART_PAID, SERVED or ISSUED to match its balance and service. */
    public void refreshStatus(DemandNotice notice, User by) {
        if (!LIVE.contains(notice.getStatus())) {
            return;
        }
        DemandNoticeStatus from = notice.getStatus();
        if (notice.balance().signum() <= 0) {
            notice.setStatus(DemandNoticeStatus.SETTLED);
            notice.setClosedAt(LocalDateTime.now());
            notice.setClosedReason("Nothing more is owed");
            record(notice, DemandNoticeAction.SETTLED, from, null, by);
            return;
        }
        notice.setStatus(notice.paid().signum() > 0 ? DemandNoticeStatus.PART_PAID
                : notice.getServedAt() != null ? DemandNoticeStatus.SERVED : DemandNoticeStatus.ISSUED);
    }

    public static String reason(String text, int min, int max, String what) {
        String value = text == null ? "" : text.trim();
        if (value.length() < min || value.length() > max) {
            throw new ApiException(HttpStatus.BAD_REQUEST, what + " must be between " + min + " and " + max + " characters");
        }
        return value;
    }

    public static String optional(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    public static String displayName(User user) {
        if (user == null) {
            return "System";
        }
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }

    /** Separation of duties: nobody decides on what they prepared or requested themselves. */
    public static void requireDifferentPerson(User decider, Long... makers) {
        for (Long maker : makers) {
            if (maker != null && decider != null && maker.equals(decider.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You cannot decide on something you prepared or requested. Another super admin must decide");
            }
        }
    }
}
