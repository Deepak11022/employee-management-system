package com.ems.attendance.dto;

import jakarta.validation.constraints.Size;

public record CheckOutRequest(
        Long employeeId,   // admin/HR may check out another employee; employees check out themselves
        @Size(max = 500, message = "Remarks must be at most 500 characters") String remarks
) {
}
