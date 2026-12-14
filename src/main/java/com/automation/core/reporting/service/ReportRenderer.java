package com.automation.core.reporting.service;

import com.automation.core.reporting.enums.ExportFormat;
import com.automation.core.reporting.model.ReportTable;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Font;
import com.itextpdf.text.FontFactory;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Turns a report into a downloadable file. */
@Component
@RequiredArgsConstructor
public class ReportRenderer {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int MAX_COLUMN_CHARACTERS = 50;

    private final ObjectMapper objectMapper;

    public byte[] render(ReportTable table, ExportFormat format) {
        try {
            return switch (format) {
                case PDF -> pdf(table);
                case EXCEL -> excel(table);
                case CSV -> csv(table);
                case JSON -> json(table);
            };
        } catch (IOException | DocumentException e) {
            throw new IllegalStateException("Could not generate the " + format + " report", e);
        }
    }

    private byte[] pdf(ReportTable table) throws DocumentException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 24, 24, 24, 24);
        PdfWriter.getInstance(document, out);
        document.open();
        document.addTitle(table.title());

        Font small = FontFactory.getFont(FontFactory.HELVETICA, 8);
        Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        document.add(new Paragraph(table.title() + " Report", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
        document.add(new Paragraph("Generated " + LocalDateTime.now().format(DATE_TIME) + "   |   Records: "
                + table.totalRecords(), small));
        for (Map.Entry<String, Object> total : table.totals().entrySet()) {
            document.add(new Paragraph(total.getKey() + ": " + text(total.getValue()), bold));
        }

        PdfPTable grid = new PdfPTable(table.columns().size());
        grid.setWidthPercentage(100);
        grid.setSpacingBefore(10);
        grid.setHeaderRows(1);
        for (String column : table.columns()) {
            PdfPCell cell = new PdfPCell(new Phrase(column, bold));
            cell.setBackgroundColor(BaseColor.LIGHT_GRAY);
            cell.setPadding(4);
            grid.addCell(cell);
        }
        for (List<Object> row : table.rows()) {
            for (Object value : row) {
                PdfPCell cell = new PdfPCell(new Phrase(text(value), small));
                cell.setPadding(3);
                grid.addCell(cell);
            }
        }
        document.add(grid);
        document.close();
        return out.toByteArray();
    }

    private byte[] excel(ReportTable table) throws IOException {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle header = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font bold = workbook.createFont();
            bold.setBold(true);
            header.setFont(bold);
            CellStyle money = style(workbook, "#,##0.00");
            CellStyle date = style(workbook, "yyyy-mm-dd");
            CellStyle dateTime = style(workbook, "yyyy-mm-dd hh:mm");

            Sheet sheet = workbook.createSheet(table.title());
            sheet.createFreezePane(0, 1);
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < table.columns().size(); i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(table.columns().get(i));
                cell.setCellStyle(header);
                sheet.setColumnWidth(i, columnCharacters(table, i) * 256);
            }

            int rowNumber = 1;
            for (List<Object> values : table.rows()) {
                Row row = sheet.createRow(rowNumber++);
                for (int i = 0; i < values.size(); i++) {
                    write(row.createCell(i), values.get(i), money, date, dateTime);
                }
            }
            rowNumber++;
            for (Map.Entry<String, Object> total : table.totals().entrySet()) {
                Row row = sheet.createRow(rowNumber++);
                Cell label = row.createCell(0);
                label.setCellValue(total.getKey());
                label.setCellStyle(header);
                write(row.createCell(1), total.getValue(), money, date, dateTime);
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    /** Excel's own auto-sizing needs system fonts, which the Alpine server image does not have. */
    private static int columnCharacters(ReportTable table, int column) {
        int longest = table.rows().stream().mapToInt(row -> text(row.get(column)).length()).max().orElse(0);
        return Math.min(Math.max(longest, table.columns().get(column).length()) + 4, MAX_COLUMN_CHARACTERS);
    }

    private static CellStyle style(Workbook workbook, String format) {
        CellStyle style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        return style;
    }

    private static void write(Cell cell, Object value, CellStyle money, CellStyle date, CellStyle dateTime) {
        if (value instanceof BigDecimal number) {
            cell.setCellValue(number.doubleValue());
            cell.setCellStyle(money);
        } else if (value instanceof LocalDateTime moment) {
            cell.setCellValue(moment);
            cell.setCellStyle(dateTime);
        } else if (value instanceof LocalDate day) {
            cell.setCellValue(day);
            cell.setCellStyle(date);
        } else {
            cell.setCellValue(text(value));
        }
    }

    private byte[] csv(ReportTable table) {
        StringBuilder csv = new StringBuilder(csvLine(table.columns()));
        table.rows().forEach(row -> csv.append(csvLine(row)));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String csvLine(List<?> values) {
        return values.stream().map(ReportRenderer::csvCell).collect(Collectors.joining(",", "", "\r\n"));
    }

    private static String csvCell(Object value) {
        if (value instanceof BigDecimal number) {
            return number.toPlainString();
        }
        String text = text(value);
        // Applicants choose these values; the quote stops spreadsheets running them as formulas
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return text.matches("(?s).*[,\"\r\n].*") ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }

    private byte[] json(ReportTable table) throws IOException {
        List<Map<String, Object>> records = table.rows().stream().map(row -> {
            Map<String, Object> values = new LinkedHashMap<>();
            for (int i = 0; i < row.size(); i++) {
                values.put(table.columns().get(i), row.get(i));
            }
            return values;
        }).toList();
        return objectMapper.writeValueAsBytes(records);
    }

    private static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof LocalDateTime moment) {
            return moment.format(DATE_TIME);
        }
        if (value instanceof BigDecimal number) {
            return new DecimalFormat("#,##0.00").format(number);
        }
        return value instanceof Enum<?> constant ? constant.name().replace('_', ' ') : value.toString();
    }
}
