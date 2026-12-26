package com.automation.util;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.BarcodeQRCode;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.ColumnText;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfGState;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.PdfStamper;
import com.itextpdf.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the permits and licences issued when an application is approved. Every one shares the same
 * certificate layout: a security border, the state seal, a serial number, the holder, the details, the
 * dates and a signature block with an official seal and a QR code holding the permit's details.
 */
public class PermitUtil {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    private static final BaseColor GREEN = new BaseColor(11, 83, 53);
    private static final BaseColor LIGHT_GREEN = new BaseColor(160, 196, 172);
    private static final BaseColor FAINT_GREEN = new BaseColor(226, 237, 229);
    private static final BaseColor GOLD = new BaseColor(176, 132, 46);
    private static final BaseColor PALE_GOLD = new BaseColor(226, 211, 174);
    private static final BaseColor PAPER = new BaseColor(253, 251, 245);
    private static final BaseColor TINT = new BaseColor(247, 243, 231);
    private static final BaseColor INK = new BaseColor(30, 34, 38);
    private static final BaseColor MUTED = new BaseColor(96, 103, 110);
    private static final BaseColor SERIAL_RED = new BaseColor(150, 28, 28);

    private static final float PAGE_MARGIN = 22;
    private static final float BAND_OUTER = 28;
    private static final float BAND_INNER = 42;
    private static final float CONTENT_X = 72;
    private static final float FOOTER_TOP = 184;

    private static final String SEAL_RESOURCE = "/permit/abia-seal.png";

    private static final float SIGNATURE_LINE = 132;
    private static final float SIGNATURE_BOX_WIDTH = 150;
    private static final float SIGNATURE_BOX_HEIGHT = 40;

    /** What one certificate says. Rows with no value are left out rather than printed as N/A. */
    private static final class Certificate {
        String agency;            // "MINISTRY OF COMMERCE"
        String title;             // "BUSINESS PREMISES PERMIT"
        String reference;         // the tracking reference, printed as the permit number
        String opening;           // "This is to certify that the business premises of"
        String holder;            // "Ada Stores"
        String statement;         // the rest of the sentence after the holder
        Map<String, String> details = new LinkedHashMap<>();
        LocalDate issuedOn;
        LocalDate validUntil;     // null when the permit has no stated expiry
        String signatory;         // "Honourable Commissioner for Commerce"
        String signatoryName;     // "Dr. Ngozi Okafor", printed above the title; null when not set
        byte[] signature;         // PNG or JPEG drawn above the signature line; null when none
        String instruction;       // a short line in the footer, e.g. where to display it
    }

    // ---------------------------------------------------------------- permits

    public static byte[] generateBusinessPremisesPermit(BusinessRegistration registration, LocalDate issuedOn) {
        return generateBusinessPremisesPermit(registration, null, issuedOn);
    }

    public static byte[] generateBusinessPremisesPermit(BusinessRegistration registration, String reference, LocalDate issuedOn) {
        return generateBusinessPremisesPermit(registration, reference, issuedOn, null);
    }

    /** @param signature the Ministry of Commerce's signatory, or null for the default title and no signature */
    public static byte[] generateBusinessPremisesPermit(BusinessRegistration registration, String reference, LocalDate issuedOn,
                                                        PermitSignature signature) {
        Certificate c = new Certificate();
        c.agency = "MINISTRY OF COMMERCE";
        c.title = "BUSINESS PREMISES PERMIT";
        c.reference = reference;
        c.opening = "This is to certify that the business premises of";
        c.holder = registration.getBusinessName();
        c.statement = "located at " + location(registration) + " has been inspected and approved in accordance with "
                + "the regulations of the Abia State Ministry of Commerce, and is hereby granted this permit.";
        c.details.put("Business Number", registration.getBusinessNumber());
        c.details.put("Owner Name", registration.getOwnerName());
        // Businesses registered before these were collected have none: the rows are left out
        c.details.put("Business Category", categoryName(registration));
        c.details.put("Address", registration.getAddress());
        c.details.put("Ward", wardName(registration));
        c.details.put("Local Government Area", lgaName(registration));
        c.details.put("Phone", registration.getPhone());
        c.details.put("Email", registration.getEmail());
        c.issuedOn = issuedOn;
        c.validUntil = issuedOn.plusYears(1).minusDays(1);
        c.signatory = "Honourable Commissioner for Commerce";
        c.instruction = "This permit must be displayed conspicuously at the business premises.";
        sign(c, signature);
        return render(c);
    }

    public static byte[] generateEnvironmentPermit(EnvironmentApplication registration, LocalDate issuedOn) {
        return generateEnvironmentPermit(registration, null, issuedOn);
    }

    public static byte[] generateEnvironmentPermit(EnvironmentApplication registration, String reference, LocalDate issuedOn) {
        return generateEnvironmentPermit(registration, reference, issuedOn, null);
    }

