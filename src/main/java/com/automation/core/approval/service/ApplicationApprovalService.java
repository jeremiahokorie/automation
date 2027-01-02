package com.automation.core.approval.service;

import com.automation.core.approval.dto.request.LevelDecisionRequest;
import com.automation.core.approval.dto.response.ApprovalProgressResponse;
import com.automation.core.approval.repository.ApplicationApprovalStepRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.inspection.service.PendingApproval;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.util.SecurityUtils;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

/** What approvers see and do: their queue, an application's progress and their decision. */
@Service
@RequiredArgsConstructor
public class ApplicationApprovalService {

    private final InspectionRepository inspections;
    private final ApplicationApprovalStepRepository steps;
    private final ApprovalStepService stepService;
    private final ApplicationWorkflowService workflow;
    private final SettingsEditor editor;

    /** Applications waiting at a level the caller can act on, longest waiting first. */
    @Transactional(readOnly = true)
    public Page<InspectionResponse> mine(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be 0 or more and size between 1 and 100");
        }
        Set<String> roles = SecurityUtils.currentRoles();
        PageRequest pageable = PageRequest.of(page, size);
        if (roles.isEmpty()) {
            return Page.empty(pageable);
        }
        return inspections.findAwaitingApprover(roles, ApprovalStepService.lower(SecurityUtils.getCurrentUserEmail()),
                PendingApproval.UNDECIDED, pageable).map(InspectionResponse::from);
    }

    @Transactional(readOnly = true)
    public ApprovalProgressResponse progress(Long inspectionId) {
        return progress(inspections.findById(inspectionId).orElseThrow(ApplicationApprovalService::notFound));
    }

    @Transactional
    public ApprovalProgressResponse decide(Long inspectionId, LevelDecisionRequest request) {
        String decision = request == null || request.decision() == null ? ""
                : request.decision().strip().toUpperCase(Locale.ROOT);
        if (!decision.equals("APPROVED") && !decision.equals("REJECTED")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The decision must be APPROVED or REJECTED");
        }
        Inspection inspection = inspections.findByIdForUpdate(inspectionId)
                .orElseThrow(ApplicationApprovalService::notFound);
        workflow.decideLevel(inspection, request.level(), Status.valueOf(decision), editor.displayName(),
                request.comment());
        return progress(inspection);
    }

    private ApprovalProgressResponse progress(Inspection inspection) {
        boolean canAct = inspection.getApprovalCurrentLevel() != null
                && PendingApproval.isPendingApproval(inspection)
                && SecurityUtils.hasRole(inspection.getApprovalCurrentRole())
                && !stepService.hasActed(inspection.getId(), SecurityUtils.getCurrentUserEmail());
        return new ApprovalProgressResponse(inspection.getId(), inspection.getApprovalTotalLevels(),
                inspection.getApprovalCurrentLevel(), canAct,
                steps.findByInspectionIdOrderByLevelNoAsc(inspection.getId()).stream()
                        .map(step -> new ApprovalProgressResponse.Step(step.getLevelNo(), step.getName(),
                                step.getRoleValue(), step.getStatus(), step.getActedByName(), step.getComment(),
                                step.getActivatedAt(), step.getActedAt()))
                        .toList());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Application not found");
    }
}
