package com.ems.attendance.dto;

import jakarta.validation.constraints.Size;

public record CheckInRequest(
        Long employeeId,   // admin/HR may check in another employee; employees check in themselves
        @Size(max = 500, message = "Remarks must be at most 500 characters") String remarks
) {
}
