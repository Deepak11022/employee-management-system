package com.ems.department.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AssignEmployeesRequest(
        @NotEmpty(message = "At least one employee id is required") List<Long> employeeIds
) {
}
