package com.automation.core.global.service;

import com.automation.core.global.controller.AccessControlController;
import com.automation.core.global.controller.PermissionController;
import com.automation.core.global.controller.UserController;
import com.automation.core.global.dto.request.ChangePasswordRequest;
import com.automation.core.global.dto.request.UserAdminRequest;
import com.automation.core.global.dto.request.UserRequest;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.DuplicateResourceException;
import com.automation.core.global.dto.response.UserResponse;
import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.UserServiceImpl;
import com.automation.core.lga.model.LocalGovernment;
import com.automation.core.lga.model.Ward;
import com.automation.core.lga.repository.LocalGovernmentRepository;
import com.automation.core.lga.repository.WardRepository;
import com.automation.events.EmailNotificationEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final String SUPER_ADMIN_ONLY = "hasRole('SUPERADMIN')";

    @Mock
    private UserRepository users;
    @Mock
    private RoleRepository roles;
    @Mock
    private LocalGovernmentRepository localGovernments;
    @Mock
    private WardRepository wards;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private ApplicationEventPublisher publisher;
    @InjectMocks
    private UserServiceImpl service;

    @BeforeEach
    void login() {
        loginAs("sa@x.ng", "ROLE_SUPERADMIN");
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void userAndRoleManagementIsLimitedToSuperAdmins() throws Exception {
        assertEquals(SUPER_ADMIN_ONLY, UserController.class.getMethod("createAdminUser", UserAdminRequest.class)
                .getAnnotation(PreAuthorize.class).value());
        assertEquals(SUPER_ADMIN_ONLY, UserController.class.getMethod("deleteUserById", Long.class)
                .getAnnotation(PreAuthorize.class).value());
        // Giving roles to users: super admins (top roles are checked in the service)
        assertEquals(SUPER_ADMIN_ONLY, AccessControlController.class.getAnnotation(PreAuthorize.class).value());
        // Creating or changing roles and permissions: global admins only
        assertEquals("hasAuthority('ROLE_GLOBALADMIN')", PermissionController.class.getAnnotation(PreAuthorize.class).value());
        for (String method : new String[]{"createRole", "createPermission", "assignPermissionToRole", "updateRole"}) {
            java.lang.reflect.Method m = java.util.Arrays.stream(AccessControlController.class.getMethods())
                    .filter(x -> x.getName().equals(method)).findFirst().orElseThrow();
            assertEquals("hasAuthority('ROLE_GLOBALADMIN')", m.getAnnotation(PreAuthorize.class).value(), method);
        }
    }

    @Test
    void staffAreCreatedWithoutAWard() {
        when(roles.findById(4L)).thenReturn(Optional.of(role("STAFF")));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals("STAFF name", service.createAdminUser(request()).getRole());
        verify(publisher).publishEvent(argThat((ApplicationEvent event) -> event instanceof EmailNotificationEvent mail
                && mail.getType().equals("welcome-admin") && mail.getMessage().get("password").equals("password1")));
        verify(users).save(argThat(user -> user.getWard() == null && user.hasDefaultPassword() && "STAFF".equals(user.getRoles().get(0).getValue())));
    }

    @Test
    void citizenAndWardlessWardLeaderAccountsAreRejected() {
        for (String value : List.of("USER", "WARD_LEADER")) {
            when(roles.findById(4L)).thenReturn(Optional.of(role(value)));
            assertEquals(HttpStatus.BAD_REQUEST,
                    assertThrows(ApiException.class, () -> service.createAdminUser(request())).getStatus());
        }
        verify(users, never()).save(any());
    }

    @Test
    void selfRegisteredUsersAlwaysBecomeCitizens() {
        Role citizen = role("USER");
        citizen.getPermissions().add(Permission.builder().id(1L).value("BUS_REG_W").build());
        when(roles.findFirstByValueOrderByIdAsc("USER")).thenReturn(Optional.of(citizen));
        LocalGovernment lga = LocalGovernment.builder().id("lga").build();
        when(localGovernments.findById("lga")).thenReturn(Optional.of(lga));
        when(wards.findById("ward")).thenReturn(Optional.of(Ward.builder().id("ward").localGovernment(lga).build()));

        UserResponse created = service.createUser(UserRequest.builder().email(" new@x.ng ").password("password1")
                .firstName("A").lastName("B").localGovernmentId("lga").wardId("ward").build());

        assertEquals("new@x.ng", created.getEmail());
        assertEquals(List.of("USER"), created.getRoles());
        assertEquals(List.of("BUS_REG_W"), created.getPermissions());
    }

    @Test
    void registrationRejectsShortPasswordsAndBadEmails() {
        for (UserRequest request : List.of(UserRequest.builder().email("a@x.ng").password("short").build(),
                UserRequest.builder().email("nope").password("password1").build(), new UserRequest())) {
            assertEquals(HttpStatus.BAD_REQUEST,
                    assertThrows(ApiException.class, () -> service.createUser(request)).getStatus());
        }
    }

    @Test
    void duplicateEmailIsRejected() {
        when(users.findByEmail("new@x.ng")).thenReturn(Optional.of(new User()));
        assertThrows(DuplicateResourceException.class, () -> service.createAdminUser(request()));
    }

    @Test
    void deletingAUserNeverTouchesRoles() {
        User staff = user(1L, "staff@x.ng");
        when(users.findById(1L)).thenReturn(Optional.of(staff));
        service.deleteById(1L);
        verify(users).delete(staff);
        verifyNoInteractions(roles);
    }

    @Test
    void superAdminCannotDeleteThemselves() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "sa@x.ng")));
        assertThrows(ApiException.class, () -> service.deleteById(5L));
        verify(users, never()).delete(any());
    }

    @Test
    void onlyTheOwnerOrASuperAdminCanEditAProfile() {
        loginAs("staff@x.ng", "ROLE_STAFF");
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "sa@x.ng")));
        assertThrows(AccessDeniedException.class, () -> service.updateUser(5L, new UserRequest()));
        verify(users, never()).save(any());
    }

    @Test
    void wardLeadersAndRepresentativesCannotMoveThemselvesToAnotherWard() {
        LocalGovernment lga = LocalGovernment.builder().id("lga").build();
        Ward home = Ward.builder().id("home").localGovernment(lga).build();
        Ward other = Ward.builder().id("other").localGovernment(lga).build();
        when(localGovernments.findById("lga")).thenReturn(Optional.of(lga));
        when(wards.findById("home")).thenReturn(Optional.of(home));
        when(wards.findById("other")).thenReturn(Optional.of(other));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));

        for (String value : List.of("WARD_LEADER", "REPRESENTATIVE")) {
            User leader = user(1L, "leader@x.ng");
            leader.setFirstName("Old");
            leader.setWard(home);
            leader.setRoles(new ArrayList<>(List.of(role(value))));
            when(users.findById(1L)).thenReturn(Optional.of(leader));
            loginAs("leader@x.ng", "ROLE_" + value);

            assertThrows(AccessDeniedException.class, () -> service.updateUser(1L, profile("other")));
            assertEquals("home", leader.getWard().getId());
            assertEquals("Old", leader.getFirstName());

            // Sending their current ward back, as the profile form does, is still allowed
            assertEquals("New", service.updateUser(1L, profile("home")).getFirstName());

            loginAs("sa@x.ng", "ROLE_SUPERADMIN");
            service.updateUser(1L, profile("other"));
            assertEquals("other", leader.getWard().getId());
        }
    }

    @Test
    void citizensCanStillChangeTheirWard() {
        LocalGovernment lga = LocalGovernment.builder().id("lga").build();
        when(localGovernments.findById("lga")).thenReturn(Optional.of(lga));
        when(wards.findById("other")).thenReturn(Optional.of(Ward.builder().id("other").localGovernment(lga).build()));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        User citizen = user(1L, "c@x.ng");
        citizen.setRoles(new ArrayList<>(List.of(role("USER"))));
        when(users.findById(1L)).thenReturn(Optional.of(citizen));
        loginAs("c@x.ng", "ROLE_USER");

        service.updateUser(1L, profile("other"));
        assertEquals("other", citizen.getWard().getId());
    }

    private static UserRequest profile(String wardId) {
        return UserRequest.builder().firstName("New").lastName("Name").localGovernmentId("lga").wardId(wardId).build();
    }

    @Test
    void changingThePasswordLiftsTheRestrictionButReusingItDoesNot() {
        User staff = user(1L, "staff@x.ng");
        staff.setPassword("hash");
        staff.setMustChangePassword(true);
        when(users.findByEmail("staff@x.ng")).thenReturn(Optional.of(staff));
        when(passwordEncoder.matches("default1", "hash")).thenReturn(true);

        assertThrows(ApiException.class,
                () -> service.changePassword("staff@x.ng", new ChangePasswordRequest("default1", "default1")));
        assertTrue(staff.hasDefaultPassword());

        service.changePassword("staff@x.ng", new ChangePasswordRequest("default1", "my-own-1"));
        assertFalse(staff.hasDefaultPassword());
    }

    // --- top roles: only a global admin creates, changes or deletes super admins and global admins ---

    @Test
    void superAdminCannotCreateASuperAdminOrGlobalAdmin() {
        for (String value : List.of("SUPERADMIN", "GLOBALADMIN")) {
            when(roles.findById(4L)).thenReturn(Optional.of(role(value)));
            AccessDeniedException e = assertThrows(AccessDeniedException.class, () -> service.createAdminUser(request()));
            assertEquals("Only a global admin can give or remove the Global Admin and Super Admin roles", e.getMessage());
        }
        verify(users, never()).save(any());
    }

    @Test
    void globalAdminCanCreateASuperAdmin() {
        loginAs("global@x.ng", "ROLE_GLOBALADMIN");
        when(roles.findById(4L)).thenReturn(Optional.of(role("SUPERADMIN")));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals("SUPERADMIN name", service.createAdminUser(request()).getRole());
    }

    @Test
    void superAdminCannotEditOrDeleteATopAdmin() {
        for (String value : List.of("SUPERADMIN", "GLOBALADMIN")) {
            User top = user(9L, "top@x.ng");
            top.setRoles(new ArrayList<>(List.of(role(value))));
            when(users.findById(9L)).thenReturn(Optional.of(top));

            assertEquals("Only a global admin can change or delete a global admin or super admin account",
                    assertThrows(AccessDeniedException.class, () -> service.deleteById(9L)).getMessage());
            assertThrows(AccessDeniedException.class, () -> service.updateUser(9L, new UserRequest()));
        }
        verify(users, never()).delete(any());
        verify(users, never()).save(any());
    }

    @Test
    void globalAdminCanDeleteASuperAdmin() {
        loginAs("global@x.ng", "ROLE_GLOBALADMIN");
        User top = user(9L, "top@x.ng");
        top.setRoles(new ArrayList<>(List.of(role("SUPERADMIN"))));
        when(users.findById(9L)).thenReturn(Optional.of(top));

        service.deleteById(9L);
        verify(users).delete(top);
    }

    private static UserAdminRequest request() {
        return UserAdminRequest.builder().email("new@x.ng").password("password1").roleId(4L)
                .firstName("New").lastName("Staff").build();
    }

    private static Role role(String value) {
        return Role.builder().id(4L).name(value + " name").value(value).permissions(new ArrayList<>()).build();
    }

    private static User user(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        return user;
    }

    private static void loginAs(String email, String authority) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, "p", authority));
    }
}
