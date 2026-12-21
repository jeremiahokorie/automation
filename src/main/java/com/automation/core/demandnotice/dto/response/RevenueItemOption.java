package com.automation.core.demandnotice.dto.response;

import java.util.List;

/** mdaIds empty: the revenue item is not tied to particular MDAs and can be billed for any. */
public record RevenueItemOption(Long id, String name, String revenueHeadCode, List<Long> mdaIds) {
}
