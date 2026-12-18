package com.automation.core.permit.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.permit.dto.response.PermitFlagSummary;
import com.automation.core.permit.dto.response.PermitHistoryResponse;
import com.automation.core.permit.dto.response.PermitRecord;
import com.automation.core.permit.enums.PermitAction;
import com.automation.core.permit.enums.PermitStatus;
import com.automation.core.permit.model.PermitFlag;
import com.automation.core.permit.model.PermitHistory;
import com.automation.core.permit.repository.PermitFlagRepository;
import com.automation.core.permit.repository.PermitHistoryRepository;
import com.automation.core.permit.repository.PermitRecordRepository;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.tracking.model.ApplicationTracking;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The register of issued permits and licences: who holds them, whether they are valid, officers' flags, and
 * a super admin's suspensions, reinstatements and revocations. A permit is an approved tracking record.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermitRegistryService {

    public static final String NOT_FOUND = "Permit not found";
    static final int MIN_FLAG_REASON = 10;
    static final int MAX_REASON = 500;
    static final List<String> SERVICES = Arrays.stream(ServiceType.values()).map(Enum::name).toList();

    private final PermitRecordRepository recordRepository;
    private final PermitFlagRepository flagRepository;
    private final PermitHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final ApplicationNotificationService notificationService;

    @Transactional(readOnly = true)
    public Page<PermitRecord> list(PermitStatus status, ServiceType serviceType, Boolean flagged, String search, Pageable pageable) {
        String pattern = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Page<Object[]> rows = recordRepository.search(SERVICES, status, serviceType == null ? null : serviceType.name(),
                Boolean.TRUE.equals(flagged), Boolean.FALSE.equals(flagged), pattern, pageable);

        List<Long> ids = rows.getContent().stream().map(row -> ((ApplicationTracking) row[0]).getId()).toList();
        Map<Long, List<PermitFlag>> openFlags = ids.isEmpty() ? Map.of()
                : flagRepository.findOpenByTrackingIds(ids).stream().collect(Collectors.groupingBy(f -> f.getTracking().getId()));
        return rows.map(row -> toRecord(row, openFlags.getOrDefault(((ApplicationTracking) row[0]).getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public PermitRecord get(String trackingReference) {
        Object[] row = findRow(trackingReference);
        ApplicationTracking tracking = (ApplicationTracking) row[0];
        List<PermitHistoryResponse> history = historyRepository.findByTrackingIdOrderByPerformedAtDescIdDesc(tracking.getId())
                .stream().map(h -> new PermitHistoryResponse(h.getAction(), h.getReason(), h.getPerformedBy(), h.getPerformedAt()))
                .toList();
        return toRecord(row, flagRepository.findOpenByTrackingIds(List.of(tracking.getId()))).withHistory(history);
    }

    /** An officer raises a concern. Suspended permits can still be flagged; revoked ones cannot. */
    @Transactional
    public PermitRecord flag(String trackingReference, String reason) {
        String text = reason == null ? "" : reason.trim();
        if (text.length() < MIN_FLAG_REASON || text.length() > MAX_REASON) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The reason must be between " + MIN_FLAG_REASON + " and " + MAX_REASON + " characters");
        }
        ApplicationTracking tracking = (ApplicationTracking) findRow(trackingReference)[0];
        if (statusOf(tracking) == PermitStatus.REVOKED) {
            throw new ApiException(HttpStatus.CONFLICT, "This permit has been revoked");
        }

        User officer = currentUser();
        LocalDateTime now = LocalDateTime.now();
        flagRepository.save(PermitFlag.builder().tracking(tracking).reason(text)
                .flaggedById(officer == null ? null : officer.getId()).flaggedByName(displayName(officer))
                .flaggedAt(now).build());
        record(tracking, PermitAction.FLAGGED, text, displayName(officer), now);
        return get(trackingReference);
    }

    @Transactional
    public PermitRecord dismissFlags(String trackingReference, String reason) {
        String text = optionalReason(reason);
        ApplicationTracking tracking = (ApplicationTracking) findRow(trackingReference)[0];
        List<PermitFlag> open = flagRepository.findOpenByTrackingIds(List.of(tracking.getId()));
        if (open.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "This permit has no open flags");
        }
        String by = displayName(currentUser());
        LocalDateTime now = LocalDateTime.now();
        open.forEach(flag -> {
            flag.setDismissedAt(now);
            flag.setDismissedBy(by);
            flag.setDismissReason(text);
        });
        record(tracking, PermitAction.FLAG_DISMISSED, text, by, now);
        return get(trackingReference);
    }

    /**
     * Suspends, reinstates (ACTIVE) or revokes a permit, closing any open flags when suspending or revoking,
     * and emails the holder. Revocation is final.
     */
    @Transactional
    public PermitRecord changeStatus(String trackingReference, String requestedStatus, String reason) {
        PermitStatus target = parseStatus(requestedStatus);
        Object[] row = findRow(trackingReference);
        ApplicationTracking tracking = (ApplicationTracking) row[0];
        PermitStatus current = statusOf(tracking);

        if (current == PermitStatus.REVOKED) {
            throw new ApiException(HttpStatus.CONFLICT, "This permit has been revoked and cannot be changed");
        }
        if (target == current) {
            throw new ApiException(HttpStatus.CONFLICT, "This permit is already " + target.name().toLowerCase(Locale.ROOT));
        }
        String text = optionalReason(reason);
        if (target != PermitStatus.ACTIVE && text == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give a reason for " + (target == PermitStatus.REVOKED ? "revoking" : "suspending") + " this permit");
        }

        String by = displayName(currentUser());
        LocalDateTime now = LocalDateTime.now();
        tracking.setPermitStatus(target);
        tracking.setPermitStatusReason(text);
        tracking.setPermitStatusChangedBy(by);
        tracking.setPermitStatusChangedAt(now);
        if (target != PermitStatus.ACTIVE) {
            flagRepository.findOpenByTrackingIds(List.of(tracking.getId())).forEach(flag -> flag.setResolvedByAction(target));
        }
        PermitAction action = switch (target) {
            case ACTIVE -> PermitAction.REINSTATED;
            case SUSPENDED -> PermitAction.SUSPENDED;
            case REVOKED -> PermitAction.REVOKED;
        };
        record(tracking, action, text, by, now);
        log.info("Permit {} changed from {} to {} by {}", trackingReference, current, target, by);

        notificationService.sendPermitEmail(tracking.getUser().getEmail(), (String) row[1], serviceLabel(tracking),
                trackingReference, action, text);
        return get(trackingReference);
    }

    /** Called on final approval: the permit becomes ACTIVE and its history starts with ISSUED. */
    @Transactional
    public void recordIssued(ApplicationTracking tracking) {
        String by = displayName(currentUser());
        LocalDateTime now = LocalDateTime.now();
        tracking.setPermitStatus(PermitStatus.ACTIVE);
        tracking.setPermitStatusReason(null);
        tracking.setPermitStatusChangedBy(by);
        tracking.setPermitStatusChangedAt(now);
        record(tracking, PermitAction.ISSUED, null, by, now);
    }

    /** Approved applications from before the registry have no status; they count as active. */
    public static PermitStatus statusOf(ApplicationTracking tracking) {
        return tracking.getPermitStatus() == null ? PermitStatus.ACTIVE : tracking.getPermitStatus();
    }

    public static PermitStatus parseStatus(String value) {
        try {
            return PermitStatus.valueOf(value == null ? "" : value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status must be ACTIVE, SUSPENDED or REVOKED");
        }
    }

    private Object[] findRow(String trackingReference) {
        return recordRepository.findIssued(trackingReference, SERVICES).stream().findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    private void record(ApplicationTracking tracking, PermitAction action, String reason, String by, LocalDateTime at) {
        historyRepository.save(PermitHistory.builder().tracking(tracking).action(action).reason(reason)
                .performedBy(by).performedAt(at).build());
    }

    private PermitRecord toRecord(Object[] row, List<PermitFlag> openFlags) {
        ApplicationTracking tracking = (ApplicationTracking) row[0];
        PermitFlag latest = openFlags.isEmpty() ? null : openFlags.get(0);
        ServiceType type = ServiceType.valueOf(tracking.getServiceId());
        return new PermitRecord(tracking.getTrackingReference(), type, type.getLabel(), blankToNull((String) row[1]),
                (String) row[2], (LocalDateTime) row[3], statusOf(tracking), tracking.getPermitStatusReason(),
                tracking.getPermitStatusChangedBy(), tracking.getPermitStatusChangedAt(), openFlags.size(),
                latest == null ? null : new PermitFlagSummary(latest.getReason(), latest.getFlaggedByName(), latest.getFlaggedAt()),
                null);
    }

    private static String serviceLabel(ApplicationTracking tracking) {
        return ServiceType.isKnown(tracking.getServiceId()) ? ServiceType.valueOf(tracking.getServiceId()).getLabel() : "application";
    }

    private static String optionalReason(String reason) {
        String text = reason == null ? null : reason.trim();
        if (text != null && text.length() > MAX_REASON) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The reason must be at most " + MAX_REASON + " characters");
        }
        return text == null || text.isEmpty() ? null : text;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private User currentUser() {
        String email = SecurityUtils.getCurrentUserEmail();
        return email == null ? null : userRepository.findByEmail(email).orElse(null);
    }

    static String displayName(User user) {
        if (user == null) {
            return "System";
        }
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isEmpty() ? user.getEmail() : name;
    }
}
