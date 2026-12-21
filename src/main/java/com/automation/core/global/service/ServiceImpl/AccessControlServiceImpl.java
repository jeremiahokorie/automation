package com.automation.core.global.service.ServiceImpl;

import java.util.ArrayList;
import org.springframework.http.HttpStatus;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.global.exception.DuplicateResourceException;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.dto.response.UserResponse;
import com.automation.core.global.dto.request.PermissionRequest;
import com.automation.core.global.dto.request.RolesRequest;
import com.automation.core.global.dto.response.PermissionResponse;
import com.automation.core.global.dto.response.RolesResponse;
import com.automation.core.global.model.Permission;
import com.automation.core.global.model.Role;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.PermissionRepository;
import com.automation.core.global.repository.RoleRepository;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.global.service.UserService.AccessControlService;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collector;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class AccessControlServiceImpl implements AccessControlService {
    /** Referred to by value in the code. */
    private static final Set<String> BUILT_IN_ROLES = Set.of("GLOBALADMIN", "SUPERADMIN", "SUPER_USER", "ADMIN", "STAFF", "USER");

    private final RoleRepository roleRepo;
    private final PermissionRepository permissionRepo;
    private final UserRepository userRepo;


    @Override
    public RolesResponse createRole(RolesRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.ROLES_DENIED);
        String value = normaliseRoleValue(request);
        if (roleRepo.findByValue(value).isPresent()) {
            throw new DuplicateResourceException("A role with the value " + value + " already exists");
        }
        Role role = new Role();
        role.setName(request.getName());
        role.setValue(value);
        role.setDescription(request.getDescription());
        role.setPermissions(findPermissions(request.getPermissionIds()));
        return toResponse(roleRepo.save(role));
    }

    @Override
    public PermissionResponse createPermission(PermissionRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.ROLES_DENIED);
        Permission permission = new Permission();
        permission.setName(request.getName());
        permission.setValue(request.getValue());
        permission.setDescription(request.getDescription());
        permissionRepo.save(permission);
        return PermissionResponse.builder().id(permission.getId()).name(permission.getName())
                .value(permission.getValue()).description(permission.getDescription()).build();
    }

    @Override
    public RolesResponse assignPermissionToRole(Long roleId, Long permissionId) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.ROLES_DENIED);
        Role role = findRole(roleId);
        Permission permission = permissionRepo.findById(permissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Permission not found"));
        if (role.getPermissions().stream().noneMatch(p -> p.getId().equals(permissionId))) {
            role.getPermissions().add(permission);
            roleRepo.save(role);
        }
        return toResponse(role);
    }

    @Override
    @Transactional
    public UserResponse assignRoleToUser(Long userId, Long roleId) {
        User user = userRepo.findByIdForUpdate(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Role role = findRole(roleId);
        requireGlobalAdminForTopRole(role);
        if (user.getRoles().stream().noneMatch(r -> r.getId().equals(roleId) || (role.getValue() != null && role.getValue().equalsIgnoreCase(r.getValue())))) {
            user.getRoles().add(role);
            userRepo.save(user);
        }
        return toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse removeRoleFromUser(Long userId, Long roleId) {
        User user = userRepo.findByIdForUpdate(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Role role = findRole(roleId);
        requireGlobalAdminForTopRole(role);
        if (isTopRole(role) && SecurityUtils.getCurrentUserEmail().equalsIgnoreCase(user.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot remove your own "
                    + ("GLOBALADMIN".equalsIgnoreCase(role.getValue()) ? "global admin" : "super admin") + " role");
        }
        if (user.getRoles().removeIf(held -> held.getId().equals(roleId))) {
            if (user.getRoles().isEmpty()) {
                user.getRoles().add(roleRepo.findFirstByValueOrderByIdAsc("USER")
                        .orElseThrow(() -> new ResourceNotFoundException("Role not found")));
            }
            if (user.getRole() != null && user.getRole().getId().equals(roleId)) {
                user.setRole(user.getRoles().get(0));
            }
            userRepo.save(user);
        }
        return toResponse(user);
    }

    private static UserResponse toResponse(User user) {
        return UserResponse.builder().id(user.getId()).email(user.getEmail())
                .firstName(user.getFirstName()).lastName(user.getLastName())
                .roleName(user.roleNames())
                .roles(user.roleValues())
                .permissions(user.permissionValues())
                .build();
    }

    @Override
    public List<PermissionResponse> getPermissions() {
        List<Permission> permissions = permissionRepo.findAll();
        return permissions.stream().map(permissions1 ->
                PermissionResponse.builder()
                        .id(permissions1.getId())
                        .name(permissions1.getName())
                        .description(permissions1.getDescription())
                        .value(permissions1.getValue())
                        .build())
                .collect(Collectors.toList());

    }

    @Override
    public List<RolesResponse> getRoles() {
        return roleRepo.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    public RolesResponse updateRole(Long id, RolesRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.ROLES_DENIED);
        Role role = findRole(id);
        String value = normaliseRoleValue(request);
        if (!value.equals(role.getValue())) {
            if (BUILT_IN_ROLES.contains(role.getValue())) {
                throw new ApiException(HttpStatus.CONFLICT, "The value of the " + role.getValue() + " role cannot be changed");
            }
            if (roleRepo.findByValue(value).filter(other -> !other.getId().equals(id)).isPresent()) {
                throw new DuplicateResourceException("A role with the value " + value + " already exists");
            }
        }
        role.setName(request.getName());
        role.setValue(value);
        role.setDescription(request.getDescription());
        if (request.getPermissionIds() != null) {
            role.setPermissions(findPermissions(request.getPermissionIds()));
        }
        return toResponse(roleRepo.save(role));
    }

    private Role findRole(Long id) {
        return roleRepo.findById(id).orElseThrow(() -> new ResourceNotFoundException("Role not found"));
    }

    private List<Permission> findPermissions(List<Long> ids) {
        return ids == null ? new ArrayList<>() : new ArrayList<>(permissionRepo.findAllById(ids));
    }

    private static boolean isTopRole(Role role) {
        return role.getValue() != null && SecurityUtils.TOP_ROLES.contains(role.getValue().toUpperCase(java.util.Locale.ROOT));
    }

    /** Super admins may give and remove any role except Global Admin and Super Admin. */
    private static void requireGlobalAdminForTopRole(Role role) {
        if (isTopRole(role)) {
            SecurityUtils.requireGlobalAdmin(SecurityUtils.TOP_ROLE_DENIED);
        }
    }

    /** Access checks compare "ROLE_" + value exactly, so "Admin" or "ROLE_ADMIN" would grant nothing. */
    private static String normaliseRoleValue(RolesRequest request) {
        if (request.getName() == null || request.getName().isBlank()
                || request.getValue() == null || request.getValue().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A role needs a name and a value");
        }
        return request.getValue().trim().toUpperCase().replaceAll("[\\s-]+", "_").replaceFirst("^ROLE_", "");
    }

    private RolesResponse toResponse(Role role) {
        return RolesResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .value(role.getValue())
                .description(role.getDescription())
                .permissionIds(role.getPermissions() == null ? List.of()
                        : role.getPermissions().stream().map(Permission::getId).toList())
                .build();
    }
}
