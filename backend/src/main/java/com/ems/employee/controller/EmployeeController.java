package com.ems.employee.controller;

import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.response.PageResponse;
import com.ems.employee.dto.EmployeeCreateRequest;
import com.ems.employee.dto.EmployeeResponse;
import com.ems.employee.dto.EmployeeUpdateRequest;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.service.EmployeeService;
import com.ems.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/employees")
@Tag(name = "Employees", description = "Employee CRUD, search, filtering, pagination, sorting")
public class EmployeeController {

    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "id", "employeeCode", "firstName", "lastName", "email", "joiningDate",
            "designation", "employmentStatus", "employmentType", "createdAt", "updatedAt");
    private static final int MAX_PAGE_SIZE = 100;

    private final EmployeeService employeeService;
    private final com.ems.security.PermissionService permissionService;

    public EmployeeController(EmployeeService employeeService, com.ems.security.PermissionService permissionService) {
        this.employeeService = employeeService;
        this.permissionService = permissionService;
    }

    @GetMapping
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_READ')")
    @Operation(summary = "List employees with search / department / status filters + pagination + sorting")
    public ResponseEntity<PageResponse<EmployeeResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) EmploymentStatus employmentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sort,
            @RequestParam(defaultValue = "asc") String direction) {

        String sortField = SORTABLE_FIELDS.contains(sort) ? sort : "id";
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size), Sort.by(sortDirection, sortField));
        PageResponse<EmployeeResponse> result = employeeService.search(
                search, departmentId, employmentStatus, pageable, sortField + "," + sortDirection);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/me")
    @Operation(summary = "Current employee's own profile")
    public ResponseEntity<EmployeeResponse> me(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(employeeService.getMyProfile(user.getId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Employee details. Employees may only view their own record; admin/HR per policy.")
    public ResponseEntity<EmployeeResponse> get(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user) {
        if (permissionService.isAllowed(com.ems.security.PermissionService.EMPLOYEE_READ)) {
            return ResponseEntity.ok(employeeService.get(id));
        }
        Long ownEmployeeId = employeeService.findEmployeeIdByUserId(user.getId());
        if (ownEmployeeId == null || !ownEmployeeId.equals(id)) {
            throw new ForbiddenOperationException("Employees can only view their own information");
        }
        return ResponseEntity.ok(employeeService.get(id));
    }

    @PostMapping
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_WRITE')")
    @Operation(summary = "Add employee")
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeCreateRequest request,
                                                   @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(employeeService.create(request, user.getId()));
    }

    @PostMapping("/generate-code")
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_WRITE')")
    @Operation(summary = "Preview a generated employee code")
    public ResponseEntity<java.util.Map<String, String>> generateCode() {
        return ResponseEntity.ok(java.util.Map.of("employeeCode", employeeService.generateEmployeeCode()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_WRITE')")
    @Operation(summary = "Edit employee")
    public ResponseEntity<EmployeeResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody EmployeeUpdateRequest request,
                                                   @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(employeeService.update(id, request, user.getId()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@permissionService.isAllowed('EMPLOYEE_WRITE')")
    @Operation(summary = "Deactivate / soft-delete employee")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user) {
        employeeService.delete(id, user.getId());
        return ResponseEntity.noContent().build();
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
    }
}
