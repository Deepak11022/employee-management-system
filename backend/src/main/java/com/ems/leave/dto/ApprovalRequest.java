package com.ems.leave.dto;

import jakarta.validation.constraints.Size;

public record ApprovalRequest(
        @Size(max = 1000, message = "Remarks must be at most 1000 characters") String remarks
) {
}
