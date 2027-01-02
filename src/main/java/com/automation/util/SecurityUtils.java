package com.automation.util;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;

/**
 * Utility class for retrieving the currently authenticated user's identity and roles.
 */
public class SecurityUtils {

    private SecurityUtils() {
        // Private constructor to prevent instantiation
    }

    /**
     * Retrieves the email (username) of the currently authenticated user.
     * @return the user's email or null if not authenticated.
     */
    public static String getCurrentUserEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication != null) ? authentication.getName() : null;
    }

    // Access is decided by permissions, so changing a role's permissions takes effect on the next request.
    // ROLE_SUPERADMIN is always allowed, so a super admin cannot be locked out.

    /**
     * For {@code @PreAuthorize} on final approvals and fee changes. Pair it with {@code @HandleAuthorizationDenied}
     * and {@link com.automation.config.FinalApprovalDeniedHandler} or {@link com.automation.config.FeeChangeDeniedHandler}
     * so a refusal carries the message below instead of "Access Denied".
     */
    public static final String IS_SUPER_ADMIN = "hasAuthority('ROLE_SUPERADMIN')";

    public static final String FINAL_APPROVAL_DENIED = "Only a super admin can give final approval";

    public static final String FEE_CHANGE_DENIED = "Only a super admin can change fees";

    // --- Global admin: above super admin ---
    // A global admin also holds ROLE_SUPERADMIN (CustomUserDetailsService adds it), so every super-admin check
    // passes for them. Only roles and permissions, system settings and the two top roles are global-admin only.

    /** Role values that only a global admin may give, take away, or manage the holders of. */
    public static final Set<String> TOP_ROLES = Set.of("GLOBALADMIN", "SUPERADMIN");

    /** For {@code @PreAuthorize} on system settings and on creating or changing roles and permissions. */
    public static final String IS_GLOBAL_ADMIN = "hasAuthority('ROLE_GLOBALADMIN')";

    public static final String SETTINGS_DENIED = "Only a global admin can manage system settings";

    public static final String ROLES_DENIED = "Only a global admin can create or change roles and permissions";

    public static final String TOP_ROLE_DENIED = "Only a global admin can give or remove the Global Admin and Super Admin roles";

    public static final String TOP_USER_DENIED = "Only a global admin can change or delete a global admin or super admin account";

    public static final String OVERRIDE_DENIED = "Only a global admin can see or override applications pending approval";

    public static boolean isGlobalAdmin() {
        return hasAny("ROLE_GLOBALADMIN");
    }

    /** Service-level guard for global-admin-only code paths, so they stay protected whoever calls them. */
    public static void requireGlobalAdmin(String refusal) {
        if (!isGlobalAdmin()) {
            throw new AccessDeniedException(refusal);
        }
    }

    /** Service-level guard for code paths that approve or change fees, so they stay protected whoever calls them. */
    public static void requireSuperAdmin(String refusal) {
        if (!isSuperAdmin()) {
            throw new AccessDeniedException(refusal);
        }
    }

    /** For {@code @PreAuthorize} on endpoints that process applications. */
    public static final String IS_OFFICER = "hasAnyAuthority('ROLE_SUPERADMIN', 'INSP_W', 'INSP_A')";

    /** For {@code @PreAuthorize} on lists of everyone's applications. */
    public static final String CAN_VIEW_ALL_APPLICATIONS = "hasAnyAuthority('ROLE_SUPERADMIN', 'INSP_R')";

    /** For {@code @PreAuthorize} on ministries, wards, fees and other portal settings. */
    public static final String CAN_CONFIGURE = "hasAnyAuthority('ROLE_SUPERADMIN', 'SYS_CFG')";

    /** The only authority held by someone still using a default password; JwtAuthenticationFilter acts on it. */
    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    /** For {@code @PreAuthorize} on reports that cover every applicant. */
    /** Demand notices: staff read with DN_R, and prepare, issue, serve and revise with DN_W. Decisions are super admin only. */
    public static final String CAN_READ_DEMAND_NOTICES = "hasAnyAuthority('ROLE_SUPERADMIN', 'DN_R', 'DN_W')";

    public static final String CAN_WRITE_DEMAND_NOTICES = "hasAnyAuthority('ROLE_SUPERADMIN', 'DN_W')";

    public static final String CAN_VIEW_ALL_REPORTS = "hasAnyAuthority('ROLE_SUPERADMIN', 'REPORT_GEN')";

    public static boolean canViewAllReports() {
        return hasAny("ROLE_SUPERADMIN", "REPORT_GEN");
    }

    /** Same check as {@link #CAN_CONFIGURE}. */
    public static boolean canConfigure() {
        return hasAny("ROLE_SUPERADMIN", "SYS_CFG");
    }

    /** Whether the caller holds the role with this value. Used for approval levels, which name roles. */
    public static boolean hasRole(String value) {
        return value != null && hasAny("ROLE_" + value);
    }

    /** The values of the roles the caller holds. */
    public static Set<String> currentRoles() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(java.util.stream.Collectors.toSet());
    }

    public static boolean isSuperAdmin() {
        return hasAny("ROLE_SUPERADMIN");
    }

    /** Officers and admins see everyone's applications; citizens only their own. */
    public static boolean canViewAllApplications() {
        return hasAny("ROLE_SUPERADMIN", "INSP_R");
    }

    private static boolean hasAny(String... authorities) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Set.of(authorities)::contains);
    }
}
