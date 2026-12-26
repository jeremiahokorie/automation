package com.automation.core.inspection.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.util.enums.Status;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Which applications are pending approval: paid (or from before online payment, with nothing to pay) and not yet
 * decided. {@code InspectionRepository.findPendingApproval} and {@code countPendingApproval} apply the same rule.
 */
public final class PendingApproval {

    /** Whose decision a pending application is waiting on. */
    public enum WaitingOn { OFFICER, SUPERADMIN }

    public static final Set<Status> WAITING_ON_OFFICER =
            Collections.unmodifiableSet(EnumSet.of(Status.PENDING, Status.UNDER_REVIEW));
    public static final Set<Status> WAITING_ON_SUPER_ADMIN =
            Collections.unmodifiableSet(EnumSet.of(Status.REVIEWED, Status.VERIFIED));
    public static final Set<Status> UNDECIDED = Collections.unmodifiableSet(
            EnumSet.of(Status.PENDING, Status.UNDER_REVIEW, Status.REVIEWED, Status.VERIFIED));

    private PendingApproval() {
    }

    /** Paid, or created before online payment existed (null). UNPAID applications are awaiting payment. */
    public static boolean isPaid(Inspection inspection) {
        return inspection.getPaymentStatus() == null || inspection.getPaymentStatus() == PaymentStatus.PAID;
    }

    public static boolean isPendingApproval(Inspection inspection) {
        return isPaid(inspection) && inspection.getStatus() != null && UNDECIDED.contains(inspection.getStatus());
    }

    /** The statuses an application has while waiting on {@code waitingOn}; all undecided ones when it is null. */
    public static Set<Status> statuses(WaitingOn waitingOn) {
        if (waitingOn == null) {
            return UNDECIDED;
        }
        return waitingOn == WaitingOn.OFFICER ? WAITING_ON_OFFICER : WAITING_ON_SUPER_ADMIN;
    }

    /** Reads the {@code waitingOn} query parameter: blank means everyone; anything but OFFICER or SUPERADMIN is a 400. */
    public static WaitingOn parseWaitingOn(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return WaitingOn.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "waitingOn must be OFFICER or SUPERADMIN");
        }
    }
}
