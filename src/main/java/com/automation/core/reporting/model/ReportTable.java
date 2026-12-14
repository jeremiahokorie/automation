package com.automation.core.reporting.model;

import org.springframework.data.domain.Page;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Report data before it is rendered.
 *
 * @param rows   cell values in column order: text, numbers, dates or enums
 * @param totals summary figures for the whole report, not just these rows
 */
public record ReportTable(String title, List<String> columns, List<List<Object>> rows, long totalRecords,
                          Map<String, Object> totals) {

    public static ReportTable of(String title, List<String> columns, Page<Object[]> page) {
        return new ReportTable(title, columns, page.map(Arrays::asList).getContent(), page.getTotalElements(), Map.of());
    }

    public ReportTable withTotals(Map<String, Object> totals) {
        return new ReportTable(title, columns, rows, totalRecords, totals);
    }
}
