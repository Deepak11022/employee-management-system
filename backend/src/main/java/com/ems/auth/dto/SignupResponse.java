package com.ems.auth.dto;

/** Safe registration acknowledgement. No credentials, secrets, or private employee fields. */
public record SignupResponse(String message) {

    public static SignupResponse created() {
        return new SignupResponse("Account created. You can now sign in.");
    }
}
