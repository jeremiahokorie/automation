package com.automation.core.global.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;


@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserAdminRequest {
    @NotBlank
    @Email
    private String email;
    @NotBlank
    @Size(min = 8)
    private String password;
    @NotNull
    private Long roleId;
    @NotBlank
    private String firstName;
    @NotBlank
    private String lastName;
    private String phoneNumber;
    private String address;
    private String street;
    private String city;
    private String zip;
    private String nin;
    /** Optional, together with wardId, except for ward leaders. */
    private String localGovernmentId;
    private String wardId;
}