    /** @param signature the Ministry of Environment's signatory, or null for the default title and no signature */
    public static byte[] generateEnvironmentPermit(EnvironmentApplication registration, String reference, LocalDate issuedOn,
                                                   PermitSignature signature) {
        Certificate c = new Certificate();
        c.agency = "MINISTRY OF ENVIRONMENT";
        c.title = "ENVIRONMENTAL OPERATIONAL PERMIT";
        c.reference = reference;
        c.opening = "This is to certify that";
        c.holder = registration.getApplicantName();
        c.statement = "is authorised to operate in accordance with the environmental regulations of Abia State, "
                + "subject to the conditions under which this permit is issued.";
        c.details.put("Contact Person", registration.getContactPerson());
        c.details.put("Industry Type", registration.getIndustryType());
        c.details.put("Permit Type", registration.getPermitType() == null ? null : titleCase(registration.getPermitType().toString().replace('_', ' ')));
        c.details.put("Operational Licence", registration.getOperationalLicenseNumber());
        c.details.put("Address", registration.getAddress());
        c.details.put("Waste Description", registration.getWasteDescription());
        c.issuedOn = issuedOn;
        c.signatory = "Honourable Commissioner for Environment";
        c.instruction = "This permit must be kept at the place of operation and produced on request.";
        sign(c, signature);
        return render(c);
    }

    /**
     * A licence for services without a layout of their own (education, health, land).
     *
     * @param ministry  e.g. "ABIA STATE MINISTRY OF EDUCATION"
     * @param holder    the name printed large, e.g. the school's name
     * @param statement what the holder is granted, continuing the sentence after the holder's name
     */
    public static byte[] generateLicence(String ministry, String title, String reference, String holder,
                                         String statement, Map<String, String> details, LocalDate issuedOn) {
        return generateLicence(ministry, title, reference, holder, statement, details, issuedOn, null);
    }

    /** @param signature the ministry's signatory, or null for the title worked out from the ministry and no signature */
    public static byte[] generateLicence(String ministry, String title, String reference, String holder,
                                         String statement, Map<String, String> details, LocalDate issuedOn,
                                         PermitSignature signature) {
        Certificate c = new Certificate();
        c.agency = agency(ministry);
        c.title = title;
        c.reference = reference;
        c.opening = "This is to certify that";
        c.holder = holder;
        c.statement = statement;
        details.forEach((label, value) -> c.details.put(label, value));
        c.issuedOn = issuedOn;
        c.signatory = signatory(ministry);
        sign(c, signature);
        return render(c);
    }

    /** The older form: the reference is taken from a "Reference:" row and the first other row names the holder. */
    public static byte[] generateLicence(String ministry, String title, Map<String, String> details, LocalDate issuedOn) {
        Map<String, String> rest = new LinkedHashMap<>(details);
        String reference = rest.remove("Reference:");
        String holder = rest.values().stream().filter(v -> v != null && !v.isBlank()).findFirst().orElse(null);
        rest.values().remove(holder);
        return generateLicence(ministry, title, reference, holder,
                "has been granted this " + titleCase(title) + " by the Abia State " + titleCase(agency(ministry)) + ".",
                rest, issuedOn);
    }

    /** The saved title replaces the default; the name and image are printed when set. */
    private static void sign(Certificate c, PermitSignature signature) {
        if (signature == null) {
            return;
        }
        if (!blank(signature.title())) {
            c.signatory = signature.title().trim();
        }
        c.signatoryName = blank(signature.name()) ? null : signature.name().trim();
        c.signature = signature.image() == null || signature.image().length == 0 ? null : signature.image();
    }

    // ---------------------------------------------------------------- location helpers

    private static String wardName(BusinessRegistration registration) {
        return registration.getWard() == null ? null : registration.getWard().getName();
    }

    private static String lgaName(BusinessRegistration registration) {
        return registration.getLocalGovernment() == null ? null : registration.getLocalGovernment().getName();
    }

    private static String categoryName(BusinessRegistration registration) {
        return registration.getBusinessType() == null ? null : registration.getBusinessType().getName();
    }

    /** "12 Library Avenue, Ibeku East I Ward, Umuahia North LGA", leaving out whatever was not recorded. */
    static String location(BusinessRegistration registration) {
        StringBuilder location = new StringBuilder();
        append(location, registration.getAddress(), "");
        append(location, wardName(registration), " Ward");
        append(location, lgaName(registration), " LGA");
        return location.length() == 0 ? "the registered address" : location.toString();
    }

