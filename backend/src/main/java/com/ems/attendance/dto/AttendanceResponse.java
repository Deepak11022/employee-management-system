package com.ems.attendance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record AttendanceResponse(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Long departmentId,
        String departmentName,
        LocalDate attendanceDate,
        Instant checkInAt,
        Instant checkOutAt,
        BigDecimal workingHours,
        String status,
        String remarks,
        Instant createdAt,
        Instant updatedAt
) {
}
