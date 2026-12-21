package com.automation.core.wardactivity.service;

import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.WardRepository;
import com.automation.core.wardactivity.dto.request.CreateActivityReportRequest;
import com.automation.core.wardactivity.dto.request.CreateWardRequest;
import com.automation.core.wardactivity.dto.request.UpdateActivityReportRequest;
import com.automation.core.wardactivity.dto.response.ActivityReportResponse;
import com.automation.core.wardactivity.dto.response.WardSimpleResponse;
import com.automation.core.wardactivity.enums.ActivityCategory;
import com.automation.core.wardactivity.enums.ActivityStatus;
import com.automation.core.wardactivity.model.ActivityReport;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import jakarta.persistence.EntityNotFoundException;
import org.hibernate.ObjectNotFoundException;
import org.hibernate.proxy.HibernateProxy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.WeekFields;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class WardActivityServiceImpl implements WardActivityService {

    private static final String DELETED_USER = "Deleted user";

    /** See and manage the activity of every ward. */
    private static final Set<String> ALL_WARDS_ROLES = Set.of("GLOBALADMIN", "SUPERADMIN", "ADMIN");
    /** See and manage only the activity of the ward their account is linked to. */
    private static final Set<String> OWN_WARD_ROLES = Set.of("REPRESENTATIVE", "WARD_LEADER");

    /** How much ward activity a user may reach. A user holding roles of both kinds gets the wider scope. */
    enum WardScope { ALL_WARDS, OWN_WARD, NONE }

    private final ActivityReportRepository activityReportRepository;
    private final UserRepository userRepository;
    private final WardRepository wardRepository;
    private final com.automation.core.lga.repository.LocalGovernmentRepository localGovernmentRepository;

    public WardActivityServiceImpl(ActivityReportRepository activityReportRepository,
                                   UserRepository userRepository,
                                   WardRepository wardRepository,
                                   com.automation.core.lga.repository.LocalGovernmentRepository localGovernmentRepository) {
        this.activityReportRepository = activityReportRepository;
        this.userRepository = userRepository;
        this.wardRepository = wardRepository;
        this.localGovernmentRepository = localGovernmentRepository;
    }

    @Override
    public WardSimpleResponse createWard(CreateWardRequest request, String actorEmail) {
        User actor = getUser(actorEmail);
        // Unchanged by the split: every ward-activity role may create wards
        if (scopeOf(actor) == WardScope.NONE) {
            throw new AccessDeniedException("Only representative can create wards");
        }

        com.automation.core.lga.model.LocalGovernment lga = localGovernmentRepository.findById(request.getLocalGovernmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Local government not found with ID: " + request.getLocalGovernmentId()));

        com.automation.core.lga.model.Ward ward = com.automation.core.lga.model.Ward.builder()
                .name(request.getName())
                .localGovernment(lga)
                .build();

        // The Ward entity doesn't have a 'code' field in the model provided earlier,
        // but the request has one. I should check if the model needs it.
        // Looking at src/main/java/com/automation/core/lga/model/Ward.java, it only has id, name, localGovernment, createdAt, updatedAt.
        // I'll stick to the model fields.

        com.automation.core.lga.model.Ward savedWard = wardRepository.save(ward);
        return toWardSimple(savedWard);
    }

    @Override
    public Page<WardSimpleResponse> getWards(Pageable pageable, String actorEmail) {
        getUser(actorEmail);
        return wardRepository.findAll(pageable).map(this::toWardSimple);
    }

    @Override
    public ActivityReportResponse createReport(CreateActivityReportRequest request, String actorEmail) {
        User actor = getUser(actorEmail);
        if (scopeOf(actor) == WardScope.NONE) {
            throw new AccessDeniedException("Only ward leaders can create reports");
        }

        // Reports always belong to the creator's own ward, whatever their scope
        Ward ward = resolveUserWard(actor);
        ActivityReport report = new ActivityReport();
        report.setWard(ward);
        report.setSubmittedBy(actor);
        report.setDate(request.getDate());
        report.setCategory(request.getCategory());
        report.setTitle(request.getTitle());
        report.setDescription(request.getDescription());
        report.setStatus(request.getStatus());

        return toResponse(activityReportRepository.save(report));
    }

    @Override
    public Page<ActivityReportResponse> getReports(String actorEmail, String wardId, ActivityStatus status, ActivityCategory category, LocalDate from, LocalDate to, Pageable pageable) {
        User actor = getUser(actorEmail);
        WardScope scope = requireScope(actor, "You do not have access to ward activity reports");

        if (scope == WardScope.ALL_WARDS) {
            return activityReportRepository
                    .searchAll(wardId, status, category, from, to, pageable)
                    .map(this::toResponse);
        }

        // The requested wardId is ignored: own-ward users only ever see their ward
        Ward ward = resolveUserWard(actor);
        return activityReportRepository
                .searchByWard(ward.getId(), status, category, from, to, pageable)
                .map(this::toResponse);
    }

    @Override
    public ActivityReportResponse getReportById(Long id, String actorEmail) {
        User actor = getUser(actorEmail);
        WardScope scope = requireScope(actor, "You do not have access to ward activity reports");
        ActivityReport report = getReport(id);

        if (scope == WardScope.ALL_WARDS) {
            return toResponse(report);
        }

        Ward ward = resolveUserWard(actor);
        if (!report.getWard().getId().equals(ward.getId())) {
            throw new AccessDeniedException("You cannot view reports outside your ward");
        }
        return toResponse(report);
    }

    @Override
    public ActivityReportResponse updateReport(Long id, UpdateActivityReportRequest request, String actorEmail) {
        User actor = getUser(actorEmail);
        WardScope scope = requireScope(actor, "You do not have access to ward activity reports");
        ActivityReport report = getReport(id);

        if (scope == WardScope.ALL_WARDS) {
            if (request.getStatus() == null) {
                throw new AccessDeniedException("Representative can only update status");
            }
            report.setStatus(request.getStatus());
            return toResponse(activityReportRepository.save(report));
        }

        Ward ward = resolveUserWard(actor);
        if (!report.getWard().getId().equals(ward.getId())) {
            throw new AccessDeniedException("You cannot update reports outside your ward");
        }

        if (request.getDate() != null) report.setDate(request.getDate());
        if (request.getCategory() != null) report.setCategory(request.getCategory());
        if (request.getTitle() != null && !request.getTitle().isBlank()) report.setTitle(request.getTitle());
        if (request.getDescription() != null && !request.getDescription().isBlank()) report.setDescription(request.getDescription());
        if (request.getStatus() != null) report.setStatus(request.getStatus());

        return toResponse(activityReportRepository.save(report));
    }

    @Override
    public Map<String, Object> getDashboardSummary(String actorEmail) {
        User actor = getUser(actorEmail);
        WardScope scope = requireScope(actor, "Only representative can view dashboard summary");

        LocalDate now = LocalDate.now();
        LocalDate startOfWeek = now.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1);
        LocalDate startOfMonth = now.withDayOfMonth(1);

        Map<String, Object> summary = new HashMap<>();
        if (scope == WardScope.OWN_WARD) {
            String wardId = resolveUserWard(actor).getId();
            summary.put("totalThisWeek", activityReportRepository.countByWardIdAndDateGreaterThanEqual(wardId, startOfWeek));
            summary.put("totalThisMonth", activityReportRepository.countByWardIdAndDateGreaterThanEqual(wardId, startOfMonth));
            summary.put("reportsPerWard", activityReportRepository.countReportsPerWardForWard(wardId));
            summary.put("needsAttentionPerWard",
                    activityReportRepository.countNeedsAttentionPerWardForWard(ActivityStatus.NEEDS_ATTENTION, wardId));
            return summary;
        }
        summary.put("totalThisWeek", activityReportRepository.countByDateGreaterThanEqual(startOfWeek));
        summary.put("totalThisMonth", activityReportRepository.countByDateGreaterThanEqual(startOfMonth));
        summary.put("reportsPerWard", activityReportRepository.countReportsPerWard());
        summary.put("needsAttentionPerWard", activityReportRepository.countNeedsAttentionPerWard(ActivityStatus.NEEDS_ATTENTION));
        return summary;
    }

    private ActivityReport getReport(Long id) {
        return activityReportRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Report not found"));
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }

    WardScope scopeOf(User user) {
        Set<String> roles = user.getRoles() == null ? Set.of()
                : user.getRoles().stream().map(Role::getValue).collect(Collectors.toSet());
        if (roles.stream().anyMatch(ALL_WARDS_ROLES::contains)) {
            return WardScope.ALL_WARDS;
        }
        if (roles.stream().anyMatch(OWN_WARD_ROLES::contains)) {
            return WardScope.OWN_WARD;
        }
        return WardScope.NONE;
    }

    private WardScope requireScope(User user, String refusal) {
        WardScope scope = scopeOf(user);
        if (scope == WardScope.NONE) {
            throw new AccessDeniedException(refusal);
        }
        return scope;
    }

    /**
     * The ward set on the account by a super admin. The address is deliberately not used: users can edit
     * their own address, so it would let them choose which ward's activity they see.
     */
    private Ward resolveUserWard(User user) {
        if (user.getWard() == null) {
            throw new AccessDeniedException("Your account is not linked to a ward. Ask a super admin to set your ward");
        }
        return user.getWard();
    }

    private WardSimpleResponse toWardSimple(Ward ward) {
        WardSimpleResponse response = new WardSimpleResponse();
        response.setId(ward.getId());
        response.setName(ward.getName());
        response.setCode(ward.getId());
        return response;
    }

    /**
     * Reports can outlive the account that submitted them (for example a user deleted directly in the
     * database), and loading that missing user would fail the whole list.
     */
    private static void setSubmitter(ActivityReportResponse response, User submitter) {
        if (submitter == null) {
            response.setSubmittedByName(DELETED_USER);
            return;
        }
        try {
            response.setSubmittedByUserId(submitter.getId());
            response.setSubmittedByName(submitter.getFirstName() + " " + submitter.getLastName());
        } catch (EntityNotFoundException | ObjectNotFoundException e) {
            if (submitter instanceof HibernateProxy proxy) {
                response.setSubmittedByUserId((Long) proxy.getHibernateLazyInitializer().getIdentifier());
            }
            response.setSubmittedByName(DELETED_USER);
        }
    }

    private ActivityReportResponse toResponse(ActivityReport report) {
        ActivityReportResponse response = new ActivityReportResponse();
        response.setId(report.getId());
        response.setWardId(report.getWard().getId());
        response.setWardName(report.getWard().getName());
        setSubmitter(response, report.getSubmittedBy());
        response.setDate(report.getDate());
        response.setCategory(report.getCategory());
        response.setTitle(report.getTitle());
        response.setDescription(report.getDescription());
        response.setStatus(report.getStatus());
        response.setCreatedAt(report.getCreatedAt());
        response.setUpdatedAt(report.getUpdatedAt());
        return response;
    }
}
