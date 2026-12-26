package com.automation.core.transport;

import com.automation.core.declaration.model.ApplicationDeclaration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.inspection.repository.InspectionRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.service.LocationResolver;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import com.automation.core.payment.enums.PaymentStatus;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.transport.dto.request.VehicleLicenceRenewalRequest;
import com.automation.core.transport.dto.request.VehicleLicenceRequest;
import com.automation.core.transport.dto.response.VehicleLicenceResponse;
import com.automation.core.transport.enums.VehicleCategory;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.transport.model.TransportDocument;
import com.automation.core.transport.repository.CommercialVehicleLicenceRepository;
import com.automation.core.transport.repository.TransportDocumentRepository;
import com.automation.core.transport.service.serviceImpl.TransportDocumentService;
import com.automation.core.transport.service.serviceImpl.VehicleLicenceServiceImpl;
import com.automation.util.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VehicleLicenceServiceTest {

    static final String DESCRIPTION = "Licence for my Toyota Hiace bus on the Aba to Umuahia route";

    CommercialVehicleLicenceRepository licences = mock(CommercialVehicleLicenceRepository.class);
    TransportDocumentRepository documentRows = mock(TransportDocumentRepository.class);
    InspectionRepository inspections = mock(InspectionRepository.class);
    ApplicationWorkflowService workflow = mock(ApplicationWorkflowService.class);
    LocationResolver locations = mock(LocationResolver.class);
    UserRepository users = mock(UserRepository.class);
    VehicleLicenceServiceImpl service = new VehicleLicenceServiceImpl(licences, new TransportDocumentService(documentRows),
            inspections, workflow, locations, users);

    User citizen = user(1L, "citizen@x.ng");
    User other = user(2L, "other@x.ng");
    ApplicationPaymentInfo payment = new ApplicationPaymentInfo("TRK-1", ServiceType.TRANSPORT_VEHICLE_LICENCE,
            new BigDecimal("15000"), "NGN", PaymentStatus.UNPAID);

    @BeforeEach
    void setUp() {
        signIn("citizen@x.ng", "ROLE_USER", "TRN_R", "TRN_W");
        when(users.findByEmail("citizen@x.ng")).thenReturn(Optional.of(citizen));
        when(users.findByEmail("other@x.ng")).thenReturn(Optional.of(other));
        when(locations.require("lga-1", "ward-1", "the vehicle")).thenReturn(new LocationResolver.Location(
                LocalGovernment.builder().id("lga-1").name("Aba North").build(), Ward.builder().id("ward-1").name("Ward 3").build()));
        when(licences.save(any())).thenAnswer(call -> {
            CommercialVehicleLicence l = call.getArgument(0);
            if (l.getId() == null) l.setId(42L);
            return l;
        });
        when(inspections.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(any())).thenReturn(Optional.empty());
        when(workflow.open(any(), any(), any(), any(), any(), any())).thenReturn(payment);
        when(documentRows.findInfo(any())).thenReturn(List.of());
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // --- apply ---

    @Test
    void applyingSavesTheVehicleAndItsDocumentsAndOpensTheApplication() {
        VehicleLicenceResponse response = service.apply(request(), allDocuments());

        ArgumentCaptor<CommercialVehicleLicence> saved = ArgumentCaptor.forClass(CommercialVehicleLicence.class);
        verify(licences).save(saved.capture());
        CommercialVehicleLicence licence = saved.getValue();
        assertEquals("ABC123XY", licence.getPlateNumber(), "plate in upper case without spaces");
        assertEquals(Status.PENDING, licence.getStatus());
        assertFalse(licence.getIsPayed());
        assertSame(citizen, licence.getCreatedBy());
        assertEquals("Aba North", licence.getLocalGovernment().getName());
        verify(documentRows, times(6)).save(any(TransportDocument.class));

        ArgumentCaptor<Inspection> inspection = ArgumentCaptor.forClass(Inspection.class);
        ArgumentCaptor<ApplicationDeclaration> declaration = ArgumentCaptor.forClass(ApplicationDeclaration.class);
        verify(workflow).open(eq(ServiceType.TRANSPORT_VEHICLE_LICENCE), eq(42L), eq(citizen), inspection.capture(),
                eq("owner@x.ng"), declaration.capture());
        assertSame(licence, inspection.getValue().getCommercialVehicleLicence());
        assertEquals("BUS", inspection.getValue().getApplicationType());
        assertEquals("Chidi Okafor", inspection.getValue().getApplicantName());
        assertEquals(DESCRIPTION, declaration.getValue().getDescription());

        assertEquals(42L, response.getId());
        assertSame(payment, response.getPayment());
        assertEquals(7, response.getDocuments().size());
    }

    @Test
    void theDeclarationIsCheckedBeforeAnythingElse() {
        VehicleLicenceRequest request = request();
        request.setDeclarationAccepted(false);
        ApiException e = assertThrows(ApiException.class, () -> service.apply(request, allDocuments()));
        assertEquals("Confirm the declaration and indemnity before you submit", e.getMessage());
        verifyNoInteractions(licences, documentRows, workflow);
    }

    @Test
    void aMissingRequiredDocumentIsRefusedBeforeAnythingIsSaved() {
        Map<String, MultipartFile> files = allDocuments();
        files.remove("insuranceCertificate");
        files.remove("passportPhoto");
        ApiException e = assertThrows(ApiException.class, () -> service.apply(request(), files));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("Upload the insurance certificate, owner's passport photograph.", e.getMessage());
        verify(licences, never()).save(any());
        verifyNoInteractions(workflow);
    }

    @Test
    void anUnknownOrWrongTypeOfFileIsRefused() {
        Map<String, MultipartFile> unknown = allDocuments();
        unknown.put("driversLicence", pdf("driversLicence"));
        assertTrue(assertThrows(ApiException.class, () -> service.apply(request(), unknown)).getMessage()
                .startsWith("'driversLicence' is not a vehicle licence document"));

        Map<String, MultipartFile> text = allDocuments();
        text.put("proofOfOwnership", new MockMultipartFile("proofOfOwnership", "a.txt", "application/pdf", "hello".getBytes()));
        assertEquals("Proof of ownership must be a PDF, JPG or PNG file.",
                assertThrows(ApiException.class, () -> service.apply(request(), text)).getMessage());
        verify(licences, never()).save(any());
    }

    @Test
    void requiredFieldsAndRangesAreChecked() {
        VehicleLicenceRequest noPlate = request();
        noPlate.setPlateNumber("  ");
        assertEquals("Enter the plate number", assertThrows(ApiException.class, () -> service.apply(noPlate, allDocuments())).getMessage());

        VehicleLicenceRequest noCategory = request();
        noCategory.setVehicleCategory(null);
        assertEquals("Choose the vehicle category", assertThrows(ApiException.class, () -> service.apply(noCategory, allDocuments())).getMessage());

        VehicleLicenceRequest oldYear = request();
        oldYear.setYearOfManufacture(1900);
        assertTrue(assertThrows(ApiException.class, () -> service.apply(oldYear, allDocuments())).getMessage()
                .startsWith("Enter the year of manufacture"));

        VehicleLicenceRequest seats = request();
        seats.setSeatingCapacity(0);
        assertEquals("The seating capacity must be between 1 and 100",
                assertThrows(ApiException.class, () -> service.apply(seats, allDocuments())).getMessage());
        verify(licences, never()).save(any());
    }

    @Test
    void aPlateAlreadyOnRecordCannotBeAppliedForAgain() {
        CommercialVehicleLicence approved = licence(Status.APPROVED, citizen);
        approved.setLicenceNumber("MOT-CVL-000007");
        when(licences.findByPlateNumber("ABC123XY")).thenReturn(Optional.of(approved));
        ApiException mine = assertThrows(ApiException.class, () -> service.apply(request(), allDocuments()));
        assertEquals(HttpStatus.CONFLICT, mine.getStatus());
        assertEquals("This vehicle is already licensed (MOT-CVL-000007). Renew the licence instead", mine.getMessage());

        when(licences.findByPlateNumber("ABC123XY")).thenReturn(Optional.of(licence(Status.PENDING, other)));
        assertEquals("This plate number is already registered. Contact the Ministry of Transportation if it is yours",
                assertThrows(ApiException.class, () -> service.apply(request(), allDocuments())).getMessage());

        when(licences.findByPlateNumber("ABC123XY")).thenReturn(Optional.of(licence(Status.REJECTED, other)));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.apply(request(), allDocuments())).getStatus());
        verify(licences, never()).save(any());
        verifyNoInteractions(workflow);
    }

    @Test
    void theApplicantMayApplyAgainAfterARejectionOnTheSameRecord() {
        CommercialVehicleLicence rejected = licence(Status.REJECTED, citizen);
        rejected.setComment("Insurance expired");
        when(licences.findByPlateNumber("ABC123XY")).thenReturn(Optional.of(rejected));

        service.apply(request(), allDocuments());

        assertEquals(Status.PENDING, rejected.getStatus());
        assertNull(rejected.getComment());
        assertNull(rejected.getRejectionDate());
        verify(workflow).open(eq(ServiceType.TRANSPORT_VEHICLE_LICENCE), eq(7L), eq(citizen), any(), any(), any());
    }

    // --- renew ---

    @Test
    void renewingAnApprovedLicenceNeedsNewInsuranceAndRoadworthinessAndOpensARenewal() {
        CommercialVehicleLicence licence = licence(Status.APPROVED, citizen);
        licence.setIsPayed(true);
        Inspection inspection = new Inspection();
        when(licences.findById(7L)).thenReturn(Optional.of(licence));
        when(inspections.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(7L)).thenReturn(Optional.of(inspection));

        Map<String, MultipartFile> onlyInsurance = new HashMap<>(Map.of("insuranceCertificate", pdf("insuranceCertificate")));
        assertEquals("Upload the roadworthiness certificate.",
                assertThrows(ApiException.class, () -> service.renew(7L, renewal(), onlyInsurance)).getMessage());
        assertEquals(Status.APPROVED, licence.getStatus());

        Map<String, MultipartFile> files = new HashMap<>(onlyInsurance);
        files.put("roadworthinessCertificate", pdf("roadworthinessCertificate"));
        VehicleLicenceRenewalRequest request = renewal();
        request.setRoute("Aba - Owerri");
        service.renew(7L, request, files);

        assertEquals(Status.PENDING, licence.getStatus());
        assertFalse(licence.getIsPayed());
        assertNotNull(licence.getRenewedAt());
        assertEquals("Aba - Owerri", licence.getRoute());
        assertEquals("Park A", licence.getMotorPark(), "a blank field keeps the stored value");
        verify(documentRows, times(2)).save(any(TransportDocument.class));
        verify(workflow).open(eq(ServiceType.TRANSPORT_VEHICLE_LICENCE_RENEWAL), eq(7L), eq(citizen), same(inspection), any(), any());
    }

    @Test
    void onlyTheOwnerMayRenewAndOnlyAnApprovedLicence() {
        when(licences.findById(7L)).thenReturn(Optional.of(licence(Status.APPROVED, other)));
        assertThrows(AccessDeniedException.class, () -> service.renew(7L, renewal(), renewalDocuments()));

        when(licences.findById(7L)).thenReturn(Optional.of(licence(Status.PENDING, citizen)));
        ApiException e = assertThrows(ApiException.class, () -> service.renew(7L, renewal(), renewalDocuments()));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("Only an approved licence can be renewed", e.getMessage());

        when(licences.findById(8L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.renew(8L, renewal(), renewalDocuments())).getStatus());
        verifyNoInteractions(workflow);
    }

    // --- viewing and deciding ---

    @Test
    void aCitizenSeesOnlyTheirOwnLicenceAndItsDocuments() {
        when(licences.findById(7L)).thenReturn(Optional.of(licence(Status.PENDING, other)));
        assertThrows(AccessDeniedException.class, () -> service.get(7L));
        assertThrows(AccessDeniedException.class, () -> service.document(7L, "passportPhoto"));
        assertThrows(AccessDeniedException.class, () -> service.licence(7L));
        verifyNoInteractions(documentRows);

        signIn("other@x.ng", "ROLE_STAFF", "INSP_R");
        assertEquals(7L, service.get(7L).getId());
    }

    @Test
    void anApprovedLicencePastItsExpiryIsMarkedExpired() {
        CommercialVehicleLicence licence = licence(Status.APPROVED, citizen);
        licence.setExpiresAt(LocalDateTime.now().minusDays(1));
        when(licences.findById(7L)).thenReturn(Optional.of(licence));
        assertTrue(service.get(7L).getExpired());

        licence.setExpiresAt(LocalDateTime.now().plusMonths(3));
        assertFalse(service.get(7L).getExpired());
    }

    @Test
    void decisionsGoThroughTheWorkflowAndRejectingNeedsAReason() {
        signIn("officer@x.ng", "ROLE_STAFF", "INSP_W", "TRN_A");
        Inspection inspection = new Inspection();
        when(licences.findById(7L)).thenReturn(Optional.of(licence(Status.PENDING, citizen)));
        when(inspections.findFirstByCommercialVehicleLicenceIdOrderByIdDesc(7L)).thenReturn(Optional.of(inspection));

        service.review(7L, "Papers checked");
        verify(workflow).changeStatus(inspection, Status.REVIEWED, "officer@x.ng", "Papers checked");

        assertEquals("Give the reason for rejecting", assertThrows(ApiException.class, () -> service.reject(7L, " ")).getMessage());
        service.reject(7L, "Insurance expired");
        verify(workflow).changeStatus(inspection, Status.REJECTED, "officer@x.ng", "Insurance expired");

        assertThrows(AccessDeniedException.class, () -> service.approve(7L, "ok"));
        verify(workflow, never()).changeStatus(any(), eq(Status.APPROVED), any(), any());

        signIn("sa@x.ng", "ROLE_SUPERADMIN");
        service.approve(7L, "Approved");
        verify(workflow).changeStatus(inspection, Status.APPROVED, "sa@x.ng", "Approved");
    }

    // --- fixtures ---

    private static VehicleLicenceRequest request() {
        return VehicleLicenceRequest.builder()
                .ownerName("Chidi Okafor").ownerPhone("08031234567").ownerEmail("owner@x.ng").ownerAddress("4 Market Road, Aba")
                .localGovernmentId("lga-1").wardId("ward-1")
                .vehicleCategory(VehicleCategory.BUS).plateNumber(" abc 123 xy ").chassisNumber("jtfss22p0g0123456")
                .engineNumber("2tr1234567").make("Toyota").model("Hiace").yearOfManufacture(2016).seatingCapacity(14)
                .route("Aba - Umuahia").motorPark("Park A").unionName("NURTW")
                .description(DESCRIPTION).declarationAccepted(true)
                .build();
    }

    private static VehicleLicenceRenewalRequest renewal() {
        return VehicleLicenceRenewalRequest.builder().description(DESCRIPTION).declarationAccepted(true).build();
    }

    private static Map<String, MultipartFile> allDocuments() {
        Map<String, MultipartFile> files = new HashMap<>();
        for (String name : List.of("vehicleRegistration", "proofOfOwnership", "insuranceCertificate",
                "roadworthinessCertificate", "ownerIdentification", "passportPhoto")) {
            files.put(name, pdf(name));
        }
        return files;
    }

    private static Map<String, MultipartFile> renewalDocuments() {
        return new HashMap<>(Map.of("insuranceCertificate", pdf("insuranceCertificate"),
                "roadworthinessCertificate", pdf("roadworthinessCertificate")));
    }

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile(name, name + ".pdf", "application/pdf", "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII));
    }

    private static CommercialVehicleLicence licence(Status status, User owner) {
        return CommercialVehicleLicence.builder().id(7L).status(status).createdBy(owner).ownerName("Chidi Okafor")
                .plateNumber("ABC123XY").vehicleCategory(VehicleCategory.BUS).motorPark("Park A")
                .rejectionDate(status == Status.REJECTED ? java.time.LocalDate.now() : null).build();
    }

    private static User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        return user;
    }

    private static void signIn(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, "p", authorities));
    }
}
