package com.automation.config;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/** Refuses permit status changes with a clear 403 message. Must be a bean: method security looks the handler up in the context. */
@Component
public class PermitStatusDeniedHandler implements MethodAuthorizationDeniedHandler {

    public static final String MESSAGE = "Only a super admin can suspend, reinstate or revoke a permit";

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(MESSAGE);
    }
}
