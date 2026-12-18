package com.automation.core.commerce.service.serviceImpl;

import com.automation.core.commerce.dto.request.BusinessTypeRequest;
import com.automation.core.commerce.dto.response.BusinessTypeResponse;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import com.automation.core.commerce.service.service.BusinessTypeService;
import com.automation.core.global.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Service
public class BusinessTypeServiceImpl implements BusinessTypeService {

    private static final int MAX_NAME = 100;
    private static final int MAX_DESCRIPTION = 255;

    private final BusinessTypeRepository businessTypeRepository;
    private final BusinessRepository businessRepository;

    @Override
    @Transactional
    public BusinessTypeResponse createBusinessType(BusinessTypeRequest request) {
        String name = requireName(request.getName());
        if (businessTypeRepository.findFirstByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A business category named '" + name + "' already exists");
        }
        BusinessType category = new BusinessType();
        category.setName(name);
        category.setDescription(description(request.getDescription()));
        category.setActive(request.getActive() == null || request.getActive());
        return toResponse(businessTypeRepository.save(category));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BusinessTypeResponse> getAllBusiness() {
        return businessTypeRepository.findByNameIsNotNullOrderByNameAsc().stream()
                .filter(BusinessType::isActive).map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BusinessTypeResponse> getAllIncludingInactive() {
        return businessTypeRepository.findByNameIsNotNullOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public BusinessTypeResponse updateBusinessType(Long id, BusinessTypeRequest request) {
        BusinessType category = find(id);
        if (request.getName() != null) {
            String name = requireName(request.getName());
            businessTypeRepository.findFirstByNameIgnoreCase(name)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new ApiException(HttpStatus.CONFLICT, "A business category named '" + name + "' already exists");
                    });
            category.setName(name);
        }
        if (request.getDescription() != null) {
            category.setDescription(description(request.getDescription()));
        }
        if (request.getActive() != null) {
            category.setActive(request.getActive());
        }
        return toResponse(businessTypeRepository.save(category));
    }

    @Override
    @Transactional
    public void deleteBusinessType(Long id) {
        BusinessType category = find(id);
        long used = businessRepository.countByBusinessType(category);
        if (used > 0) {
            throw new ApiException(HttpStatus.CONFLICT, used + " business(es) use '" + category.getName()
                    + "'. Deactivate it instead, so it is no longer offered on the form");
        }
        businessTypeRepository.delete(category);
    }

    private BusinessType find(Long id) {
        return businessTypeRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Business category not found"));
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a name for the business category");
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_NAME) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The category name can be at most " + MAX_NAME + " characters");
        }
        return trimmed;
    }

    private static String description(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String trimmed = description.trim();
        if (trimmed.length() > MAX_DESCRIPTION) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The description can be at most " + MAX_DESCRIPTION + " characters");
        }
        return trimmed;
    }

    private BusinessTypeResponse toResponse(BusinessType category) {
        return BusinessTypeResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .description(category.getDescription())
                .active(category.isActive())
                .businessCount(category.getId() == null ? 0 : businessRepository.countByBusinessType(category))
                .build();
    }
}
