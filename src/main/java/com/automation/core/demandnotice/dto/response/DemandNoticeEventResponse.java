package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.DemandNoticeAction;
import com.automation.core.demandnotice.enums.DemandNoticeStatus;

import java.time.LocalDateTime;

public record DemandNoticeEventResponse(DemandNoticeAction action, DemandNoticeStatus fromStatus,
                                        DemandNoticeStatus toStatus, String details, String by, LocalDateTime at) {
}
