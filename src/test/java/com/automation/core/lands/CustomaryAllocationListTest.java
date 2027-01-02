package com.automation.core.lands;

import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.inspection.service.ApplicationWorkflowService;
import com.automation.core.lands.dto.response.CustomaryAllocationResponse;
import com.automation.core.lands.model.CustomaryAllocationApplication;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The customary land list: newest first, with each record's id and the date it was submitted. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:customary;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CustomaryAllocationListTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = CustomaryAllocationRepository.class)
    static class Config {
    }

    private static final LocalDate SAVED = LocalDate.of(2025, 3, 4);

    @Autowired
    private CustomaryAllocationRepository applications;
    @Autowired
    private EntityManager em;

    private LandApplicationServiceImpl service;
    private Long first;
    private Long second;
    private Long third;

    @BeforeEach
    void setUp() {
        User ada = user("ada@x.ng");
        User chika = user("chika@x.ng");
        first = application(ada, SAVED, LocalDateTime.of(2025, 3, 4, 9, 0));
        second = application(chika, null, LocalDateTime.of(2025, 5, 6, 23, 30));
        third = application(ada, null, null);
        em.clear();

        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("ada@x.ng")).thenReturn(Optional.of(ada));
        service = new LandApplicationServiceImpl(mock(LandApplicationRepository.class), mock(StatutoryApplicationRepository.class),
                mock(StorageService.class), applications, users, mock(ApplicationWorkflowService.class),
                mock(StatutoryAllocationRepository.class), mock(LandDocumentService.class));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void staffGetEveryApplicationNewestFirstWithItsId() {
        signIn("officer@x.ng", "INSP_R");

        assertEquals(List.of(third, second, first), ids(service.getAllCustomaryAllocations()));
    }

    @Test
    void anApplicantGetsOnlyTheirOwnNewestFirst() {
        // The one with no creation date is left out of the order check: databases place nulls differently
        em.createQuery("UPDATE CustomaryAllocationApplication a SET a.createdAt = :at WHERE a.id = :id")
                .setParameter("at", LocalDateTime.of(2025, 7, 1, 9, 0)).setParameter("id", third).executeUpdate();
        signIn("ada@x.ng", "COO_R");

        assertEquals(List.of(third, first), ids(service.getAllCustomaryAllocations()));
    }

    @Test
    void theApplicationDateIsTheSavedOneOrTheCreationDate() {
        signIn("officer@x.ng", "INSP_R");

        List<LocalDate> dates = service.getAllCustomaryAllocations().stream()
                .map(CustomaryAllocationResponse::getApplicationDate).toList();

        // third has neither, second only a creation time, first a saved date
        assertEquals(java.util.Arrays.asList(null, LocalDate.of(2025, 5, 6), SAVED), dates);
    }

    private static List<Long> ids(List<CustomaryAllocationResponse> responses) {
        return responses.stream().map(CustomaryAllocationResponse::getId).toList();
    }

    private static void signIn(String email, String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, null, authority));
    }

    private User user(String email) {
        User user = new User();
        user.setEmail(email);
        em.persist(user);
        return user;
    }

    private Long application(User owner, LocalDate applicationDate, LocalDateTime createdAt) {
        CustomaryAllocationApplication application = new CustomaryAllocationApplication();
        application.setCreatedBy(owner);
        application.setApplicationDate(applicationDate);
        em.persist(application);
        em.flush();
        // createdAt is set on insert; replace it with the value under test
        em.createQuery("UPDATE CustomaryAllocationApplication a SET a.createdAt = :at WHERE a.id = :id")
                .setParameter("at", createdAt).setParameter("id", application.getId()).executeUpdate();
        return application.getId();
    }
}
