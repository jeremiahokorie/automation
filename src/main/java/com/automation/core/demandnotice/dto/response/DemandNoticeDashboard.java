package com.automation.core.demandnotice.dto.response;

import java.util.List;
import java.util.Map;

/** byMda covers notices that are issued, served, part paid or settled. */
public record DemandNoticeDashboard(Map<String, Long> countsByStatus, long overdue, long pendingApprovals,
                                    long pendingAdjustments, long pendingObjections, List<MdaTotals> byMda) {
}
