package com.automation.core.inspection.service.InspectionServiceImpl;

import com.automation.core.global.exception.GlobalException;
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

@RequiredArgsConstructor
@Service
public class InspectionServiceImpl implements InspectionService {
    private final InspectionRepository inspectionRepository;
    private final ApplicationWorkflowService workflowService;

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
                .build();
    }
}
