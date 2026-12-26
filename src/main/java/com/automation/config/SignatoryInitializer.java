package com.automation.config;

import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.model.PermitSignatory;
import com.automation.core.settings.repository.PermitSignatoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * Creates the signatory of each authority that has none, with the title permits printed before signatories could
 * be edited, so nothing changes on a permit until a global admin edits it. Saved signatories are never changed.
 * Runs at start-up because Hibernate creates the table.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignatoryInitializer implements ApplicationRunner {

    private final PermitSignatoryRepository signatories;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<PermitSignatory> missing = Arrays.stream(SignatoryKey.values())
                .filter(key -> !signatories.existsById(key))
                .map(PermitSignatory::new)
                .toList();
        if (!missing.isEmpty()) {
            signatories.saveAll(missing);
            log.info("Added {} default permit signatories", missing.size());
        }
    }
}
