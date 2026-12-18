package com.automation.core.commerce;

import com.automation.core.commerce.dto.request.BusinessTypeRequest;
import com.automation.core.commerce.dto.response.BusinessTypeResponse;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import com.automation.core.commerce.service.serviceImpl.BusinessTypeServiceImpl;
import com.automation.core.global.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BusinessTypeServiceTest {

    private final BusinessTypeRepository categories = mock(BusinessTypeRepository.class);
    private final BusinessRepository businesses = mock(BusinessRepository.class);
    private final BusinessTypeServiceImpl service = new BusinessTypeServiceImpl(categories, businesses);

    private final BusinessType retail = BusinessType.builder().id(1L).name("Retail").active(true).build();
    private final BusinessType mining = BusinessType.builder().id(2L).name("Mining").active(false).build();
    private final BusinessType legacy = BusinessType.builder().id(3L).name("Agriculture").active(null).build();

    @Test
    void createSavesNameDescriptionAndReturnsTheId() {
        when(categories.findFirstByNameIgnoreCase("Fashion")).thenReturn(Optional.empty());
        when(categories.save(any())).thenAnswer(call -> {
            BusinessType saved = call.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        BusinessTypeResponse response = service.createBusinessType(new BusinessTypeRequest("  Fashion ", "Clothing and tailoring", null));

        assertEquals(10L, response.getId());
        assertEquals("Fashion", response.getName());
        assertEquals("Clothing and tailoring", response.getDescription());
        assertTrue(response.isActive());
    }

    @Test
    void aDuplicateNameInAnyCaseIsAConflict() {
        when(categories.findFirstByNameIgnoreCase("retail")).thenReturn(Optional.of(retail));

        ApiException error = assertThrows(ApiException.class, () -> service.createBusinessType(new BusinessTypeRequest("retail", null, null)));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
    }

    @Test
    void aBlankNameIsRefused() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.createBusinessType(new BusinessTypeRequest(" ", null, null))).getStatus());
    }

    @Test
    void theFormListHidesInactiveCategoriesAndCountsOldRowsAsActive() {
        when(categories.findByNameIsNotNullOrderByNameAsc()).thenReturn(List.of(legacy, mining, retail));

        assertEquals(List.of("Agriculture", "Retail"), service.getAllBusiness().stream().map(BusinessTypeResponse::getName).toList());
        assertEquals(3, service.getAllIncludingInactive().size());
    }

    @Test
    void renamingToAnotherCategorysNameIsAConflictButKeepingYourOwnIsFine() {
        when(categories.findById(1L)).thenReturn(Optional.of(retail));
        when(categories.findFirstByNameIgnoreCase("Mining")).thenReturn(Optional.of(mining));
        when(categories.findFirstByNameIgnoreCase("RETAIL")).thenReturn(Optional.of(retail));
        when(categories.save(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.updateBusinessType(1L, new BusinessTypeRequest("Mining", null, null))).getStatus());
        assertEquals("RETAIL", service.updateBusinessType(1L, new BusinessTypeRequest("RETAIL", null, null)).getName());
        assertFalse(service.updateBusinessType(1L, new BusinessTypeRequest(null, null, false)).isActive());
    }

    @Test
    void aCategoryInUseCannotBeDeleted() {
        when(categories.findById(1L)).thenReturn(Optional.of(retail));
        when(businesses.countByBusinessType(retail)).thenReturn(4L);

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.deleteBusinessType(1L)).getStatus());
        verify(categories, never()).delete(any());
    }

    @Test
    void anUnusedCategoryIsDeleted() {
        when(categories.findById(2L)).thenReturn(Optional.of(mining));

        service.deleteBusinessType(2L);

        verify(categories).delete(mining);
    }

    @Test
    void anUnknownCategoryIs404() {
        when(categories.findById(5L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.deleteBusinessType(5L)).getStatus());
    }
}
