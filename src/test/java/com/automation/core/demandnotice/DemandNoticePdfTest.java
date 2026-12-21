package com.automation.core.demandnotice;

import com.automation.core.demandnotice.enums.DemandNoticeStatus;
import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.core.demandnotice.model.DemandNoticeLine;
import com.automation.core.demandnotice.service.DemandNoticePdf;
import com.automation.core.global.model.User;
import com.automation.core.mda.model.mdaModel;
import com.automation.core.revenue.model.RevenueHead;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The printed notice carries what makes it enforceable: who, what, under which law, how much, by when, and the right to object. */
class DemandNoticePdfTest {

    @Test
    void theNoticeStatesEverythingThePayerMustKnow() throws Exception {
        DemandNotice notice = DemandNotice.builder().noticeNumber("CDN-2026-000007").type(DemandNoticeType.CONSOLIDATED)
                .status(DemandNoticeStatus.ISSUED).payer(new User()).payerName("Chika Eze Stores").payerAddress("12 Aba Road, Umuahia")
                .payerAbsin("ABS-12345").issuedAt(LocalDateTime.of(2026, 3, 2, 10, 0)).issuedByName("Sade Staff")
                .decidedByName("Ada Admin").decidedAt(LocalDateTime.of(2026, 3, 1, 9, 0)).build();
        notice.getLines().add(line(notice, 1, "Ministry of Health", "Hospital Levy", "Health Levy Law 2019, s.4", "100000", "5000"));
        notice.getLines().add(line(notice, 2, "Ministry of Lands", "Ground Rent", "Land Use Law, s.9", "50000", "0"));

        String text = text(DemandNoticePdf.render(notice, new DemandNoticePdf.Terms("Abia State Government", 30, 21, "https://portal.example")));

        for (String expected : List.of("CONSOLIDATED DEMAND NOTICE", "CDN-2026-000007", "Chika Eze Stores", "12 Aba Road, Umuahia",
                "ABS-12345", "Ministry of Health", "Ministry of Lands", "Health Levy Law 2019, s.4", "Land Use Law, s.9",
                "155,000.00", "within 30 days of the date this notice is", "object in writing within 21", "Ada Admin", "Sade Staff",
                "No enforcement will be taken while your objection is pending")) {
            assertTrue(text.replace("\n", " ").replaceAll(" +", " ").contains(expected), "missing: " + expected + "\n" + text);
        }
    }

    private static DemandNoticeLine line(DemandNotice notice, int no, String mda, String head, String law, String principal, String penalty) {
        return DemandNoticeLine.builder().notice(notice).lineNo(no).mda(mdaModel.builder().id((long) no).name(mda).build())
                .revenueHead(RevenueHead.builder().id((long) no).name(head).revenueHeadCode("RH" + no).amount(BigDecimal.ONE).build())
                .mdaName(mda).revenueHeadName(head).revenueHeadCode("RH" + no).legalBasis(law)
                .periodFrom(LocalDate.of(2025, 1, 1)).periodTo(LocalDate.of(2025, 12, 31))
                .principal(new BigDecimal(principal)).penalty(new BigDecimal(penalty)).build();
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument document = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }
}
