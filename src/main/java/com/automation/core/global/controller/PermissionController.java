package com.automation.core.global.controller;


import com.automation.core.global.dto.request.PermissionRequest;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.global.dto.response.PermissionResponse;
import com.automation.core.global.service.UserService.PermissionService;
import com.automation.util.constant.AppConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.automation.config.RoleChangeDeniedHandler;
import com.automation.util.SecurityUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;

@RestController
@Slf4j
@RequestMapping("api/auth")
@RequiredArgsConstructor
@PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
@HandleAuthorizationDenied(handlerClass = RoleChangeDeniedHandler.class)
public class PermissionController {
    private final PermissionService permissionService;


    @PostMapping("/addPermission")
    public ResponseEntity<AppResponse<PermissionResponse>> addPermission(@RequestBody PermissionRequest permission){
        PermissionResponse permissionResponse = permissionService.addPermission(permission);
        return ResponseEntity.ok().body(AppResponse.<PermissionResponse>builder()
                .message(AppConstant.ApiResponseMessage.SUCCESSFUL)
                .status(HttpStatus.OK.value()).data(permissionResponse).build());
    }

}
