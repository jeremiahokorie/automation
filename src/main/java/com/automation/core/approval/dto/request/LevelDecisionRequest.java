package com.automation.core.approval.dto.request;

/** A decision at one level: {@code level} is the level the approver was looking at. */
public record LevelDecisionRequest(Integer level, String decision, String comment) {
}
