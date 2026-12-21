package com.automation.config;

import com.automation.core.demandnotice.service.DemandNoticeSupport;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.method.MethodAuthorizationDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Gives the 403 a clear message when someone other than a super admin or global admin tries to approve or reject a
 * demand notice, a waiver, concession or cancellation, decide an objection or authorise enforcement.
 */
@Component
public class DemandNoticeDecisionDeniedHandler implements MethodAuthorizationDeniedHandler {

    @Override
    public Object handleDeniedInvocation(MethodInvocation methodInvocation, AuthorizationResult authorizationResult) {
        throw new AccessDeniedException(DemandNoticeSupport.DECISION_DENIED);
    }
}
