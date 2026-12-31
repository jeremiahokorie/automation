package com.automation.config;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class EmailConfigTest {

    private static JavaMailSenderImpl sender(String port) {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.mail.host", "transoragroup.com")
                .withProperty("spring.mail.port", port)
                .withProperty("spring.mail.username", "donotreply@transoragroup.com")
                .withProperty("spring.mail.password", "test-only");
        return (JavaMailSenderImpl) new EmailConfig(env).sendMailConfig();
    }

    @Test
    void port465UsesSslFromTheStartAndChecksTheCertificate() {
        JavaMailSenderImpl mail = sender("465");
        Properties props = mail.getJavaMailProperties();

        assertThat(mail.getHost()).isEqualTo("transoragroup.com");
        assertThat(mail.getPort()).isEqualTo(465);
        assertThat(mail.getUsername()).isEqualTo("donotreply@transoragroup.com");
        assertThat(props.getProperty("mail.smtp.ssl.enable")).isEqualTo("true");
        assertThat(props.getProperty("mail.smtp.ssl.checkserveridentity")).isEqualTo("true");
        assertThat(props.getProperty("mail.smtp.auth")).isEqualTo("true");
        // STARTTLS does not apply on a connection that is already encrypted
        assertThat(props).doesNotContainKeys("mail.smtp.starttls.enable", "mail.smtp.starttls.required");
        assertThat(props.getProperty("mail.smtp.connectiontimeout")).isEqualTo("10000");
    }

    @Test
    void otherPortsMustUpgradeWithStartTls() {
        Properties props = sender("587").getJavaMailProperties();

        assertThat(props.getProperty("mail.smtp.ssl.enable")).isEqualTo("false");
        assertThat(props.getProperty("mail.smtp.starttls.enable")).isEqualTo("true");
        // Never fall back to sending the password in plain text
        assertThat(props.getProperty("mail.smtp.starttls.required")).isEqualTo("true");
        assertThat(props.getProperty("mail.smtp.ssl.checkserveridentity")).isEqualTo("true");
    }
}
