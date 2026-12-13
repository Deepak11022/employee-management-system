package com.ems.auth.dto;

/** Safe registration acknowledgement. No password, password hash, token, phone, or secret material. */
public record RegistrationResponse(
        Long id,
        String email,
        String role,
        String firstName,
        String lastName,
        String message
) {

    public static RegistrationResponse created(com.ems.auth.entity.User user) {
        return new RegistrationResponse(user.getId(), user.getEmail(), user.getRole().name(),
                user.getFirstName(), user.getLastName(), "Registration successful. You can now sign in.");
    }
}
