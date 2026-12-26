package com.automation.core.declaration.controller;

import com.automation.core.declaration.dto.response.DeclarationResponse;
import com.automation.core.declaration.model.IndemnityDeclaration;
import com.automation.core.global.dto.response.AppResponse;
import com.automation.util.constant.AppConstant;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/declaration")
public class DeclarationController {

    @GetMapping
    @Operation(summary = "The declaration and indemnity applicants confirm on every application form")
    public ResponseEntity<AppResponse<DeclarationResponse>> get() {
        DeclarationResponse declaration = new DeclarationResponse(IndemnityDeclaration.VERSION,
                IndemnityDeclaration.TITLE, IndemnityDeclaration.CONFIRMATION_LABEL, IndemnityDeclaration.TEXT,
                IndemnityDeclaration.MIN_DESCRIPTION_LENGTH, IndemnityDeclaration.MAX_DESCRIPTION_LENGTH);
        return ResponseEntity.ok(AppResponse.<DeclarationResponse>builder()
                .status(HttpStatus.OK.value()).message(AppConstant.ApiResponseMessage.GET)
                .data(declaration).error("").build());
    }
}
