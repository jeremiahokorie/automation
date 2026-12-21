package com.automation.core.settings.controller;

import com.automation.config.SettingsChangeDeniedHandler;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.dto.request.UpdateBrandingRequest;
import com.automation.core.settings.dto.request.UpdatePaymentSettingsRequest;
import com.automation.core.settings.dto.response.BrandingResponse;
import com.automation.core.settings.dto.response.PaymentConnectionTestResponse;
import com.automation.core.settings.dto.response.PaymentSettingsResponse;
import com.automation.core.settings.enums.BrandingAssetKind;
import com.automation.core.settings.model.BrandingAsset;
import com.automation.core.settings.service.BrandingService;
import com.automation.core.settings.service.PaymentConnectionTestService;
import com.automation.core.settings.service.PaymentSettingsService;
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

import java.util.Locale;

/**
 * System settings for global admins: branding (read by everyone, before sign-in too) and Paystack. Request bodies of
 * the payment endpoints carry the secret key and are never logged.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/settings")
public class SettingsController {

    private final BrandingService brandingService;
    private final PaymentSettingsService paymentSettingsService;
    private final PaymentConnectionTestService connectionTestService;

    // --- Branding ---

    @GetMapping("/branding")
    @Operation(summary = "Application name, tagline, logo and favicon (public)",
            description = "A null field means not set: use the portal's default.")
    public ResponseEntity<AppResponse<BrandingResponse>> getBranding() {
        return ok(brandingService.get());
    }

    @PutMapping("/branding")
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Change the application name and tagline (global admin)")
    public ResponseEntity<AppResponse<BrandingResponse>> updateBranding(@RequestBody(required = false) UpdateBrandingRequest request) {
        return ok(brandingService.update(request));
    }

    @GetMapping("/branding/{kind:logo|favicon}")
    @Operation(summary = "The uploaded logo or favicon (public)", description = "404 when none has been uploaded.")
    public ResponseEntity<byte[]> getImage(@PathVariable String kind) {
        BrandingAssetKind assetKind = kindOf(kind);
        BrandingAsset image = brandingService.image(assetKind)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No " + kind + " has been uploaded"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .header("X-Content-Type-Options", "nosniff")
                // The URL carries the version, so a new upload gets a new URL
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable")
                .body(image.getContent());
    }

    @PostMapping(value = "/branding/{kind:logo|favicon}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Upload the logo (PNG, JPG or WebP, 1 MB) or favicon (PNG or ICO, 256 KB) (global admin)")
    public ResponseEntity<AppResponse<BrandingResponse>> uploadImage(@PathVariable String kind,
                                                                     @RequestPart(value = "file", required = false) MultipartFile file) {
        return ok(brandingService.upload(kindOf(kind), file));
    }

    @DeleteMapping("/branding/{kind:logo|favicon}")
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Remove the uploaded logo or favicon, so the default shows again (global admin)")
    public ResponseEntity<AppResponse<BrandingResponse>> deleteImage(@PathVariable String kind) {
        return ok(brandingService.delete(kindOf(kind)));
    }

    // --- Payment ---

    @GetMapping("/payment")
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Paystack settings in force (global admin). Never includes the secret key.")
    public ResponseEntity<AppResponse<PaymentSettingsResponse>> getPayment() {
        return ok(paymentSettingsService.get());
    }

    @PutMapping("/payment")
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Save Paystack settings; they apply at once (global admin)",
            description = "Leave secretKey out to keep the saved key.")
    public ResponseEntity<AppResponse<PaymentSettingsResponse>> updatePayment(@RequestBody(required = false) UpdatePaymentSettingsRequest request) {
        return ok(paymentSettingsService.update(request));
    }

    @PostMapping("/payment/test")
    @PreAuthorize(SecurityUtils.IS_GLOBAL_ADMIN)
    @HandleAuthorizationDenied(handlerClass = SettingsChangeDeniedHandler.class)
    @Operation(summary = "Check Paystack settings against Paystack without saving them (global admin)",
            description = "Leave secretKey out to test the saved key.")
    public ResponseEntity<AppResponse<PaymentConnectionTestResponse>> testPayment(@RequestBody(required = false) UpdatePaymentSettingsRequest request) {
        return ok(connectionTestService.test(request));
    }

    private static <T> ResponseEntity<AppResponse<T>> ok(T body) {
        return ResponseEntity.ok(AppResponse.of(HttpStatus.OK.value(), body));
    }

    private static BrandingAssetKind kindOf(String kind) {
        return BrandingAssetKind.valueOf(kind.toUpperCase(Locale.ROOT));
    }
}
