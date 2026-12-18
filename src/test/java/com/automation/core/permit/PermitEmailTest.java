package com.automation.core.permit;

import com.automation.core.global.service.ServiceImpl.ApplicationNotificationService;
import com.automation.core.permit.enums.PermitAction;
import com.automation.events.EmailNotificationEvent;
import freemarker.template.Configuration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The permit email for each action renders with the values ApplicationNotificationService sends. */
class PermitEmailTest {

    @Test
    void everyPermitEmailRenders() throws Exception {
        Configuration freemarker = new Configuration(Configuration.VERSION_2_3_32);
        freemarker.setClassForTemplateLoading(getClass(), "/templates");

        for (PermitAction action : new PermitAction[]{PermitAction.ISSUED, PermitAction.SUSPENDED, PermitAction.REINSTATED, PermitAction.REVOKED}) {
            ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
            String reason = action == PermitAction.ISSUED ? null : "Unsafe building";
            new ApplicationNotificationService(publisher)
                    .sendPermitEmail("owner@x.ng", "ada", "School Registration", "TRK-1", action, reason);

            ArgumentCaptor<EmailNotificationEvent> event = ArgumentCaptor.forClass(EmailNotificationEvent.class);
            verify(publisher).publishEvent(event.capture());
            assertEquals("permit", event.getValue().getType());
            // NotificationService adds portalUrl before rendering
            Map<String, String> model = new HashMap<>(event.getValue().getMessage());
            model.put("portalUrl", "https://portal.example");

            String html = FreeMarkerTemplateUtils.processTemplateIntoString(freemarker.getTemplate("permitNotification.ftl"), model);
            assertTrue(html.contains("TRK-1") && html.contains("School Registration") && html.contains(model.get("heading")), action.name());
            assertEquals(reason != null, html.contains("Unsafe building"), action.name());
        }
    }

    @Test
    void noAddressNoEmail() {
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        new ApplicationNotificationService(publisher).sendPermitEmail(" ", "ada", "School Registration", "TRK-1", PermitAction.ISSUED, null);
        verifyNoInteractions(publisher);
    }
}
