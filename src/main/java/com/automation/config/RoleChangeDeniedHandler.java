package com.automation.config;

import com.automation.util.SecurityUtils;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Refuses creating or changing roles and permissions to everyone but global admins with a clear 403 message. Use
 * with {@code @HandleAuthorizationDenied(handlerClass = RoleChangeDeniedHandler.class)} next to
 * {@code @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)}.
 */
@Component
public class RoleChangeDeniedHandler implements MethodAuthorizationDeniedHandler {

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(SecurityUtils.ROLES_DENIED);
    }
}
