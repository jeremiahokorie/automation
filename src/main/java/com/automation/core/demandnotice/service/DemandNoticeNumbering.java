package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.enums.DemandNoticeType;
import com.automation.core.demandnotice.model.DemandNoticeSequence;
import com.automation.core.demandnotice.repository.DemandNoticeSequenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Year;

/** Numbers issued notices per series and year without gaps: DN-2026-000001, CDN-2026-000001. */
@Component
@RequiredArgsConstructor
public class DemandNoticeNumbering {

    private final DemandNoticeSequenceRepository sequenceRepository;

    /** Must run in the transaction that issues the notice, so a failed issue does not use up a number. */
    public String next(DemandNoticeType type, Year year) {
        String series = (type == DemandNoticeType.CONSOLIDATED ? "CDN" : "DN") + "-" + year.getValue();
        DemandNoticeSequence sequence = sequenceRepository.findForUpdate(series)
                .orElseGet(() -> new DemandNoticeSequence(series, 0));
        sequence.setLastValue(sequence.getLastValue() + 1);
        sequenceRepository.save(sequence);
        return series + "-" + String.format("%06d", sequence.getLastValue());
    }
}
