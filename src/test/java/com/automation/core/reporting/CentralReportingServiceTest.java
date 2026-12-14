package com.automation.core.reporting;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.provider.ReportProvider;
import com.automation.core.reporting.service.CentralReportingService;
import com.automation.core.reporting.service.ReportRenderer;
import com.automation.core.reporting.service.ReportingDispatcher;
import com.automation.util.enums.Status;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CentralReportingServiceTest {

    private final ReportProvider provider = mock(ReportProvider.class);
    private final UserRepository users = mock(UserRepository.class);
    private CentralReportingService reporting;

    @BeforeEach
    void setUp() {
        when(provider.getSource()).thenReturn(ReportSource.APPLICATIONS);
        when(provider.fetch(any(), any(), any())).thenReturn(table(3));
        reporting = new CentralReportingService(new ReportingDispatcher(List.of(provider)),
                new ReportRenderer(new ObjectMapper()), users);
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void applicantOnlySeesTheirOwnRecordsEvenWhenAskingForAnotherUser() {
        loginAs("ROLE_USER");
        User user = new User();
        user.setId(7L);
        when(users.findByEmail("u")).thenReturn(Optional.of(user));

        reporting.preview(request().userId(99L).build(), 0, 20);

        verify(provider).fetch(any(), eq(7L), any());
    }

    @Test
    void staffWithReportAccessSeeEveryoneOrOneChosenUser() {
        loginAs("REPORT_GEN");
        reporting.preview(request().build(), 0, 20);
        verify(provider).fetch(any(), isNull(), any());

        reporting.preview(request().userId(99L).build(), 0, 20);
        verify(provider).fetch(any(), eq(99L), any());
    }

    @Test
    void applicantCannotOpenStaffOnlyReports() {
        loginAs("ROLE_USER");
        when(provider.isStaffOnly()).thenReturn(true);
        assertThrows(AccessDeniedException.class, () -> reporting.export(request().build()));
        verify(provider, never()).fetch(any(), any(), any());
    }

    @Test
    void tooManyRowsIsAnErrorRatherThanAShortenedFile() {
        loginAs("ROLE_ADMIN");
        when(provider.fetch(any(), any(), any())).thenReturn(table(10_001));
        ApiException e = assertThrows(ApiException.class, () -> reporting.export(request().format(ExportFormat.PDF).build()));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatus());
    }

    @Test
    void badFiltersAreRejected() {
        loginAs("ROLE_ADMIN");
        ReportRequest reversed = request().startDate(LocalDate.of(2026, 2, 1)).endDate(LocalDate.of(2026, 1, 1)).build();
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> reporting.export(reversed)).getStatus());
        ReportRequest unknown = request().status("NOPE").build();
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> unknown.statusAs(Status.class)).getStatus());
    }

    private static ReportRequest.ReportRequestBuilder request() {
        return ReportRequest.builder().source(ReportSource.APPLICATIONS);
    }

    private static ReportTable table(long total) {
        return new ReportTable("Applications", List.of("Reference"), List.of(List.of("TRK-1")), total, Map.of());
    }

    private static void loginAs(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", authority));
    }
}
