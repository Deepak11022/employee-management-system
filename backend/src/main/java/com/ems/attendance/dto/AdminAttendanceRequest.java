package com.ems.attendance.dto;

import com.ems.attendance.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record AdminAttendanceRequest(
        @NotNull(message = "Employee is required") Long employeeId,
        @NotNull(message = "Attendance date is required") LocalDate attendanceDate,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        @NotNull(message = "Status is required") AttendanceStatus status,
        @Size(max = 500, message = "Remarks must be at most 500 characters") String remarks
) {
}
