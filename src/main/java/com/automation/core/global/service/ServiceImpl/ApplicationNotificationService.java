package com.automation.core.global.service.ServiceImpl;

import com.automation.events.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApplicationNotificationService {

    private final ApplicationEventPublisher publisher;

    public void sendApplicationSubmittedEmail(
            String recipient,
            String applicantName,
            String applicationType,
            String applicationReference,
            LocalDate submissionDate,
            String status) {
        log.info("Sending application submitted email for {}", applicationReference);
        publisher.publishEvent(new EmailNotificationEvent(this, recipient,
                applicantName == null || applicantName.isBlank() ? "Applicant" : applicantName,
                applicationType, applicationReference, submissionDate, status));
    }
}
