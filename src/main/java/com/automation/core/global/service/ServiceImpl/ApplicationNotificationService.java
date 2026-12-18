package com.automation.core.global.service.ServiceImpl;

import com.automation.core.permit.enums.PermitAction;
import com.automation.events.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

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

    /**
     * Tells the permit holder their permit was issued (on final approval), suspended, reinstated or revoked.
     *
     * @param action ISSUED, SUSPENDED, REINSTATED or REVOKED; other actions send nothing
     * @param reason shown in the email when not blank
     */
    public void sendPermitEmail(String recipient, String name, String permitName, String reference,
                                PermitAction action, String reason) {
        if (recipient == null || recipient.isBlank()) {
            log.warn("No email address for permit {}; {} email not sent", reference, action);
            return;
        }
        String[] text = switch (action) {
            case ISSUED -> new String[]{"Your application has been approved",
                    "Your permit has been issued",
                    "Your " + permitName + " application has been approved and your permit is ready. "
                            + "Sign in to the portal to download it.",
                    "ACTIVE", "#2F855A", "Download Your Permit"};
            case SUSPENDED -> new String[]{"Your permit has been suspended",
                    "Your permit has been suspended",
                    "Your " + permitName + " permit has been suspended. It is not valid until it is reinstated.",
                    "SUSPENDED", "#B7791F", "View on the Portal"};
            case REINSTATED -> new String[]{"Your permit has been reinstated",
                    "Your permit has been reinstated",
                    "Your " + permitName + " permit has been reinstated and is valid again.",
                    "ACTIVE", "#2F855A", "Download Your Permit"};
            case REVOKED -> new String[]{"Your permit has been revoked",
                    "Your permit has been revoked",
                    "Your " + permitName + " permit has been revoked and is no longer valid.",
                    "REVOKED", "#C53030", "View on the Portal"};
            default -> null;
        };
        if (text == null) {
            return;
        }
        Map<String, String> message = new HashMap<>();
        message.put("recipient", recipient);
        message.put("subject", text[0]);
        message.put("heading", text[1]);
        message.put("message", text[2]);
        message.put("status", text[3]);
        message.put("statusColour", text[4]);
        message.put("buttonText", text[5]);
        message.put("name", name == null || name.isBlank() ? "Applicant" : name);
        message.put("applicationType", permitName);
        message.put("applicationReference", reference);
        message.put("date", LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMMM yyyy")));
        message.put("reason", reason == null ? "" : reason);
        log.info("Sending permit {} email for {}", action, reference);
        publisher.publishEvent(new EmailNotificationEvent(this, "permit", message));
    }
}
