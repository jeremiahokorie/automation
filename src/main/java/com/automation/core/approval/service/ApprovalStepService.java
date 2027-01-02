package com.automation.core.approval.service;

import com.automation.core.approval.enums.StepStatus;
import com.automation.core.approval.model.ApplicationApprovalStep;
import com.automation.core.approval.model.ApprovalLevel;
import com.automation.core.approval.repository.ApplicationApprovalStepRepository;
import com.automation.core.approval.repository.ApprovalLevelRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.util.SecurityUtils;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Keeps an application's approval steps and the copy of the current level on its inspection. It checks no rules:
 * {@code ApplicationWorkflowService} does, and is the only caller.
 */
@Service
@RequiredArgsConstructor
public class ApprovalStepService {

    private final ApprovalLevelRepository levels;
    private final ApplicationApprovalStepRepository steps;

    /** Copies the service's chain onto a newly paid application. No chain leaves it on the single officer review. */
    public void start(Inspection inspection, String serviceType) {
        List<ApprovalLevel> chain = levels.findByServiceTypeOrderByLevelNoAsc(serviceType);
        if (chain.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        List<ApplicationApprovalStep> copy = chain.stream().map(level -> ApplicationApprovalStep.builder()
                .inspectionId(inspection.getId())
                .levelNo(level.getLevelNo())
                .name(level.getName())
                .roleValue(level.getRoleValue())
                .status(StepStatus.WAITING)
                .build()).toList();
        copy.get(0).setStatus(StepStatus.ACTIVE);
        copy.get(0).setActivatedAt(now);
        steps.saveAll(copy);
        inspection.setApprovalTotalLevels(copy.size());
        point(inspection, copy.get(0));
    }

    /** For a renewal, which reopens the same inspection. */
    public void clear(Inspection inspection) {
        steps.deleteSteps(inspection.getId());
        inspection.setApprovalTotalLevels(null);
        point(inspection, null);
    }

    public boolean hasActed(Long inspectionId, String email) {
        return steps.existsByInspectionIdAndActedByEmail(inspectionId, lower(email));
    }

    /** Approves the active level and activates the next one. Returns false when that was the last level. */
    public boolean approve(Inspection inspection, String actorName, String comment) {
        List<ApplicationApprovalStep> all = steps.findByInspectionIdOrderByLevelNoAsc(inspection.getId());
        LocalDateTime now = LocalDateTime.now();
        ApplicationApprovalStep active = active(all);
        record(active, StepStatus.APPROVED, actorName, comment, now);
        ApplicationApprovalStep next = all.stream().filter(step -> step.getStatus() == StepStatus.WAITING)
                .findFirst().orElse(null);
        if (next != null) {
            next.setStatus(StepStatus.ACTIVE);
            next.setActivatedAt(now);
        }
        steps.saveAll(all);
        point(inspection, next);
        return next != null;
    }

    /** Ends a chain that is still running: rejected or cancelled at the active level, or approved by override. */
    public void close(Inspection inspection, Status decision, String actorName, String comment) {
        List<ApplicationApprovalStep> all = steps.findByInspectionIdOrderByLevelNoAsc(inspection.getId());
        if (decision != Status.APPROVED) {
            record(active(all), StepStatus.REJECTED, actorName, comment, LocalDateTime.now());
        }
        all.stream().filter(step -> step.getStatus() == StepStatus.ACTIVE || step.getStatus() == StepStatus.WAITING)
                .forEach(step -> step.setStatus(StepStatus.SKIPPED));
        steps.saveAll(all);
        point(inspection, null);
    }

    public static String lower(String email) {
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    private static ApplicationApprovalStep active(List<ApplicationApprovalStep> all) {
        return all.stream().filter(step -> step.getStatus() == StepStatus.ACTIVE).findFirst()
                .orElseThrow(() -> new IllegalStateException("No active approval level"));
    }

    private static void record(ApplicationApprovalStep step, StepStatus status, String actorName, String comment,
                               LocalDateTime when) {
        step.setStatus(status);
        step.setActedByEmail(lower(SecurityUtils.getCurrentUserEmail()));
        step.setActedByName(actorName);
        step.setComment(comment == null || comment.length() <= 500 ? comment : comment.substring(0, 500));
        step.setActedAt(when);
    }

    private static void point(Inspection inspection, ApplicationApprovalStep step) {
        inspection.setApprovalCurrentLevel(step == null ? null : step.getLevelNo());
        inspection.setApprovalCurrentLevelName(step == null ? null : step.getName());
        inspection.setApprovalCurrentRole(step == null ? null : step.getRoleValue());
    }
}
