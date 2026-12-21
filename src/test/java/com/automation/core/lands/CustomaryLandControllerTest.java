package com.automation.core.lands;

import com.automation.core.global.exception.GlobalExceptionHandler;
import com.automation.core.lands.controller.LandApplicationController;
import com.automation.core.lands.dto.response.LandSubmissionResponse;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.service.service.LandApplicationService;
import com.automation.core.payment.dto.response.ApplicationPaymentInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** What the customary land endpoints receive from a real multipart request, and how documents are served. */
class CustomaryLandControllerTest {

    private LandApplicationService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        service = mock(LandApplicationService.class);
        when(service.submitCustomaryApplication(any(), any()))
                .thenReturn(new LandSubmissionResponse(7L, Map.of("passportPhoto", "Uploaded Successfully"), mock(ApplicationPaymentInfo.class)));
        mvc = MockMvcBuilders.standaloneSetup(new LandApplicationController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void documentsSentAsNamedPartsReachTheService() throws Exception {
        mvc.perform(multipart("/api/land/submit-customary")
                        .file(new MockMultipartFile("data", "blob", "application/json", "{\"firstName\":\"Ada\",\"lastName\":\"Obi\"}".getBytes()))
                        .file(new MockMultipartFile("passportPhoto", "me.jpg", "image/jpeg", new byte[]{1}))
                        .file(new MockMultipartFile("taxClearance", "tax.pdf", "application/pdf", new byte[]{2})))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formId").value(7))
                .andExpect(jsonPath("$.uploads.passportPhoto").value("Uploaded Successfully"));

        ArgumentCaptor<Map<String, MultipartFile>> files = ArgumentCaptor.forClass(Map.class);
        verify(service).submitCustomaryApplication(any(), files.capture());
        assertTrue(files.getValue().keySet().containsAll(java.util.Set.of("passportPhoto", "taxClearance")), files.getValue().keySet().toString());
        assertEquals("me.jpg", files.getValue().get("passportPhoto").getOriginalFilename());
    }

    @Test
    void applicationWithoutDocumentsStillWorks() throws Exception {
        mvc.perform(multipart("/api/land/submit-customary")
                        .file(new MockMultipartFile("data", "", "application/json", "{\"firstName\":\"Ada\"}".getBytes())))
                .andExpect(status().isOk());
    }

    @Test
    void documentIsServedInlineWithItsType() throws Exception {
        LandDocument document = new LandDocument();
        document.setFieldName("taxClearance");
        document.setFileName("tax clearance 2026.pdf");
        document.setContentType("application/pdf");
        document.setContent(new byte[]{'%', 'P', 'D', 'F'});
        when(service.getCustomaryDocument(7L, "taxClearance")).thenReturn(document);

        mvc.perform(get("/api/land/customary/7/documents/taxClearance"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[]{'%', 'P', 'D', 'F'}))
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline; filename=")));
    }
}
