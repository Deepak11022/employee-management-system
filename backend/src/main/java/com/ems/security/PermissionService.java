package com.ems.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Role + permission checks. ADMIN has full access. HR is restricted to configurable
 * HR permissions (ems.security.hr-permissions); HR can never reach admin-only operations
 * because those endpoints require ROLE_ADMIN explicitly.
 */
@Service("permissionService")
public class PermissionService {

    /** HR-operation permission names. */
    public static final String EMPLOYEE_READ = "EMPLOYEE_READ";
    public static final String EMPLOYEE_WRITE = "EMPLOYEE_WRITE";
    public static final String DEPARTMENT_READ = "DEPARTMENT_READ";
    public static final String DEPARTMENT_WRITE = "DEPARTMENT_WRITE";
    public static final String ATTENDANCE_READ = "ATTENDANCE_READ";
    public static final String ATTENDANCE_WRITE = "ATTENDANCE_WRITE";
    public static final String LEAVE_READ = "LEAVE_READ";
    public static final String LEAVE_APPROVE = "LEAVE_APPROVE";
    public static final String REPORTS_VIEW = "REPORTS_VIEW";
    public static final String NOTIFICATIONS_READ = "NOTIFICATIONS_READ";

    /** Permissions HR can ever hold; anything outside this set is admin-only. */
    public static final Set<String> HR_OPERATIONS = Set.of(
            EMPLOYEE_READ, EMPLOYEE_WRITE, DEPARTMENT_READ, DEPARTMENT_WRITE,
            ATTENDANCE_READ, ATTENDANCE_WRITE, LEAVE_READ, LEAVE_APPROVE,
            REPORTS_VIEW, NOTIFICATIONS_READ);

    private final Set<String> hrPermissions;

    public PermissionService(@Value("${ems.security.hr-permissions:}") String hrPermissionsCsv) {
        if (hrPermissionsCsv == null || hrPermissionsCsv.isBlank()) {
            this.hrPermissions = HR_OPERATIONS; // secure default: all HR operations for HR role; admin-only ops remain closed
        } else {
            List<String> parsed = Arrays.stream(hrPermissionsCsv.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .map(s -> s.toUpperCase(Locale.ROOT))
                    .toList();
            this.hrPermissions = parsed.stream().filter(HR_OPERATIONS::contains).collect(Collectors.toSet());
        }
    }

    public Role currentRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CustomUserDetails user)) {
            return null;
        }
        return user.getRole();
    }

    public boolean isAdmin() { return currentRole() == Role.ADMIN; }

    public boolean isHr() { return currentRole() == Role.HR; }

    public boolean isAdminOrHr() { return isAdmin() || isHr(); }

    public boolean isAllowed(String permission) {
        Role role = currentRole();
        if (role == Role.ADMIN) return true;
        return role == Role.HR
                && HR_OPERATIONS.contains(permission)
                && hrPermissions.contains(permission);
    }

    /** SpEL-friendly alias. */
    public boolean hasHrPermission(String permission) { return isAllowed(permission); }

    public Set<String> getHrPermissions() { return Collections.unmodifiableSet(hrPermissions); }
}
