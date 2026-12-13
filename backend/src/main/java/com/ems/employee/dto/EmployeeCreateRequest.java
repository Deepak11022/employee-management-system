package com.ems.employee.dto;

import com.ems.common.validation.FourDigitDate;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.entity.Gender;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record EmployeeCreateRequest(
        @Size(max = 50, message = "Employee code must be at most 50 characters") String employeeCode,

        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name must be at most 100 characters")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name must be at most 100 characters")
        String lastName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @Pattern(regexp = "^[+0-9()\\-\\s]{6,30}$", message = "Phone number is invalid")
        String phone,

        @PastOrPresent(message = "Date of birth must not be in the future")
        @FourDigitDate LocalDate dateOfBirth,
        Gender gender,
        @Size(max = 500, message = "Address must be at most 500 characters") String address,

        @NotNull(message = "Joining date is required")
        @FourDigitDate LocalDate joiningDate,

        @NotBlank(message = "Designation is required")
        @Size(max = 100, message = "Designation must be at most 100 characters")
        String designation,

        Long departmentId,
        @NotNull(message = "Employment type is required") EmploymentType employmentType,
        EmploymentStatus employmentStatus,
        Long managerId,
        @Size(max = 500) String profileImage,

        @NotBlank(message = "Initial password is required for employee login")
        @Size(min = 8, max = 100, message = "Initial password must be 8-100 characters")
        String password
) {
}
