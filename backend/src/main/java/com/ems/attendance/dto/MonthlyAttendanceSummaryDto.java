package com.ems.attendance.dto;

import java.math.BigDecimal;

public record MonthlyAttendanceSummaryDto(
        Long employeeId,
        int year,
        int month,
        long presentDays,
        long absentDays,
        long halfDayDays,
        long leaveDays,
        long totalRecords,
        BigDecimal totalWorkingHours,
        long checkIns,
        long checkOuts
) {
}
