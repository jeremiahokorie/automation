package com.automation.events;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Getter
public class EmailNotificationEvent extends ApplicationEvent {

    private final String type;
    private final Map<String, String> message;

    public EmailNotificationEvent(Object source, String type, Map<String, String> message) {
        super(source);
        this.message = message;
        this.type = type;
    }

    public EmailNotificationEvent(
            Object source,
            String recipient,
            String name,
            String applicationType,
            String applicationReference,
            LocalDate submissionDate,
            String status
    ) {
        super(source);
        this.type = "request";

        this.message = Map.of(
                "recipient", recipient,
                "name", name,
                "applicationType", applicationType,
                "applicationReference", applicationReference,
                "submissionDate", submissionDate.format(
                        DateTimeFormatter.ofPattern("dd MMMM yyyy")
                ),
                "status", status,
                "portalUrl", "https://eprocess.space"
        );
    }

    public EmailNotificationEvent(Object source, Map<String, String> message) {
        super(source);
        this.message = message;
        this.type = "default";
    }

}