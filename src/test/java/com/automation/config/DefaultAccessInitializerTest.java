package com.automation.config;

import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultAccessInitializerTest {

    private static final String[] PERMISSIONS = {"USER_R", "USER_M", "ROLE_R", "ROLE_M", "ROLE_W", "BUS_REG_R", "BUS_REG_W", "BUS_REG_A",
            "INSP_R", "INSP_W", "SYS_CFG", "REPORT_GEN", null};

    @Mock
    private RoleRepository roles;
    @Mock
    private PermissionRepository permissions;
    @Mock
    private UserRepository users;
    @InjectMocks
    private DefaultAccessInitializer initializer;

    private final List<Role> stored = new ArrayList<>();
    private final List<Permission> all = new ArrayList<>();

    @BeforeEach
    void setUp() {
        Arrays.stream(PERMISSIONS).forEach(value -> all.add(permission((long) all.size() + 1, value)));
        when(permissions.findAll()).thenReturn(all);
        when(roles.findAll()).thenAnswer(call -> new ArrayList<>(stored));
        lenient().when(roles.save(any())).thenAnswer(call -> {
            Role role = call.getArgument(0);
            if (!stored.contains(role)) {
                role.setId((long) stored.size() + 100);
                stored.add(role);
            }
            return role;
        });
    }

    @Test
    void createsMissingRolesWithTheirPermissions() {
        initializer.run(null);

        assertEquals(List.of("BUS_REG_R", "BUS_REG_W"), access().get("USER"));
        assertEquals(List.of("BUS_REG_A", "BUS_REG_R", "BUS_REG_W", "INSP_R", "INSP_W", "REPORT_GEN"), access().get("STAFF"));
        assertTrue(access().get("ADMIN").containsAll(List.of("USER_R", "SYS_CFG")));
        assertFalse(access().get("ADMIN").contains("USER_M"));
        assertFalse(access().get("SUPER_USER").contains("SYS_CFG"));
        assertEquals(PERMISSIONS.length - 1, access().get("GLOBALADMIN").size());
        // Everything but changing roles and permissions
        assertEquals(PERMISSIONS.length - 2, access().get("SUPERADMIN").size());
        assertFalse(access().get("SUPERADMIN").contains("ROLE_W"));
        assertTrue(access().get("SUPERADMIN").containsAll(List.of("ROLE_R", "USER_R", "SYS_CFG")));
    }

    @Test
    void superAdminLosesRoleChangesAndItsOldDescription() {
        Role superAdmin = Role.builder().id(1L).value("SUPERADMIN").description("Has all permissions including user and role management")
                .permissions(new ArrayList<>(List.of(permission(5L, "ROLE_W"), permission(3L, "ROLE_R")))).build();
        stored.add(superAdmin);

        initializer.run(null);

        assertFalse(access().get("SUPERADMIN").contains("ROLE_W"));
        assertTrue(access().get("SUPERADMIN").contains("ROLE_R"));
        assertEquals("Has all permissions except managing roles, permissions and system settings", superAdmin.getDescription());
        assertTrue(access().get("GLOBALADMIN").contains("ROLE_W"));
    }

    @Test
    void theGlobalAdminRoleIsNeverGivenToAnyoneAtStartup() {
        initializer.run(null);
        verify(users, never()).save(any());
    }

    @Test
    void keepsPermissionsTheSuperAdminChose() {
        stored.add(Role.builder().id(1L).value("STAFF").permissions(new ArrayList<>(List.of(permission(8L, "INSP_R")))).build());

        initializer.run(null);
        initializer.run(null);

        assertEquals(List.of("INSP_R"), access().get("STAFF"));
        assertEquals(6, stored.size());
    }

    @Test
    void accountsWithoutARoleBecomeCitizens() {
        User user = new User();
        when(users.findWithoutRole()).thenReturn(List.of(user));

        initializer.run(null);

        assertEquals("USER", user.getRoles().get(0).getValue());
        assertEquals(List.of("BUS_REG_R", "BUS_REG_W"), user.permissionValues());
    }

    @Test
    void oldDefaultDescriptionsAreUpdatedButEditedOnesAreKept() {
        Role admin = Role.builder().id(3L).value("ADMIN").description("Manages fees, ministries, local governments and reports")
                .permissions(new ArrayList<>(List.of(permission(10L, "SYS_CFG")))).build();
        stored.add(admin);
        Permission cofo = Permission.builder().id(50L).value("COO_A")
                .description("Permission to approve/reject certificate of occupancy applications").build();
        Permission statutory = Permission.builder().id(51L).value("STAT_ALLOC_A")
                .description("Permission to approve/reject statutory allocation applications").build();
        Permission groundRent = Permission.builder().id(52L).value("GR_A").description("Edited by the super admin").build();
        all.addAll(List.of(cofo, statutory, groundRent));

        initializer.run(null);

        assertEquals("Manages ministries, local governments and reports", admin.getDescription());
        assertEquals("Permission to reject certificate of occupancy applications", cofo.getDescription());
        assertEquals("Permission to reject statutory allocation applications", statutory.getDescription());
        assertEquals("Edited by the super admin", groundRent.getDescription());
        verify(permissions).save(cofo);
        verify(permissions, never()).save(groundRent);
        assertEquals("Manages ministries, local governments and reports",
                stored.stream().filter(r -> "ADMIN".equals(r.getValue())).findFirst().orElseThrow().getDescription());
    }

    private Map<String, List<String>> access() {
        Map<String, List<String>> access = new TreeMap<>();
        stored.forEach(role -> access.put(role.getValue(), role.permissionValues().stream().sorted().toList()));
        return access;
    }

    private static Permission permission(Long id, String value) {
        return Permission.builder().id(id).value(value).build();
    }
}
