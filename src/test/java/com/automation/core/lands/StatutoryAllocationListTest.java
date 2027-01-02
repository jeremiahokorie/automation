package com.automation.core.lands;

import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lands.dto.response.StatutoryApplicationResponse;
import com.automation.core.lands.model.StatutoryAllocationApplication;
import com.automation.core.lands.repository.*;
import com.automation.core.lands.service.service.StorageService;
import com.automation.core.lands.service.serviceImpl.LandApplicationServiceImpl;
import com.automation.core.lands.service.serviceImpl.LandDocumentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The statutory allocation application list: newest first, with each record's id. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:statutory;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class StatutoryAllocationListTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = StatutoryApplicationRepository.class)
    static class Config {
    }

    @Autowired
    private StatutoryApplicationRepository applications;
    @Autowired
    private EntityManager em;

    private LandApplicationServiceImpl service;
    private Long first;
    private Long second;
    private Long third;

    @BeforeEach
    void setUp() {
        first = application("ada@x.ng");
        second = application("chika@x.ng");
        third = application("Ada@X.ng");
        em.flush();
        em.clear();
        service = new LandApplicationServiceImpl(mock(LandApplicationRepository.class), applications,
                mock(StorageService.class), mock(CustomaryAllocationRepository.class), mock(UserRepository.class),
                mock(ApplicationWorkflowService.class), mock(StatutoryAllocationRepository.class),
                mock(LandDocumentService.class));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void staffGetEveryApplicationNewestFirstWithItsId() {
        signIn("officer@x.ng", "INSP_R");

        assertEquals(List.of(third, second, first), ids(service.getAllStatutoryAllocations()));
    }

    @Test
    void anApplicantGetsOnlyTheirOwnNewestFirst() {
        signIn("ada@x.ng", "STAT_ALLOC_R");

        assertEquals(List.of(third, first), ids(service.getAllStatutoryAllocations()));
    }

    private static List<Long> ids(List<StatutoryApplicationResponse> responses) {
        return responses.stream().map(StatutoryApplicationResponse::getId).toList();
    }

    private static void signIn(String email, String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authority));
    }

    private Long application(String email) {
        StatutoryAllocationApplication application = new StatutoryAllocationApplication();
        application.setEmail(email);
        em.persist(application);
        return application.getId();
    }
}
