package com.automation.config;

import com.automation.util.SecurityUtils;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Refuses final approvals with a clear 403 message. Use with
 * {@code @HandleAuthorizationDenied(handlerClass = FinalApprovalDeniedHandler.class)} next to
 * {@code @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)}. Must be a bean: method security looks the handler up in the context.
 */
@Component
public class FinalApprovalDeniedHandler implements MethodAuthorizationDeniedHandler {

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(SecurityUtils.FINAL_APPROVAL_DENIED);
    }
}
