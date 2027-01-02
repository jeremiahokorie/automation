package com.automation.core.approval.dto.response;

import com.automation.core.approval.enums.StepStatus;

import java.time.LocalDateTime;
import java.util.List;

/** Where an application is in its chain. {@code canAct} says whether the caller may decide the current level now. */
public record ApprovalProgressResponse(Long inspectionId, Integer totalLevels, Integer currentLevel, boolean canAct,
                                       List<Step> steps) {

    public record Step(int level, String name, String roleValue, StepStatus status, String actedBy, String comment,
                       LocalDateTime activatedAt, LocalDateTime actedAt) {
    }
}
