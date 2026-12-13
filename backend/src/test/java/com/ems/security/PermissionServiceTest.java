package com.ems.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PermissionServiceTest {

    private final PermissionService service = new PermissionService("EMPLOYEE_READ,ATTENDANCE_READ");

    @AfterEach
    void tearDown() { SecurityContextHolder.clearContext(); }

    private void authenticate(Role role) {
        CustomUserDetails user = new CustomUserDetails(1L, "u@example.com", "x", role, true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @Test
    void admin_can_do_everything() {
        authenticate(Role.ADMIN);
        assertThat(service.isAllowed(PermissionService.EMPLOYEE_WRITE)).isTrue();
        assertThat(service.isAllowed(PermissionService.LEAVE_APPROVE)).isTrue();
        assertThat(service.isAdmin()).isTrue();
    }

    @Test
    void hr_only_configured_permissions() {
        authenticate(Role.HR);
        assertThat(service.isAllowed(PermissionService.EMPLOYEE_READ)).isTrue();
        assertThat(service.isAllowed(PermissionService.ATTENDANCE_READ)).isTrue();
        assertThat(service.isAllowed(PermissionService.EMPLOYEE_WRITE)).isFalse();   // not configured
        assertThat(service.isAllowed(PermissionService.LEAVE_APPROVE)).isFalse();
        assertThat(service.isAllowed("SYSTEM_ADMIN")).isFalse();                    // outside HR operations
    }

    @Test
    void hr_default_all_hr_operations_when_unset() {
        PermissionService unrestricted = new PermissionService("");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new CustomUserDetails(1L, "u@example.com", "x", Role.HR, true), null, List.of()));
        assertThat(unrestricted.isAllowed(PermissionService.LEAVE_APPROVE)).isTrue();
        assertThat(unrestricted.isAllowed(PermissionService.EMPLOYEE_WRITE)).isTrue();
        assertThat(unrestricted.isAllowed("USER_MANAGEMENT")).isFalse();
    }

    @Test
    void employee_has_no_privileged_permissions() {
        authenticate(Role.EMPLOYEE);
        assertThat(service.isAllowed(PermissionService.EMPLOYEE_READ)).isFalse();
        assertThat(service.isAllowed(PermissionService.REPORTS_VIEW)).isFalse();
    }

    @Test
    void unauthenticated_denied() {
        assertThat(service.isAllowed(PermissionService.EMPLOYEE_READ)).isFalse();
        assertThat(service.currentRole()).isNull();
    }
}
