package com.automation.config;

import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Adds the default business categories when there are none, so the registration form has something to offer.
 * Runs at startup rather than as a migration because the {@code active} column is created by Hibernate.
 * Once any named category exists nothing is added, so categories an administrator removed stay removed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BusinessCategoryInitializer implements ApplicationRunner {

    static final Map<String, String> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("Agriculture", "Farming, fishing, livestock and agro-processing");
        DEFAULTS.put("Construction", "Building, civil works and related services");
        DEFAULTS.put("E-commerce", "Selling goods or services online");
        DEFAULTS.put("Education", "Schools, training and educational services");
        DEFAULTS.put("Entertainment", "Events, media, music, film and sports");
        DEFAULTS.put("Financial Services", "Banks, microfinance, insurance and investment firms");
        DEFAULTS.put("Healthcare", "Clinics, pharmacies and medical services");
        DEFAULTS.put("Hospitality", "Hotels, restaurants and other food and accommodation");
        DEFAULTS.put("Manufacturing", "Producing goods from raw materials");
        DEFAULTS.put("Real Estate", "Buying, selling, letting and managing property");
        DEFAULTS.put("Retail", "Selling goods directly to consumers");
        DEFAULTS.put("Services", "Professional, personal and other services");
        DEFAULTS.put("Technology", "Software, hardware and IT services");
        DEFAULTS.put("Transportation", "Moving goods or people, logistics");
        DEFAULTS.put("Utilities", "Electricity, gas, water and waste");
    }

    private final BusinessTypeRepository businessTypeRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (businessTypeRepository.existsByNameIsNotNull()) {
            return;
        }
        DEFAULTS.forEach((name, description) -> businessTypeRepository.save(
                BusinessType.builder().name(name).description(description).active(true).build()));
        log.info("Added {} default business categories", DEFAULTS.size());
    }
}
