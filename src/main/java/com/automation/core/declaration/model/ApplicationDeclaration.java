package com.automation.core.declaration.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * The applicant's description of what they are applying for and their acceptance of the declaration and
 * indemnity, as given on one submission. Null on records that predate it.
 */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationDeclaration {

    @Column(name = "application_description", length = IndemnityDeclaration.MAX_DESCRIPTION_LENGTH)
    private String description;

    @Column(name = "declaration_accepted_at")
    private LocalDateTime acceptedAt;

    /** The {@link IndemnityDeclaration#VERSION} the applicant accepted. */
    @Column(name = "declaration_version", length = 20)
    private String version;
}
