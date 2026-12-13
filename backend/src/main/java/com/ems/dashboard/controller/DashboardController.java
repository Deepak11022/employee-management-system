package com.ems.dashboard.controller;

import com.ems.dashboard.dto.DashboardDtos.*;
import com.ems.dashboard.service.DashboardService;
import com.ems.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Role-specific dashboards; all figures come from backend APIs")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminDashboardDto> admin() {
        return ResponseEntity.ok(dashboardService.adminDashboard());
    }

    @GetMapping("/hr")
    @PreAuthorize("@permissionService.isAllowed('REPORTS_VIEW')")
    public ResponseEntity<HrDashboardDto> hr() {
        return ResponseEntity.ok(dashboardService.hrDashboard());
    }

    @GetMapping("/employee")
    public ResponseEntity<EmployeeDashboardDto> employee(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(dashboardService.employeeDashboard(user.getId()));
    }
}
