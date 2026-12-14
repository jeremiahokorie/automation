package com.automation.core.reporting.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.reporting.enums.ReportSource;
import com.automation.core.reporting.provider.ReportProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportingDispatcher {
    private final Map<ReportSource, ReportProvider> providers = new EnumMap<>(ReportSource.class);

    public ReportingDispatcher(List<ReportProvider> providerList) {
        providerList.forEach(p -> providers.put(p.getSource(), p));
    }

    public ReportProvider getProvider(ReportSource source) {
        if (source == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a report source");
        }
        ReportProvider provider = providers.get(source);
        if (provider == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Report source not supported: " + source);
        }
        return provider;
    }
}
