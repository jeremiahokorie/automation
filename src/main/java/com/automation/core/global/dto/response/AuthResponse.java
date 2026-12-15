package com.automation.core.global.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AuthResponse {
    private String token;
    /** If true, every request except changing the password is refused. */
    private boolean mustChangePassword;
}