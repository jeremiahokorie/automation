package com.automation.config;


import com.automation.util.SecurityUtils;
import java.util.stream.Stream;
import java.util.Objects;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomUserDetailsService implements UserDetailsService {
    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        log.info("bcrypt password: {}", email);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
       // log.info("bcrypt password: {}", user.getEmail());
        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                getAuthorities(user)
        );
    }

    private Collection<? extends GrantedAuthority> getAuthorities(User user) {
        if (user.hasDefaultPassword()) {
            return List.of(new SimpleGrantedAuthority(SecurityUtils.PASSWORD_CHANGE_REQUIRED));
        }
        // ROLE_<value> and permission values are what hasRole/hasAuthority checks expect;
        // the display name is kept for roles that were created without a value
        // A global admin is also a super admin, so every super-admin check passes for them
        boolean globalAdmin = user.getRoles().stream().anyMatch(role -> "GLOBALADMIN".equals(role.getValue()));
        return Stream.concat(
                        user.getRoles().stream().flatMap(role -> Stream.concat(Stream.of(role.getName()), role.getAuthorities().stream())),
                        globalAdmin ? Stream.of("ROLE_SUPERADMIN") : Stream.<String>empty())
                .filter(Objects::nonNull)
                .distinct()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

}
