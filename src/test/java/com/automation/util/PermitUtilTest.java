package com.automation.util;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.model.BusinessType;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.util.enums.PermitType;
import com.itextpdf.text.pdf.PdfReader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PermitUtilTest {

    private static final LocalDate ISSUED = LocalDate.of(2026, 12, 16);

    private BusinessRegistration business() {
        BusinessRegistration business = new BusinessRegistration();
        business.setBusinessName("Ada Stores");
        business.setBusinessNumber("BN-12345");
        business.setOwnerName("Ada Obi");
        business.setAddress("12 Library Avenue");
        return business;
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument document = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
        }
    }

    @Test
    void thePermitShowsCategoryLgaAndWard() throws Exception {
        BusinessRegistration business = business();
        LocalGovernment lga = LocalGovernment.builder().id("l").name("Umuahia North").build();
        business.setLocalGovernment(lga);
        business.setWard(Ward.builder().id("w").name("Ibeku East I").localGovernment(lga).build());
        business.setBusinessType(BusinessType.builder().id(1L).name("Retail").build());

        String text = text(PermitUtil.generateBusinessPremisesPermit(business, ISSUED));

        assertTrue(text.contains("BUSINESS CATEGORY Retail"), text);
        assertTrue(text.contains("LOCAL GOVERNMENT AREA Umuahia North"), text);
        assertTrue(text.contains("WARD Ibeku East I"), text);
        assertTrue(text.contains("located at 12 Library Avenue, Ibeku East I Ward, Umuahia North LGA has been inspected"), text);
    }

    @Test
    void anOlderBusinessWithoutThemStillGetsAPermitWithoutEmptyRows() throws Exception {
        String text = text(PermitUtil.generateBusinessPremisesPermit(business(), ISSUED));

        assertFalse(text.contains("BUSINESS CATEGORY"), text);
        assertFalse(text.contains("LOCAL GOVERNMENT AREA"), text);
        assertFalse(text.contains("WARD"), text);
        assertFalse(text.contains("Ward"), text);
        assertTrue(text.contains("located at 12 Library Avenue has been inspected"), text);
    }

    @Test
    void namesThatAlreadySayWardOrLgaAreNotRepeated() {
        BusinessRegistration business = business();
        business.setAddress(null);
        LocalGovernment lga = LocalGovernment.builder().name("Aba North LGA").build();
        business.setLocalGovernment(lga);
        business.setWard(Ward.builder().name("Ward 3").localGovernment(lga).build());

        assertEquals("Ward 3, Aba North LGA", PermitUtil.location(business));
    }

    private EnvironmentApplication environment(String wasteDescription) {
        EnvironmentApplication environment = new EnvironmentApplication();
        environment.setApplicantName("Green Waste Ltd");
        environment.setContactPerson("Chidi Okafor");
        environment.setIndustryType("Waste Management");
        environment.setPermitType(PermitType.Solid_Waste_Disposal);
        environment.setOperationalLicenseNumber("OPL-778");
        environment.setAddress("4 Factory Road, Aba");
        environment.setWasteDescription(wasteDescription);
        return environment;
    }

    private static Map<String, String> details(String... pairs) {
        Map<String, String> details = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            details.put(pairs[i], pairs[i + 1]);
        }
        return details;
    }

    private static byte[] licence(String ministry, String title, String holder, Map<String, String> details) {
        return PermitUtil.generateLicence(ministry, title, "TRK-1", holder, "is licensed.", details, ISSUED);
    }

    private static int pages(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            return reader.getNumberOfPages();
        } finally {
            reader.close();
        }
    }

    @Test
    void everyPermitFitsOnOnePage() throws Exception {
        BusinessRegistration business = business();
        business.setPhone("08030000000");
        business.setEmail("ada@example.com");
        List<byte[]> permits = List.of(
                PermitUtil.generateBusinessPremisesPermit(business, "TRK-1", ISSUED),
                PermitUtil.generateEnvironmentPermit(environment("Solid waste from the factory floor, sorted on site. ".repeat(12)), "TRK-1", ISSUED),
                licence("ABIA STATE MINISTRY OF EDUCATION", "SCHOOL REGISTRATION LICENCE", "Bright Future Academy",
                        details("School Type", "Primary", "Proprietor", "Ngozi Eze", "Address", "3 School Road",
                                "Ward", "Ariaria Market", "Local Government Area", "Aba North")),
                licence("ABIA STATE MINISTRY OF EDUCATION", "LESSON CENTRE LICENCE", "Excel Lessons",
                        details("Specialization", "Mathematics", "Proprietor", "Ike Uche", "Address", "9 Market Road")),
                licence("ABIA STATE MINISTRY OF HEALTH", "HEALTH FACILITY LICENCE", "Hope Clinic",
                        details("Facility Type", "Clinic", "Owner", "Dr Amaka Nwosu", "Address", "1 Hospital Road")),
                licence("ABIA STATE MINISTRY OF HEALTH", "RESEARCH ETHICAL APPROVAL", "A".repeat(200),
                        details("Principal Investigator", "Prof Obinna Kalu", "Institution", "Abia State University")),
                licence("ABIA STATE MINISTRY OF LANDS", "CUSTOMARY LAND ALLOCATION APPROVAL", "Emeka Nnadi",
                        details("Purpose", "Residential", "Land Location", "Umuopara", "Local Government Area", "Umuahia South")),
                licence("ABIA STATE MINISTRY OF LANDS", "STATUTORY LAND ALLOCATION APPROVAL", "Emeka Nnadi",
                        details("Application Number", "SA-001", "Plot Type", "Commercial", "Local Government Area", "Aba South")));

        for (byte[] permit : permits) {
            assertEquals(1, pages(permit));
        }
    }

    @Test
    void theReferenceIsPrintedAsThePermitNumber() throws Exception {
        String with = text(PermitUtil.generateBusinessPremisesPermit(business(), "TRK-9", ISSUED));
        assertTrue(with.contains("No. TRK-9"), with);
        assertTrue(with.contains("PERMIT NUMBER TRK-9"), with);

        String without = text(PermitUtil.generateBusinessPremisesPermit(business(), ISSUED));
        assertFalse(without.contains("No. TRK"), without);
        assertFalse(without.contains("PERMIT NUMBER"), without);
    }

    @Test
    void onlyTheBusinessPermitHasAnExpiry() throws Exception {
        String business = text(PermitUtil.generateBusinessPremisesPermit(business(), "TRK-1", ISSUED));
        assertTrue(business.contains("VALID UNTIL 15 December 2027"), business);

        String school = text(licence("ABIA STATE MINISTRY OF EDUCATION", "SCHOOL REGISTRATION LICENCE", "Bright Future Academy",
                details("School Type", "Primary")));
        assertFalse(school.contains("VALID UNTIL"), school);
    }

    @Test
    void theEnvironmentPermitIsIssuedByTheMinistryOfEnvironment() throws Exception {
        String text = text(PermitUtil.generateEnvironmentPermit(environment("Plastic offcuts"), "TRK-1", ISSUED));
        assertTrue(text.contains("MINISTRY OF ENVIRONMENT"), text);
        assertTrue(text.contains("Honourable Commissioner for Environment"), text);
    }

    @Test
    void emptyDetailsAreLeftOutNotPrintedAsNA() throws Exception {
        String text = text(licence("ABIA STATE MINISTRY OF HEALTH", "HEALTH FACILITY LICENCE", "Hope Clinic",
                details("Facility Type", null, "Owner", "Dr Amaka Nwosu")));
        assertFalse(text.contains("N/A"), text);
        assertFalse(text.contains("FACILITY TYPE"), text);
    }
}
