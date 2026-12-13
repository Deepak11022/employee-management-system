package com.ems.department.service;

import com.ems.common.audit.AuditService;
import com.ems.common.exception.ConflictException;
import com.ems.department.dto.DepartmentCreateRequest;
import com.ems.department.dto.DepartmentUpdateRequest;
import com.ems.department.entity.Department;
import com.ems.department.repository.DepartmentRepository;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeMapper;
import com.ems.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    @Mock DepartmentRepository departmentRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;

    DepartmentService service;

    @BeforeEach
    void setUp() {
        service = new DepartmentService(departmentRepository, employeeRepository, new EmployeeMapper(),
                notificationService, auditService);
    }

    private Department dept(long id, String name, String code) {
        Department d = new Department();
        // id setter not on entity; use reflection-free pattern not needed since not asserting id
        d.setName(name); d.setCode(code);
        return d;
    }

    @Test
    void create_checks_duplicate_name_case_insensitive() {
        when(departmentRepository.findByNameIgnoreCase("Engineering")).thenReturn(Optional.of(dept(1, "Engineering", "ENG")));
        var req = new DepartmentCreateRequest("Engineering", "ENG2", null, null);
        assertThatThrownBy(() -> service.create(req, 1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void create_checks_duplicate_code() {
        when(departmentRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(departmentRepository.findByCodeIgnoreCase("ENG")).thenReturn(Optional.of(dept(1, "X", "ENG")));
        var req = new DepartmentCreateRequest("Engineering", "eng", null, null);
        assertThatThrownBy(() -> service.create(req, 1L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void delete_blocked_when_active_employees_assigned() {
        Department d = dept(1, "Engineering", "ENG");
        // need id on department; obtain via reflection helper
        setId(d, 1L);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(d));
        Employee active = new Employee();
        active.setEmploymentStatus(EmploymentStatus.ACTIVE);
        active.setDepartment(d);
        when(employeeRepository.findByDepartment_IdAndDeletedAtIsNull(1L)).thenReturn(List.of(active));
        assertThatThrownBy(() -> service.delete(1L, null, 1L))
                .isInstanceOf(ConflictException.class).hasMessageContaining("active employee");
    }

    @Test
    void delete_with_reassignment_moves_employees() {
        Department d = dept(1, "Engineering", "ENG"); setId(d, 1L);
        Department target = dept(2, "Ops", "OPS"); setId(target, 2L);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(d));
        when(departmentRepository.findById(2L)).thenReturn(Optional.of(target));
        Employee active = new Employee(); active.setEmploymentStatus(EmploymentStatus.ACTIVE); active.setDepartment(d);
        when(employeeRepository.findByDepartment_IdAndDeletedAtIsNull(1L)).thenReturn(List.of(active));
        when(employeeRepository.findAll()).thenReturn(List.of(active));
        service.delete(1L, 2L, 1L);
        assertThat(active.getDepartment()).isEqualTo(target);
        verify(departmentRepository).delete(d);
    }

    @Test
    void delete_inactive_department_ok_when_no_active_employees() {
        Department d = dept(1, "Old", "OLD"); setId(d, 1L);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(d));
        when(employeeRepository.findByDepartment_IdAndDeletedAtIsNull(1L)).thenReturn(List.of());
        when(employeeRepository.findAll()).thenReturn(List.of());
        assertThatCode(() -> service.delete(1L, null, 1L)).doesNotThrowAnyException();
    }

    private static void setId(Object entity, long id) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true); field.set(entity, id);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
