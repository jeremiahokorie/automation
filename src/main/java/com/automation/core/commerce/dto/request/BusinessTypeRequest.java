package com.automation.core.commerce.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BusinessTypeRequest {
    private String name;
    private String description;
    /** Optional. False hides the category from the registration form. */
    private Boolean active;
}
