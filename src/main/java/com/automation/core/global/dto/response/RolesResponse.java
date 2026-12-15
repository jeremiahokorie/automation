package com.automation.core.global.dto.response;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RolesResponse {
    private Long id;
    private String name;
    private String value;
    private String description;
    private List<Long> permissionIds;
}
