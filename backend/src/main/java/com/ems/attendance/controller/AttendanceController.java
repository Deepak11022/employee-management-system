package com.ems.attendance.controller;

import com.ems.attendance.dto.AdminAttendanceRequest;
import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.dto.CheckInRequest;
import com.ems.attendance.dto.CheckOutRequest;
import com.ems.attendance.dto.MonthlyAttendanceSummaryDto;
import com.ems.attendance.service.AttendanceService;
import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.response.PageResponse;
import com.ems.employee.service.EmployeeService;
import com.ems.security.CustomUserDetails;
import com.ems.security.PermissionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance", description = "Check-in/out, attendance marking, history, monthly summary")
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final EmployeeService employeeService;
    private final PermissionService permissionService;

    public AttendanceController(AttendanceService attendanceService,
                                EmployeeService employeeService,
                                PermissionService permissionService) {
        this.attendanceService = attendanceService;
        this.employeeService = employeeService;
        this.permissionService = permissionService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<AttendanceResponse>> list(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CustomUserDetails user) {

        boolean privileged = permissionService.isAllowed(PermissionService.ATTENDANCE_READ);
        Long effectiveEmployeeId = employeeId;
        if (!privileged) {
            effectiveEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
            if (employeeId != null && !employeeId.equals(effectiveEmployeeId)) {
                throw new ForbiddenOperationException("Employees can only view their own attendance");
            }
        }
        LocalDate fromDate = from == null || from.isBlank() ? null : LocalDate.parse(from);
        LocalDate toDate = to == null || to.isBlank() ? null : LocalDate.parse(to);
        // AttendanceRepository.search applies ORDER BY in JPQL; pageable carries paging only
        Pageable pagingOnly = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ResponseEntity.ok(attendanceService.search(effectiveEmployeeId, fromDate, toDate, status,
                privileged ? departmentId : null, pagingOnly));
    }

    @PostMapping("/check-in")
    public ResponseEntity<AttendanceResponse> checkIn(@Valid @RequestBody(required = false) CheckInRequest request,
                                                      @AuthenticationPrincipal CustomUserDetails user) {
        CheckInRequest req = request == null ? new CheckInRequest(null, null) : request;
        Long employeeId = resolveTargetEmployeeId(req.employeeId(), user, "check in");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceService.checkIn(employeeId, req.remarks(), user.getId()));
    }

    @PostMapping("/check-out")
    public ResponseEntity<AttendanceResponse> checkOut(@Valid @RequestBody(required = false) CheckOutRequest request,
                                                       @AuthenticationPrincipal CustomUserDetails user) {
        CheckOutRequest req = request == null ? new CheckOutRequest(null, null) : request;
        Long employeeId = resolveTargetEmployeeId(req.employeeId(), user, "check out");
        return ResponseEntity.ok(attendanceService.checkOut(employeeId, req.remarks(), user.getId()));
    }

    @GetMapping("/my")
    public ResponseEntity<List<AttendanceResponse>> myAttendance(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @AuthenticationPrincipal CustomUserDetails user) {
        Long employeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        LocalDate fromDate = from == null || from.isBlank() ? null : LocalDate.parse(from);
        LocalDate toDate = to == null || to.isBlank() ? null : LocalDate.parse(to);
        return ResponseEntity.ok(attendanceService.myAttendance(employeeId, fromDate, toDate));
    }

    @GetMapping("/employee/{employeeId}")
    public ResponseEntity<List<AttendanceResponse>> employeeAttendance(
            @PathVariable Long employeeId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @AuthenticationPrincipal CustomUserDetails user) {
        boolean privileged = permissionService.isAllowed(PermissionService.ATTENDANCE_READ);
        if (!privileged) {
            Long ownEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
            if (!ownEmployeeId.equals(employeeId)) {
                throw new ForbiddenOperationException("Employees can only view their own attendance");
            }
        }
        LocalDate fromDate = from == null || from.isBlank() ? null : LocalDate.parse(from);
        LocalDate toDate = to == null || to.isBlank() ? null : LocalDate.parse(to);
        return ResponseEntity.ok(attendanceService.employeeAttendance(employeeId, fromDate, toDate));
    }

    @GetMapping("/summary")
    public ResponseEntity<MonthlyAttendanceSummaryDto> summary(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @AuthenticationPrincipal CustomUserDetails user) {
        boolean privileged = permissionService.isAllowed(PermissionService.ATTENDANCE_READ);
        Long targetEmployeeId = employeeId;
        if (!privileged) {
            Long ownEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
            if (employeeId != null && !employeeId.equals(ownEmployeeId)) {
                throw new ForbiddenOperationException("Employees can only view their own attendance summary");
            }
            targetEmployeeId = ownEmployeeId;
        } else if (targetEmployeeId == null) {
            // admin/HR may query any; default to self if linked
            targetEmployeeId = employeeService.findEmployeeIdByUserId(user.getId());
            if (targetEmployeeId == null) throw new ForbiddenOperationException("No employee profile linked");
        }
        LocalDate now = LocalDate.now();
        int y = year == null ? now.getYear() : year;
        int m = month == null ? now.getMonthValue() : month;
        return ResponseEntity.ok(attendanceService.monthlySummary(targetEmployeeId, y, m));
    }

    /** Admin / HR attendance marking (PRESENT / ABSENT / HALF_DAY / LEAVE, optional times, remarks). */
    @PostMapping
    @PreAuthorize("@permissionService.isAllowed('ATTENDANCE_WRITE')")
    public ResponseEntity<AttendanceResponse> mark(@Valid @RequestBody AdminAttendanceRequest request,
                                                   @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attendanceService.markAttendance(request, user.getId()));
    }

    /** Today's attendance for the current employee (used by dashboards). */
    @GetMapping("/today")
    public ResponseEntity<AttendanceResponse> today(@AuthenticationPrincipal CustomUserDetails user) {
        Long employeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        return ResponseEntity.ok(attendanceService.todayForEmployee(employeeId));
    }

    private Long resolveTargetEmployeeId(Long requestedEmployeeId, CustomUserDetails user, String action) {
        boolean privileged = permissionService.isAllowed(PermissionService.ATTENDANCE_WRITE);
        Long ownEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        if (requestedEmployeeId == null) return ownEmployeeId;
        if (!requestedEmployeeId.equals(ownEmployeeId) && !privileged) {
            throw new ForbiddenOperationException("Employees can only " + action + " for themselves");
        }
        return privileged ? requestedEmployeeId : ownEmployeeId;
    }
}
