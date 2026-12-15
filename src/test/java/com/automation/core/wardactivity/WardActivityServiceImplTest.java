package com.automation.core.wardactivity;

import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.core.wardactivity.dto.request.CreateActivityReportRequest;
import com.automation.core.wardactivity.dto.request.UpdateActivityReportRequest;
import com.automation.core.wardactivity.enums.ActivityStatus;
import com.automation.core.wardactivity.model.ActivityReport;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import com.automation.core.wardactivity.service.WardActivityServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WardActivityServiceImplTest {

    private static final Pageable PAGE = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "date"));
    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 31);

    private final Ward home = Ward.builder().id("W1").name("Home").build();
    private final Ward other = Ward.builder().id("W2").name("Other").build();

    @Mock
    private ActivityReportRepository reports;
    @Mock
    private UserRepository users;
    @Mock
    private WardRepository wards;
    @Mock
    private LocalGovernmentRepository localGovernments;
    @InjectMocks
    private WardActivityServiceImpl service;

    @Test
    void superAdminAndAdminReadEveryWard() {
        when(reports.searchAll(any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());
        for (String role : List.of("SUPERADMIN", "ADMIN")) {
            signIn(role, null);
            service.getReports("me@x.ng", null, ActivityStatus.NEEDS_ATTENTION, null, FROM, TO, PAGE);
            service.getReports("me@x.ng", "W2", null, null, null, null, PAGE);
        }
        verify(reports, times(2)).searchAll(null, ActivityStatus.NEEDS_ATTENTION, null, FROM, TO, PAGE);
        verify(reports, times(2)).searchAll("W2", null, null, null, null, PAGE);
        verify(reports, never()).searchByWard(any(), any(), any(), any(), any(), any());
    }

    @Test
    void wardLeaderAndRepresentativeOnlyGetTheirOwnWard() {
        when(reports.searchByWard(any(), any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of()));
        for (String role : List.of("WARD_LEADER", "REPRESENTATIVE")) {
            signIn(role, home);
            service.getReports("me@x.ng", "W2", ActivityStatus.NEEDS_ATTENTION, null, FROM, TO, PAGE);
        }
        verify(reports, times(2)).searchByWard("W1", ActivityStatus.NEEDS_ATTENTION, null, FROM, TO, PAGE);
        verify(reports, never()).searchAll(any(), any(), any(), any(), any(), any());
    }

    @Test
    void theWiderScopeWinsForSomeoneWithBothKindsOfRole() {
        signIn(null, "WARD_LEADER", "ADMIN");
        when(reports.searchAll(any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());
        service.getReports("me@x.ng", "W2", null, null, null, null, PAGE);
        verify(reports).searchAll("W2", null, null, null, null, PAGE);
    }

    @Test
    void ownWardUsersCannotReadOrUpdateAnotherWardsReport() {
        signIn("WARD_LEADER", home);
        when(reports.findById(7L)).thenReturn(Optional.of(report(other)));
        UpdateActivityReportRequest update = new UpdateActivityReportRequest();
        update.setStatus(ActivityStatus.NEEDS_ATTENTION);

        assertThrows(AccessDeniedException.class, () -> service.getReportById(7L, "me@x.ng"));
        assertThrows(AccessDeniedException.class, () -> service.updateReport(7L, update, "me@x.ng"));
        verify(reports, never()).save(any());
    }

    @Test
    void ownWardUsersCanUpdateTheirOwnWardsReport() {
        signIn("REPRESENTATIVE", home);
        ActivityReport report = report(home);
        when(reports.findById(7L)).thenReturn(Optional.of(report));
        when(reports.save(any())).thenAnswer(call -> call.getArgument(0));
        UpdateActivityReportRequest update = new UpdateActivityReportRequest();
        update.setTitle("New title");

        assertEquals("New title", service.updateReport(7L, update, "me@x.ng").getTitle());
    }

    @Test
    void adminsMayOnlyChangeTheStatus() {
        signIn("ADMIN", null);
        when(reports.findById(7L)).thenReturn(Optional.of(report(other)));
        UpdateActivityReportRequest update = new UpdateActivityReportRequest();
        update.setTitle("New title");

        assertThrows(AccessDeniedException.class, () -> service.updateReport(7L, update, "me@x.ng"));
    }

    @Test
    void summaryIsCountedForTheLeadersWardOnly() {
        signIn("WARD_LEADER", home);
        List<Object[]> perWard = new ArrayList<>();
        perWard.add(new Object[]{"W1", "Home", 3L});
        when(reports.countByWardIdAndDateGreaterThanEqual(eq("W1"), any())).thenReturn(2L, 3L);
        when(reports.countReportsPerWardForWard("W1")).thenReturn(perWard);
        when(reports.countNeedsAttentionPerWardForWard(ActivityStatus.NEEDS_ATTENTION, "W1")).thenReturn(List.of());

        Map<String, Object> summary = service.getDashboardSummary("me@x.ng");

        assertEquals(2L, summary.get("totalThisWeek"));
        assertEquals(3L, summary.get("totalThisMonth"));
        assertSame(perWard, summary.get("reportsPerWard"));
        assertEquals(List.of(), summary.get("needsAttentionPerWard"));
        verify(reports, never()).countByDateGreaterThanEqual(any());
        verify(reports, never()).countReportsPerWard();
        verify(reports, never()).countNeedsAttentionPerWard(any());
    }

    @Test
    void plainUsersAreRefusedEverywhere() {
        signIn("USER", home);

        assertThrows(AccessDeniedException.class, () -> service.getReports("me@x.ng", null, null, null, null, null, PAGE));
        assertThrows(AccessDeniedException.class, () -> service.getReportById(7L, "me@x.ng"));
        assertThrows(AccessDeniedException.class, () -> service.updateReport(7L, new UpdateActivityReportRequest(), "me@x.ng"));
        assertThrows(AccessDeniedException.class, () -> service.createReport(new CreateActivityReportRequest(), "me@x.ng"));
        assertThrows(AccessDeniedException.class, () -> service.getDashboardSummary("me@x.ng"));
        verifyNoInteractions(reports);
    }

    @Test
    void aWardLeaderWithoutAWardIsRefused() {
        signIn("WARD_LEADER", null);

        assertThrows(AccessDeniedException.class, () -> service.getReports("me@x.ng", null, null, null, null, null, PAGE));
        assertThrows(AccessDeniedException.class, () -> service.getDashboardSummary("me@x.ng"));
        assertThrows(AccessDeniedException.class, () -> service.createReport(new CreateActivityReportRequest(), "me@x.ng"));
        verify(reports, never()).searchByWard(any(), any(), any(), any(), any(), any());
    }

    @Test
    void anAddressMatchingAWardGivesNoAccess() {
        User leader = signIn("WARD_LEADER", null);
        leader.setAddress("W2");

        assertThrows(AccessDeniedException.class, () -> service.getReports("me@x.ng", null, null, null, null, null, PAGE));
        verifyNoInteractions(wards, reports);
    }

    @Test
    void aReportWhoseAuthorWasDeletedStillLists() {
        signIn("ADMIN", null);
        User missing = mock(User.class);
        when(missing.getId()).thenThrow(new jakarta.persistence.EntityNotFoundException("Unable to find User with id 15"));
        ActivityReport orphan = ActivityReport.builder().id(8L).ward(home).submittedBy(missing).title("Old").build();
        when(reports.searchAll(any(), any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(orphan)));

        var page = service.getReports("me@x.ng", null, null, null, null, null, PAGE);

        assertEquals("Deleted user", page.getContent().get(0).getSubmittedByName());
    }

    @Test
    void reportsAreAlwaysCreatedInTheCreatorsWard() {
        signIn("ADMIN", home);
        when(reports.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals("W1", service.createReport(new CreateActivityReportRequest(), "me@x.ng").getWardId());
    }

    private User signIn(String role, Ward ward) {
        return signIn(ward, role);
    }

    private User signIn(Ward ward, String... roles) {
        User user = new User();
        user.setId(1L);
        user.setEmail("me@x.ng");
        user.setFirstName("Me");
        user.setWard(ward);
        user.setRoles(Arrays.stream(roles).map(value -> Role.builder().value(value).build()).toList());
        when(users.findByEmail("me@x.ng")).thenReturn(Optional.of(user));
        return user;
    }

    private static ActivityReport report(Ward ward) {
        User author = new User();
        author.setId(2L);
        return ActivityReport.builder().id(7L).ward(ward).submittedBy(author).title("Old").build();
    }
}
