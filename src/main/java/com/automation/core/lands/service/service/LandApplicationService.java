package com.automation.core.lands.service.service;

import com.automation.core.lands.dto.response.LandSubmissionResponse;
import com.automation.core.commerce.dto.response.LandApplicationSummaryResponse;
import com.automation.core.lands.dto.request.CustomaryAllocationRequest;
import com.automation.core.lands.dto.request.LandApplicationRequest;
import com.automation.core.lands.dto.request.StatutoryApplicationRequest;
import com.automation.core.lands.dto.response.CustomaryAllocationResponse;
import com.automation.core.lands.dto.response.LandApplicationResponse;
import com.automation.core.lands.dto.response.StatutoryApplicationResponse;
import com.automation.util.enums.LandApplicationType;
import com.automation.util.enums.ReportType;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface LandApplicationService {

//    LandApplicationResponse applyForLand(LandApplicationRequest landApplicationRequest);
//
//    List<LandApplicationResponse> getAllApplication();

    List<LandApplicationResponse> getByTypeAndDate(LandApplicationType applicationType, LocalDate startDate, LocalDate endDate);

    List<LandApplicationResponse> getFilteredReport(LandApplicationType applicationType, String applicantName, ReportType reportType, LocalDate startDate, LocalDate endDate);

    LandSubmissionResponse submitCustomaryApplication(CustomaryAllocationRequest request, Map<String, MultipartFile> files) throws IOException;

    LandSubmissionResponse submitStatutoryApplication(StatutoryApplicationRequest request, Map<String, MultipartFile> files) throws IOException;

    List<StatutoryApplicationResponse> getAllStatutoryAllocations();

    List<CustomaryAllocationResponse> getAllCustomaryAllocations();

    LandApplicationSummaryResponse getAllStatutorySummary();

    LandApplicationSummaryResponse getAllCustomarySummary();

    LandSubmissionResponse saveFormRequest(CustomaryAllocationRequest formRequest);

    /** A customary application's document, for its applicant or staff who see everyone's applications. */
    com.automation.core.lands.model.LandDocument getCustomaryDocument(Long formId, String fieldName);

    void uploadFilesCustomary(Long formId, MultipartFile passportPhoto, MultipartFile taxClearance, MultipartFile affidavit, MultipartFile communityConsentLetter, MultipartFile developmentSketch) throws IOException;

    LandSubmissionResponse saveStatutoryFormRequest(StatutoryApplicationRequest formRequest);

    void uploadFilesStatutory(Long formId, MultipartFile passportPhoto, MultipartFile taxClearance, MultipartFile affidavit, MultipartFile communityConsentLetter, MultipartFile developmentSketch, MultipartFile oathDeclaration) throws IOException;
}
