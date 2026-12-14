package com.automation.core.reporting;

import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.model.ReportTable;
import com.automation.core.reporting.service.ReportRenderer;
import com.automation.core.tracking.enums.ApplicationStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReportRendererTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final ReportRenderer renderer = new ReportRenderer(mapper);
    private final LocalDateTime submitted = LocalDateTime.of(2026, 1, 2, 9, 30);
    private final ReportTable table = new ReportTable("Payments", List.of("Name", "Status", "Amount", "Submitted", "Paid"),
            List.of(Arrays.asList("=HYPERLINK(\"x\"), Ada", ApplicationStatus.IN_REVIEW, new BigDecimal("15000.50"), submitted, null)),
            1, Map.of("Total", new BigDecimal("15000.50")));

    @Test
    void excelKeepsNumbersAndDatesAndNeverStoresFormulas() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(renderer.render(table, ExportFormat.EXCEL)))) {
            Sheet sheet = workbook.getSheet("Payments");
            assertEquals("Submitted", sheet.getRow(0).getCell(3).getStringCellValue());
            assertEquals("=HYPERLINK(\"x\"), Ada", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("IN REVIEW", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals(15000.50, sheet.getRow(1).getCell(2).getNumericCellValue());
            assertEquals(submitted, sheet.getRow(1).getCell(3).getLocalDateTimeCellValue());
            assertEquals(15000.50, sheet.getRow(3).getCell(1).getNumericCellValue());
        }
    }

    @Test
    void csvLinesUpWithItsHeaderAndNeutralisesFormulas() {
        String csv = new String(renderer.render(table, ExportFormat.CSV), StandardCharsets.UTF_8);
        assertEquals("Name,Status,Amount,Submitted,Paid\r\n"
                + "\"'=HYPERLINK(\"\"x\"\"), Ada\",IN REVIEW,15000.50,2026-01-02 09:30,\r\n", csv);
    }

    @Test
    void pdfShowsRowsAndTotals() throws Exception {
        String text = PdfTextExtractor.getTextFromPage(new PdfReader(renderer.render(table, ExportFormat.PDF)), 1);
        assertTrue(text.contains("Payments Report") && text.contains("Total: 15,000.50") && text.contains("2026-01-02"), text);
    }

    @Test
    void jsonSupportsDates() throws Exception {
        JsonNode row = mapper.readTree(renderer.render(table, ExportFormat.JSON)).get(0);
        assertEquals("IN_REVIEW", row.get("Status").asText());
        assertTrue(row.has("Submitted"));
    }
}
