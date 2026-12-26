package com.automation.core.lga;

import com.automation.core.education.dto.request.LessonCentreRegistrationRequest;
import com.automation.core.education.dto.request.SchoolRegistrationRequest;
import com.automation.core.education.dto.response.EducationRegistrationResponse;
import com.automation.core.education.model.LessonCentre;
import com.automation.core.education.model.SchoolRegistration;
import com.automation.core.education.repository.LessonCentreRegistrationRepository;
import com.automation.core.education.repository.SchoolRegistrationRepository;
import com.automation.core.education.service.EducationServiceImpl;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.health.dto.request.HealthFacilityRegistrationRequest;
import com.automation.core.health.dto.request.ResearchEthicalApprovalRequest;
import com.automation.core.health.dto.response.HealthRegistrationResponse;
import com.automation.core.health.model.HealthFacility;
import com.automation.core.health.model.ResearchEthicalApproval;
import com.automation.core.health.repository.HealthFacilityRegistrationRepository;
import com.automation.core.health.repository.ResearchEthicalApprovalRepository;
import com.automation.core.health.service.HealthServiceImpl;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.core.lga.service.LocationResolver;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Schools, lesson centres and health facilities record their local government and ward; research may. */
class ApplicationLocationTest {

    private final LocalGovernment umuahiaNorth = LocalGovernment.builder().id("lga-1").name("Umuahia North").build();
    private final LocalGovernment abaSouth = LocalGovernment.builder().id("lga-2").name("Aba South").build();
    private final Ward ibekuEast = Ward.builder().id("ward-1").name("Ibeku East I").localGovernment(umuahiaNorth).build();

