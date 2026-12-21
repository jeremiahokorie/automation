package com.automation.core.demandnotice.service;

import com.automation.core.demandnotice.model.DemandNotice;
import com.automation.events.EmailNotificationEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Emails the payer about their notice with demandNotice.ftl. Sent only once the change is committed, so the payer is
 * never told about something that was rolled back, and a mail failure never undoes the change.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemandNoticeNotifier {

    public static final String EVENT_TYPE = "demand-notice";

    private final ApplicationEventPublisher publisher;

    /**
     * @param status shown as the notice's state, for example "ISSUED"
     * @param colour hex colour for the status
     * @param reason optional extra line, shown as "Details"
     */
    public void send(DemandNotice notice, String subject, String message, String status, String colour, String reason) {
        String recipient = notice.getPayerEmail();
        if (recipient == null || recipient.isBlank()) {
            log.warn("Demand notice {} has no payer email; '{}' not sent", notice.getNoticeNumber(), subject);
            return;
        }
        Map<String, String> fields = new HashMap<>();
        fields.put("recipient", recipient);
        fields.put("subject", subject);
        fields.put("heading", subject);
        fields.put("message", message);
        fields.put("status", status);
        fields.put("statusColour", colour);
        fields.put("name", notice.getPayerName() == null ? "Payer" : notice.getPayerName());
        fields.put("noticeNumber", notice.getNoticeNumber() == null ? "" : notice.getNoticeNumber());
        fields.put("noticeType", notice.getType().name().equals("CONSOLIDATED") ? "Consolidated Demand Notice" : "Demand Notice");
        fields.put("amountDue", money(notice.balance(), notice.getCurrency()));
        fields.put("dueDate", notice.getDueDate() == null ? "" : notice.getDueDate().format(DateTimeFormatter.ofPattern("dd MMMM yyyy")));
        fields.put("date", LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMMM yyyy")));
        fields.put("reason", reason == null ? "" : reason);

        Runnable publish = () -> {
            try {
                publisher.publishEvent(new EmailNotificationEvent(this, EVENT_TYPE, fields));
            } catch (RuntimeException e) {
                log.error("Could not send '{}' for demand notice {}: {}", subject, notice.getNoticeNumber(), e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish.run();
                }
            });
        } else {
            publish.run();
        }
    }

    static String money(BigDecimal amount, String currency) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.UK);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return ("NGN".equals(currency) ? "₦" : currency + " ") + format.format(amount);
    }
}
