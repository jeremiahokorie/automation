package com.automation.core.commerce.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class BusinessTypeResponse {
    private Long id;
    private String name;
    private String description;
    private boolean active;
    /** How many registered businesses use this category. */
    private long businessCount;
}
