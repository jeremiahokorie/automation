package com.automation.config;

import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Makes sure the roles the application relies on exist and have permissions. This runs at startup rather
 * than as a Flyway migration because Hibernate creates part of the schema after Flyway has finished.
 * Safe to repeat: a role that already has permissions keeps exactly what was chosen for it, except GLOBALADMIN,
 * which always has every permission, and SUPERADMIN, which always has every permission but ROLE_W.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultAccessInitializer implements ApplicationRunner {

    private static final Set<String> CITIZEN = Set.of("BUS_REG_R", "BUS_REG_W", "COO_R", "COO_W", "CUST_ALLOC_R",
            "CUST_ALLOC_W", "STAT_ALLOC_R", "STAT_ALLOC_W", "ENV_R", "ENV_W", "GR_R", "SVC_R", "TRN_R", "TRN_W");

    private static final Set<String> OFFICER = Set.of("BUS_REG_R", "BUS_REG_W", "BUS_REG_A", "COO_R", "COO_W", "COO_A",
            "CUST_ALLOC_R", "CUST_ALLOC_W", "CUST_ALLOC_A", "STAT_ALLOC_R", "STAT_ALLOC_W", "STAT_ALLOC_A",
            "ENV_R", "ENV_W", "ENV_A", "GR_R", "GR_W", "GR_A", "INSP_R", "INSP_W", "INSP_A", "MDA_R", "SVC_R", "SVC_W",
            "DASH_ACCESS", "REPORT_GEN", "DN_R", "DN_W", "TRN_R", "TRN_W", "TRN_A");

    /** Everything except managing users, roles and the system, as in migration V2. */
    private static final Predicate<String> SUPER_USER = value -> Set.of("USER_R", "USER_W", "ROLE_R").contains(value)
            || !(value.startsWith("USER_") || value.startsWith("ROLE_") || Set.of("SYS_CFG", "AUDIT_LOGS").contains(value));

    /**
     * Default descriptions that changed when final approval and fees became super-admin only: old text to new text.
     * Rows are only rewritten while they still hold the old default, so text a super admin edited is kept.
     */
    static final Map<String, String[]> ROLE_DESCRIPTION_UPDATES = Map.of(
            "ADMIN", new String[]{"Manages fees, ministries, local governments and reports",
                    "Manages ministries, local governments and reports"},
            "SUPERADMIN", new String[]{"Has all permissions including user and role management",
                    "Has all permissions except managing roles, permissions and system settings"});

    /** Changing roles and permissions is for global admins only, so super admins do not hold it. */
    static final Set<String> GLOBAL_ADMIN_ONLY = Set.of("ROLE_W");
    static final Map<String, String[]> PERMISSION_DESCRIPTION_UPDATES = Map.of(
            "COO_A", new String[]{"Permission to approve/reject certificate of occupancy applications",
                    "Permission to reject certificate of occupancy applications"},
            "STAT_ALLOC_A", new String[]{"Permission to approve/reject statutory allocation applications",
                    "Permission to reject statutory allocation applications"},
            "GR_A", new String[]{"Permission to approve/reject ground rent records",
                    "Permission to reject ground rent records"});

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<Role> roles = roleRepository.findAll();
        List<Permission> permissions = permissionRepository.findAll().stream()
                .filter(permission -> permission.getValue() != null).toList();

        // The global admin is given to its first holder by docs/sql/global_admin_role.sql, never automatically
        Role globalAdmin = ensure(roles, "Global Administrator", "GLOBALADMIN",
                "Has every permission, including roles, permissions and system settings");
        grantMissing(globalAdmin, permissions);
        Role superAdmin = ensure(roles, "Super Administrator", "SUPERADMIN", ROLE_DESCRIPTION_UPDATES.get("SUPERADMIN")[1]);
        grantMissing(superAdmin, permissions.stream().filter(p -> !GLOBAL_ADMIN_ONLY.contains(p.getValue())).toList());
        revoke(superAdmin, GLOBAL_ADMIN_ONLY);
        grantDefaults(ensure(roles, "Super User", "SUPER_USER", "Has all application permissions but cannot manage users or roles"),
                permissions, SUPER_USER);
        Role admin = ensure(roles, "Administrator", "ADMIN", ROLE_DESCRIPTION_UPDATES.get("ADMIN")[1]);
        grantDefaults(admin, permissions, SUPER_USER.or("SYS_CFG"::equals));
        updateDefaultDescriptions(admin, permissions);
        String[] superAdminText = ROLE_DESCRIPTION_UPDATES.get("SUPERADMIN");
        if (superAdminText[0].equals(superAdmin.getDescription())) {
            superAdmin.setDescription(superAdminText[1]);
            roleRepository.save(superAdmin);
        }
        grantDefaults(ensure(roles, "Staff", "STAFF", "MDA staff who process and review applications"), permissions, OFFICER::contains);
        find(roles, "OFFICER").ifPresent(officer -> grantDefaults(officer, permissions, OFFICER::contains));
        Role citizen = ensure(roles, "User", "USER", "Citizen. Can create and view their own applications only");
        grantDefaults(citizen, permissions, CITIZEN::contains);

        List<User> withoutRole = userRepository.findWithoutRole();
        withoutRole.forEach(user -> user.setRoles(new ArrayList<>(List.of(citizen))));
        if (!withoutRole.isEmpty()) {
            log.info("Gave the USER role to {} accounts that had no role", withoutRole.size());
        }
    }

    private void revoke(Role role, Set<String> values) {
        if (role.getPermissions() != null && role.getPermissions().removeIf(p -> values.contains(p.getValue()))) {
            roleRepository.save(role);
            log.info("Removed {} from the {} role", values, role.getValue());
        }
    }

    private void updateDefaultDescriptions(Role admin, List<Permission> permissions) {
        String[] adminText = ROLE_DESCRIPTION_UPDATES.get("ADMIN");
        if (adminText[0].equals(admin.getDescription())) {
            admin.setDescription(adminText[1]);
            roleRepository.save(admin);
        }
        for (Permission permission : permissions) {
            String[] text = PERMISSION_DESCRIPTION_UPDATES.get(permission.getValue());
            if (text != null && text[0].equals(permission.getDescription())) {
                permission.setDescription(text[1]);
                permissionRepository.save(permission);
                log.info("Updated the description of the {} permission", permission.getValue());
            }
        }
    }

    private static Optional<Role> find(List<Role> roles, String value) {
        return roles.stream().filter(role -> value.equalsIgnoreCase(role.getValue())).min(Comparator.comparing(Role::getId));
    }

    private Role ensure(List<Role> roles, String name, String value, String description) {
        return find(roles, value).orElseGet(() -> {
            log.info("Creating the {} role", value);
            return roleRepository.save(Role.builder().name(name).value(value).description(description)
                    .permissions(new ArrayList<>()).build());
        });
    }

    private void grantDefaults(Role role, List<Permission> all, Predicate<String> defaults) {
        List<Permission> wanted = all.stream().filter(permission -> defaults.test(permission.getValue())).toList();
        if (role.permissionValues().isEmpty()) {
            grantMissing(role, wanted);
            return;
        }
        String missing = wanted.stream().map(Permission::getValue)
                .filter(value -> !role.permissionValues().contains(value)).sorted().collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            log.warn("The {} role was customised and does not have: {}", role.getValue(), missing);
        }
    }

    private void grantMissing(Role role, List<Permission> wanted) {
        if (role.getPermissions() == null) {
            role.setPermissions(new ArrayList<>());
        }
        Set<Long> held = role.getPermissions().stream().map(Permission::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Permission> missing = wanted.stream().filter(permission -> !held.contains(permission.getId())).toList();
        if (!missing.isEmpty()) {
            role.getPermissions().addAll(missing);
            roleRepository.save(role);
            log.info("Gave {} permissions to the {} role", missing.size(), role.getValue());
        }
    }
}
