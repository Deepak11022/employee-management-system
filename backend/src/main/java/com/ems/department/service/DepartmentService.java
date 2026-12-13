package com.ems.department.service;

import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.department.dto.DepartmentCreateRequest;
import com.ems.department.dto.DepartmentResponse;
import com.ems.department.dto.DepartmentStatsDto;
import com.ems.department.dto.DepartmentUpdateRequest;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.employee.dto.EmployeeResponse;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeMapper;
import com.ems.notification.entity.NotificationType;
import com.ems.notification.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeMapper employeeMapper;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public DepartmentService(DepartmentRepository departmentRepository,
                             EmployeeRepository employeeRepository,
                             EmployeeMapper employeeMapper,
                             NotificationService notificationService,
                             AuditService auditService) {
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.employeeMapper = employeeMapper;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    public List<DepartmentResponse> list() {
        return departmentRepository.findAll(org.springframework.data.domain.Sort.by("name")).stream()
                .map(this::toResponse).toList();
    }

    public DepartmentResponse get(Long id) {
        return toResponse(load(id));
    }

    public List<EmployeeResponse> employees(Long departmentId) {
        load(departmentId);
        return employeeRepository.findByDepartment_IdAndDeletedAtIsNull(departmentId).stream()
                .map(employeeMapper::toResponse).toList();
    }

    public List<DepartmentStatsDto> statistics() {
        return departmentRepository.findAll(org.springframework.data.domain.Sort.by("name")).stream()
                .map(d -> {
                    long total = employeeRepository.countByDepartment_IdAndDeletedAtIsNull(d.getId());
                    long active = employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(
                            d.getId(), EmploymentStatus.ACTIVE);
                    return new DepartmentStatsDto(d.getId(), d.getName(), d.getCode(), total, active, total - active);
                }).toList();
    }

    @Transactional
    public DepartmentResponse create(DepartmentCreateRequest request, Long actorUserId) {
        String name = request.name().trim();
        String code = normalizeCode(request.code());
        checkNameAvailable(name, null);
        checkCodeAvailable(code, null);

        Department department = new Department();
        department.setName(name);
        department.setCode(code);
        department.setDescription(blankToNull(request.description()));
        department.setHeadEmployee(resolveHeadEmployee(request.headEmployeeId()));
        Department saved = departmentRepository.save(department);

        notificationService.notifyAdminsAndHr(NotificationType.DEPARTMENT_CREATED,
                "Department created", "Department " + saved.getName() + " was created.",
                "DEPARTMENT", saved.getId());
        auditService.record(actorUserId, "DEPARTMENT_CREATED", "DEPARTMENT", saved.getId(), saved.getCode());
        return toResponse(saved);
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentUpdateRequest request, Long actorUserId) {
        Department department = load(id);
        String name = request.name().trim();
        String code = normalizeCode(request.code());
        checkNameAvailable(name, id);
        checkCodeAvailable(code, id);

        department.setName(name);
        department.setCode(code);
        department.setDescription(blankToNull(request.description()));
        department.setHeadEmployee(resolveHeadEmployee(request.headEmployeeId()));
        Department saved = departmentRepository.save(department);
        auditService.record(actorUserId, "DEPARTMENT_UPDATED", "DEPARTMENT", id, saved.getCode());
        return toResponse(saved);
    }

    @Transactional
    public DepartmentResponse assignHead(Long id, Long headEmployeeId, Long actorUserId) {
        Department department = load(id);
        department.setHeadEmployee(resolveHeadEmployee(headEmployeeId));
        Department saved = departmentRepository.save(department);
        auditService.record(actorUserId, "DEPARTMENT_HEAD_ASSIGNED", "DEPARTMENT", id,
                "head=" + headEmployeeId);
        return toResponse(saved);
    }

    @Transactional
    public void assignEmployees(Long id, List<Long> employeeIds, Long actorUserId) {
        Department department = load(id);
        for (Long employeeId : employeeIds) {
            Employee employee = employeeRepository.findById(employeeId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Employee", employeeId));
            if (employee.getDeletedAt() != null) {
                throw new BusinessRuleException("Employee " + employeeId + " is not active");
            }
            employee.setDepartment(department);
            employeeRepository.save(employee);
        }
        auditService.record(actorUserId, "DEPARTMENT_EMPLOYEES_ASSIGNED", "DEPARTMENT", id,
                "count=" + employeeIds.size());
    }

    /**
     * Delete when safe. If employees are assigned, deletion is blocked UNLESS they are reassigned
     * (reassignToDepartmentId points at another existing department, or employees are inactive).
     * Blocks deletion while any ACTIVE employee remains assigned.
     */
    @Transactional
    public void delete(Long id, Long reassignToDepartmentId, Long actorUserId) {
        Department department = load(id);
        List<Employee> assigned = employeeRepository.findByDepartment_IdAndDeletedAtIsNull(id);
        long activeCount = assigned.stream().filter(Employee::isActive).count();

        if (reassignToDepartmentId != null) {
            if (reassignToDepartmentId.equals(id)) {
                throw new BusinessRuleException("Cannot reassign employees to the department being deleted");
            }
            Department target = departmentRepository.findById(reassignToDepartmentId)
                    .orElseThrow(() -> ResourceNotFoundException.of("Reassignment department", reassignToDepartmentId));
            for (Employee e : assigned) {
                e.setDepartment(target);
                employeeRepository.save(e);
            }
        } else if (activeCount > 0) {
            throw new ConflictException("Department has " + activeCount
                    + " active employee(s). Reassign them (reassignToDepartmentId) before deleting.");
        } else if (!assigned.isEmpty()) {
            // no active employees; clear references from inactive employees
            for (Employee e : assigned) {
                e.setDepartment(null);
                employeeRepository.save(e);
            }
        }

        // any remaining references (deleted employees) are released
        for (Employee e : employeeRepository.findAll()) {
            if (e.getDepartment() != null && e.getDepartment().getId().equals(id)) {
                e.setDepartment(reassignToDepartmentId == null ? null
                        : departmentRepository.findById(reassignToDepartmentId).orElse(null));
                employeeRepository.save(e);
            }
        }

        // release department head pointing at this department's head? head belongs to employees; FK on employees->departments already handled
        department.setHeadEmployee(null);
        departmentRepository.save(department);
        departmentRepository.delete(department);
        auditService.record(actorUserId, "DEPARTMENT_DELETED", "DEPARTMENT", id, department.getCode());
    }

    // ---------- helpers ----------

    private DepartmentResponse toResponse(Department d) {
        Long id = d.getId();
        long total = employeeRepository.countByDepartment_IdAndDeletedAtIsNull(id);
        long active = employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(id, EmploymentStatus.ACTIVE);
        Long headId = d.getHeadEmployee() == null ? null : d.getHeadEmployee().getId();
        String headName = d.getHeadEmployee() == null ? null : d.getHeadEmployee().getFullName();
        return new DepartmentResponse(id, d.getName(), d.getCode(), d.getDescription(),
                headId, headName, total, active, d.getCreatedAt(), d.getUpdatedAt());
    }

    private Department load(Long id) {
        return departmentRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Department", id));
    }

    private Employee resolveHeadEmployee(Long headEmployeeId) {
        if (headEmployeeId == null) return null;
        Employee employee = employeeRepository.findById(headEmployeeId)
                .orElseThrow(() -> ResourceNotFoundException.of("Head employee", headEmployeeId));
        if (employee.getDeletedAt() != null) throw new BusinessRuleException("Head employee is not active");
        return employee;
    }

    private void checkNameAvailable(String name, Long excludeId) {
        departmentRepository.findByNameIgnoreCase(name).ifPresent(other -> {
            if (excludeId == null || !other.getId().equals(excludeId)) {
                throw new ConflictException("Department name already in use: " + name);
            }
        });
    }

    private void checkCodeAvailable(String code, Long excludeId) {
        departmentRepository.findByCodeIgnoreCase(code).ifPresent(other -> {
            if (excludeId == null || !other.getId().equals(excludeId)) {
                throw new ConflictException("Department code already in use: " + code);
            }
        });
    }

    private static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "_");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
