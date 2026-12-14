package com.automation.core.reporting.dto.response;

import java.util.List;
import java.util.Map;

/** One page of a report for display on screen. */
public record ReportPreviewResponse(String title, List<String> columns, List<List<Object>> rows,
                                    Map<String, Object> totals, int page, int size, long totalElements, int totalPages) {
}
