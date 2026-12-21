package com.automation.core.global.service;

import com.automation.core.global.dto.response.UserResponse;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.AccessControlServiceImpl;
import com.automation.core.global.service.ServiceImpl.UserServiceImpl;
import com.automation.util.jwt.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** The user_roles table has no unique key, so a citizen can hold USER twice; it must still show once. */
@ExtendWith(MockitoExtension.class)
class DuplicateRoleTest {

    @Mock
    private UserRepository users;
    @Mock
    private RoleRepository roles;
    @Mock
    private PermissionRepository permissions;
    @InjectMocks
    private UserServiceImpl userService;

    private static Role role(long id, String name, String value) {
        Role role = new Role();
        role.setId(id);
        role.setName(name);
        role.setValue(value);
        role.setPermissions(new ArrayList<>());
        return role;
    }

    private static User citizenHoldingUserTwice() {
        Role user = role(3, "User", "USER");
        User citizen = new User();
        citizen.setId(10L);
        citizen.setEmail("c@x.ng");
        // the same role stored twice, and a second role row with the same value
        citizen.setRoles(new ArrayList<>(List.of(user, user, role(7, "User", "USER"))));
        return citizen;
    }

    @Test
    void profileListsEachRoleOnce() {
        when(users.findByEmail("c@x.ng")).thenReturn(Optional.of(citizenHoldingUserTwice()));

        UserResponse profile = userService.getProfile("c@x.ng");

        assertEquals(List.of("USER"), profile.getRoles());
        assertEquals("User", profile.getRoleName());
    }

    @Test
    void tokenListsEachRoleOnce() {
        String secret = Base64.getEncoder().encodeToString(new byte[32]);
        JwtUtil jwt = new JwtUtil(secret, 60_000);
        ReflectionTestUtils.setField(jwt, "SECRET_KEY", secret);  // injected separately, as in the app

        String token = jwt.generateToken(citizenHoldingUserTwice());

        assertEquals(List.of("USER"), jwt.extractRoles(token));
    }

    @Test
    void assigningARoleTheUserAlreadyHoldsByValueAddsNothing() {
        User citizen = new User();
        citizen.setId(10L);
        citizen.setRoles(new ArrayList<>(List.of(role(3, "User", "USER"))));
        when(users.findByIdForUpdate(10L)).thenReturn(Optional.of(citizen));
        when(roles.findById(7L)).thenReturn(Optional.of(role(7, "User", "USER")));

        UserResponse response = new AccessControlServiceImpl(roles, permissions, users).assignRoleToUser(10L, 7L);

        assertEquals(1, citizen.getRoles().size());
        assertEquals(List.of("USER"), response.getRoles());
        verify(users, never()).save(any());
    }

    @Test
    void differentRolesAreAllKept() {
        User staff = new User();
        staff.setRoles(new ArrayList<>(List.of(role(3, "User", "USER"), role(4, "Staff", "STAFF"))));

        assertEquals(List.of("USER", "STAFF"), staff.roleValues());
        assertEquals("User, Staff", staff.roleNames());
    }
    @Test
    void aGlobalAdminWhoStillHoldsSuperAdminShowsAsGlobalAdminOnly() {
        User admin = new User();
        admin.setRoles(new ArrayList<>(List.of(
                role(1, "Super Administrator", "SUPERADMIN"), role(2, "Global Administrator", "GLOBALADMIN"))));

        assertEquals(List.of("GLOBALADMIN"), admin.roleValues());
        assertEquals("Global Administrator", admin.roleNames());
    }

    @Test
    void aSuperAdminWithoutGlobalAdminStillShowsAsSuperAdmin() {
        User admin = new User();
        admin.setRoles(new ArrayList<>(List.of(role(1, "Super Administrator", "SUPERADMIN"), role(4, "Staff", "STAFF"))));

        assertEquals(List.of("SUPERADMIN", "STAFF"), admin.roleValues());
        assertEquals("Super Administrator, Staff", admin.roleNames());
    }
}
