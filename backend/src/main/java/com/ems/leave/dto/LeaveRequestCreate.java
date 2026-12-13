package com.ems.leave.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record LeaveRequestCreate(
        Long employeeId,   // admin/HR may apply on behalf; employees always use their own id
        @NotNull(message = "Leave type is required") Long leaveTypeId,
        @NotNull(message = "Start date is required") LocalDate startDate,
        @NotNull(message = "End date is required") LocalDate endDate,
        @Size(max = 1000, message = "Reason must be at most 1000 characters") String reason
) {
}
