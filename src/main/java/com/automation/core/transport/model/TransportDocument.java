package com.automation.core.transport.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A document uploaded with a vehicle licence application or renewal, stored in the database like customary land
 * documents (local disk does not survive every deployment). One row per document of a licence; a renewal that
 * sends it again replaces it.
 */
@Entity
@Table(name = "transport_document", uniqueConstraints = @UniqueConstraint(name = "uk_transport_document_field",
        columnNames = {"licence_id", "field_name"}))
@Getter
@Setter
@NoArgsConstructor
public class TransportDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "licence_id", nullable = false)
    private Long licenceId;

    /** vehicleRegistration, proofOfOwnership, ... */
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
