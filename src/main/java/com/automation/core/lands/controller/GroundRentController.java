package com.automation.core.lands.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import com.automation.config.FinalApprovalDeniedHandler;
import com.automation.util.SecurityUtils;
import com.automation.core.basepa.dto.request.ApprovalRequest;
import com.automation.core.basepa.dto.response.ApprovalResponse;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.lands.dto.response.GroundRentResponse;
import com.automation.core.lands.service.service.GroundRentService;
import com.automation.util.constant.AppConstant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/lands/ground-rent")
@RequiredArgsConstructor
public class GroundRentController {

    private final GroundRentService grountRentService;

    @PostMapping("/upload")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'GR_W')")
    public ResponseEntity<Map<String, String>> uploadDocuments(@RequestParam String baNo,
                                                               @RequestParam String landNo,
                                                               @RequestParam String record,
                                                               @RequestParam Double rent,
                                                               @RequestParam(required = false) String description,
                                                               @RequestParam(required = false) Boolean declarationAccepted,
                                                               @RequestParam(required = false) MultipartFile file) throws Exception {
        Map<String, String> response = grountRentService.submitform(baNo, landNo, record, rent, description, declarationAccepted, file);
        return ResponseEntity.ok(response);
    }

//    @GetMapping("/all")
//    public ResponseEntity<List<GroundRent>> getAllGroundRents() {
//        List<GroundRent> rent = grountRentService.getAllRentService();
//        return ResponseEntity.ok(rent);
//    }


    @GetMapping("/all")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'GR_R')")
    public ResponseEntity<AppResponse<List<GroundRentResponse>>> getAllAllocations() {
        List<GroundRentResponse> applyCofO = grountRentService.getCofOs();
        return ResponseEntity.ok().body(AppResponse.<List<GroundRentResponse>>builder()
                .message(AppConstant.ApiResponseMessage.GET)
                .status(HttpStatus.OK.value()).data(applyCofO).error("").build());
    }


    @PutMapping("/{id}/approve")
    @PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)
    @HandleAuthorizationDenied(handlerClass = FinalApprovalDeniedHandler.class)
    public ResponseEntity<AppResponse<ApprovalResponse>> approvePermit(
            @PathVariable Long id,
            @Valid @RequestBody ApprovalRequest commentRequest) {

        ApprovalResponse approval = grountRentService.approveGroundRent(id, commentRequest);

        AppResponse<ApprovalResponse> response = AppResponse.<ApprovalResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value())
                .data(approval)
                .error("")
                .build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyAuthority('ROLE_SUPERADMIN', 'GR_A')")
    public ResponseEntity<AppResponse<ApprovalResponse>> rejectBusiness(
            @PathVariable Long id,
            @RequestBody ApprovalRequest commentRequest) {

        ApprovalResponse reject = grountRentService.rejectGrounRent(id, commentRequest);

        AppResponse<ApprovalResponse> response = AppResponse.<ApprovalResponse>builder()
                .message(AppConstant.ApiResponseMessage.UPDATE)
                .status(HttpStatus.OK.value())
                .data(reject)
                .error("")
                .build();

        return new ResponseEntity<>(response, HttpStatus.OK);
    }

}
