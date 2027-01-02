package com.automation.core.approval.dto.response;

import com.automation.core.tracking.enums.ServiceType;

import java.time.LocalDateTime;
import java.util.List;

public record ApprovalChainResponse(ServiceType serviceType, String serviceName, String ministry, List<Level> levels,
                                    String updatedBy, LocalDateTime updatedAt) {

    /** {@code holders} is how many accounts can act; with 0 an application stops at this level. */
    public record Level(int level, String name, String roleValue, String roleName, long holders) {
    }
}
