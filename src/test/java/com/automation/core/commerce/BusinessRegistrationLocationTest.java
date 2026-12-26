package com.automation.core.commerce;

import com.automation.core.commerce.dto.request.BusinessRegistrationRequest;
import com.automation.core.commerce.dto.response.BusinessRegistrationResponse;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import com.automation.core.commerce.service.serviceImpl.BusinessRegistrationServiceImpl;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BusinessRegistrationLocationTest {

    @Mock BusinessRepository businessRepository;
    @Mock BusinessTypeRepository businessTypeRepository;
    @Mock com.automation.core.inspection.repository.InspectionRepository inspectionRepository;
    @Mock UserRepository userRepository;
    @Mock ApplicationWorkflowService workflowService;
    @Mock LocalGovernmentRepository localGovernmentRepository;
    @Mock WardRepository wardRepository;
    @InjectMocks BusinessRegistrationServiceImpl service;

    private final LocalGovernment umuahia = LocalGovernment.builder().id("lga-1").name("Umuahia North").build();
    private final LocalGovernment aba = LocalGovernment.builder().id("lga-2").name("Aba South").build();
    private final Ward ward = Ward.builder().id("ward-1").name("Ibeku East I").localGovernment(umuahia).build();
    private final BusinessType retail = BusinessType.builder().id(7L).name("Retail").active(true).build();

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("ada@example.com", null, "ROLE_USER"));
        User citizen = new User();
        citizen.setId(1L);
        citizen.setEmail("ada@example.com");
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(citizen));
        when(localGovernmentRepository.findById("lga-1")).thenReturn(Optional.of(umuahia));
        when(localGovernmentRepository.findById("lga-2")).thenReturn(Optional.of(aba));
        when(wardRepository.findById("ward-1")).thenReturn(Optional.of(ward));
        when(businessTypeRepository.findById(7L)).thenReturn(Optional.of(retail));
        when(businessRepository.save(any())).thenAnswer(call -> {
            BusinessRegistration saved = call.getArgument(0);
            saved.setId(99L);
            return saved;
        });
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private BusinessRegistrationRequest request() {
        return BusinessRegistrationRequest.builder()
                .businessNumber("BN-12345").businessName("Ada Stores").ownerName("Ada Obi")
                .address("12 Library Avenue").phone("08030000000").email("ada@example.com")
                .localGovernmentId("lga-1").wardId("ward-1").businessTypeId(7L)
                .description("Registering a new retail shop selling groceries").declarationAccepted(true)
                .build();
    }

    @Test
    void savesAndReturnsTheLocationAndCategory() {
        BusinessRegistrationResponse response = service.register(request());

        ArgumentCaptor<BusinessRegistration> saved = ArgumentCaptor.forClass(BusinessRegistration.class);
        verify(businessRepository).save(saved.capture());
        assertSame(umuahia, saved.getValue().getLocalGovernment());
        assertSame(ward, saved.getValue().getWard());
        assertSame(retail, saved.getValue().getBusinessType());

        assertEquals("lga-1", response.getLocalGovernmentId());
        assertEquals("Umuahia North", response.getLocalGovernmentName());
        assertEquals("ward-1", response.getWardId());
        assertEquals("Ibeku East I", response.getWardName());
        assertEquals(7L, response.getBusinessTypeId());
        assertEquals("Retail", response.getBusinessTypeName());
    }

    @Test
    void aWardFromAnotherLgaIsRefused() {
        BusinessRegistrationRequest request = request();
        request.setLocalGovernmentId("lga-2");

        ApiException error = assertThrows(ApiException.class, () -> service.register(request));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("The selected ward is not in Aba South", error.getMessage());
        verify(businessRepository, never()).save(any());
    }

    @Test
    void eachSelectionIsRequired() {
        BusinessRegistrationRequest noLga = request();
        noLga.setLocalGovernmentId(null);
        BusinessRegistrationRequest noWard = request();
        noWard.setWardId(" ");
        BusinessRegistrationRequest noCategory = request();
        noCategory.setBusinessTypeId(null);

        for (BusinessRegistrationRequest request : new BusinessRegistrationRequest[]{noLga, noWard, noCategory}) {
            ApiException error = assertThrows(ApiException.class, () -> service.register(request));
            assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        }
        verify(businessRepository, never()).save(any());
    }

    @Test
    void unknownSelectionsAreRefused() {
        BusinessRegistrationRequest unknownWard = request();
        unknownWard.setWardId("nope");
        BusinessRegistrationRequest unknownCategory = request();
        unknownCategory.setBusinessTypeId(404L);

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.register(unknownWard)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.register(unknownCategory)).getStatus());
    }

    @Test
    void anInactiveCategoryIsRefused() {
        retail.setActive(false);

        ApiException error = assertThrows(ApiException.class, () -> service.register(request()));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        verify(businessRepository, never()).save(any());
    }

    @Test
    void aDuplicateBusinessNumberIsAConflictNotAServerError() {
        when(businessRepository.findBybusinessNumber("BN-12345")).thenReturn(new BusinessRegistration());

        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.register(request())).getStatus());
    }
}
