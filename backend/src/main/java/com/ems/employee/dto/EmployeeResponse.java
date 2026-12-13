package com.ems.employee.dto;

import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.entity.Gender;

import java.time.Instant;
import java.time.LocalDate;

/** Employee API response. Never exposes password or auth internals. */
public record EmployeeResponse(
        Long id,
        String employeeCode,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        Gender gender,
        String address,
        LocalDate joiningDate,
        String designation,
        Long departmentId,
        String departmentName,
        EmploymentType employmentType,
        EmploymentStatus employmentStatus,
        Long managerId,
        String managerName,
        String profileImage,
        Long userId,
        Instant createdAt,
        Instant updatedAt
) {
}
