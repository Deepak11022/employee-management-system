package com.ems.leave.controller;

import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.response.PageResponse;
import com.ems.employee.service.EmployeeService;
import com.ems.leave.dto.ApprovalRequest;
import com.ems.leave.dto.LeaveBalanceDto;
import com.ems.leave.dto.LeaveRequestCreate;
import com.ems.leave.dto.LeaveRequestResponse;
import com.ems.leave.dto.LeaveTypeDto;
import com.ems.leave.service.LeaveService;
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
@RequestMapping("/api/v1/leaves")
@Tag(name = "Leave", description = "Leave application, approval workflow, balances, types")
public class LeaveController {

    private final LeaveService leaveService;
    private final EmployeeService employeeService;
    private final PermissionService permissionService;

    public LeaveController(LeaveService leaveService, EmployeeService employeeService, PermissionService permissionService) {
        this.leaveService = leaveService;
        this.employeeService = employeeService;
        this.permissionService = permissionService;
    }

    @PostMapping
    public ResponseEntity<LeaveRequestResponse> apply(@Valid @RequestBody LeaveRequestCreate request,
                                                      @AuthenticationPrincipal CustomUserDetails user) {
        boolean privileged = permissionService.isAllowed(PermissionService.LEAVE_APPROVE);
        Long employeeId;
        if (request.employeeId() != null) {
            if (!privileged) throw new ForbiddenOperationException("Employees can only apply for their own leave");
            employeeId = request.employeeId();
        } else {
            employeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(leaveService.apply(employeeId, request, user.getId()));
    }

    @GetMapping
    public ResponseEntity<PageResponse<LeaveRequestResponse>> list(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long leaveTypeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction,
            @AuthenticationPrincipal CustomUserDetails user) {

        boolean privileged = permissionService.isAllowed(PermissionService.LEAVE_READ);
        Long effectiveEmployeeId = employeeId;
        if (!privileged) {
            Long ownEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
            if (employeeId != null && !employeeId.equals(ownEmployeeId)) {
                throw new ForbiddenOperationException("Employees can only view their own leave requests");
            }
            effectiveEmployeeId = ownEmployeeId;
        }
        LocalDate fromDate = from == null || from.isBlank() ? null : LocalDate.parse(from);
        LocalDate toDate = to == null || to.isBlank() ? null : LocalDate.parse(to);
        // LeaveRequestRepository.search applies ORDER BY in JPQL; pageable carries paging only
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ResponseEntity.ok(leaveService.search(effectiveEmployeeId, leaveTypeId, status,
                privileged ? departmentId : null, fromDate, toDate, pageable));
    }

    @GetMapping("/my")
    public ResponseEntity<List<LeaveRequestResponse>> my(@AuthenticationPrincipal CustomUserDetails user) {
        Long employeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        return ResponseEntity.ok(leaveService.myLeaves(employeeId));
    }

    @GetMapping("/types")
    public ResponseEntity<List<LeaveTypeDto>> types() {
        return ResponseEntity.ok(leaveService.leaveTypes());
    }

    @GetMapping("/balance")
    public ResponseEntity<List<LeaveBalanceDto>> balance(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Integer year,
            @AuthenticationPrincipal CustomUserDetails user) {
        boolean privileged = permissionService.isAllowed(PermissionService.LEAVE_READ);
        Long targetEmployeeId = employeeId;
        if (!privileged) {
            Long ownEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
            if (employeeId != null && !employeeId.equals(ownEmployeeId)) {
                throw new ForbiddenOperationException("Employees can only view their own leave balance");
            }
            targetEmployeeId = ownEmployeeId;
        } else if (targetEmployeeId == null) {
            targetEmployeeId = employeeService.findEmployeeIdByUserIdOrThrow(user.getId());
        }
        int y = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(leaveService.balances(targetEmployeeId, y));
    }

    @PutMapping("/{id}/approve")
    @PreAuthorize("@permissionService.isAllowed('LEAVE_APPROVE')")
    public ResponseEntity<LeaveRequestResponse> approve(@PathVariable Long id,
                                                        @Valid @RequestBody(required = false) ApprovalRequest request,
                                                        @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(leaveService.approve(id, user.getId(),
                request == null ? null : request.remarks()));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("@permissionService.isAllowed('LEAVE_APPROVE')")
    public ResponseEntity<LeaveRequestResponse> reject(@PathVariable Long id,
                                                       @Valid @RequestBody(required = false) ApprovalRequest request,
                                                       @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(leaveService.reject(id, user.getId(),
                request == null ? null : request.remarks()));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<LeaveRequestResponse> cancel(@PathVariable Long id,
                                                       @AuthenticationPrincipal CustomUserDetails user) {
        boolean privileged = permissionService.isAllowed(PermissionService.LEAVE_APPROVE);
        return ResponseEntity.ok(leaveService.cancel(id, user.getId(), privileged));
    }
}
