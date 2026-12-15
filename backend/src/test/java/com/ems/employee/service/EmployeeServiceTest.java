package com.ems.employee.service;

import com.ems.auth.repository.RefreshTokenRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.auth.entity.User;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.BusinessRuleException;
import com.ems.department.repository.DepartmentRepository;
import com.ems.designation.service.DesignationService;
import com.ems.employee.dto.EmployeeCreateRequest;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.entity.Gender;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock EmployeeRepository employeeRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;
    @Mock DesignationService designationService;

    EmployeeService service;

    @BeforeEach
    void setUp() {
        service = new EmployeeService(employeeRepository, departmentRepository, userRepository,
                refreshTokenRepository, passwordEncoder, notificationService, auditService,
                new EmployeeMapper(), designationService);
    }

    private EmployeeCreateRequest createRequest(String email, String code) {
        return new EmployeeCreateRequest(code, "Ada", "Lovelace", email, null, null, Gender.FEMALE, null,
                LocalDate.of(2024, 1, 15), "Software Developer", null, EmploymentType.FULL_TIME, EmploymentStatus.ACTIVE,
                null, null, "password123");
    }

    @Test
    void create_employee_success_with_bcrypt_user_and_generated_code() {
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmployeeCode(anyString())).thenReturn(false);
        when(employeeRepository.findAllEmployeeCodes()).thenReturn(List.of("EMP-000001", "EMP-000003", "OTHER"));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> { User u = inv.getArgument(0); return u; });
        when(passwordEncoder.encode("password123")).thenReturn("$2a$12$hashedvalue");
        when(designationService.requireValidDesignation("Software Developer")).thenReturn("Software Developer");
        when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.create(createRequest("ada@example.com", null), 1L);

        assertThat(response.firstName()).isEqualTo("Ada");
        assertThat(response.email()).isEqualTo("ada@example.com");
        assertThat(response.designation()).isEqualTo("Software Developer");
        // generated code picks highest EMP- number + 1
        assertThat(response.employeeCode()).isEqualTo("EMP-000004");
        // BCrypt-encoded, never plaintext
        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPasswordHash()).isEqualTo("$2a$12$hashedvalue");
        assertThat(userCaptor.getValue().getPasswordHash()).isNotEqualTo("password123");
    }

    @Test
    void create_rejects_duplicate_email_case_insensitive() {
        when(employeeRepository.existsByEmailIgnoreCase("ada@example.com")).thenReturn(true);
        assertThatThrownBy(() -> service.create(createRequest("ADA@example.com", null), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Email already in use");
    }

    @Test
    void create_rejects_duplicate_employee_code() {
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmployeeCode("EMP-000001")).thenReturn(true);
        assertThatThrownBy(() -> service.create(createRequest("ada@example.com", "EMP-000001"), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Employee code already in use");
    }

    @Test
    void create_rejects_duplicate_user_email() {
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmployeeCode(anyString())).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(true);
        assertThatThrownBy(() -> service.create(createRequest("ada@example.com", null), 1L))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void create_rejects_invalid_designation() {
        when(employeeRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(employeeRepository.existsByEmployeeCode(anyString())).thenReturn(false);
        when(employeeRepository.findAllEmployeeCodes()).thenReturn(List.of());
        when(designationService.requireValidDesignation("Software Developer"))
                .thenThrow(new BusinessRuleException("Invalid designation. Select a value from the managed designation list."));

        assertThatThrownBy(() -> service.create(createRequest("ada@example.com", null), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Invalid designation");
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void update_rejects_employee_self_manager() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmployeeCode("EMP-000007");
        employee.setEmail("a@example.com");
        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee));
        when(employeeRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(employee));
        when(employeeRepository.findByEmployeeCode(anyString())).thenReturn(Optional.of(employee));

        var req = new com.ems.employee.dto.EmployeeUpdateRequest("EMP-000007", "A", "B", "a@example.com",
                null, null, null, null, LocalDate.now(), "Software Developer", null, EmploymentType.FULL_TIME,
                EmploymentStatus.ACTIVE, 7L, null);
        assertThatThrownBy(() -> service.update(7L, req, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("own manager");
    }

    @Test
    void delete_soft_deletes_and_disables_user_and_revokes_tokens() {
        Employee employee = new Employee();
        employee.setId(3L);
        employee.setEmployeeCode("EMP-000003");
        employee.setFirstName("Grace");
        employee.setLastName("Hopper");
        employee.setUserId(30L);
        employee.setEmploymentStatus(EmploymentStatus.ACTIVE);
        when(employeeRepository.findById(3L)).thenReturn(Optional.of(employee));
        User user = new User();
        user.setId(30L);
        user.setEnabled(true);
        when(userRepository.findById(30L)).thenReturn(Optional.of(user));
        when(employeeRepository.findAll()).thenReturn(List.of(employee));
        when(departmentRepository.findAll()).thenReturn(List.of());

        service.delete(3L, 1L);

        assertThat(employee.getDeletedAt()).isNotNull();
        assertThat(employee.getEmploymentStatus()).isEqualTo(EmploymentStatus.INACTIVE);
        assertThat(user.isEnabled()).isFalse();
        verify(refreshTokenRepository).revokeAllForUser(eq(30L), any());
    }
}
