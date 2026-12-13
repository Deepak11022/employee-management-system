package com.ems.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentCreateRequest(
        @NotBlank(message = "Department name is required")
        @Size(max = 150, message = "Department name must be at most 150 characters")
        String name,

        @NotBlank(message = "Department code is required")
        @Size(max = 50, message = "Department code must be at most 50 characters")
        String code,

        @Size(max = 500, message = "Description must be at most 500 characters") String description,
        Long headEmployeeId
) {
}
