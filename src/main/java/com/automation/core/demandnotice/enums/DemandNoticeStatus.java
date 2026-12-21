package com.automation.core.demandnotice.enums;

/**
 * DRAFT and REJECTED can be edited; PENDING_APPROVAL waits for a super admin; APPROVED can be issued. ISSUED,
 * SERVED and PART_PAID are live (money is owed). SETTLED, CANCELLED and SUPERSEDED are closed. Stored as text.
 */
public enum DemandNoticeStatus {
    DRAFT,
    PENDING_APPROVAL,
    REJECTED,
    APPROVED,
    ISSUED,
    SERVED,
    PART_PAID,
    SETTLED,
    CANCELLED,
    SUPERSEDED;

    public boolean isEditable() {
        return this == DRAFT || this == REJECTED;
    }

    /** Issued and still owed: can be paid, served, objected to, adjusted and enforced. */
    public boolean isLive() {
        return this == ISSUED || this == SERVED || this == PART_PAID;
    }
}
