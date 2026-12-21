package com.automation.core.demandnotice.dto.response;

import com.automation.core.demandnotice.enums.ServiceMethod;

import java.time.LocalDateTime;

public record ServiceDetails(LocalDateTime servedAt, ServiceMethod method, String servedTo, String servedBy, String proof,
                             String recordedBy) {
}
