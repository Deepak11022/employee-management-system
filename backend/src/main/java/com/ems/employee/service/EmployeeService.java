package com.ems.employee.service;

import com.ems.auth.entity.User;
import com.ems.auth.repository.RefreshTokenRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.common.response.PageResponse;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.designation.service.DesignationService;
import com.ems.employee.dto.EmployeeCreateRequest;
import com.ems.employee.dto.EmployeeResponse;
import com.ems.employee.dto.EmployeeUpdateRequest;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.notification.entity.NotificationType;
import com.ems.notification.service.NotificationService;
import com.ems.security.Role;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private static final Pattern EMPLOYEE_CODE_PATTERN = Pattern.compile("^EMP-(\\d+)$");

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final EmployeeMapper mapper;
    private final DesignationService designationService;

    public EmployeeService(EmployeeRepository employeeRepository,
                           DepartmentRepository departmentRepository,
                           UserRepository userRepository,
                           RefreshTokenRepository refreshTokenRepository,
                           PasswordEncoder passwordEncoder,
                           NotificationService notificationService,
                           AuditService auditService,
                           EmployeeMapper mapper,
                           DesignationService designationService) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.mapper = mapper;
        this.designationService = designationService;
    }

    // ---------- queries ----------

    public PageResponse<EmployeeResponse> search(String keyword,
                                                 Long departmentId,
                                                 EmploymentStatus employmentStatus,
                                                 Pageable pageable,
                                                 String sortDescription) {
        Specification<Employee> spec = Specification.where(EmployeeSpecifications.notDeleted())
                .and(EmployeeSpecifications.keyword(keyword))
                .and(EmployeeSpecifications.inDepartment(departmentId))
                .and(EmployeeSpecifications.hasStatus(employmentStatus));
        PageResponse<EmployeeResponse> result = PageResponse.from(
                employeeRepository.findAll(spec, pageable).map(mapper::toResponse),
                sortDescription);
        return result;
    }

    public EmployeeResponse get(Long id) {
        return mapper.toResponse(loadNotDeleted(id));
    }

    public Employee findEntity(Long id) {
        return loadNotDeleted(id);
    }

    public EmployeeResponse getMyProfile(Long userId) {
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee profile is linked to your account"));
        if (employee.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Employee record is no longer active");
        }
        return mapper.toResponse(employee);
    }

    public Long findEmployeeIdByUserId(Long userId) {
        return employeeRepository.findByUserId(userId).map(Employee::getId).orElse(null);
    }

    public Long findEmployeeIdByUserIdOrThrow(Long userId) {
        return employeeRepository.findByUserId(userId)
                .map(Employee::getId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee profile is linked to your account"));
    }

    // ---------- mutations ----------

    @Transactional
    public EmployeeResponse create(EmployeeCreateRequest request, Long actorUserId) {
        String email = normalizeEmail(request.email());
        checkEmailAvailableForNew(email);

        String employeeCode = request.employeeCode() == null || request.employeeCode().isBlank()
                ? generateEmployeeCode()
                : request.employeeCode().trim();
        if (employeeRepository.existsByEmployeeCode(employeeCode)) {
            throw new ConflictException("Employee code already in use: " + employeeCode);
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("A user account already exists with this email");
        }

        Department department = resolveDepartment(request.departmentId());
        Employee manager = resolveManager(request.managerId(), null);
        String designation = designationService.requireValidDesignation(request.designation());

        EmploymentStatus status = request.employmentStatus() == null ? EmploymentStatus.ACTIVE : request.employmentStatus();

        // Create login account for the employee (BCrypt; no plaintext storage)
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.EMPLOYEE);
        user.setEnabled(status != EmploymentStatus.INACTIVE && status != EmploymentStatus.TERMINATED
                && status != EmploymentStatus.RESIGNED);
        User savedUser = userRepository.save(user);

        Employee employee = new Employee();
        employee.setEmployeeCode(employeeCode);
        employee.setFirstName(request.firstName().trim());
        employee.setLastName(request.lastName().trim());
        employee.setEmail(email);
        employee.setPhone(blankToNull(request.phone()));
        employee.setDateOfBirth(request.dateOfBirth());
        employee.setGender(request.gender());
        employee.setAddress(blankToNull(request.address()));
        employee.setJoiningDate(request.joiningDate());
        employee.setDesignation(designation);
        employee.setDepartment(department);
        employee.setEmploymentType(request.employmentType());
        employee.setEmploymentStatus(status);
        employee.setManager(manager);
        employee.setProfileImage(blankToNull(request.profileImage()));
        employee.setUserId(savedUser.getId());
        Employee saved = employeeRepository.save(employee);

        notificationService.notifyAdminsAndHr(NotificationType.EMPLOYEE_CREATED,
                "Employee created",
                saved.getFullName() + " (" + saved.getEmployeeCode() + ") has been added.",
                "EMPLOYEE", saved.getId());
        notificationService.notify(savedUser.getId(), NotificationType.EMPLOYEE_CREATED,
                "Welcome to the organization",
                "Your employee profile has been created. Employee code: " + saved.getEmployeeCode(),
                "EMPLOYEE", saved.getId());
        auditService.record(actorUserId, "EMPLOYEE_CREATED", "EMPLOYEE", saved.getId(),
                saved.getEmployeeCode() + " " + email);
        return mapper.toResponse(saved);
    }

    @Transactional
    public EmployeeResponse update(Long id, EmployeeUpdateRequest request, Long actorUserId) {
        Employee employee = loadNotDeleted(id);

        String email = normalizeEmail(request.email());
        // uniqueness checks (excluding self)
        employeeRepository.findByEmailIgnoreCase(email).ifPresent(other -> {
            if (!other.getId().equals(id)) throw new ConflictException("Email already in use: " + email);
        });
        if (userRepository.existsByEmailIgnoreCase(email)) {
            // allow if the matching user is this employee's own user
            boolean ownUser = employee.getUserId() != null
                    && userRepository.findByEmailIgnoreCase(email)
                            .map(u -> u.getId().equals(employee.getUserId())).orElse(false);
            if (!ownUser) throw new ConflictException("A user account already exists with this email");
        }

        String employeeCode = request.employeeCode() == null || request.employeeCode().isBlank()
                ? employee.getEmployeeCode()
                : request.employeeCode().trim();
        employeeRepository.findByEmployeeCode(employeeCode).ifPresent(other -> {
            if (!other.getId().equals(id)) throw new ConflictException("Employee code already in use: " + employeeCode);
        });

        Department department = resolveDepartment(request.departmentId());
        Employee manager = resolveManager(request.managerId(), id);
        String designation = designationService.requireValidDesignation(request.designation());

        // sync login email if changed
        if (employee.getUserId() != null && !employee.getEmail().equalsIgnoreCase(email)) {
            User user = userRepository.findById(employee.getUserId()).orElse(null);
            if (user != null) {
                user.setEmail(email);
                userRepository.save(user);
            }
        }

        employee.setEmployeeCode(employeeCode);
        employee.setFirstName(request.firstName().trim());
        employee.setLastName(request.lastName().trim());
        employee.setEmail(email);
        employee.setPhone(blankToNull(request.phone()));
        employee.setDateOfBirth(request.dateOfBirth());
        employee.setGender(request.gender());
        employee.setAddress(blankToNull(request.address()));
        employee.setJoiningDate(request.joiningDate());
        employee.setDesignation(designation);
        employee.setDepartment(department);
        employee.setEmploymentType(request.employmentType());
        if (request.employmentStatus() != null) {
            employee.setEmploymentStatus(request.employmentStatus());
        }
        employee.setManager(manager);
        employee.setProfileImage(blankToNull(request.profileImage()));
        Employee saved = employeeRepository.save(employee);

        notificationService.notifyAdminsAndHr(NotificationType.EMPLOYEE_UPDATED,
                "Employee updated", saved.getFullName() + " (" + saved.getEmployeeCode() + ") was updated.",
                "EMPLOYEE", saved.getId());
        auditService.record(actorUserId, "EMPLOYEE_UPDATED", "EMPLOYEE", saved.getId(), saved.getEmployeeCode());
        return mapper.toResponse(saved);
    }

    /** Soft-delete / deactivate. Never removes historical attendance/leave records. */
    @Transactional
    public void delete(Long id, Long actorUserId) {
        Employee employee = loadNotDeleted(id);
        employee.setEmploymentStatus(EmploymentStatus.INACTIVE);
        employee.setDeletedAt(Instant.now());
        employeeRepository.save(employee);

        // disable login + revoke sessions
        if (employee.getUserId() != null) {
            userRepository.findById(employee.getUserId()).ifPresent(user -> {
                user.setEnabled(false);
                userRepository.save(user);
                refreshTokenRepository.revokeAllForUser(user.getId(), Instant.now());
            });
        }
        // release references
        for (Department d : departmentRepository.findAll()) {
            if (d.getHeadEmployee() != null && d.getHeadEmployee().getId().equals(id)) {
                d.setHeadEmployee(null);
                departmentRepository.save(d);
            }
        }
        for (Employee e : employeeRepository.findAll()) {
            if (e.getManager() != null && e.getManager().getId().equals(id)) {
                e.setManager(null);
                employeeRepository.save(e);
            }
        }
        notificationService.notifyAdminsAndHr(NotificationType.EMPLOYEE_DEACTIVATED,
                "Employee deactivated", employee.getFullName() + " has been deactivated.",
                "EMPLOYEE", employee.getId());
        auditService.record(actorUserId, "EMPLOYEE_DEACTIVATED", "EMPLOYEE", id, employee.getEmployeeCode());
    }

    // ---------- employee code generation ----------

    public synchronized String generateEmployeeCode() {
        long highest = 0;
        for (String code : employeeRepository.findAllEmployeeCodes()) {
            Matcher m = EMPLOYEE_CODE_PATTERN.matcher(code == null ? "" : code.trim());
            if (m.matches()) {
                try {
                    highest = Math.max(highest, Long.parseLong(m.group(1)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        long next = highest + 1;
        String candidate;
        do {
            candidate = "EMP-%06d".formatted(next++);
        } while (employeeRepository.existsByEmployeeCode(candidate));
        return candidate;
    }

    // ---------- helpers ----------

    private Employee loadNotDeleted(Long id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Employee", id));
        if (employee.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Employee not found with id: " + id);
        }
        return employee;
    }

    private void checkEmailAvailableForNew(String email) {
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already in use: " + email);
        }
    }

    private Department resolveDepartment(Long departmentId) {
        if (departmentId == null) return null;
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Department", departmentId));
    }

    private Employee resolveManager(Long managerId, Long selfId) {
        if (managerId == null) return null;
        if (selfId != null && managerId.equals(selfId)) {
            throw new BusinessRuleException("An employee cannot be their own manager");
        }
        Employee manager = employeeRepository.findById(managerId)
                .orElseThrow(() -> ResourceNotFoundException.of("Manager employee", managerId));
        if (manager.getDeletedAt() != null) throw new BusinessRuleException("Manager is not an active employee");
        return manager;
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
