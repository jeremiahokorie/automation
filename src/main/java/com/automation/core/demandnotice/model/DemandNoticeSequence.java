package com.automation.core.demandnotice.model;

import jakarta.persistence.*;
import lombok.*;

/** Last number used per series ("DN-2026", "CDN-2026"), so issued notices are numbered without gaps. */
@Entity
@Table(name = "demand_notice_sequence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DemandNoticeSequence {

    @Id
    @Column(length = 20)
    private String series;

    @Column(name = "last_value", nullable = false)
    private long lastValue;
}
