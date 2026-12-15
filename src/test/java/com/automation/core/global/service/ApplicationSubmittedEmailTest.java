package com.automation.core.global.service;

import com.automation.core.global.service.ServiceImpl.EmailSenderService;
import com.automation.core.global.service.ServiceImpl.NotificationService;
import com.automation.events.EmailNotificationEvent;
import freemarker.template.Configuration;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Renders the real FreeMarker template, so a missing template variable fails the test. */
class ApplicationSubmittedEmailTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailSenderService emailSender = new EmailSenderService(
                new Configuration(Configuration.VERSION_2_3_32), new SimpleMailMessage(), mailSender);
        notificationService = new NotificationService(emailSender);
        ReflectionTestUtils.setField(notificationService, "emailFrom", "Portal <portal@example.com>");
    }

    @Test
    void sendsEmailWithAllApplicationDetails() throws Exception {
        notificationService.NewApplicationNotificationEmail(event());

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        assertEquals("ada@example.com", sent.getValue().getAllRecipients()[0].toString());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sent.getValue().writeTo(out);
        String body = out.toString();
        for (String expected : new String[]{
                "Dear Ada", "School Registration", "REF-42", "05 March 2026", "PENDING", "https://eprocess.space"}) {
            assertTrue(body.contains(expected), "missing from email: " + expected);
        }
    }

    @Test
    void mailFailureDoesNotPropagateToTheApplicationRequest() {
        doThrow(new MailAuthenticationException("bad credentials")).when(mailSender).send(any(MimeMessage.class));

        assertDoesNotThrow(() -> notificationService.NewApplicationNotificationEmail(event()));
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void newStaffReceiveTheirDefaultPasswordExactlyAsSet() throws Exception {
        ReflectionTestUtils.setField(notificationService, "portalUrl", "https://portal.example.com");
        notificationService.sendNewAdminUserNotificationEmail(new EmailNotificationEvent(this, "welcome-admin", Map.of(
                "recipient", "staff@example.com", "name", "Ngozi Eze", "role", "Staff", "password", "a<b&c9xyz")));

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        sent.getValue().writeTo(out);
        String body = out.toString();
        for (String expected : new String[]{
                "Dear Ngozi Eze", "staff@example.com", "<strong>a&lt;b&amp;c9xyz</strong>", "https://portal.example.com"}) {
            assertTrue(body.contains(expected), "missing from email: " + expected);
        }
    }

    private EmailNotificationEvent event() {
        return new EmailNotificationEvent(this, "ada@example.com", "ada", "School Registration",
                "REF-42", LocalDate.of(2026, 3, 5), "PENDING");
    }
}
