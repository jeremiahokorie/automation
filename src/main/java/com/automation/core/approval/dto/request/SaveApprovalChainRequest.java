package com.automation.core.approval.dto.request;

import java.util.List;

/** The whole chain of a service, in order. An empty list goes back to the single officer review. */
public record SaveApprovalChainRequest(List<Level> levels) {

    public record Level(String name, String roleValue) {
    }
}
