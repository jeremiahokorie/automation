package com.automation.core.settings.model;

import com.automation.core.settings.enums.BrandingAssetKind;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The uploaded logo or favicon. Stored in the database because local uploads do not survive every deployment. */
@Entity
@Table(name = "branding_asset")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BrandingAsset {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private BrandingAssetKind kind;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    /**
     * MEDIUMBLOB (16 MB): without it Hibernate's MySQL dialect makes a 255-byte TINYBLOB. The service caps the logo
     * at 1 MB and the favicon at 256 KB.
     */
    // MEDIUMBLOB in MySQL, bytea in PostgreSQL. Not @Lob, which PostgreSQL would store as a separate large object
    @Column(nullable = false, length = 16777215)
    private byte[] content;

    /** Part of the image URL, so browsers can cache an image for good and still fetch a new upload. */
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private String updatedBy;
}