    private final LocalGovernmentRepository lgas = mock(LocalGovernmentRepository.class);
    private final WardRepository wards = mock(WardRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationWorkflowService workflow = mock(ApplicationWorkflowService.class);
    private final SchoolRegistrationRepository schools = mock(SchoolRegistrationRepository.class);
    private final LessonCentreRegistrationRepository centres = mock(LessonCentreRegistrationRepository.class);
    private final HealthFacilityRegistrationRepository facilities = mock(HealthFacilityRegistrationRepository.class);
    private final ResearchEthicalApprovalRepository research = mock(ResearchEthicalApprovalRepository.class);

    private final LocationResolver resolver = new LocationResolver(lgas, wards);
    private final EducationServiceImpl education = new EducationServiceImpl(schools, centres, users,
            mock(InspectionRepository.class), workflow, resolver);
    private final HealthServiceImpl health = new HealthServiceImpl(facilities, research, users,
            mock(InspectionRepository.class), workflow, resolver);

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("c@x.ng", null));
        when(users.findByEmail("c@x.ng")).thenReturn(Optional.of(new User()));
        when(lgas.findById("lga-1")).thenReturn(Optional.of(umuahiaNorth));
        when(lgas.findById("lga-2")).thenReturn(Optional.of(abaSouth));
        when(wards.findById("ward-1")).thenReturn(Optional.of(ibekuEast));
        when(schools.save(any())).thenAnswer(i -> i.getArgument(0));
        when(centres.save(any())).thenAnswer(i -> i.getArgument(0));
        when(facilities.save(any())).thenAnswer(i -> i.getArgument(0));
        when(research.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static SchoolRegistrationRequest school(String lgaId, String wardId) {
        SchoolRegistrationRequest request = new SchoolRegistrationRequest();
        request.setSchoolName("Hill School");
        request.setSchoolType("Primary");
        request.setAddress("1 Hill Road");
        request.setPhone("0801");
        request.setEmail("s@x.ng");
        request.setOwnerName("Ada");
        request.setLocalGovernmentId(lgaId);
        request.setWardId(wardId);
        request.setDescription("Registering a new primary school in the ward");
        request.setDeclarationAccepted(true);
        return request;
    }

    private static void assertBadRequest(String message, Runnable call) {
        ApiException error = assertThrows(ApiException.class, call::run);
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals(message, error.getMessage());
    }

    @Test
    void schoolSavesAndReturnsItsLocation() {
        EducationRegistrationResponse response = education.registerSchool(school("lga-1", "ward-1"));

        assertEquals("lga-1", response.getLocalGovernmentId());
        assertEquals("Umuahia North", response.getLocalGovernmentName());
        assertEquals("ward-1", response.getWardId());
        assertEquals("Ibeku East I", response.getWardName());
        verify(schools).save(argThat(saved -> saved.getWard() == ibekuEast && saved.getLocalGovernment() == umuahiaNorth));
    }

    @Test
    void schoolLocationErrorsAre400sNotSystemErrors() {
        assertBadRequest("Select the local government area of the school", () -> education.registerSchool(school(null, "ward-1")));
        assertBadRequest("Select the ward of the school", () -> education.registerSchool(school("lga-1", " ")));
        assertBadRequest("The selected ward is not in Aba South", () -> education.registerSchool(school("lga-2", "ward-1")));
        assertBadRequest("The selected ward does not exist", () -> education.registerSchool(school("lga-1", "nope")));
        assertBadRequest("The selected local government area does not exist", () -> education.registerSchool(school("nope", "ward-1")));
        verify(schools, never()).save(any());
        verify(workflow, never()).open(any(), any(), any(), any(), anyString(), any());
    }

    @Test
    void applicationsNeedADescriptionAndTheDeclaration() {
        SchoolRegistrationRequest noDescription = school("lga-1", "ward-1");
        noDescription.setDescription("  ");
        assertBadRequest("Describe what you are applying for", () -> education.registerSchool(noDescription));

        SchoolRegistrationRequest notConfirmed = school("lga-1", "ward-1");
        notConfirmed.setDeclarationAccepted(null);
        assertBadRequest("Confirm the declaration and indemnity before you submit", () -> education.registerSchool(notConfirmed));

        verify(schools, never()).save(any());
        verify(workflow, never()).open(any(), any(), any(), any(), anyString(), any());
    }

    @Test
    void theDescriptionReachesTheWorkflow() {
        education.registerSchool(school("lga-1", "ward-1"));
        verify(workflow).open(any(), any(), any(), any(), anyString(), argThat(declaration ->
                declaration.getDescription().equals("Registering a new primary school in the ward")
                        && declaration.getAcceptedAt() != null && declaration.getVersion() != null));
    }

    @Test
    void lessonCentreNeedsALocation() {
        LessonCentreRegistrationRequest request = new LessonCentreRegistrationRequest();
        request.setCentreName("Bright Lessons");
        request.setDescription("Registering a lesson centre for secondary school pupils");
        request.setDeclarationAccepted(true);
        assertBadRequest("Select the local government area of the lesson centre", () -> education.registerLessonCentre(request));

        request.setLocalGovernmentId("lga-1");
        request.setWardId("ward-1");
        assertEquals("Ibeku East I", education.registerLessonCentre(request).getWardName());
    }

    @Test
    void healthFacilityNeedsALocation() {
        HealthFacilityRegistrationRequest request = new HealthFacilityRegistrationRequest();
        request.setFacilityName("Hope Clinic");
        request.setDescription("Registering a new primary health clinic");
        request.setDeclarationAccepted(true);
        request.setLocalGovernmentId("lga-1");
        assertBadRequest("Select the ward of the facility", () -> health.registerFacility(request));

        request.setWardId("ward-1");
        HealthRegistrationResponse response = health.registerFacility(request);
        assertEquals("Umuahia North", response.getLocalGovernmentName());
        assertEquals("Ibeku East I", response.getWardName());
    }

    @Test
    void researchLocationIsOptionalButMustBeComplete() {
        ResearchEthicalApprovalRequest request = new ResearchEthicalApprovalRequest();
        request.setProjectTitle("Malaria study");
        request.setDescription("Ethical approval for a study of malaria in children");
        request.setDeclarationAccepted(true);
        HealthRegistrationResponse none = health.registerResearch(request);
        assertNull(none.getLocalGovernmentId());
        assertNull(none.getWardName());

        request.setLocalGovernmentId("lga-1");
        assertBadRequest("Select the ward of the research site", () -> health.registerResearch(request));

        request.setWardId("ward-1");
        assertEquals("Ibeku East I", health.registerResearch(request).getWardName());
    }

    @Test
    void applicationsFromBeforeTheChangeListWithoutALocation() {
        SchoolRegistration old = SchoolRegistration.builder().id(1L).schoolName("Old School").status(Status.APPROVED).build();
        HealthFacility oldFacility = HealthFacility.builder().id(2L).facilityName("Old Clinic").status(Status.APPROVED).build();
        when(schools.findByCreatedBy(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(old)));
        when(facilities.findByCreatedBy(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(oldFacility)));

        Page<EducationRegistrationResponse> schoolPage = education.getSchools(0, 10, "id", "desc", null);
        Page<HealthRegistrationResponse> facilityPage = health.getFacilities(0, 10, "id", "desc", null);

        assertNull(schoolPage.getContent().get(0).getLocalGovernmentName());
        assertNull(facilityPage.getContent().get(0).getWardName());
    }

    @Test
    void listsIncludeTheLocation() {
        LessonCentre centre = LessonCentre.builder().id(3L).centreName("C").status(Status.PENDING)
                .localGovernment(umuahiaNorth).ward(ibekuEast).build();
        ResearchEthicalApproval study = ResearchEthicalApproval.builder().id(4L).projectTitle("S").status(Status.PENDING)
                .localGovernment(umuahiaNorth).ward(ibekuEast).build();
        when(centres.findByCreatedBy(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(centre)));
        when(research.findByCreatedBy(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(study)));

        assertEquals("Umuahia North", education.getLessonCentres(0, 10, "id", "desc", null).getContent().get(0).getLocalGovernmentName());
        assertEquals("ward-1", health.getResearchApplications(0, 10, "id", "desc", null).getContent().get(0).getWardId());
    }
}
