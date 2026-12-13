package com.ems.attendance.service;

import com.ems.attendance.dto.AdminAttendanceRequest;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.BusinessRuleException;
import com.ems.common.exception.ConflictException;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    @Mock AttendanceRepository attendanceRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;

    AttendanceService service;

    @BeforeEach
    void setUp() {
        service = new AttendanceService(attendanceRepository, employeeRepository, notificationService,
                auditService, new AttendanceMapper());
    }

    private Employee employee(long id) {
        Employee e = new Employee();
        e.setId(id);
        e.setEmployeeCode("EMP-%06d".formatted(id));
        e.setFirstName("Test");
        e.setLastName("User");
        return e;
    }

    // ---------- pure rules ----------

    @Test
    void validateCheckInOut_rejects_checkout_before_checkin() {
        Instant in = Instant.now();
        assertThatThrownBy(() -> AttendanceService.validateCheckInOut(in, in.minusSeconds(1)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("later than check-in");
    }

    @Test
    void validateCheckInOut_rejects_equal_times() {
        Instant in = Instant.now();
        assertThatThrownBy(() -> AttendanceService.validateCheckInOut(in, in))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void validateCheckInOut_rejects_missing_times() {
        assertThatThrownBy(() -> AttendanceService.validateCheckInOut(null, Instant.now()))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AttendanceService.validateCheckInOut(Instant.now(), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void validateCheckInOut_accepts_checkout_after_checkin() {
        Instant in = Instant.now();
        assertThatCode(() -> AttendanceService.validateCheckInOut(in, in.plusSeconds(60))).doesNotThrowAnyException();
    }

    @Test
    void computeWorkingHours_rounds_to_two_decimals() {
        Instant in = Instant.parse("2024-01-01T09:00:00Z");
        Instant out = Instant.parse("2024-01-01T17:30:00Z");
        assertThat(AttendanceService.computeWorkingHours(in, out)).isEqualByComparingTo("8.50");
    }

    // ---------- check-in ----------

    @Test
    void checkIn_rejects_duplicate_attendance_for_same_date() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(eq(1L), any(LocalDate.class))).thenReturn(true);
        assertThatThrownBy(() -> service.checkIn(1L, null, 99L))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Duplicate attendance");
    }

    @Test
    void checkIn_creates_present_record_for_today() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(false);
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));
        var res = service.checkIn(1L, "morning", 99L);
        assertThat(res.status()).isEqualTo("PRESENT");
        assertThat(res.checkInAt()).isNotNull();
        assertThat(res.attendanceDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void checkOut_requires_existing_checkIn() {
        when(attendanceRepository.findByEmployee_IdAndAttendanceDate(1L, LocalDate.now())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.checkOut(1L, null, 99L))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("check-in");
    }

    @Test
    void checkOut_rejects_when_already_checked_out() {
        Attendance a = new Attendance();
        a.setEmployee(employee(1));
        a.setCheckInAt(Instant.now().minusSeconds(3600));
        a.setCheckOutAt(Instant.now());
        when(attendanceRepository.findByEmployee_IdAndAttendanceDate(1L, LocalDate.now())).thenReturn(Optional.of(a));
        assertThatThrownBy(() -> service.checkOut(1L, null, 99L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void checkOut_computes_working_hours_and_checkout_time() {
        Attendance a = new Attendance();
        a.setEmployee(employee(1));
        a.setCheckInAt(Instant.now().minusSeconds(8 * 3600));
        when(attendanceRepository.findByEmployee_IdAndAttendanceDate(1L, LocalDate.now())).thenReturn(Optional.of(a));
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));
        var res = service.checkOut(1L, null, 99L);
        assertThat(res.checkOutAt()).isNotNull();
        assertThat(res.workingHours()).isEqualByComparingTo(BigDecimal.valueOf(8.0));
        assertThat(res.workingHours()).isCloseTo(BigDecimal.valueOf(8), within(BigDecimal.valueOf(0.02)));
    }

    // ---------- admin marking ----------

    @Test
    void admin_marking_rejects_duplicate() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(1L, LocalDate.now())).thenReturn(true);
        var req = new AdminAttendanceRequest(1L, LocalDate.now(), null, null, AttendanceStatus.ABSENT, null);
        assertThatThrownBy(() -> service.markAttendance(req, 99L)).isInstanceOf(ConflictException.class);
    }

    @Test
    void admin_marking_rejects_checkout_before_checkin() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(false);
        var req = new AdminAttendanceRequest(1L, LocalDate.now(), LocalTime.of(17, 0), LocalTime.of(9, 0),
                AttendanceStatus.PRESENT, null);
        assertThatThrownBy(() -> service.markAttendance(req, 99L))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Check-out time must be later");
    }

    @Test
    void admin_marking_checkout_without_checkin_rejected() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(false);
        var req = new AdminAttendanceRequest(1L, LocalDate.now(), null, LocalTime.of(17, 0),
                AttendanceStatus.PRESENT, null);
        assertThatThrownBy(() -> service.markAttendance(req, 99L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void admin_marking_absent_clears_times_and_hours() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(false);
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));
        var req = new AdminAttendanceRequest(1L, LocalDate.now(), LocalTime.of(9, 0), LocalTime.of(17, 0),
                AttendanceStatus.ABSENT, null);
        var res = service.markAttendance(req, 99L);
        assertThat(res.checkInAt()).isNull();
        assertThat(res.checkOutAt()).isNull();
        assertThat(res.workingHours()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void admin_marking_half_day_with_times_computes_hours() {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee(1)));
        when(attendanceRepository.existsByEmployee_IdAndAttendanceDate(any(), any())).thenReturn(false);
        when(attendanceRepository.save(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));
        var req = new AdminAttendanceRequest(1L, LocalDate.now(), LocalTime.of(9, 0), LocalTime.of(13, 0),
                AttendanceStatus.HALF_DAY, "half day");
        var res = service.markAttendance(req, 99L);
        assertThat(res.workingHours()).isEqualByComparingTo("4.00");
    }

    // ---------- monthly summary ----------

    @Test
    void monthly_summary_counts_statuses_and_hours() {
        LocalDate day = LocalDate.now().withDayOfMonth(1);
        Attendance p = new Attendance(); p.setStatus(AttendanceStatus.PRESENT); p.setWorkingHours(BigDecimal.valueOf(8)); p.setAttendanceDate(day);
        Attendance a = new Attendance(); a.setStatus(AttendanceStatus.ABSENT); a.setWorkingHours(BigDecimal.ZERO); a.setAttendanceDate(day.plusDays(1));
        Attendance h = new Attendance(); h.setStatus(AttendanceStatus.HALF_DAY); h.setWorkingHours(BigDecimal.valueOf(4)); h.setAttendanceDate(day.plusDays(2));
        Attendance l = new Attendance(); l.setStatus(AttendanceStatus.LEAVE); l.setWorkingHours(BigDecimal.ZERO); l.setAttendanceDate(day.plusDays(3));
        when(attendanceRepository.findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(any(), any(), any()))
                .thenReturn(java.util.List.of(p, a, h, l));
        var summary = service.monthlySummary(1L, day.getYear(), day.getMonthValue());
        assertThat(summary.presentDays()).isEqualTo(1);
        assertThat(summary.absentDays()).isEqualTo(1);
        assertThat(summary.halfDayDays()).isEqualTo(1);
        assertThat(summary.leaveDays()).isEqualTo(1);
        assertThat(summary.totalWorkingHours()).isEqualByComparingTo("12.00");
    }
}
