package com.ems.leave.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record LeaveTypeDto(
        Long id,
        String name,
        String description,
        BigDecimal annualQuota,
        boolean paid,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
