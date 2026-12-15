package com.ems.repository;

import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.leave.entity.LeaveRequest;
import com.ems.leave.entity.LeaveStatus;
import com.ems.leave.entity.LeaveType;
import com.ems.leave.repository.LeaveRequestRepository;
import com.ems.leave.repository.LeaveTypeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LeaveRequestRepositoryTest {

    @Autowired LeaveRequestRepository leaveRequestRepository;
    @Autowired LeaveTypeRepository leaveTypeRepository;
    @Autowired EmployeeRepository employeeRepository;

    private Employee employee() {
        Employee e = new Employee();
        e.setEmployeeCode("EMP-000001"); e.setFirstName("Ada"); e.setLastName("Lovelace"); e.setEmail("a@example.com");
        e.setJoiningDate(LocalDate.now()); e.setDesignation("Engineer"); e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setEmploymentStatus(EmploymentStatus.ACTIVE);
        return employeeRepository.save(e);
    }

    private LeaveType leaveType() {
        LeaveType t = new LeaveType();
        t.setName("Casual Leave"); t.setAnnualQuota(BigDecimal.valueOf(12)); t.setPaid(true); t.setActive(true);
        return leaveTypeRepository.save(t);
    }

    private LeaveRequest leave(Employee e, LeaveType t, LocalDate start, LocalDate end, LeaveStatus status) {
        LeaveRequest r = new LeaveRequest();
        r.setEmployee(e); r.setLeaveType(t); r.setStartDate(start); r.setEndDate(end);
        r.setNumberOfDays(BigDecimal.valueOf(java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1));
        r.setStatus(status);
        return leaveRequestRepository.save(r);
    }

    @Test
    void overlap_detection_includes_boundaries_and_blocking_statuses_only() {
        Employee e = employee(); LeaveType t = leaveType();
        LocalDate d = LocalDate.of(2024, 5, 10);
        leave(e, t, d, d.plusDays(3), LeaveStatus.PENDING);

        assertThat(leaveRequestRepository.existsOverlapping(e.getId(), d.plusDays(3), d.plusDays(5),
                List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED), null)).isTrue();   // shared boundary day
        assertThat(leaveRequestRepository.existsOverlapping(e.getId(), d.plusDays(4), d.plusDays(5),
                List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED), null)).isFalse();
        assertThat(leaveRequestRepository.existsOverlapping(e.getId(), d, d, List.of(LeaveStatus.APPROVED), null))
                .isFalse();   // pending excluded when only checking approved
    }

    @Test
    void cancelled_and_rejected_do_not_block_overlap() {
        Employee e = employee(); LeaveType t = leaveType();
        LocalDate d = LocalDate.of(2024, 5, 10);
        leave(e, t, d, d.plusDays(3), LeaveStatus.CANCELLED);
        leave(e, t, d, d.plusDays(3), LeaveStatus.REJECTED);
        assertThat(leaveRequestRepository.existsOverlapping(e.getId(), d, d.plusDays(3),
                List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED), null)).isFalse();
    }

    @Test
    void balance_sums_approved_and_pending_by_type_and_year() {
        Employee e = employee(); LeaveType t = leaveType();
        LocalDate inYear = LocalDate.of(2024, 3, 1);
        leave(e, t, inYear, inYear.plusDays(1), LeaveStatus.APPROVED);       // 2 days
        leave(e, t, inYear.plusDays(10), inYear.plusDays(10), LeaveStatus.PENDING);  // 1 pending
        leave(e, t, LocalDate.of(2023, 3, 1), LocalDate.of(2023, 3, 1), LeaveStatus.APPROVED); // other year
        assertThat(leaveRequestRepository.sumApprovedDaysInYear(e.getId(), t.getId(), 2024))
                .isEqualByComparingTo("2");
        assertThat(leaveRequestRepository.sumPendingDaysInYear(e.getId(), t.getId(), 2024))
                .isEqualByComparingTo("1");
    }
}
