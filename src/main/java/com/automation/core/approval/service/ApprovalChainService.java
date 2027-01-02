package com.automation.core.approval.service;

import com.automation.core.approval.dto.request.SaveApprovalChainRequest;
import com.automation.core.approval.dto.response.ApprovalChainResponse;
import com.automation.core.approval.dto.response.ApproverRoleResponse;
import com.automation.core.approval.model.ApprovalLevel;
import com.automation.core.approval.repository.ApprovalLevelRepository;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.Role;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.service.SettingsEditor;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** The approval chain of each service, managed by global admins. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalChainService {

    public static final int MAX_LEVELS = 20;

    private final ApprovalLevelRepository levels;
    private final RoleRepository roles;
    private final UserRepository users;
    private final SettingsEditor editor;

    @Transactional(readOnly = true)
    public List<ApprovalChainResponse> list() {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        return ServiceType.applications().stream().map(this::chain).toList();
    }

    /** Roles a level can name: those that may open applications (INSP_R). */
    @Transactional(readOnly = true)
    public List<ApproverRoleResponse> approverRoles() {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        return roles.findAll().stream()
                .filter(role -> role.permissionValues().contains("INSP_R"))
                .map(role -> new ApproverRoleResponse(role.getValue(), role.getName(),
                        users.countDistinctByRoles_Value(role.getValue())))
                .sorted(Comparator.comparing(ApproverRoleResponse::value))
                .toList();
    }

    /** Replaces the chain. Applications already paid keep the one they started with. */
    @Transactional
    public ApprovalChainResponse save(String serviceType, SaveApprovalChainRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        ServiceType type = parse(serviceType);
        if (request == null || request.levels() == null) {
            throw bad("Send the levels, or an empty list to remove them");
        }
        if (request.levels().size() > MAX_LEVELS) {
            throw bad("A service can have at most " + MAX_LEVELS + " approval levels");
        }
        LocalDateTime now = LocalDateTime.now();
        String by = editor.displayName();
        List<ApprovalLevel> chain = new ArrayList<>();
        for (SaveApprovalChainRequest.Level level : request.levels()) {
            int number = chain.size() + 1;
            String name = level == null || level.name() == null ? "" : level.name().strip();
            if (name.isEmpty() || name.length() > 100) {
                throw bad("Level " + number + ": give a name of 1 to 100 characters");
            }
            Role role = level.roleValue() == null ? null : roles.findFirstByValueOrderByIdAsc(level.roleValue()).orElse(null);
            if (role == null) {
                throw bad("Level " + number + ": choose an existing role");
            }
            if (!role.permissionValues().contains("INSP_R")) {
                throw bad("Level " + number + ": the role " + role.getName()
                        + " cannot open applications. Give it the INSP_R permission first");
            }
            chain.add(ApprovalLevel.builder().serviceType(type.name()).levelNo(number).name(name)
                    .roleValue(role.getValue()).updatedBy(by).updatedAt(now).build());
        }
        levels.deleteChain(type.name());
        levels.saveAll(chain);
        log.info("{} set {} approval levels for {}", editor.email(), chain.size(), type);
        return chain(type);
    }

    private ApprovalChainResponse chain(ServiceType type) {
        List<ApprovalLevel> chain = levels.findByServiceTypeOrderByLevelNoAsc(type.name());
        return new ApprovalChainResponse(type, type.getLabel(), ministry(type),
                chain.stream().map(level -> new ApprovalChainResponse.Level(level.getLevelNo(), level.getName(),
                        level.getRoleValue(),
                        roles.findFirstByValueOrderByIdAsc(level.getRoleValue()).map(Role::getName).orElse(null),
                        users.countDistinctByRoles_Value(level.getRoleValue()))).toList(),
                chain.isEmpty() ? null : chain.get(0).getUpdatedBy(),
                chain.isEmpty() ? null : chain.get(0).getUpdatedAt());
    }

    private static String ministry(ServiceType type) {
        SignatoryKey key = switch (type) {
            case COMMERCE_BUSINESS, COMMERCE_BUSINESS_RENEWAL -> SignatoryKey.COMMERCE;
            case BASEPA_ENV, BASEPA_ENV_RENEWAL -> SignatoryKey.ENVIRONMENT;
            case SCHOOL_REG, LESSON_CENTRE_REG -> SignatoryKey.EDUCATION;
            case HEALTH_FACILITY_REG, RESEARCH_ETHICS -> SignatoryKey.HEALTH;
            case LANDS_CUSTOMARY, LANDS_STATUTORY -> SignatoryKey.LANDS;
            case TRANSPORT_VEHICLE_LICENCE, TRANSPORT_VEHICLE_LICENCE_RENEWAL -> SignatoryKey.TRANSPORTATION;
            case DEMAND_NOTICE -> throw new IllegalArgumentException("Not an application");
        };
        return key.ministry();
    }

    private static ServiceType parse(String value) {
        return Arrays.stream(ServiceType.values())
                .filter(type -> type != ServiceType.DEMAND_NOTICE && type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unknown service"));
    }

    private static ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}
