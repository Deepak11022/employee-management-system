package com.ems.auth.dto;

import com.ems.security.Role;

import java.time.Instant;

/** Current-user profile. Never includes password or token material. */
public record UserDto(
        Long id,
        String email,
        Role role,
        boolean enabled,
        Long employeeId,
        String employeeCode,
        String firstName,
        String lastName,
        String profileImage,
        Instant createdAt
) {
}
