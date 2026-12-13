package com.ems.employee.repository;

import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    Optional<Employee> findByEmployeeCode(String employeeCode);

    boolean existsByEmployeeCode(String employeeCode);

    Optional<Employee> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<Employee> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    long countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus employmentStatus);

    long countByDeletedAtIsNull();

    long countByDepartment_IdAndDeletedAtIsNull(Long departmentId);

    long countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(Long departmentId, EmploymentStatus status);

    List<Employee> findByDepartment_IdAndDeletedAtIsNull(Long departmentId);

    List<Employee> findByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(Long departmentId, EmploymentStatus status);

    @Query("SELECT e.employeeCode FROM Employee e WHERE e.employeeCode IS NOT NULL")
    List<String> findAllEmployeeCodes();

    List<Employee> findTop10ByDeletedAtIsNullOrderByCreatedAtDesc();
}
