package com.automation.core.settings.controller;

import com.automation.config.SettingsChangeDeniedHandler;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.settings.dto.request.UpdateSignatoryRequest;
import com.automation.core.settings.dto.response.SignatoryResponse;
import com.automation.core.settings.service.SignatoryService;
import com.automation.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authorization.method.HandleAuthorizationDenied;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * The authorities that sign permits and licences (global admins only). The signature image is never public: only
 * global admins can download it, and it is not listed in {@code WebSecurityConfig}'s public endpoints.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/settings/signatories")
@PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
@HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
public class SignatoryController {

    private final SignatoryService signatoryService;

    @GetMapping
    @Operation(summary = "Every authority that signs permits, with its title, name and signature (global admin)")
    public ResponseEntity<AppResponse<List<SignatoryResponse>>> list() {
        return ok(signatoryService.list());
    }

    @PutMapping("/{key}")
    @Operation(summary = "Change the title and name printed in the signature block (global admin)",
            description = "A blank name removes it.")
    public ResponseEntity<AppResponse<SignatoryResponse>> update(@PathVariable String key,
                                                                 @RequestBody(required = false) UpdateSignatoryRequest request) {
        return ok(signatoryService.update(key, request));
    }

    @PostMapping(value = "/{key}/signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload the signature (PNG or JPG, 512 KB), replacing any earlier one (global admin)")
    public ResponseEntity<AppResponse<SignatoryResponse>> upload(@PathVariable String key,
                                                                 @RequestPart(value = "file", required = false) MultipartFile file) {
        return ok(signatoryService.upload(key, file));
    }

    @DeleteMapping("/{key}/signature")
    @Operation(summary = "Remove the signature; later permits print none (global admin)")
    public ResponseEntity<AppResponse<SignatoryResponse>> deleteSignature(@PathVariable String key) {
        return ok(signatoryService.deleteSignature(key));
    }

    @GetMapping("/{key}/signature")
    @Operation(summary = "The uploaded signature image (global admin)", description = "404 when none has been uploaded.")
    public ResponseEntity<byte[]> signature(@PathVariable String key) {
        SignatoryService.SignatureImage image = signatoryService.image(key);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(image.content());
    }

    @GetMapping("/{key}/sample")
    @Operation(summary = "A sample permit of this authority, with its signature, stamped SAMPLE (global admin)")
    public ResponseEntity<byte[]> sample(@PathVariable String key) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"sample-permit.pdf\"")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(signatoryService.sample(key));
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T body) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), body));
    }
}
