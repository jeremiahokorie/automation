package com.automation.core.lands.dto.response;

import com.automation.core.payment.dto.response.ApplicationPaymentInfo;

import java.util.Map;

public record LandSubmissionResponse(Long formId, Map<String, String> uploads, ApplicationPaymentInfo payment) {
}
