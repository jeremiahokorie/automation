package com.automation.core.inspection.dto.response;

import java.util.List;

/** A group of submitted fields, as the form groups them. */
public record ReviewSection(String title, List<ReviewField> fields) {
}
