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

    // ---------------------------------------------------------------- signatory

    @Test
    void aSignatureIsDrawnWithTheNameAndTitleUnderIt() throws Exception {
        PermitSignature signature = new PermitSignature("Commissioner for Health", "Dr. Ngozi Okafor", signaturePng(600, 120));
        byte[] signed = PermitUtil.generateLicence("ABIA STATE MINISTRY OF HEALTH", "HEALTH FACILITY LICENCE", "TRK-1",
                "Hope Clinic", "is licensed.", details("Owner", "Dr Amaka Nwosu"), ISSUED, signature);
        byte[] unsigned = licence("ABIA STATE MINISTRY OF HEALTH", "HEALTH FACILITY LICENCE", "Hope Clinic", details("Owner", "Dr Amaka Nwosu"));

        assertEquals(images(unsigned) + 1, images(signed));
        String text = text(signed);
        assertTrue(text.contains("Dr. Ngozi Okafor"), text);
        assertTrue(text.contains("Commissioner for Health"), text);
        assertFalse(text.contains("Honourable Commissioner for Health"), text);
        assertTrue(text.contains("Abia State Ministry of Health"), text);
        assertFalse(text.contains("AUTHORISED SIGNATURE"), text);
        assertEquals(1, pages(signed));
    }

    @Test
    void withoutASignatureThePermitIsAsBefore() throws Exception {
        byte[] none = PermitUtil.generateBusinessPremisesPermit(business(), "TRK-1", ISSUED, null);
        byte[] titleOnly = PermitUtil.generateBusinessPremisesPermit(business(), "TRK-1", ISSUED,
                new PermitSignature("Honourable Commissioner for Commerce", null, null));
        byte[] before = PermitUtil.generateBusinessPremisesPermit(business(), "TRK-1", ISSUED);

        for (byte[] pdf : List.of(none, titleOnly)) {
            assertEquals(images(before), images(pdf));
            assertEquals(text(before), text(pdf));
        }
        String text = text(before);
        assertTrue(text.contains("AUTHORISED SIGNATURE"), text);
        assertTrue(text.contains("Honourable Commissioner for Commerce"), text);
    }

    @Test
    void aSavedTitleAndNameArePrintedWithoutAnImage() throws Exception {
        String text = text(PermitUtil.generateEnvironmentPermit(environment("Plastic offcuts"), "TRK-1", ISSUED,
                new PermitSignature("Commissioner for Environment and Climate", "Mrs. Ada Eze", null)));
        assertTrue(text.contains("Mrs. Ada Eze"), text);
        assertTrue(text.contains("Commissioner for Environment and Climate"), text);
        assertTrue(text.contains("AUTHORISED SIGNATURE"), text);
    }

    @Test
    void aTitleAndNameOf120CharactersStillLeaveRoomForTheMinistry() throws Exception {
        String title = padTo("Honourable Commissioner for Transportation, Road Safety and Mass Transit, Abia State Executive Council, Umuahia", 120);
        String name = padTo("Engineer Chukwuemeka Uchenna Okonkwo-Nwachukwu, Fellow of the Nigerian Society of Engineers and Chartered Engineer", 120);
        PermitSignature signature = new PermitSignature(title, name, signaturePng(200, 200));
        byte[] pdf = PermitUtil.generateLicence("ABIA STATE MINISTRY OF TRANSPORTATION", "COMMERCIAL VEHICLE LICENCE", "TRK-1",
                "Ada Obi", "is licensed.", details("Plate Number", "ABC123XY"), ISSUED, signature);
        assertEquals(1, pages(pdf));
        String text = text(pdf);
        assertTrue(text.contains("Okonkwo-Nwachukwu"), text);
        assertTrue(text.contains("Mass Transit"), text);
        assertTrue(text.contains("Abia State Ministry of Transportation"), text);
    }

    private static String padTo(String text, int length) {
        assertTrue(text.length() <= length, text.length() + "");
        return (text + " " + "x".repeat(length)).substring(0, length);
    }

    /** Images drawn on the first page; a transparent image's alpha mask is part of it, not another image. */
    private static int images(byte[] pdf) throws Exception {
        try (PDDocument document = PDDocument.load(pdf)) {
            org.apache.pdfbox.pdmodel.PDResources resources = document.getPage(0).getResources();
            List<org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject> found = new java.util.ArrayList<>();
            for (org.apache.pdfbox.cos.COSName name : resources.getXObjectNames()) {
                if (resources.getXObject(name) instanceof org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image) {
                    found.add(image);
                }
            }
            java.util.Set<Object> masks = new java.util.HashSet<>();
            for (var image : found) {
                if (image.getSoftMask() != null) {
                    masks.add(image.getSoftMask().getCOSObject());
                }
            }
            return (int) found.stream().filter(image -> !masks.contains(image.getCOSObject())).count();
        }
    }

    private static byte[] signaturePng(int width, int height) throws Exception {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.BLUE);
        g.drawLine(5, height - 5, width - 5, 5);
        g.dispose();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
