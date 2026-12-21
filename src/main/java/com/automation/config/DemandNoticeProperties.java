package com.automation.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Statutory periods for demand notices, in days. Set them to what the revenue law in force requires; the notice
 * prints them and the system enforces them. They are counted from the day the notice is served.
 */
@ConfigurationProperties(prefix = "demand-notice")
@Component
@Data
public class DemandNoticeProperties {

    /** Days after service the payer has to pay. */
    private int paymentWindowDays = 30;

    /** Days after service the payer has to object. */
    private int objectionWindowDays = 30;

    /** Days a final notice gives before enforcement can be authorised. */
    private int finalNoticeDays = 14;

    /** Government or authority named on the notice. Blank uses the portal name from the branding settings. */
    private String authorityName;
}
