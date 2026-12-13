package com.ems.department.dto;

import java.time.Instant;

public record DepartmentResponse(
        Long id,
        String name,
        String code,
        String description,
        Long headEmployeeId,
        String headEmployeeName,
        long employeeCount,
        long activeEmployeeCount,
        Instant createdAt,
        Instant updatedAt
) {
}
