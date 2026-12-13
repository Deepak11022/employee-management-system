package com.ems.department.controller;

import com.ems.department.dto.AssignEmployeesRequest;
import com.ems.department.dto.DepartmentCreateRequest;
import com.ems.department.dto.DepartmentResponse;
import com.ems.department.dto.DepartmentStatsDto;
import com.ems.department.dto.DepartmentUpdateRequest;
import com.ems.department.service.DepartmentService;
import com.ems.employee.dto.EmployeeResponse;
import com.ems.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/departments")
@Tag(name = "Departments", description = "Department management")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @GetMapping
    public ResponseEntity<List<DepartmentResponse>> list() {
        return ResponseEntity.ok(departmentService.list());
    }

    @GetMapping("/stats")
    @PreAuthorize("@permissionService.isAllowed('DEPARTMENT_READ')")
    public ResponseEntity<List<DepartmentStatsDto>> stats() {
        return ResponseEntity.ok(departmentService.statistics());
    }

    @GetMapping("/{id}")
    public ResponseEntity<DepartmentResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(departmentService.get(id));
    }

    @GetMapping("/{id}/employees")
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_READ')")
    public ResponseEntity<List<EmployeeResponse>> employees(@PathVariable Long id) {
        return ResponseEntity.ok(departmentService.employees(id));
    }

    @PostMapping
    @PreAuthorize("@permissionService.isAllowed('DEPARTMENT_WRITE')")
    public ResponseEntity<DepartmentResponse> create(@Valid @RequestBody DepartmentCreateRequest request,
                                                     @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(departmentService.create(request, user.getId()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@permissionService.isAllowed('DEPARTMENT_WRITE')")
    public ResponseEntity<DepartmentResponse> update(@PathVariable Long id,
                                                     @Valid @RequestBody DepartmentUpdateRequest request,
                                                     @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(departmentService.update(id, request, user.getId()));
    }

    @PutMapping("/{id}/head")
    @PreAuthorize("@permissionService.isAllowed('DEPARTMENT_WRITE')")
    public ResponseEntity<DepartmentResponse> assignHead(@PathVariable Long id,
                                                         @RequestBody Map<String, Long> body,
                                                         @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(departmentService.assignHead(id, body.get("headEmployeeId"), user.getId()));
    }

    @PutMapping("/{id}/employees")
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_WRITE')")
    public ResponseEntity<Void> assignEmployees(@PathVariable Long id,
                                                @Valid @RequestBody AssignEmployeesRequest request,
                                                @AuthenticationPrincipal CustomUserDetails user) {
        departmentService.assignEmployees(id, request.employeeIds(), user.getId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@permissionService.isAllowed('DEPARTMENT_WRITE')")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @RequestParam(required = false) Long reassignToDepartmentId,
                                       @AuthenticationPrincipal CustomUserDetails user) {
        departmentService.delete(id, reassignToDepartmentId, user.getId());
        return ResponseEntity.noContent().build();
    }
}
