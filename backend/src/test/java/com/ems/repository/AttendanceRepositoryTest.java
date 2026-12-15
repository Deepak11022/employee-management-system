package com.ems.repository;

import com.ems.attendance.entity.Attendance;
import com.ems.attendance.entity.AttendanceStatus;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AttendanceRepositoryTest {

    @Autowired AttendanceRepository attendanceRepository;
    @Autowired EmployeeRepository employeeRepository;

    private Employee employee(String code, String email) {
        Employee e = new Employee();
        e.setEmployeeCode(code); e.setFirstName("Ada"); e.setLastName("Lovelace"); e.setEmail(email);
        e.setJoiningDate(LocalDate.now()); e.setDesignation("Engineer"); e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setEmploymentStatus(EmploymentStatus.ACTIVE);
        return employeeRepository.save(e);
    }

    private Attendance attendance(Employee e, LocalDate date, AttendanceStatus status) {
        Attendance a = new Attendance();
        a.setEmployee(e); a.setAttendanceDate(date); a.setStatus(status); a.setWorkingHours(BigDecimal.ZERO);
        return attendanceRepository.save(a);
    }

    @Test
    void one_record_per_employee_per_date() {
        Employee e = employee("EMP-000001", "a@example.com");
        attendance(e, LocalDate.now(), AttendanceStatus.PRESENT);
        assertThat(attendanceRepository.existsByEmployee_IdAndAttendanceDate(e.getId(), LocalDate.now())).isTrue();
        Optional<Attendance> found = attendanceRepository.findByEmployee_IdAndAttendanceDate(e.getId(), LocalDate.now());
        assertThat(found).isPresent();
        // DB unique constraint backstop
        assertThatThrownBy(() -> { attendance(e, LocalDate.now(), AttendanceStatus.ABSENT); attendanceRepository.flush(); })
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void history_and_monthly_range_queries() {
        Employee e = employee("EMP-000001", "a@example.com");
        LocalDate first = LocalDate.now().withDayOfMonth(1);
        attendance(e, first, AttendanceStatus.PRESENT);
        attendance(e, first.plusDays(1), AttendanceStatus.LEAVE);
        var records = attendanceRepository.findByEmployee_IdAndAttendanceDateBetweenOrderByAttendanceDateAsc(
                e.getId(), first, first.plusDays(5));
        assertThat(records).hasSize(2);
        assertThat(records.get(0).getAttendanceDate()).isEqualTo(first);
    }
}
