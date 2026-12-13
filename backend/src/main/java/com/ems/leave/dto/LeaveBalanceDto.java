package com.ems.leave.dto;

import java.math.BigDecimal;

public record LeaveBalanceDto(
        Long employeeId,
        Long leaveTypeId,
        String leaveTypeName,
        int year,
        BigDecimal annualQuota,
        BigDecimal usedDays,
        BigDecimal pendingDays,
        BigDecimal availableDays,
        boolean paid,
        boolean unlimited
) {
}
