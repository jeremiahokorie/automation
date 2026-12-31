package com.automation.core.demandnotice.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * The PDF exactly as issued, kept so the document served on the payer can always be produced again byte for byte.
 * Separate from the notice so lists never load it.
 */
@Entity
@Table(name = "demand_notice_document")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false, unique = true)
    private DemandNotice notice;

    // MEDIUMBLOB in MySQL, bytea in PostgreSQL. Not @Lob, which PostgreSQL would store as a separate large object
    @Column(nullable = false, length = 16777215)
    private byte[] content;

    /** SHA-256 of content, hex. */
    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;
}
