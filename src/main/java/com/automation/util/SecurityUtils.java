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

    /** For {@code @PreAuthorize} on endpoints that process applications. */
    public static final String IS_OFFICER = "hasAnyAuthority('INSP_W', 'INSP_A', 'ROLE_SUPERADMIN', 'ROLE_SUPER_USER', 'ROLE_ADMIN', 'ROLE_STAFF', 'ROLE_OFFICER')";

    /** For {@code @PreAuthorize} on reports that cover every applicant. */
    public static final String CAN_VIEW_ALL_REPORTS = "hasAnyAuthority('REPORT_GEN', 'ROLE_SUPERADMIN', 'ROLE_SUPER_USER', 'ROLE_ADMIN')";

    public static boolean canViewAllReports() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(Set.of("REPORT_GEN", "ROLE_SUPERADMIN", "ROLE_SUPER_USER", "ROLE_ADMIN")::contains);
    }

    public static boolean isSuperAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_SUPERADMIN".equals(authority.getAuthority()));
    }

    /**
     * Checks if the currently authenticated user has administrative privileges.
     * @return true if the user has ROLE_ADMIN or ROLE_SUPERADMIN.
     */
    public static boolean isAdminOrSuperAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(auth -> "ROLE_ADMIN".equals(auth) || "ROLE_SUPERADMIN".equals(auth));
    }
}
