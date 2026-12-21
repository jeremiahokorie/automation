package com.automation.core.inspection;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.basepa.service.EnvironmentServiceImpl.EnvironmentServiceImpl;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.commerce.service.serviceImpl.BusinessRegistrationServiceImpl;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The old business and environment permit downloads hand over to the tracking permit rules. */
@ExtendWith(MockitoExtension.class)
class LegacyPermitDownloadTest {

    @Mock ApplicationWorkflowService workflow;
    @Mock UserRepository users;
    @Mock BusinessRepository businesses;
    @Mock EnvironmentRepository environments;
    @InjectMocks BusinessRegistrationServiceImpl businessService;
    @InjectMocks EnvironmentServiceImpl environmentService;

    private User owner;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setId(1L);
        owner.setEmail("c1@x.ng");
        signIn("c1@x.ng");
        lenient().when(users.findByEmail("c1@x.ng")).thenReturn(Optional.of(owner));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void businessPermitGoesThroughTheTrackingRules() {
        when(businesses.findBybusinessNumber("BUS-1")).thenReturn(business(Status.APPROVED, "/uploads/p.pdf"));
        ByteArrayResource pdf = new ByteArrayResource(new byte[]{1});
        when(workflow.getLatestPermit(ServiceType.COMMERCE_BUSINESS, ServiceType.COMMERCE_BUSINESS_RENEWAL, 9L, "/uploads/p.pdf", owner))
                .thenReturn(pdf);

        assertSame(pdf, businessService.getPermit("BUS-1"));
    }

    @Test
    void unapprovedBusinessOffersNoStoredFile() {
        when(businesses.findBybusinessNumber("BUS-1")).thenReturn(business(Status.UNDER_REVIEW, "/uploads/p.pdf"));
        businessService.getPermit("BUS-1");
        verify(workflow).getLatestPermit(any(), any(), eq(9L), isNull(), eq(owner));
    }

    @Test
    void environmentPermitGoesThroughTheTrackingRules() {
        EnvironmentApplication application = new EnvironmentApplication();
        application.setId(3L);
        application.setCreatedBy(owner);
        application.setStatus(Status.APPROVED);
        application.setPermitUrl("/uploads/env.pdf");
        when(environments.findById(3L)).thenReturn(Optional.of(application));

        environmentService.getPermit(3L);

        verify(workflow).getLatestPermit(ServiceType.BASEPA_ENV, ServiceType.BASEPA_ENV_RENEWAL, 3L, "/uploads/env.pdf", owner);
    }

    @Test
    void someoneElsesPermitIsRefusedBeforeLookingItUp() {
        User other = new User();
        other.setId(2L);
        BusinessRegistration registration = business(Status.APPROVED, "/uploads/p.pdf");
        registration.setCreatedBy(other);
        when(businesses.findBybusinessNumber("BUS-1")).thenReturn(registration);

        assertThrows(AccessDeniedException.class, () -> businessService.getPermit("BUS-1"));
        verifyNoInteractions(workflow);
    }

    private BusinessRegistration business(Status status, String permitUrl) {
        BusinessRegistration registration = new BusinessRegistration();
        registration.setId(9L);
        registration.setCreatedBy(owner);
        registration.setStatus(status);
        registration.setPermitUrl(permitUrl);
        return registration;
    }

    private static void signIn(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authorities));
    }
}
