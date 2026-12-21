package com.automation.security;

import com.automation.config.CustomUserDetailsService;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.ServiceImpl.AccessControlServiceImpl;
import com.automation.core.global.dto.request.PermissionRequest;
import com.automation.core.global.dto.request.RolesRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Global admins are above super admins: they alone manage roles, permissions and the two top roles. */
@ExtendWith(MockitoExtension.class)
class GlobalAdminRoleTest {

    @Mock
    private RoleRepository roles;
    @Mock
    private PermissionRepository permissions;
    @Mock
    private UserRepository users;
    @InjectMocks
    private AccessControlServiceImpl access;

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aGlobalAdminAlsoPassesEverySuperAdminCheck() {
        User global = user(1L, "global@x.ng", role(1L, "GLOBALADMIN", "SYS_CFG"));
        User superAdmin = user(2L, "sa@x.ng", role(2L, "SUPERADMIN", "SYS_CFG"));
        global.setPassword("hash");
        superAdmin.setPassword("hash");
        when(users.findByEmail("global@x.ng")).thenReturn(Optional.of(global));
        when(users.findByEmail("sa@x.ng")).thenReturn(Optional.of(superAdmin));
        CustomUserDetailsService details = new CustomUserDetailsService(users);

        List<String> authorities = details.loadUserByUsername("global@x.ng").getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList();
        assertTrue(authorities.containsAll(List.of("ROLE_GLOBALADMIN", "ROLE_SUPERADMIN", "SYS_CFG")), authorities.toString());
        assertFalse(details.loadUserByUsername("sa@x.ng").getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_GLOBALADMIN")));
    }

    @Test
    void superAdminCannotCreateOrChangeRolesOrPermissions() {
        loginAs("sa@x.ng", "ROLE_SUPERADMIN");
        assertEquals("Only a global admin can create or change roles and permissions",
                assertThrows(AccessDeniedException.class, () -> access.createRole(new RolesRequest())).getMessage());
        assertThrows(AccessDeniedException.class, () -> access.createPermission(new PermissionRequest()));
        assertThrows(AccessDeniedException.class, () -> access.assignPermissionToRole(1L, 2L));
        assertThrows(AccessDeniedException.class, () -> access.updateRole(1L, new RolesRequest()));
        verifyNoInteractions(roles, permissions);
    }

    @Test
    void superAdminCanGiveAndRemoveOrdinaryRoles() {
        loginAs("sa@x.ng", "ROLE_SUPERADMIN");
        User staff = user(5L, "staff@x.ng", role(3L, "USER"));
        Role inspector = role(4L, "STAFF");
        when(users.findByIdForUpdate(5L)).thenReturn(Optional.of(staff));
        when(roles.findById(4L)).thenReturn(Optional.of(inspector));

        access.assignRoleToUser(5L, 4L);
        assertTrue(staff.getRoles().contains(inspector));
        access.removeRoleFromUser(5L, 4L);
        assertFalse(staff.getRoles().contains(inspector));
    }

    @Test
    void superAdminCannotGiveOrRemoveTheTopRoles() {
        loginAs("sa@x.ng", "ROLE_SUPERADMIN");
        for (String value : List.of("SUPERADMIN", "GLOBALADMIN")) {
            Role top = role(9L, value);
            User target = user(5L, "staff@x.ng", role(3L, "USER"), top);
            when(users.findByIdForUpdate(5L)).thenReturn(Optional.of(target));
            when(roles.findById(9L)).thenReturn(Optional.of(top));

            assertEquals("Only a global admin can give or remove the Global Admin and Super Admin roles",
                    assertThrows(AccessDeniedException.class, () -> access.assignRoleToUser(5L, 9L)).getMessage());
            assertThrows(AccessDeniedException.class, () -> access.removeRoleFromUser(5L, 9L));
            assertTrue(target.getRoles().contains(top));
        }
        verify(users, never()).save(any());
    }

    @Test
    void globalAdminCanMakeAndUnmakeSuperAdmins() {
        loginAs("global@x.ng", "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN");
        Role superAdmin = role(9L, "SUPERADMIN");
        User target = user(5L, "staff@x.ng", role(3L, "STAFF"));
        when(users.findByIdForUpdate(5L)).thenReturn(Optional.of(target));
        when(roles.findById(9L)).thenReturn(Optional.of(superAdmin));

        access.assignRoleToUser(5L, 9L);
        assertTrue(target.getRoles().contains(superAdmin));
        access.removeRoleFromUser(5L, 9L);
        assertFalse(target.getRoles().contains(superAdmin));
    }

    @Test
    void globalAdminCannotRemoveTheirOwnGlobalAdminRole() {
        loginAs("global@x.ng", "ROLE_GLOBALADMIN", "ROLE_SUPERADMIN");
        Role global = role(1L, "GLOBALADMIN");
        when(users.findByIdForUpdate(7L)).thenReturn(Optional.of(user(7L, "global@x.ng", global)));
        when(roles.findById(1L)).thenReturn(Optional.of(global));

        assertEquals("You cannot remove your own global admin role",
                assertThrows(ApiException.class, () -> access.removeRoleFromUser(7L, 1L)).getMessage());
    }

    private static Role role(Long id, String value, String... permissionValues) {
        List<Permission> held = new ArrayList<>();
        for (String p : permissionValues) {
            held.add(Permission.builder().value(p).build());
        }
        return Role.builder().id(id).name(value + " name").value(value).permissions(held).build();
    }

    private static User user(Long id, String email, Role... held) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setRoles(new ArrayList<>(List.of(held)));
        return user;
    }

    private static void loginAs(String email, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(email, "p", authorities));
    }
}
