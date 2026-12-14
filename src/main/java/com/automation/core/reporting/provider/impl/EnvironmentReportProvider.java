package com.automation.core.reporting.provider.impl;

import com.automation.core.basepa.repository.EnvironmentRepository;
import com.automation.core.reporting.enums.ReportSource;
import org.springframework.stereotype.Service;

/** Another name for the BASEPA report, kept for existing callers. */
@Service
public class EnvironmentReportProvider extends BasepaReportProvider {

    public EnvironmentReportProvider(EnvironmentRepository environmentRepository) {
        super(environmentRepository);
    }

    @Override
    public ReportSource getSource() {
        return ReportSource.ENVIRONMENT;
    }
}
