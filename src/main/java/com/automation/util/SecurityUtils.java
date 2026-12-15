package com.automation.util;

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

    /** For {@code @PreAuthorize} on endpoints that process applications. */
    public static final String IS_OFFICER = "hasAnyAuthority('ROLE_SUPERADMIN', 'INSP_W', 'INSP_A')";

    /** For {@code @PreAuthorize} on lists of everyone's applications. */
    public static final String CAN_VIEW_ALL_APPLICATIONS = "hasAnyAuthority('ROLE_SUPERADMIN', 'INSP_R')";

    /** For {@code @PreAuthorize} on ministries, wards, fees and other portal settings. */
    public static final String CAN_CONFIGURE = "hasAnyAuthority('ROLE_SUPERADMIN', 'SYS_CFG')";

    /** The only authority held by someone still using a default password; JwtAuthenticationFilter acts on it. */
    public static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    /** For {@code @PreAuthorize} on reports that cover every applicant. */
    public static final String CAN_VIEW_ALL_REPORTS = "hasAnyAuthority('ROLE_SUPERADMIN', 'REPORT_GEN')";

    public static boolean canViewAllReports() {
        return hasAny("ROLE_SUPERADMIN", "REPORT_GEN");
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
