package com.automation.core.transport.service;

import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.transport.dto.request.VehicleLicenceRenewalRequest;
import com.automation.core.transport.dto.request.VehicleLicenceRequest;
import com.automation.core.transport.dto.response.VehicleLicenceResponse;
import com.automation.core.transport.dto.response.VehicleLicenceSummaryResponse;
import com.automation.util.enums.Status;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

public interface VehicleLicenceService {

    VehicleLicenceResponse apply(VehicleLicenceRequest request, Map<String, MultipartFile> files);

    VehicleLicenceResponse renew(Long id, VehicleLicenceRenewalRequest request, Map<String, MultipartFile> files);

    Page<VehicleLicenceResponse> list(int page, int size, String sortBy, String sortDir, Status status);

    VehicleLicenceResponse get(Long id);

    VehicleLicenceSummaryResponse summary();

    void review(Long id, String comment);

    void approve(Long id, String comment);

    void reject(Long id, String comment);

    DocumentFile document(Long id, String documentId);

    Resource licence(Long id);
}
