package com.automation.config;

import com.automation.util.SecurityUtils;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Refuses portal settings (branding, payment) to everyone but super admins with a clear 403 message. Use with
 * {@code @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)} next to
 * {@code @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)}.
 */
@Component
public class SettingsChangeDeniedHandler implements MethodAuthorizationDeniedHandler {

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(SecurityUtils.SETTINGS_DENIED);
    }
}
