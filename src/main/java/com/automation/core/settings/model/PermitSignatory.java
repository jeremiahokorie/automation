package com.automation.core.settings.model;

import com.automation.core.settings.enums.SignatoryKey;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Who signs the permits and licences of one authority: the title and name printed in the signature block. The
 * image is in {@link PermitSignatureImage}, so listing the signatories does not load it.
 */
@Entity
@Table(name = "permit_signatory")
@Getter
@Setter
@NoArgsConstructor
public class PermitSignatory {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "signatory_key", length = 30)
    private SignatoryKey key;

    @Column(nullable = false, length = 120)
    private String title;

    /** Null when not set. */
    @Column(length = 120)
    private String name;

    /** Content type of the uploaded signature, or null when there is none. */
    @Column(name = "signature_content_type", length = 20)
    private String signatureContentType;

    /** Raised on every upload and never reused, so the signature URL changes with each one. */
    @Column(name = "signature_version", nullable = false)
    private long signatureVersion;

    /** Null until a global admin first changes it. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Email of the global admin who last changed it. */
    @Column(name = "updated_by")
    private String updatedBy;

    public PermitSignatory(SignatoryKey key) {
        this.key = key;
        this.title = key.defaultTitle();
    }

    public boolean hasSignature() {
        return signatureContentType != null;
    }
}
