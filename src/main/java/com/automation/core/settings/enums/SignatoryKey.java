package com.automation.core.settings.enums;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The authorities that sign permits and licences, in the order the portal lists them. Stored as text, so Hibernate
 * puts a CHECK constraint on {@code permit_signatory.signatory_key} and {@code permit_signature_image.signatory_key}
 * that {@code ddl-auto=update} never widens: a new value needs a migration that drops those checks.
 */
public enum SignatoryKey {
    COMMERCE("Ministry of Commerce", "Honourable Commissioner for Commerce",
            List.of("Business Premises Permit")),
    ENVIRONMENT("Ministry of Environment", "Honourable Commissioner for Environment",
            List.of("Environmental Permit")),
    EDUCATION("Ministry of Education", "Honourable Commissioner for Education",
            List.of("School Registration Licence", "Lesson Centre Licence")),
    HEALTH("Ministry of Health", "Honourable Commissioner for Health",
            List.of("Health Facility Licence", "Research Ethical Approval")),
    LANDS("Ministry of Lands", "Honourable Commissioner for Lands",
            List.of("Customary Land Allocation Approval", "Statutory Land Allocation Approval")),
    TRANSPORTATION("Ministry of Transportation", "Honourable Commissioner for Transportation",
            List.of("Commercial Vehicle Licence"));

    private final String ministry;
    private final String defaultTitle;
    private final List<String> documents;

    SignatoryKey(String ministry, String defaultTitle, List<String> documents) {
        this.ministry = ministry;
        this.defaultTitle = defaultTitle;
        this.documents = documents;
    }

    public String ministry() {
        return ministry;
    }

    public String defaultTitle() {
        return defaultTitle;
    }

    public List<String> documents() {
        return documents;
    }

    /** The key in a URL, in any case; empty for anything else. */
    public static Optional<SignatoryKey> parse(String key) {
        if (key == null) {
            return Optional.empty();
        }
        for (SignatoryKey k : values()) {
            if (k.name().equalsIgnoreCase(key.trim())) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }

    /**
     * The authority of a ministry as {@code PermitUtil.generateLicence} names it ("ABIA STATE MINISTRY OF HEALTH"),
     * or empty for a ministry without a signatory.
     */
    public static Optional<SignatoryKey> forMinistry(String ministry) {
        if (ministry == null) {
            return Optional.empty();
        }
        String m = ministry.trim().toUpperCase(Locale.ENGLISH);
        if (m.startsWith("ABIA STATE ")) {
            m = m.substring("ABIA STATE ".length()).trim();
        }
        for (SignatoryKey k : values()) {
            if (k.ministry.toUpperCase(Locale.ENGLISH).equals(m)) {
                return Optional.of(k);
            }
        }
        return Optional.empty();
    }
}
