package com.automation.core.settings.model;

import com.automation.core.settings.enums.SignatoryKey;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * The uploaded signature of one authority. Stored in the database, as the branding logo is, so every server instance
 * sees the same signature.
 */
@Entity
@Table(name = "permit_signature_image")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PermitSignatureImage {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "signatory_key", length = 30)
    private SignatoryKey key;

    /** MEDIUMBLOB: without it Hibernate's MySQL dialect makes a 255-byte TINYBLOB. The service caps it at 512 KB. */
    // MEDIUMBLOB in MySQL, bytea in PostgreSQL. Not @Lob, which PostgreSQL would store as a separate large object
    @Column(nullable = false, length = 16777215)
    private byte[] content;
}
