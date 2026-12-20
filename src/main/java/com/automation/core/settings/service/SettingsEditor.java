package com.automation.core.settings.service;

import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Who is changing a setting: the email for logs, and the name shown as "updated by". */
@Component
@RequiredArgsConstructor
public class SettingsEditor {

    private final UserRepository userRepository;

    public String email() {
        return SecurityUtils.getCurrentUserEmail();
    }

    /** The user's full name, or their email if they have no name. */
    public String displayName() {
        String email = email();
        return userRepository.findByEmail(email).map(SettingsEditor::fullName).filter(name -> !name.isBlank()).orElse(email);
    }

    private static String fullName(User user) {
        return Stream.of(user.getFirstName(), user.getLastName())
                .filter(part -> part != null && !part.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
    }
}
