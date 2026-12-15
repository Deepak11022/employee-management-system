package com.ems.repository;

import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.entity.EmploymentType;
import com.ems.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EmployeeRepositoryTest {

    @Autowired EmployeeRepository repository;

    private Employee employee(String code, String email) {
        Employee e = new Employee();
        e.setEmployeeCode(code); e.setFirstName("Ada"); e.setLastName("Lovelace"); e.setEmail(email);
        e.setJoiningDate(LocalDate.now()); e.setDesignation("Engineer"); e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setEmploymentStatus(EmploymentStatus.ACTIVE);
        return repository.save(e);
    }

    @Test
    void finds_by_email_case_insensitive_and_code() {
        employee("EMP-000001", "ada@example.com");
        assertThat(repository.findByEmailIgnoreCase("ADA@EXAMPLE.COM")).isPresent();
        assertThat(repository.existsByEmailIgnoreCase("Ada@Example.com")).isTrue();
        assertThat(repository.findByEmployeeCode("EMP-000001")).isPresent();
        assertThat(repository.existsByEmployeeCode("EMP-000001")).isTrue();
    }

    @Test
    void duplicate_email_and_code_rejected_by_db_constraints() {
        employee("EMP-000001", "ada@example.com");
        assertThatThrownBy(() -> { employee("EMP-000002", "ada@example.com"); repository.flush(); })
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void counts_and_soft_delete_filtering() {
        Employee e = employee("EMP-000001", "a@example.com");
        assertThat(repository.countByDeletedAtIsNull()).isEqualTo(1);
        assertThat(repository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).isEqualTo(1);
        e.setDeletedAt(Instant.now());
        e.setEmploymentStatus(EmploymentStatus.INACTIVE);
        repository.save(e);
        assertThat(repository.countByDeletedAtIsNull()).isZero();
    }
}
