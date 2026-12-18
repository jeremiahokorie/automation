package com.automation.core.commerce.service.service;

import com.automation.core.commerce.dto.request.BusinessTypeRequest;
import com.automation.core.commerce.dto.response.BusinessTypeResponse;

import java.util.List;

/** Business categories. */
public interface BusinessTypeService {
    BusinessTypeResponse createBusinessType(BusinessTypeRequest businessTypeRequest);

    /** Active categories only, by name: what the registration form offers. */
    List<BusinessTypeResponse> getAllBusiness();

    /** Every category, inactive ones included, by name. */
    List<BusinessTypeResponse> getAllIncludingInactive();

    BusinessTypeResponse updateBusinessType(Long id, BusinessTypeRequest request);

    /** Deletes a category no business uses; one in use can only be deactivated. */
    void deleteBusinessType(Long id);
}
