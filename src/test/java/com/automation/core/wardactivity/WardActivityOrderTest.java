package com.automation.core.wardactivity;

import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.core.reporting.dto.request.ReportRequest;
import com.automation.core.reporting.provider.impl.WardActivityReportProvider;
import com.automation.core.wardactivity.controller.WardActivityController;
import com.automation.core.wardactivity.enums.ActivityCategory;
import com.automation.core.wardactivity.enums.ActivityStatus;
import com.automation.core.wardactivity.model.ActivityReport;
import com.automation.core.wardactivity.repository.ActivityReportRepository;
import com.automation.core.wardactivity.service.WardActivityServiceImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The order of ward activity records: the report is newest first, GET /reports sorts as the client asks. */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:activities;MODE=MySQL;NON_KEYWORDS=USER,VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class WardActivityOrderTest {

    @Configuration
    @EntityScan("com.automation")
    @EnableJpaRepositories(basePackageClasses = ActivityReportRepository.class)
    static class Config {
    }

    @Autowired
    private ActivityReportRepository reports;
    @Autowired
    private EntityManager em;

    private User user;

    @BeforeEach
    void setUp() {
        LocalGovernment lga = new LocalGovernment();
        lga.setName("North");
        em.persist(lga);
        Ward ward = Ward.builder().name("Home").localGovernment(lga).build();
        em.persist(ward);
        user = new User();
        user.setEmail("me@x.ng");
        em.persist(user);
        // Activity dates deliberately disagree with the order of entry
        for (int[] entry : new int[][]{{1, 3}, {2, 5}, {3, 1}, {4, 4}, {5, 2}}) {
            em.persist(ActivityReport.builder().ward(ward).submittedBy(user).date(LocalDate.of(2026, 1, entry[1]))
                    .category(ActivityCategory.values()[0]).title("R" + entry[0]).description("d")
                    .status(ActivityStatus.values()[0]).build());
        }
        em.flush();
        em.clear();
    }

    @Test
    void theReportIsNewestFirstAndItsPagesNeitherRepeatNorSkipARow() {
        WardActivityReportProvider provider = new WardActivityReportProvider(reports);

        assertEquals(List.of("R5", "R4"), titles(provider, 0));
        assertEquals(List.of("R3", "R2"), titles(provider, 1));
        assertEquals(List.of("R1"), titles(provider, 2));
    }

    @Test
    void getReportsKeepsTheSortTheClientSends() throws Exception {
        User admin = new User();
        admin.setRoles(List.of(Role.builder().value("SUPERADMIN").build()));
        UserRepository users = mock(UserRepository.class);
        when(users.findByEmail("me@x.ng")).thenReturn(Optional.of(admin));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new WardActivityController(new WardActivityServiceImpl(
                        reports, users, mock(WardRepository.class), mock(LocalGovernmentRepository.class))))
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();

        expectOrder(mvc, "id,desc", "R5", "R4", "R3", "R2", "R1");
        expectOrder(mvc, "id,asc", "R1", "R2", "R3", "R4", "R5");
        expectOrder(mvc, "date,desc", "R2", "R4", "R1", "R5", "R3");
    }

    private static void expectOrder(MockMvc mvc, String sort, String... titles) throws Exception {
        var result = mvc.perform(get("/reports").param("sort", sort)
                .principal(new TestingAuthenticationToken("me@x.ng", null))).andExpect(status().isOk());
        for (int i = 0; i < titles.length; i++) {
            result.andExpect(jsonPath("$.content[" + i + "].title").value(titles[i]));
        }
    }

    private static List<Object> titles(WardActivityReportProvider provider, int page) {
        return provider.fetch(new ReportRequest(), null, PageRequest.of(page, 2)).rows().stream()
                .map(row -> row.get(1)).toList();
    }
}
