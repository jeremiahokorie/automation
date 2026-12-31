package com.automation.core.lands.model;

import com.automation.core.lands.enums.LandDocumentOwner;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A document uploaded with a land application, stored in the database: local disk does not survive every
 * deployment, and the GitHub repository is public and redeploys the server on every commit. One row per document
 * of an application; uploading it again replaces it.
 */
@Entity
@Table(name = "land_document", uniqueConstraints = @UniqueConstraint(name = "uk_land_document_field",
        columnNames = {"owner_type", "application_id", "field_name"}))
@Getter
@Setter
@NoArgsConstructor
public class LandDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 20)
    private LandDocumentOwner ownerType;

    @Column(name = "application_id", nullable = false)
    private Long applicationId;

    /** passportPhoto, taxClearance, ... */
    @Column(name = "field_name", nullable = false, length = 50)
    private String fieldName;

    /** As sent by the applicant; only used to name the download. */
    @Column(name = "file_name")
    private String fileName;

    /** Detected from the file's bytes, never taken from the upload. */
    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(nullable = false)
    private long size;

    /** MEDIUMBLOB (16 MB): without it Hibernate's MySQL dialect makes a 255-byte TINYBLOB. */
    // MEDIUMBLOB in MySQL, bytea in PostgreSQL. Not @Lob, which PostgreSQL would store as a separate large object
    @Column(nullable = false, length = 16777215)
    private byte[] content;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "uploaded_by")
    private String uploadedBy;
}
