package com.automation.config;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/** Refuses dismissing permit flags with a clear 403 message. Must be a bean: method security looks the handler up in the context. */
@Component
public class FlagDismissDeniedHandler implements MethodAuthorizationDeniedHandler {

    public static final String MESSAGE = "Only a super admin can dismiss flags";

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(MESSAGE);
    }
}
