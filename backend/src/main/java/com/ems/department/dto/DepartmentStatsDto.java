package com.ems.department.dto;

public record DepartmentStatsDto(
        Long departmentId,
        String departmentName,
        String departmentCode,
        long totalEmployees,
        long activeEmployees,
        long inactiveEmployees
) {
}
