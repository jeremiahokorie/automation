package com.automation.core.inspection.service.review;

import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.dto.response.ReviewField;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Turns stored values into the text the review shows. */
public final class ReviewFields {

    private ReviewFields() {
    }

    public static ReviewSection section(String title, ReviewField... fields) {
        return new ReviewSection(title, Arrays.asList(fields));
    }

    public static ReviewField field(String label, Object value) {
        return new ReviewField(label, text(value));
    }

    /** A signature or mark: whether one was given, never its content (it may be a large image). */
    public static ReviewField signature(String label, String value) {
        return new ReviewField(label, value == null || value.isBlank() ? null : "Provided");
    }

    public static ReviewField localGovernment(LocalGovernment lga) {
        return new ReviewField("Local government area", lga == null ? null : text(lga.getName()));
    }

    public static ReviewField ward(Ward ward) {
        return new ReviewField("Ward", ward == null ? null : text(ward.getName()));
    }

    /** Dates as yyyy-MM-dd, booleans as Yes/No, enums readable, numbers without trailing zeros; empty is null. */
    public static String text(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s.isBlank() ? null : s.strip();
        }
        if (value instanceof Boolean b) {
            return b ? "Yes" : "No";
        }
        if (value instanceof LocalDate d) {
            return d.format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        if (value instanceof LocalDateTime t) {
            return t.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        if (value instanceof BigDecimal n) {
            return n.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Double n) {
            return BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
        }
        if (value instanceof Enum<?> e) {
            String words = e.name().replace('_', ' ').toLowerCase(Locale.ROOT);
            return Character.toUpperCase(words.charAt(0)) + words.substring(1);
        }
        return value.toString();
    }

    public static String fullName(String first, String last) {
        String name = ((first == null ? "" : first.strip()) + " " + (last == null ? "" : last.strip())).strip();
        return name.isEmpty() ? null : name;
    }

    public static ApiException notUploaded() {
        return new ApiException(HttpStatus.NOT_FOUND, "This document was not uploaded");
    }

    public static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "The file for this document is missing");
    }

    /** The document field with this id, or "not uploaded" when the type has no such field. */
    public static <D> D documentField(List<D> fields, java.util.function.Predicate<D> matches) {
        return fields.stream().filter(matches).findFirst().orElseThrow(ReviewFields::notUploaded);
    }
}
