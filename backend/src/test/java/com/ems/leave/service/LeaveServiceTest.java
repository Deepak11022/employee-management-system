package com.ems.leave.service;

import com.ems.attendance.repository.AttendanceRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ForbiddenOperationException;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.leave.dto.LeaveRequestCreate;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import com.ems.leave.entity.LeaveType;
import com.ems.leave.repository.LeaveRequestRepository;
import com.ems.leave.repository.LeaveTypeRepository;
import com.ems.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeaveServiceTest {

    @Mock LeaveRequestRepository leaveRequestRepository;
    @Mock LeaveTypeRepository leaveTypeRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock AttendanceRepository attendanceRepository;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;

    LeaveService service;

    @BeforeEach
    void setUp() {
        service = new LeaveService(leaveRequestRepository, leaveTypeRepository, employeeRepository,
                attendanceRepository, notificationService, auditService, new LeaveMapper());
    }

    private Employee employee(long id, long userId) {
        Employee e = new Employee();
        e.setId(id);
        e.setUserId(userId);
        e.setEmployeeCode("EMP-%06d".formatted(id));
        e.setFirstName("Test");
        e.setLastName("User");
        return e;
    }

    private LeaveType leaveType(long id, boolean paid, BigDecimal quota) {
        LeaveType t = new LeaveType();
        // no setter on id; use reflection-free approach: LeaveType id needed; add setter in production entity
        setId(t, id);
        t.setName("Casual Leave");
        t.setPaid(paid);
        t.setAnnualQuota(quota);
        t.setActive(true);
        return t;
    }

    private static void setId(Object entity, long id) {
        try {
            var field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private LeaveRequest pendingRequest(long id, Employee employee, LeaveType type, LocalDate start, LocalDate end) {
        LeaveRequest r = new LeaveRequest();
        setId(r, id);
        r.setEmployee(employee);
        r.setLeaveType(type);
        r.setStartDate(start);
        r.setEndDate(end);
        r.setNumberOfDays(BigDecimal.valueOf(java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1));
        r.setStatus(LeaveStatus.PENDING);
        return r;
    }

    // ---------- pure rules ----------

    @Test
    void validateDates_rejects_start_after_end() {
        assertThatThrownBy(() -> LeaveService.validateDates(LocalDate.now().plusDays(1), LocalDate.now()))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Start date cannot be after end date");
    }

    @Test
    void rangesOverlap_detects_overlaps() {
        LocalDate d = LocalDate.of(2024, 5, 1);
        assertThat(LeaveService.rangesOverlap(d, d.plusDays(5), d.plusDays(3), d.plusDays(7))).isTrue();
        assertThat(LeaveService.rangesOverlap(d, d.plusDays(1), d.plusDays(2), d.plusDays(3))).isFalse();
        assertThat(LeaveService.rangesOverlap(d, d.plusDays(1), d.plusDays(1), d.plusDays(1))).isTrue(); // boundary shared day
    }

    // ---------- apply ----------

    @Test
    void apply_rejects_invalid_dates() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1, 50)));
        when(leaveTypeRepository.findById(1L)).thenReturn(Optional.of(leaveType(1, true, BigDecimal.TEN)));
        var req = new LeaveRequestCreate(null, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(1), null);
        assertThatThrownBy(() -> service.apply(1L, req, 50L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void apply_rejects_overlapping_pending_or_approved() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1, 50)));
        when(leaveTypeRepository.findById(1L)).thenReturn(Optional.of(leaveType(1, true, BigDecimal.TEN)));
        when(leaveRequestRepository.existsOverlapping(anyLong(), any(), any(), any(), any())).thenReturn(true);
        var req = new LeaveRequestCreate(null, 1L, LocalDate.now().plusDays(1), LocalDate.now().plusDays(3), null);
        assertThatThrownBy(() -> service.apply(1L, req, 50L))
                .isInstanceOf(ConflictException.class).hasMessageContaining("overlapping");
    }

    @Test
    void apply_computes_number_of_days_and_notifies() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1, 50)));
        when(leaveTypeRepository.findById(1L)).thenReturn(Optional.of(leaveType(1, true, BigDecimal.TEN)));
        when(leaveRequestRepository.existsOverlapping(any(), any(), any(), any(), any())).thenReturn(false);
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        LocalDate start = LocalDate.now().plusDays(1);
        var req = new LeaveRequestCreate(null, 1L, start, start.plusDays(3), "vacation");
        var res = service.apply(1L, req, 50L);
        assertThat(res.numberOfDays()).isEqualByComparingTo("4");
        assertThat(res.status()).isEqualTo("PENDING");
        verify(notificationService).notifyAdminsAndHr(any(), anyString(), anyString(), anyString(), any());
        verify(notificationService).notify(eq(50L), any(), anyString(), anyString(), anyString(), any());
    }

    // ---------- approve ----------

    @Test
    void approve_happy_path_transactional_balance_attendance_notification() {
        Employee employee = employee(1, 50);
        LeaveType type = leaveType(1, true, BigDecimal.valueOf(12));
        LocalDate start = LocalDate.now().plusDays(1);
        LeaveRequest request = pendingRequest(10, employee, type, start, start.plusDays(1));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.existsOverlapping(any(), any(), any(), any(), any())).thenReturn(false);
        when(leaveRequestRepository.sumApprovedDaysInYear(1L, 1L, start.getYear())).thenReturn(BigDecimal.ZERO);
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(attendanceRepository.findByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(Optional.empty());

        var res = service.approve(10L, 99L /* approver */, "approved");

        assertThat(res.status()).isEqualTo("APPROVED");
        assertThat(res.approvedBy()).isEqualTo(99L);
        // attendance sync created LEAVE records
        verify(attendanceRepository, atLeastOnce()).save(argThat(a -> a.getStatus().name().equals("LEAVE")));
        verify(notificationService).notify(eq(50L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void approve_rejects_self_approval() {
        Employee employee = employee(1, 50);
        LeaveRequest request = pendingRequest(10, employee, leaveType(1, true, BigDecimal.TEN),
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        assertThatThrownBy(() -> service.approve(10L, 50L /* same user */, null))
                .isInstanceOf(ForbiddenOperationException.class).hasMessageContaining("own leave");
    }

    @Test
    void approve_rejects_when_not_pending() {
        LeaveRequest request = pendingRequest(10, employee(1, 50), leaveType(1, true, BigDecimal.TEN),
                LocalDate.now(), LocalDate.now());
        request.setStatus(LeaveStatus.APPROVED);
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        assertThatThrownBy(() -> service.approve(10L, 99L, null)).isInstanceOf(ConflictException.class);
    }

    @Test
    void approve_rejects_overlap_added_meanwhile() {
        Employee employee = employee(1, 50);
        LeaveRequest request = pendingRequest(10, employee, leaveType(1, true, BigDecimal.TEN),
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.existsOverlapping(any(), any(), any(), any(), any())).thenReturn(true);
        assertThatThrownBy(() -> service.approve(10L, 99L, null)).isInstanceOf(ConflictException.class);
    }

    @Test
    void approve_rejects_insufficient_balance_transactionally() {
        Employee employee = employee(1, 50);
        LeaveType type = leaveType(1, true, BigDecimal.valueOf(12));
        LocalDate start = LocalDate.now().plusDays(1);
        LeaveRequest request = pendingRequest(10, employee, type, start, start.plusDays(3));  // 4 days
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.existsOverlapping(any(), any(), any(), any(), any())).thenReturn(false);
        when(leaveRequestRepository.sumApprovedDaysInYear(1L, 1L, start.getYear())).thenReturn(BigDecimal.valueOf(10));
        assertThatThrownBy(() -> service.approve(10L, 99L, null))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Insufficient leave balance");
    }

    @Test
    void approve_unpaid_leave_skips_balance() {
        Employee employee = employee(1, 50);
        LeaveType type = leaveType(1, false, null);
        type.setName("Unpaid Leave");
        LocalDate start = LocalDate.now().plusDays(1);
        LeaveRequest request = pendingRequest(10, employee, type, start, start.plusDays(10));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.existsOverlapping(any(), any(), any(), any(), any())).thenReturn(false);
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(attendanceRepository.findByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(Optional.empty());
        assertThatCode(() -> service.approve(10L, 99L, null)).doesNotThrowAnyException();
        verify(leaveRequestRepository, never()).sumApprovedDaysInYear(any(), any(), anyInt());
    }

    // ---------- reject / cancel ----------

    @Test
    void reject_sets_rejected_with_approver_and_remarks_and_notifies() {
        Employee employee = employee(1, 50);
        LeaveRequest request = pendingRequest(10, employee, leaveType(1, true, BigDecimal.TEN),
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        var res = service.reject(10L, 99L, "no coverage");
        assertThat(res.status()).isEqualTo("REJECTED");
        assertThat(res.approvedBy()).isEqualTo(99L);
        assertThat(res.approvalRemarks()).isEqualTo("no coverage");
        verify(notificationService).notify(eq(50L), any(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void reject_self_rejected_blocked() {
        LeaveRequest request = pendingRequest(10, employee(1, 50), leaveType(1, true, BigDecimal.TEN),
                LocalDate.now(), LocalDate.now());
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        assertThatThrownBy(() -> service.reject(10L, 50L, null)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void cancel_pending_own_request() {
        LeaveRequest request = pendingRequest(10, employee(1, 50), leaveType(1, true, BigDecimal.TEN),
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(leaveRequestRepository.save(any(LeaveRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        var res = service.cancel(10L, 50L, false);
        assertThat(res.status()).isEqualTo("CANCELLED");
    }

    @Test
    void cancel_rejects_other_users_request_without_privilege() {
        LeaveRequest request = pendingRequest(10, employee(1, 50), leaveType(1, true, BigDecimal.TEN),
                LocalDate.now(), LocalDate.now());
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        assertThatThrownBy(() -> service.cancel(10L, 999L, false)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void cancel_rejects_non_pending() {
        LeaveRequest request = pendingRequest(10, employee(1, 50), leaveType(1, true, BigDecimal.TEN),
                LocalDate.now(), LocalDate.now());
        request.setStatus(LeaveStatus.APPROVED);
        when(leaveRequestRepository.findById(10L)).thenReturn(Optional.of(request));
        assertThatThrownBy(() -> service.cancel(10L, 50L, false)).isInstanceOf(ConflictException.class);
    }
}
