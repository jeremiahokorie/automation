package com.automation.core.global.service.UserService;


import com.automation.core.global.dto.request.PermissionRequest;
import com.automation.core.global.dto.request.RolesRequest;
import com.automation.core.global.dto.response.PermissionResponse;
import com.automation.core.global.dto.response.RolesResponse;
import com.automation.core.global.model.Permission;
import com.automation.core.global.dto.response.UserResponse;

import java.util.List;

public interface AccessControlService {
    RolesResponse createRole(RolesRequest request);

    PermissionResponse createPermission(PermissionRequest request);

    RolesResponse assignPermissionToRole(Long roleId, Long permissionId);

    UserResponse assignRoleToUser(Long userId, Long roleId);

    UserResponse removeRoleFromUser(Long userId, Long roleId);

    List<PermissionResponse> getPermissions();

    List<RolesResponse> getRoles();

    RolesResponse updateRole(Long id, RolesRequest request);
}
