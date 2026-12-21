package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.model.DemandNoticeLine;
import com.itextpdf.text.*;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Renders the notice as served. It states who is billed, for what, under which law, how much, by when (counted from
 * service), how to pay, the right to object and its deadline, the consequence of not paying, and who issued and
 * approved it. Amounts are shown as owed at issue; a revision also shows what was already paid.
 */
public final class DemandNoticePdf {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.UK);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15, new BaseColor(0, 51, 102));
    private static final Font HEADING = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font BODY = FontFactory.getFont(FontFactory.HELVETICA, 9);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, BaseColor.DARK_GRAY);

    private DemandNoticePdf() {
    }

    public record Terms(String authority, int paymentWindowDays, int objectionWindowDays, String portalUrl) {
    }

    public static byte[] render(DemandNotice notice, Terms terms) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 40);
            PdfWriter.getInstance(doc, out);
            doc.addTitle(title(notice) + " " + notice.getNoticeNumber());
            doc.open();

            Paragraph authority = new Paragraph(terms.authority().toUpperCase(Locale.ROOT), HEADING);
            authority.setAlignment(Element.ALIGN_CENTER);
            doc.add(authority);
            Paragraph title = new Paragraph(title(notice), TITLE);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(10);
            doc.add(title);

            PdfPTable head = table(new float[]{1, 1});
            head.addCell(box("Notice number", notice.getNoticeNumber()));
            head.addCell(box("Date of issue", notice.getIssuedAt().format(DAY)));
            if (notice.getRevisionOf() != null) {
                head.addCell(box("Replaces notice", notice.getRevisionOf().getNoticeNumber()));
                head.addCell(box("Reason for revision", notice.getRevisionReason()));
            }
            doc.add(head);

            doc.add(section("TO"));
            PdfPTable payer = table(new float[]{1, 1});
            payer.addCell(box("Name", notice.getPayerName()));
            payer.addCell(box("ABSIN", blank(notice.getPayerAbsin())));
            payer.addCell(box("Address", notice.getPayerAddress()));
            payer.addCell(box("Email / phone", blank(notice.getPayerEmail()) + " / " + blank(notice.getPayerPhone())));
            doc.add(payer);

            doc.add(section("LIABILITIES"));
            PdfPTable lines = table(new float[]{0.4f, 2.2f, 2.2f, 1.6f, 2.2f, 1.4f, 1.1f, 1.1f, 1.5f});
            for (String h : new String[]{"#", "MDA", "Revenue item", "Period", "Legal basis", "Principal", "Penalty", "Interest", "Total"}) {
                lines.addCell(cell(h, BOLD, new BaseColor(230, 236, 244), Element.ALIGN_LEFT));
            }
            for (DemandNoticeLine line : notice.getLines()) {
                lines.addCell(cell(String.valueOf(line.getLineNo()), BODY, null, Element.ALIGN_LEFT));
                lines.addCell(cell(line.getMdaName(), BODY, null, Element.ALIGN_LEFT));
                lines.addCell(cell(line.getRevenueHeadName() + " (" + line.getRevenueHeadCode() + ")"
                        + (line.getDescription() == null ? "" : "\n" + line.getDescription()), BODY, null, Element.ALIGN_LEFT));
                lines.addCell(cell(line.getPeriodFrom().format(DAY) + " to\n" + line.getPeriodTo().format(DAY), BODY, null, Element.ALIGN_LEFT));
                lines.addCell(cell(line.getLegalBasis(), BODY, null, Element.ALIGN_LEFT));
                lines.addCell(cell(amount(line.getPrincipal()), BODY, null, Element.ALIGN_RIGHT));
                lines.addCell(cell(amount(line.getPenalty()), BODY, null, Element.ALIGN_RIGHT));
                lines.addCell(cell(amount(line.getInterest()), BODY, null, Element.ALIGN_RIGHT));
                lines.addCell(cell(amount(line.total()), BOLD, null, Element.ALIGN_RIGHT));
            }
            total(lines, "Total assessed", notice.total());
            if (notice.reduced().signum() > 0) {
                total(lines, "Less: waivers and concessions", notice.reduced().negate());
            }
            if (notice.paid().signum() > 0) {
                total(lines, "Less: already paid", notice.paid().negate());
            }
            total(lines, "AMOUNT NOW DUE (" + notice.getCurrency() + ")", notice.balance());
            doc.add(lines);

            doc.add(section("WHAT YOU MUST DO"));
            doc.add(text("1. Pay the amount now due within " + terms.paymentWindowDays() + " days of the date this notice is "
                    + "served on you. Pay online on the portal" + (terms.portalUrl() == null ? "" : " (" + terms.portalUrl() + ")")
                    + " using notice number " + notice.getNoticeNumber() + ". Keep your receipt."));
            doc.add(text("2. If you dispute this notice, you may object in writing within " + terms.objectionWindowDays()
                    + " days of the date it is served on you, stating the grounds of your objection, on the portal or to the "
                    + "issuing office, quoting the notice number. No enforcement will be taken while your objection is pending."));
            doc.add(text("3. If you neither pay nor object within these periods, the amount may be recovered by enforcement "
                    + "in accordance with the law cited above, after a final notice to you."));
            doc.add(text("4. If this notice was sent to you in error, or you have already paid, contact the issuing office "
                    + "with this notice number."));

            doc.add(section("ISSUED BY"));
            PdfPTable by = table(new float[]{1, 1});
            by.addCell(box("Approved by", blank(notice.getDecidedByName())
                    + (notice.getDecidedAt() == null ? "" : ", " + notice.getDecidedAt().format(DAY))));
            by.addCell(box("Issued by", blank(notice.getIssuedByName()) + ", " + notice.getIssuedAt().format(DAY)));
            doc.add(by);

            Paragraph foot = new Paragraph("This notice was generated by the " + terms.authority() + " revenue portal. "
                    + "Its authenticity can be confirmed with the issuing office using the notice number.", SMALL);
            foot.setSpacingBefore(12);
            doc.add(foot);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Could not create the demand notice document", e);
        }
    }

    static String title(DemandNotice notice) {
        String base = notice.getType() == DemandNoticeType.CONSOLIDATED ? "CONSOLIDATED DEMAND NOTICE" : "DEMAND NOTICE";
        return notice.getRevisionNumber() > 0 ? "REVISED " + base : base;
    }

    private static PdfPTable table(float[] widths) throws DocumentException {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingAfter(6);
        return table;
    }

    private static PdfPCell box(String label, String value) {
        Phrase phrase = new Phrase();
        phrase.add(new Chunk(label + "\n", SMALL));
        phrase.add(new Chunk(blank(value), BOLD));
        PdfPCell cell = new PdfPCell(phrase);
        cell.setPadding(5);
        cell.setBorderColor(BaseColor.LIGHT_GRAY);
        return cell;
    }

    private static PdfPCell cell(String text, Font font, BaseColor background, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(blank(text), font));
        cell.setPadding(4);
        cell.setHorizontalAlignment(align);
        cell.setBorderColor(BaseColor.LIGHT_GRAY);
        if (background != null) {
            cell.setBackgroundColor(background);
        }
        return cell;
    }

    private static void total(PdfPTable table, String label, BigDecimal value) {
        PdfPCell name = cell(label, BOLD, null, Element.ALIGN_RIGHT);
        name.setColspan(8);
        table.addCell(name);
        table.addCell(cell(amount(value), BOLD, null, Element.ALIGN_RIGHT));
    }

    private static Paragraph section(String title) {
        Paragraph p = new Paragraph(title, HEADING);
        p.setSpacingBefore(8);
        p.setSpacingAfter(4);
        return p;
    }

    private static Paragraph text(String body) {
        Paragraph p = new Paragraph(body, BODY);
        p.setSpacingAfter(3);
        return p;
    }

    static String amount(BigDecimal value) {
        return String.format(Locale.UK, "%,.2f", value);
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
