package com.automation.core.lga.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Turns the local government and ward chosen on an application form into entities, checking that both exist and
 * that the ward is in that local government. Failures are 400s with a message for the applicant.
 */
@Component
@RequiredArgsConstructor
public class LocationResolver {

    public record Location(LocalGovernment localGovernment, Ward ward) {
        public static final Location NONE = new Location(null, null);
    }

    private final LocalGovernmentRepository localGovernments;
    private final WardRepository wards;

    /**
     * Both are required.
     *
     * @param place what is being located, for the messages, e.g. "the school"
     */
    public Location require(String localGovernmentId, String wardId, String place) {
        if (isBlank(localGovernmentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select the local government area of " + place);
        }
        if (isBlank(wardId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select the ward of " + place);
        }
        LocalGovernment lga = localGovernments.findById(localGovernmentId.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected local government area does not exist"));
        Ward ward = wards.findById(wardId.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The selected ward does not exist"));
        if (ward.getLocalGovernment() == null || !lga.getId().equals(ward.getLocalGovernment().getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The selected ward is not in " + lga.getName());
        }
        return new Location(lga, ward);
    }

    /** Neither given: no location. Otherwise both are required, as in {@link #require}. */
    public Location optional(String localGovernmentId, String wardId, String place) {
        if (isBlank(localGovernmentId) && isBlank(wardId)) {
            return Location.NONE;
        }
        return require(localGovernmentId, wardId, place);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
