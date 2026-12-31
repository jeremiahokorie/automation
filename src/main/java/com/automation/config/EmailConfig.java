package com.automation.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Objects;
import java.util.Properties;

@Configuration
@RequiredArgsConstructor
public class EmailConfig {
    private final Environment env;

    @Bean
    public JavaMailSender sendMailConfig(){
        JavaMailSenderImpl javaMailSender = new JavaMailSenderImpl();
        javaMailSender.setHost(env.getProperty("spring.mail.host"));
        javaMailSender.setPort(Integer.parseInt(Objects.requireNonNull(env.getProperty("spring.mail.port"))));
        javaMailSender.setUsername(env.getProperty("spring.mail.username"));
        javaMailSender.setPassword(env.getProperty("spring.mail.password"));
        applySecurity(javaMailSender.getJavaMailProperties(), javaMailSender.getPort());
        Properties props = javaMailSender.getJavaMailProperties();
        // Emails are sent while the user waits, so do not hang on a slow mail server
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        // mail.debug must stay off: it logs whole messages, including default passwords
        return javaMailSender;
    }

    /**
     * Port 465 (the portal's mailbox) uses SSL from the first byte; any other port, such as 587,
     * starts in plain text and must upgrade with STARTTLS. Either way the server's certificate
     * must match its host name, and the password is only sent over the encrypted connection.
     */
    static void applySecurity(Properties props, int port) {
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (port == 465) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.ssl.checkserveridentity", "true");
            props.remove("mail.smtp.starttls.enable");
            props.remove("mail.smtp.starttls.required");
        } else {
            props.put("mail.smtp.ssl.enable", "false");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.ssl.checkserveridentity", "true");
        }
    }

    @Bean
    public SimpleMailMessage simpleMailMessage() {
        return new SimpleMailMessage();
    }
}
