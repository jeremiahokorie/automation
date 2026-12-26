package com.automation.core.inspection.service.InspectionServiceImpl;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.GlobalException;
import com.automation.core.inspection.dto.request.OverrideRequest;
import com.automation.core.inspection.dto.response.PendingApprovalSummary;
import com.automation.core.inspection.service.PendingApproval;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.util.SecurityUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import com.automation.core.inspection.dto.request.InspectionRequest;
import com.automation.core.inspection.dto.request.StatusUpdateDto;
import com.automation.core.inspection.dto.response.InspectionResponse;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.inspection.service.InspectionService.InspectionService;
import com.automation.util.enums.Status;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Slf4j
@RequiredArgsConstructor
@Service
public class InspectionServiceImpl implements InspectionService {
    private static final int MAX_PAGE_SIZE = 100;

    private final InspectionRepository inspectionRepository;
    private final ApplicationWorkflowService workflowService;
    private final SettingsEditor editor;

    @Override
    @Transactional
    public InspectionResponse updateInspectionStatus(Long id, StatusUpdateDto dto) {
        Inspection inspection = inspectionRepository.findById(id)
                .orElseThrow(() -> new GlobalException("Inspection not found"));
        workflowService.changeStatus(inspection, Status.valueOf(dto.getNewStatus()), dto.getUpdatedBy(), dto.getNotes());
        return toResponse(inspection);
    }

    @Override
    public List<InspectionResponse> getAllInspectionRequest() {
        return inspectionRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Override
    public InspectionResponse createInspection(InspectionRequest inspectionRequest) {
        Inspection inspection = new Inspection();
        inspection.setRequestId(inspectionRequest.getRequestId());
        inspection.setSourceService(inspectionRequest.getSourceService());
        inspection.setApplicantName(inspectionRequest.getApplicantName());
        inspection.setApplicationType(inspectionRequest.getApplicationType());
        inspection.setStatus(Status.PENDING);
        inspectionRepository.save(inspection);
        return InspectionResponse.builder().id(inspection.getId()).build();
    }

    @Override
    public Page<InspectionResponse> getPaginatedInspection(int page, int size, String sortBy, String sortDir) {
        Sort sort = Sort.by(Sort.Direction.fromOptionalString(sortDir).orElse(Sort.Direction.DESC), sortBy);
        return inspectionRepository.findAll(PageRequest.of(page, size, sort)).map(this::toResponse);
    }

    @Override
    public Page<InspectionResponse> getPaginatedInspections(int offset, int pageSize) {
        return inspectionRepository.findAll(PageRequest.of(offset, pageSize, Sort.by(Sort.Direction.DESC, "id")))
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InspectionResponse> getPendingApproval(int page, int size, String waitingOn) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.OVERRIDE_DENIED);
        PendingApproval.WaitingOn whose = PendingApproval.parseWaitingOn(waitingOn);
        if (page < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "page must be 0 or more");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return inspectionRepository.findPendingApproval(PendingApproval.statuses(whose), PageRequest.of(page, size))
                .map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PendingApprovalSummary getPendingApprovalSummary() {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.OVERRIDE_DENIED);
        long officer = inspectionRepository.countPendingApproval(PendingApproval.WAITING_ON_OFFICER);
        long superAdmin = inspectionRepository.countPendingApproval(PendingApproval.WAITING_ON_SUPER_ADMIN);
        return new PendingApprovalSummary(officer + superAdmin, officer, superAdmin);
    }

    @Override
    @Transactional
    public InspectionResponse override(Long id, OverrideRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.OVERRIDE_DENIED);
        Status decision = parseDecision(request == null ? null : request.decision());
        Inspection inspection = inspectionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Application not found"));
        workflowService.override(inspection, decision, editor.displayName(), request.reason());
        return toResponse(inspection);
    }

    private static Status parseDecision(String decision) {
        if (decision != null) {
            String value = decision.strip().toUpperCase(Locale.ROOT);
            if (value.equals(Status.APPROVED.name()) || value.equals(Status.REJECTED.name())) {
                return Status.valueOf(value);
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "The decision must be APPROVED or REJECTED");
    }

    private InspectionResponse toResponse(Inspection inspection) {
        return InspectionResponse.builder()
                .id(inspection.getId())
                .applicantName(inspection.getApplicantName())
                .requestId(inspection.getRequestId())
                .applicationType(inspection.getApplicationType())
                .status(inspection.getStatus())
                .paymentStatus(inspection.getPaymentStatus())
                .trackingReference(inspection.getTrackingReference())
                .description(inspection.getDescription())
                .notes(inspection.getNotes())
                .sourceService(inspection.getSourceService())
                .createdAt(inspection.getCreatedAt())
                .updatedAt(inspection.getUpdatedAt())
                .assignedTo(inspection.getAssignedTo())
                .stageEnteredAt(inspection.getStageEnteredAt())
                .overridden(inspection.getOverriddenAt() != null)
                .overriddenAt(inspection.getOverriddenAt())
                .overriddenBy(inspection.getOverriddenBy())
                .overrideReason(inspection.getOverrideReason())
                .build();
    }
}