    private static void append(StringBuilder location, String part, String suffix) {
        if (part == null || part.isBlank()) {
            return;
        }
        if (location.length() > 0) {
            location.append(", ");
        }
        String trimmed = part.trim();
        location.append(trimmed);
        // Don't print "Aba North LGA LGA" or "Ward 3 Ward" when the name already says it
        String word = suffix.trim().toLowerCase();
        if (!word.isEmpty() && !trimmed.toLowerCase().endsWith(word) && !trimmed.toLowerCase().startsWith(word + " ")) {
            location.append(suffix);
        }
    }

    // ---------------------------------------------------------------- rendering

    /** Renders the certificate on one page, setting the body smaller when a long one would run onto a second. */
    private static byte[] render(Certificate c) {
        byte[] pdf = null;
        for (float scale : new float[]{1f, 0.9f, 0.8f, 0.7f}) {
            pdf = render(c, scale);
            if (pages(pdf) == 1) {
                return pdf;
            }
        }
        return pdf;
    }

    private static int pages(byte[] pdf) {
        try {
            PdfReader reader = new PdfReader(pdf);
            int pages = reader.getNumberOfPages();
            reader.close();
            return pages;
        } catch (IOException e) {
            return 1;
        }
    }

    private static byte[] render(Certificate c, float scale) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, CONTENT_X, CONTENT_X, 62, FOOTER_TOP + 4);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.addTitle(titleCase(c.title) + (c.reference == null ? "" : " " + c.reference));
            document.addAuthor("Abia State Government");
            document.open();

            Image seal = loadSeal();
            drawBackground(writer, seal);
            drawFooter(writer, c, seal, loadSignature(c.signature));

            addHeader(document, writer, c, seal, scale);
            addCertification(document, c, scale);
            addDetails(document, c, scale);
            addDates(document, c, scale);

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate " + titleCase(c.title) + " PDF", e);
        }
    }

    /** Paper colour, the guilloche security border, micro-text and a faint seal behind the text. */
    private static void drawBackground(PdfWriter writer, Image seal) throws DocumentException {
        PdfContentByte under = writer.getDirectContentUnder();
        Rectangle page = PageSize.A4;
        float w = page.getWidth();
        float h = page.getHeight();

        under.saveState();
        under.setColorFill(PAPER);
        under.rectangle(0, 0, w, h);
        under.fill();
        under.restoreState();

        // Guilloche: interlaced sine waves clipped to the band between the two borders
        under.saveState();
        under.rectangle(BAND_OUTER, BAND_OUTER, w - 2 * BAND_OUTER, h - 2 * BAND_OUTER);
        under.rectangle(BAND_INNER, BAND_INNER, w - 2 * BAND_INNER, h - 2 * BAND_INNER);
        under.eoClip();
        under.newPath();
        under.setColorStroke(LIGHT_GREEN);
        under.setLineWidth(0.35f);
        float mid = (BAND_OUTER + BAND_INNER) / 2;
        float amp = (BAND_INNER - BAND_OUTER) / 2 - 0.8f;
        for (int k = 0; k < 6; k++) {
            double phase = k * Math.PI / 3;
            wave(under, 0, w, mid, amp, phase, true);            // bottom
            wave(under, 0, w, h - mid, amp, phase, true);        // top
            wave(under, 0, h, mid, amp, phase, false);           // left
            wave(under, 0, h, w - mid, amp, phase, false);       // right
        }
        under.restoreState();

        // Faint rosette and seal behind the body
        under.saveState();
        under.setColorStroke(FAINT_GREEN);
        under.setLineWidth(0.3f);
        rosette(under, w / 2, h / 2 + 10, 190);
        under.restoreState();
        if (seal != null) {
            under.saveState();
            PdfGState faint = new PdfGState();
            faint.setFillOpacity(0.06f);
            under.setGState(faint);
            drawImage(under, seal, w / 2, h / 2 + 10, 330);
            under.restoreState();
        }

        // Borders: thick green outside, gold either side of the band, thin green inside
        PdfContentByte over = writer.getDirectContent();
        over.saveState();
        border(over, PAGE_MARGIN, GREEN, 2.4f, w, h);
        border(over, BAND_OUTER, GOLD, 0.9f, w, h);
        border(over, BAND_INNER, GOLD, 0.9f, w, h);
        border(over, BAND_INNER + 3, GREEN, 0.4f, w, h);
        for (float[] corner : new float[][]{{BAND_INNER, BAND_INNER}, {w - BAND_INNER, BAND_INNER},
                {BAND_INNER, h - BAND_INNER}, {w - BAND_INNER, h - BAND_INNER}}) {
            diamond(over, corner[0], corner[1], 6, GOLD);
            diamond(over, corner[0], corner[1], 2.6f, GREEN);
        }
        over.restoreState();

        // Micro-text just inside the inner border, top and bottom
        try {
            BaseFont helv = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            String unit = "ABIA STATE GOVERNMENT • ";
            float size = 3.4f;
            StringBuilder line = new StringBuilder();
            float span = w - 2 * (BAND_INNER + 8);
            while (helv.getWidthPoint(line + unit, size) < span) {
                line.append(unit);
            }
            over.saveState();
            over.beginText();
            over.setFontAndSize(helv, size);
            over.setColorFill(GREEN);
            over.showTextAligned(Element.ALIGN_CENTER, line.toString(), w / 2, h - BAND_INNER - 9, 0);
            over.showTextAligned(Element.ALIGN_CENTER, line.toString(), w / 2, BAND_INNER + 6.5f, 0);
            over.endText();
            over.restoreState();
        } catch (IOException e) {
            throw new DocumentException(e);
        }
    }

    private static void addHeader(Document document, PdfWriter writer, Certificate c, Image seal, float scale) throws DocumentException {
        float w = PageSize.A4.getWidth();
        float h = PageSize.A4.getHeight();

        // Serial number, top right
        if (c.reference != null && !c.reference.isBlank()) {
            Font serial = new Font(Font.FontFamily.COURIER, 10, Font.BOLD, SERIAL_RED);
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("No. " + c.reference, serial), w - CONTENT_X + 6, h - 64, 0);
        }

        // The crest is drawn in place and the text starts below it
        float crest = 78 * scale;
        if (seal != null) {
            drawImage(writer.getDirectContent(), seal, w / 2, document.top() - crest / 2, crest);
        }
        Paragraph gap = new Paragraph(" ");
        gap.setLeading(crest);
        document.add(gap);

        document.add(centred(spaced("GOVERNMENT OF ABIA STATE OF NIGERIA", new Font(Font.FontFamily.TIMES_ROMAN, 10.5f, Font.BOLD, GREEN), 1.6f), 2, 0));
        document.add(centred(spaced(c.agency, new Font(Font.FontFamily.TIMES_ROMAN, 14, Font.BOLD, INK), 1f), 2, 0));

        float y = writer.getVerticalPosition(false) - 9;
        ornamentRule(writer.getDirectContent(), w / 2, y, 120);

        float available = w - 2 * CONTENT_X;
        float titleSize = fit(c.title, BaseFont.TIMES_BOLD, 27, 1.2f, available);
        document.add(centred(spaced(c.title, new Font(Font.FontFamily.TIMES_ROMAN, titleSize, Font.BOLD, GREEN), 1.2f), 18 * scale, 0));
        document.add(centred(new Phrase("Issued under the authority of the Abia State Government",
                new Font(Font.FontFamily.TIMES_ROMAN, 9.5f, Font.ITALIC, MUTED)), 3, 0));
    }

    private static void addCertification(Document document, Certificate c, float scale) throws DocumentException {
        document.add(centred(new Phrase(c.opening, new Font(Font.FontFamily.TIMES_ROMAN, 12.5f, Font.ITALIC, MUTED)), 14 * scale, 0));

        String holder = blank(c.holder) ? "—" : c.holder.trim();
        float available = PageSize.A4.getWidth() - 2 * CONTENT_X - 40;
        float size = fit(holder, BaseFont.TIMES_BOLD, 22, 0, available);
        PdfPTable name = new PdfPTable(1);
        name.setWidthPercentage(80);
        name.setSpacingBefore(4);
        PdfPCell cell = new PdfPCell(new Phrase(holder, new Font(Font.FontFamily.TIMES_ROMAN, Math.max(size, 15), Font.BOLD, INK)));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(GOLD);
        cell.setBorderWidth(0.9f);
        cell.setPaddingBottom(6);
        name.addCell(cell);
        document.add(name);

        Paragraph statement = new Paragraph(c.statement, new Font(Font.FontFamily.TIMES_ROMAN, 11.5f * Math.max(scale, 0.85f), Font.ITALIC, INK));
        statement.setAlignment(Element.ALIGN_CENTER);
        statement.setLeading(15.5f * Math.max(scale, 0.85f));
        statement.setSpacingBefore(8);
        statement.setIndentationLeft(12);
        statement.setIndentationRight(12);
        document.add(statement);
    }

    /** Two columns of label-over-value cells; a long value takes the whole row. */
    private static void addDetails(Document document, Certificate c, float scale) throws DocumentException {
        PdfPTable grid = new PdfPTable(2);
        grid.setWidthPercentage(100);
        boolean halfRow = false;
        for (Map.Entry<String, String> row : c.details.entrySet()) {
            if (blank(row.getValue())) {
                continue;
            }
            String label = row.getKey().replaceAll(":\\s*$", "").trim();
            boolean wide = row.getValue().length() > 34;
            if (wide && halfRow) {
                grid.addCell(detailCell(null, null, 1, scale));
                halfRow = false;
            }
            grid.addCell(detailCell(label, row.getValue().trim(), wide ? 2 : 1, scale));
            if (!wide) {
                halfRow = !halfRow;
            }
        }
        if (halfRow) {
            grid.addCell(detailCell(null, null, 1, scale));
        }
        if (grid.getRows().isEmpty()) {
            return;
        }

        PdfPTable frame = new PdfPTable(1);
        frame.setWidthPercentage(100);
        frame.setSpacingBefore(12 * scale);
        PdfPCell box = new PdfPCell(grid);
        box.setBackgroundColor(TINT);
        box.setBorderColor(GOLD);
        box.setBorderWidth(0.75f);
        box.setPadding(8);
        box.setPaddingTop(4);
        frame.addCell(box);
        document.add(frame);
    }

    private static PdfPCell detailCell(String label, String value, int colspan, float scale) {
        PdfPCell cell = new PdfPCell();
        cell.setColspan(colspan);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(PALE_GOLD);
        cell.setBorderWidth(0.5f);
        cell.setPadding(4 * scale);
        cell.setPaddingBottom(5 * scale);
        if (label != null) {
            Paragraph l = new Paragraph(spaced(label.toUpperCase(Locale.ENGLISH), new Font(Font.FontFamily.HELVETICA, 6.5f, Font.BOLD, MUTED), 0.7f));
            Paragraph v = new Paragraph(value, new Font(Font.FontFamily.TIMES_ROMAN, 11.5f * Math.max(scale, 0.85f), Font.BOLD, INK));
            v.setLeading(13.5f * Math.max(scale, 0.85f));
            cell.addElement(l);
            cell.addElement(v);
        }
        return cell;
    }

    private static void addDates(Document document, Certificate c, float scale) throws DocumentException {
        Map<String, String> boxes = new LinkedHashMap<>();
        boxes.put("Date of Issue", c.issuedOn.format(DATE));
        if (c.validUntil != null) {
            boxes.put("Valid Until", c.validUntil.format(DATE));
        }
        if (!blank(c.reference)) {
            boxes.put("Permit Number", c.reference);
        }
        PdfPTable strip = new PdfPTable(boxes.size());
        strip.setWidthPercentage(boxes.size() == 1 ? 40 : boxes.size() == 2 ? 70 : 100);
        strip.setSpacingBefore(10 * scale);
        int i = 0;
        for (Map.Entry<String, String> entry : boxes.entrySet()) {
            PdfPCell cell = new PdfPCell();
            cell.setBorder(Rectangle.TOP | Rectangle.BOTTOM | (i > 0 ? Rectangle.LEFT : 0));
            cell.setBorderColor(GOLD);
            cell.setBorderWidth(0.75f);
            cell.setPadding(6);
            Paragraph l = centred(spaced(entry.getKey().toUpperCase(Locale.ENGLISH), new Font(Font.FontFamily.HELVETICA, 6.5f, Font.BOLD, MUTED), 0.7f), 0, 0);
            boolean serial = "Permit Number".equals(entry.getKey());
            Paragraph v = centred(new Phrase(entry.getValue(), serial
                    ? new Font(Font.FontFamily.COURIER, 11, Font.BOLD, SERIAL_RED)
                    : new Font(Font.FontFamily.TIMES_ROMAN, 12, Font.BOLD, GREEN)), 2, 0);
            cell.addElement(l);
            cell.addElement(v);
            strip.addCell(cell);
            i++;
        }
        document.add(strip);
    }

    /** QR code on the left, official seal in the middle, signature on the right and the notice underneath. */
    private static void drawFooter(PdfWriter writer, Certificate c, Image seal, Image signature) throws DocumentException {
        PdfContentByte canvas = writer.getDirectContent();
        float w = PageSize.A4.getWidth();

        // QR code with the permit's details, so a printed copy can be read back
        StringBuilder qr = new StringBuilder("ABIA STATE GOVERNMENT\n").append(titleCase(c.title));
        if (!blank(c.reference)) qr.append("\nNo: ").append(c.reference);
        if (!blank(c.holder)) qr.append("\nHolder: ").append(c.holder.trim());
        qr.append("\nIssued: ").append(c.issuedOn.format(DATE));
        if (c.validUntil != null) qr.append("\nValid until: ").append(c.validUntil.format(DATE));
        Image code = new BarcodeQRCode(qr.toString(), 1, 1, null).getImage();
        code.scaleAbsolute(76, 76);
        code.setAbsolutePosition(CONTENT_X - 4, 98);
        canvas.addImage(code);
        ColumnText.showTextAligned(canvas, Element.ALIGN_LEFT,
                new Phrase("Scan to read the permit details", new Font(Font.FontFamily.HELVETICA, 6, Font.NORMAL, MUTED)),
                CONTENT_X, 92, 0);

        officialSeal(canvas, seal, w / 2 - 10, 136, 40);

        // Signature block
        float sx1 = w - CONTENT_X - 160;
        float sx2 = w - CONTENT_X;
        canvas.saveState();
        canvas.setColorStroke(INK);
        canvas.setLineWidth(0.6f);
        canvas.moveTo(sx1, SIGNATURE_LINE);
        canvas.lineTo(sx2, SIGNATURE_LINE);
        canvas.stroke();
        canvas.restoreState();
        float cx = (sx1 + sx2) / 2;
        if (signature != null) {
            // Fitted into a 150 x 40 box standing on the line, so it never covers it; the signature itself
            // replaces the "AUTHORISED SIGNATURE" caption
            float ratio = Math.min(SIGNATURE_BOX_WIDTH / signature.getWidth(), SIGNATURE_BOX_HEIGHT / signature.getHeight());
            float iw = signature.getWidth() * ratio;
            float ih = signature.getHeight() * ratio;
            canvas.addImage(signature, iw, 0, 0, ih, cx - iw / 2, SIGNATURE_LINE + 2);
        } else {
            ColumnText.showTextAligned(canvas, Element.ALIGN_CENTER,
                    new Phrase("AUTHORISED SIGNATURE", new Font(Font.FontFamily.HELVETICA, 5.5f, Font.BOLD, MUTED)), cx, 136, 0);
        }

        // Under the line: the name in bold when set, then the title, then the ministry. Without a name the title
        // and ministry sit where they always have (baselines 120 and 109). A long name is set smaller to stay on one
        // line and a long title may take two; if the three still do not fit above the notice (which starts at 86),
        // all are set smaller until they do, so the ministry line is never lost.
        float width = 180;
        for (float shrink = 1f; ; shrink -= 0.1f) {
            boolean last = shrink < 0.65f;
            ColumnText block = signatureBlock(canvas, c, cx, width, shrink);
            if (last || !ColumnText.hasMoreText(block.go(true))) {
                signatureBlock(canvas, c, cx, width, shrink).go();
                break;
            }
        }


        // Notice
        Font note = new Font(Font.FontFamily.HELVETICA, 6.5f, Font.NORMAL, MUTED);
        String notice = (c.instruction == null ? "" : c.instruction + "\n")
                + "Issued electronically by the Abia State Government. Any alteration renders this document invalid.\n"
                + (blank(c.reference)
                    ? "Confirm its current status on the Abia State e-Government Services portal."
                    : "Confirm its current status on the Abia State e-Government Services portal using reference " + c.reference + ".");
        ColumnText column = new ColumnText(canvas);
        column.setSimpleColumn(CONTENT_X - 16, BAND_INNER + 10, w - CONTENT_X + 16, 86);
        Paragraph p = new Paragraph(notice, note);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setLeading(8.5f);
        column.addElement(p);
        column.go();
    }

    /** A round stamp: two rings, "ABIA STATE GOVERNMENT • OFFICIAL SEAL •" around them and the crest inside. */
    private static void officialSeal(PdfContentByte canvas, Image seal, float x, float y, float r) throws DocumentException {
        canvas.saveState();
        PdfGState ink = new PdfGState();
        ink.setFillOpacity(0.85f);
        ink.setStrokeOpacity(0.85f);
        canvas.setGState(ink);
        canvas.setColorStroke(GREEN);
        canvas.setLineWidth(1.4f);
        canvas.circle(x, y, r);
        canvas.stroke();
        canvas.setLineWidth(0.6f);
        canvas.circle(x, y, r - 3);
        canvas.stroke();
        canvas.circle(x, y, r - 14);
        canvas.stroke();

        try {
            BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);
            String text = "ABIA STATE GOVERNMENT • OFFICIAL SEAL • ";
            float size = 6.4f;
            float radius = r - 10.5f;
            float total = bold.getWidthPoint(text, size);
            // Spread the text evenly round the whole circle, reading clockwise from the top
            double perPoint = 2 * Math.PI / total;
            double angle = Math.PI / 2 + bold.getWidthPoint("ABIA STATE GOVERNMENT", size) / 2 * perPoint;
            canvas.beginText();
            canvas.setFontAndSize(bold, size);
            canvas.setColorFill(GREEN);
            for (char ch : text.toCharArray()) {
                float cw = bold.getWidthPoint(String.valueOf(ch), size);
                double a = angle - cw / 2 * perPoint;
                float px = x + (float) (radius * Math.cos(a));
                float py = y + (float) (radius * Math.sin(a));
                canvas.showTextAligned(Element.ALIGN_CENTER, String.valueOf(ch), px, py, (float) Math.toDegrees(a - Math.PI / 2));
                angle -= cw * perPoint;
            }
            canvas.endText();
        } catch (IOException e) {
            throw new DocumentException(e);
        }
        canvas.restoreState();

        if (seal != null) {
            canvas.saveState();
            PdfGState soft = new PdfGState();
            soft.setFillOpacity(0.55f);
            canvas.setGState(soft);
            drawImage(canvas, seal, x, y, 2 * (r - 16));
            canvas.restoreState();
        }
    }

    // ---------------------------------------------------------------- drawing helpers

    /** Draws the image centred on (x, y), fitted into a square; reusing one Image embeds its data only once. */
    private static void drawImage(PdfContentByte cb, Image image, float x, float y, float box) throws DocumentException {
        float ratio = Math.min(box / image.getWidth(), box / image.getHeight());
        float iw = image.getWidth() * ratio;
        float ih = image.getHeight() * ratio;
        cb.addImage(image, iw, 0, 0, ih, x - iw / 2, y - ih / 2);
    }

    private static void wave(PdfContentByte cb, float from, float to, float base, float amp, double phase, boolean horizontal) {
        double period = 22;
        boolean first = true;
        for (float t = from; t <= to + 1; t += 1.5f) {
            float offset = (float) (amp * Math.sin(2 * Math.PI * t / period + phase));
            float px = horizontal ? t : base + offset;
            float py = horizontal ? base + offset : t;
            if (first) {
                cb.moveTo(px, py);
                first = false;
            } else {
                cb.lineTo(px, py);
            }
        }
        cb.stroke();
    }

    /** A spirograph-style rosette, the kind printed on banknotes and certificates. */
    private static void rosette(PdfContentByte cb, float cx, float cy, float size) {
        for (int ring = 0; ring < 3; ring++) {
            double outer = size - ring * 34;
            double petals = 18 + ring * 6;
            for (int k = 0; k < 2; k++) {
                double shift = k * Math.PI / petals;
                boolean first = true;
                for (double t = 0; t <= 2 * Math.PI + 0.01; t += Math.PI / 720) {
                    double r = outer - 14 * (1 + Math.cos(petals * t + shift)) / 2;
                    float px = cx + (float) (r * Math.cos(t));
                    float py = cy + (float) (r * Math.sin(t));
                    if (first) {
                        cb.moveTo(px, py);
                        first = false;
                    } else {
                        cb.lineTo(px, py);
                    }
                }
                cb.stroke();
            }
        }
    }

    private static void border(PdfContentByte cb, float inset, BaseColor colour, float width, float w, float h) {
        cb.setColorStroke(colour);
        cb.setLineWidth(width);
        cb.rectangle(inset, inset, w - 2 * inset, h - 2 * inset);
        cb.stroke();
    }

    private static void diamond(PdfContentByte cb, float x, float y, float r, BaseColor colour) {
        cb.setColorFill(colour);
        cb.moveTo(x, y + r);
        cb.lineTo(x + r, y);
        cb.lineTo(x, y - r);
        cb.lineTo(x - r, y);
        cb.closePath();
        cb.fill();
    }

    private static void ornamentRule(PdfContentByte cb, float cx, float y, float half) {
        cb.saveState();
        cb.setColorStroke(GOLD);
        cb.setLineWidth(0.8f);
        cb.moveTo(cx - half, y);
        cb.lineTo(cx - 9, y);
        cb.moveTo(cx + 9, y);
        cb.lineTo(cx + half, y);
        cb.stroke();
        cb.setLineWidth(0.4f);
        cb.moveTo(cx - half + 20, y - 2.5f);
        cb.lineTo(cx - 12, y - 2.5f);
        cb.moveTo(cx + 12, y - 2.5f);
        cb.lineTo(cx + half - 20, y - 2.5f);
        cb.stroke();
        diamond(cb, cx, y, 4, GOLD);
        diamond(cb, cx - half, y, 1.8f, GOLD);
        diamond(cb, cx + half, y, 1.8f, GOLD);
        cb.restoreState();
    }

    private static Phrase spaced(String text, Font font, float spacing) {
        Chunk chunk = new Chunk(text, font);
        chunk.setCharacterSpacing(spacing);
        return new Phrase(chunk);
    }

    private static Paragraph centred(Phrase phrase, float before, float after) {
        Paragraph p = new Paragraph(phrase);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingBefore(before);
        p.setSpacingAfter(after);
        return p;
    }

    /** The largest size, up to max, at which the text fits on one line. */
    private static float fit(String text, String fontName, float max, float spacing, float width) {
        try {
            BaseFont font = BaseFont.createFont(fontName, BaseFont.WINANSI, false);
            float size = max;
            while (size > 12 && font.getWidthPoint(text, size) + spacing * text.length() > width) {
                size -= 0.5f;
            }
            return size;
        } catch (DocumentException | IOException e) {
            return max;
        }
    }

    /** The name, title and ministry under the signature line, every size multiplied by shrink. */
    private static ColumnText signatureBlock(PdfContentByte canvas, Certificate c, float cx, float width, float shrink) {
        ColumnText block = new ColumnText(canvas);
        block.setSimpleColumn(cx - width / 2, 86, cx + width / 2, 131);
        // Measured a little narrower than the column, so a line that just fits is not broken by rounding
        float line = width - 4;
        boolean named = c.signatoryName != null;
        if (named) {
            float size = fitSize(c.signatoryName, BaseFont.TIMES_BOLD, 9.5f * shrink, line);
            block.addElement(signatureLine(c.signatoryName, new Font(Font.FontFamily.TIMES_ROMAN, size, Font.BOLD, INK), 11 * shrink));
        }
        String title = blank(c.signatory) ? "Authorised Signatory" : c.signatory;
        float titleSize = fitSize(title, named ? BaseFont.TIMES_ROMAN : BaseFont.TIMES_BOLD, (named ? 9 : 9.5f) * shrink, 1.9f * line);
        block.addElement(signatureLine(title, new Font(Font.FontFamily.TIMES_ROMAN, titleSize, named ? Font.NORMAL : Font.BOLD, INK),
                named ? Math.max(titleSize + 1.5f, 8) : 11 * shrink));
        block.addElement(signatureLine("Abia State " + titleCase(c.agency),
                new Font(Font.FontFamily.TIMES_ROMAN, 8.5f * shrink, Font.ITALIC, MUTED), (named ? 10 : 11) * shrink));
        return block;
    }

    private static Paragraph signatureLine(String text, Font font, float leading) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setLeading(leading);
        return p;
    }

    /** The largest size, from max down to 6, at which the text is no wider than width. */
    private static float fitSize(String text, String fontName, float max, float width) {
        try {
            BaseFont font = BaseFont.createFont(fontName, BaseFont.WINANSI, false);
            float size = max;
            while (size > 6 && font.getWidthPoint(text, size) > width) {
                size -= 0.25f;
            }
            return size;
        } catch (DocumentException | IOException e) {
            return max;
        }
    }

    /** The uploaded signature, or null when there is none or it cannot be read (uploads are checked, so rare). */
    private static Image loadSignature(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            return Image.getInstance(bytes);
        } catch (IOException | DocumentException | RuntimeException e) {
            return null;
        }
    }

    private static Image loadSeal() {
        try (InputStream in = PermitUtil.class.getResourceAsStream(SEAL_RESOURCE)) {
            return in == null ? null : Image.getInstance(in.readAllBytes());
        } catch (IOException | DocumentException e) {
            return null;
        }
    }

    /** "ABIA STATE MINISTRY OF EDUCATION" becomes "MINISTRY OF EDUCATION". */
    private static String agency(String ministry) {
        String m = ministry == null ? "" : ministry.trim();
        return m.toUpperCase(Locale.ENGLISH).startsWith("ABIA STATE ") ? m.substring("ABIA STATE ".length()) : m;
    }

    /** "ABIA STATE MINISTRY OF EDUCATION" becomes "Honourable Commissioner for Education". */
    private static String signatory(String ministry) {
        String a = agency(ministry);
        int of = a.toUpperCase(Locale.ENGLISH).indexOf("MINISTRY OF ");
        return of < 0 ? "Authorised Signatory" : "Honourable Commissioner for " + titleCase(a.substring(of + "MINISTRY OF ".length()));
    }

    private static String titleCase(String text) {
        StringBuilder out = new StringBuilder();
        for (String word : text.toLowerCase(Locale.ENGLISH).split("\\s+")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            boolean minor = out.length() > 0 && (word.equals("of") || word.equals("for") || word.equals("and"));
            out.append(minor ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return out.toString();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * Writes a large diagonal word (e.g. SUSPENDED) across every page, so a copy of a permit that is no longer
     * valid can't pass for a valid one.
     */
    public static byte[] stamp(byte[] pdf, String word) throws IOException {
        try {
            PdfReader reader = new PdfReader(pdf);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfStamper stamper = new PdfStamper(reader, out);
            Font font = new Font(Font.FontFamily.HELVETICA, 72, Font.BOLD, new BaseColor(197, 48, 48));
            PdfGState translucent = new PdfGState();
            translucent.setFillOpacity(0.35f);
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                Rectangle size = reader.getPageSizeWithRotation(page);
                PdfContentByte over = stamper.getOverContent(page);
                over.saveState();
                over.setGState(translucent);
                ColumnText.showTextAligned(over, Element.ALIGN_CENTER, new Phrase(word, font),
                        size.getWidth() / 2, size.getHeight() / 2, 45);
                over.restoreState();
            }
            stamper.close();
            reader.close();
            return out.toByteArray();
        } catch (DocumentException e) {
            throw new IOException("Could not stamp the permit", e);
        }
    }
}
