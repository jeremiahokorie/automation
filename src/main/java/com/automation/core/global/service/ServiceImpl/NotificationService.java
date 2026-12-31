package com.automation.core.global.service.ServiceImpl;

import com.automation.core.global.model.MailModel;
import com.automation.events.EmailNotificationEvent;
import com.automation.events.SmsNotificationEvent;
import com.automation.util.integration.InfoBipSendSmsDestinationRequest;
import com.automation.util.integration.InfoBipSendSmsMessageRequest;
import com.automation.util.integration.InfoBipSendSmsRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final EmailSenderService emailService;

//    @Autowired
//    private final InfoBipIntegration infoBip;

    @Value("${spring.mail.sender}")
    String emailFrom;

    @Value("${portal.url}")
    String portalUrl;


    @Async
    @EventListener(condition = "#event.type eq 'request'")
    public void NewApplicationNotificationEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject("Application Successfully Submitted");
        model.setUseTemplate(true);
        model.setTemplateName("applicationSubmitted.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        // applicationSubmitted.ftl needs every field carried by the event
        Map<String, String> mailMap = new HashMap<>(mailInfo);
        mailMap.put("name", StringUtils.capitalize(mailInfo.get("name")));
        // The link goes to the portal this server belongs to (portal.url), as in the other emails
        mailMap.put("portalUrl", portalUrl);

        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

    @Async
    @EventListener(condition = "#event.type eq 'welcome'")
    public void sendNewUserNotificationEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject("Welcome to Abia State Mda Portal");
        model.setUseTemplate(true);
        model.setTemplateName("SignUpWelcomePage.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        Map<String, String> mailMap = new HashMap<>();
        mailMap.put("portalUrl", portalUrl);
        mailMap.put("name", StringUtils.capitalize(mailInfo.get("name")));
        mailMap.put("url", StringUtils.capitalize(mailInfo.get("url")));

        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

    @Async
    @EventListener(condition = "#event.type eq 'password'")
    public void sendUserResetTokenNotificationEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject("Welcome to Bauchi Mda Portal");
        model.setUseTemplate(true);
        model.setTemplateName("welcomePage.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        Map<String, String> mailMap = new HashMap<>();
        mailMap.put("name", StringUtils.capitalize(mailInfo.get("name")));
        mailMap.put("url", StringUtils.capitalize(mailInfo.get("url")));

        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

    @Async
    @EventListener(condition = "#event.type eq 'welcome-admin'")
    public void sendNewAdminUserNotificationEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject("Your Abia State MDA Portal account");
        model.setUseTemplate(true);
        model.setTemplateName("adminAccountCreated.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        Map<String, String> mailMap = new HashMap<>(mailInfo);
        mailMap.put("portalUrl", portalUrl);

        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

    @Async
    @EventListener(condition = "#event.type eq 'permit'")
    public void sendPermitNotificationEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject(mailInfo.get("subject"));
        model.setUseTemplate(true);
        model.setTemplateName("permitNotification.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        // permitNotification.ftl uses every key ApplicationNotificationService.sendPermitEmail sets
        Map<String, String> mailMap = new HashMap<>(mailInfo);
        mailMap.put("name", StringUtils.capitalize(mailInfo.get("name")));
        mailMap.put("portalUrl", portalUrl);

        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

    @Async
    @EventListener(condition = "#event.type eq 'demand-notice'")
    public void sendDemandNoticeEmail(EmailNotificationEvent event) {
        Map<String, String> mailInfo = event.getMessage();
        MailModel model = new MailModel();
        model.setFrom(emailFrom);
        model.setSubject(mailInfo.get("subject"));
        model.setUseTemplate(true);
        model.setTemplateName("demandNotice.ftl");
        model.setTo(new String[]{mailInfo.get("recipient")});
        // demandNotice.ftl uses every key DemandNoticeNotifier.send sets
        Map<String, String> mailMap = new HashMap<>(mailInfo);
        mailMap.put("portalUrl", portalUrl);
        model.setMessageMap(mailMap);
        emailService.sendEmail(model);
    }

//    @Async
//    @EventListener()
//    public void smsNotificationHandler(SmsNotificationEvent event) {
//        infoBip.sendSms(InfoBipSendSmsRequest.builder()
//                .messages(Collections.singletonList(InfoBipSendSmsMessageRequest.builder()
//                        .destinations(Collections.singletonList(InfoBipSendSmsDestinationRequest.builder().to(event.getMessage().get("recipient")).build()))
//                        .text(event.getMessage().get("message"))
//                        .build()
//                ))
//                .build());
//
//    }
}
