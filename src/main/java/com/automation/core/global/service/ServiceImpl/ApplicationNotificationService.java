package com.automation.core.global.service.ServiceImpl;


import com.automation.events.EmailNotificationEvent;
import com.google.common.collect.ImmutableMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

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
                String status)
    {

        log.info("Sending application submitted email to {}", recipient);
            publisher.publishEvent(new EmailNotificationEvent(
                            this,
                            "request",
                            ImmutableMap.<String, String>builder()
                                    .put("recipient", recipient)
                                    .put("name", applicantName)
                                    .put("applicationType", applicationType)
                                    .put("applicationReference", applicationReference)
                                    .put("submissionDate",submissionDate.format(DateTimeFormatter.ofPattern("dd MMMM yyyy") ))
                                    .put("status", status)
                                    .put("portalUrl", "https://eprocess.space")
                                    .build()
                    )

            );
        }
    }
