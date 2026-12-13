package com.ems.leave.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record LeaveRequestResponse(
        Long id,
        Long employeeId,
        String employeeName,
        String employeeCode,
        String departmentName,
        Long leaveTypeId,
        String leaveTypeName,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal numberOfDays,
        String reason,
        String status,
        Long approvedBy,
        String approvalRemarks,
        Instant approvedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
