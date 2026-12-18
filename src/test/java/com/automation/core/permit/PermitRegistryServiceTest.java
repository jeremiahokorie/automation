package com.automation.core.permit;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.permit.dto.response.PermitRecord;
import com.automation.core.permit.enums.PermitAction;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.model.PermitFlag;
import com.automation.core.permit.model.PermitHistory;
import com.automation.core.permit.repository.PermitFlagRepository;
import com.automation.core.permit.repository.PermitHistoryRepository;
import com.automation.core.permit.repository.PermitRecordRepository;
import com.automation.core.permit.service.PermitRegistryService;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.automation.core.tracking.model.ApplicationTracking;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PermitRegistryServiceTest {

    @Mock PermitRecordRepository recordRepository;
    @Mock PermitFlagRepository flagRepository;
    @Mock PermitHistoryRepository historyRepository;
    @Mock UserRepository userRepository;
    @Mock ApplicationNotificationService notificationService;
    @InjectMocks PermitRegistryService registry;

    private ApplicationTracking tracking;
    private final List<PermitFlag> flags = new ArrayList<>();
    private final List<PermitHistory> history = new ArrayList<>();

    @BeforeEach
    void setUp() {
        User owner = new User();
        owner.setEmail("owner@x.ng");
        tracking = ApplicationTracking.builder().id(7L).trackingReference("TRK-1").user(owner).serviceId("COMMERCE_BUSINESS")
                .applicationId(3L).currentStatus(ApplicationStatus.APPROVED).permitStatus(PermitStatus.ACTIVE).build();
        lenient().when(recordRepository.findIssued(eq("TRK-1"), anyCollection()))
                .thenAnswer(i -> List.<Object[]>of(new Object[]{tracking, "Green Farms Ltd", "owner@x.ng", LocalDateTime.of(2026, 1, 10, 9, 0)}));
        lenient().when(recordRepository.findIssued(eq("TRK-NONE"), anyCollection())).thenReturn(List.of());
        lenient().when(flagRepository.save(any())).thenAnswer(i -> {
            flags.add(i.getArgument(0));
            return i.getArgument(0);
        });
        lenient().when(flagRepository.findOpenByTrackingIds(anyCollection()))
                .thenAnswer(i -> flags.stream().filter(PermitFlag::isOpen).toList());
        lenient().when(historyRepository.save(any())).thenAnswer(i -> {
            history.add(0, i.getArgument(0));
            return i.getArgument(0);
        });
        lenient().when(historyRepository.findByTrackingIdOrderByPerformedAtDescIdDesc(7L)).thenAnswer(i -> history);

        User admin = new User();
        admin.setId(99L);
        admin.setEmail("sa@x.ng");
        admin.setFirstName("Sam");
        admin.setLastName("Admin");
        lenient().when(userRepository.findByEmail("sa@x.ng")).thenReturn(Optional.of(admin));
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("sa@x.ng", "p", "ROLE_SUPERADMIN"));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void flagAddsAnOpenFlagAndHistory() {
        PermitRecord record = registry.flag("TRK-1", "  Premises closed at inspection  ");

        assertEquals(1, record.flagCount());
        assertEquals("Premises closed at inspection", record.latestFlag().reason());
        assertEquals("Sam Admin", record.latestFlag().flaggedBy());
        assertEquals(99L, flags.get(0).getFlaggedById());
        assertEquals(PermitAction.FLAGGED, record.history().get(0).action());
        assertEquals("Green Farms Ltd", record.holderName());
        assertEquals("Business Registration", record.serviceName());
    }

    @Test
    void flagReasonMustBe10To500Characters() {
        for (String reason : new String[]{null, "", "   ", "too short", "x".repeat(501)}) {
            ApiException e = assertThrows(ApiException.class, () -> registry.flag("TRK-1", reason), String.valueOf(reason));
            assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        }
        assertNotNull(registry.flag("TRK-1", "x".repeat(500)));
        assertNotNull(registry.flag("TRK-1", "exactly 10"));
    }

    @Test
    void revokedPermitCannotBeFlaggedAndUnknownOneIsNotFound() {
        tracking.setPermitStatus(PermitStatus.REVOKED);
        ApiException revoked = assertThrows(ApiException.class, () -> registry.flag("TRK-1", "Premises closed at inspection"));
        assertEquals(HttpStatus.CONFLICT, revoked.getStatus());
        assertEquals("This permit has been revoked", revoked.getMessage());

        ApiException missing = assertThrows(ApiException.class, () -> registry.get("TRK-NONE"));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatus());
        assertEquals("Permit not found", missing.getMessage());
    }

    @Test
    void dismissClosesEveryOpenFlag() {
        ApiException none = assertThrows(ApiException.class, () -> registry.dismissFlags("TRK-1", "nothing to see"));
        assertEquals(HttpStatus.CONFLICT, none.getStatus());
        assertEquals("This permit has no open flags", none.getMessage());

        registry.flag("TRK-1", "Premises closed at inspection");
        registry.flag("TRK-1", "Owner name does not match records");
        PermitRecord record = registry.dismissFlags("TRK-1", "Checked; all in order");

        assertEquals(0, record.flagCount());
        assertNull(record.latestFlag());
        assertTrue(flags.stream().allMatch(f -> f.getDismissedAt() != null && "Sam Admin".equals(f.getDismissedBy())
                && "Checked; all in order".equals(f.getDismissReason()) && f.getResolvedByAction() == null));
        assertEquals(PermitAction.FLAG_DISMISSED, record.history().get(0).action());
    }

    @Test
    void suspendReinstateRevoke() {
        registry.flag("TRK-1", "Premises closed at inspection");

        PermitRecord suspended = registry.changeStatus("TRK-1", "SUSPENDED", "Unsafe premises");
        assertEquals(PermitStatus.SUSPENDED, suspended.status());
        assertEquals("Unsafe premises", suspended.statusReason());
        assertEquals("Sam Admin", suspended.statusChangedBy());
        assertNotNull(suspended.statusChangedAt());
        assertEquals(0, suspended.flagCount());
        assertEquals(PermitStatus.SUSPENDED, flags.get(0).getResolvedByAction());

        PermitRecord reinstated = registry.changeStatus("TRK-1", "active", null);
        assertEquals(PermitStatus.ACTIVE, reinstated.status());

        PermitRecord revoked = registry.changeStatus("TRK-1", "REVOKED", "Fraudulent documents");
        assertEquals(PermitStatus.REVOKED, revoked.status());

        assertEquals(List.of(PermitAction.REVOKED, PermitAction.REINSTATED, PermitAction.SUSPENDED, PermitAction.FLAGGED),
                revoked.history().stream().map(h -> h.action()).toList());

        ArgumentCaptor<PermitAction> emailed = ArgumentCaptor.forClass(PermitAction.class);
        verify(notificationService, times(3)).sendPermitEmail(eq("owner@x.ng"), eq("Green Farms Ltd"),
                eq("Business Registration"), eq("TRK-1"), emailed.capture(), any());
        assertEquals(List.of(PermitAction.SUSPENDED, PermitAction.REINSTATED, PermitAction.REVOKED), emailed.getAllValues());
        verify(notificationService).sendPermitEmail(any(), any(), any(), any(), eq(PermitAction.REVOKED), eq("Fraudulent documents"));
    }

    @Test
    void revocationIsFinal() {
        registry.changeStatus("TRK-1", "REVOKED", "Fraudulent documents");
        for (String status : new String[]{"ACTIVE", "SUSPENDED", "REVOKED"}) {
            ApiException e = assertThrows(ApiException.class, () -> registry.changeStatus("TRK-1", status, "Try again please"));
            assertEquals(HttpStatus.CONFLICT, e.getStatus(), status);
            assertEquals("This permit has been revoked and cannot be changed", e.getMessage());
        }
        assertThrows(ApiException.class, () -> registry.flag("TRK-1", "Premises closed at inspection"));
    }

    @Test
    void invalidChangesAreRefused() {
        assertEquals(HttpStatus.CONFLICT,
                assertThrows(ApiException.class, () -> registry.changeStatus("TRK-1", "ACTIVE", null)).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> registry.changeStatus("TRK-1", "EXPIRED", "x")).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ApiException.class, () -> registry.changeStatus("TRK-1", "SUSPENDED", " ")).getStatus());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ApiException.class, () -> registry.changeStatus("TRK-NONE", "SUSPENDED", "Unsafe premises")).getStatus());
        verifyNoInteractions(notificationService);
        assertEquals(PermitStatus.ACTIVE, tracking.getPermitStatus());
    }

    @Test
    void approvalRecordsAnIssuedActivePermit() {
        ApplicationTracking approved = ApplicationTracking.builder().id(8L).trackingReference("TRK-2").build();
        registry.recordIssued(approved);

        assertEquals(PermitStatus.ACTIVE, approved.getPermitStatus());
        assertEquals("Sam Admin", approved.getPermitStatusChangedBy());
        assertEquals(PermitAction.ISSUED, history.get(0).getAction());
        assertSame(approved, history.get(0).getTracking());
    }
}
