package com.ems.employee.service;

import com.ems.employee.entity.Employee;
import com.ems.employee.entity.EmploymentStatus;
import org.springframework.data.jpa.domain.Specification;

public final class EmployeeSpecifications {

    private EmployeeSpecifications() {
    }

    public static Specification<Employee> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    public static Specification<Employee> keyword(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;
        String like = "%" + keyword.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("firstName")), like),
                cb.like(cb.lower(root.get("lastName")), like),
                cb.like(cb.lower(root.get("email")), like),
                cb.like(cb.lower(root.get("employeeCode")), like),
                cb.like(cb.lower(root.get("designation")), like),
                cb.like(cb.lower(cb.concat(root.get("firstName"), cb.concat(" ", root.get("lastName")))), like)
        );
    }

    public static Specification<Employee> inDepartment(Long departmentId) {
        if (departmentId == null) return null;
        return (root, query, cb) -> cb.equal(root.get("department").get("id"), departmentId);
    }

    public static Specification<Employee> hasStatus(EmploymentStatus status) {
        if (status == null) return null;
        return (root, query, cb) -> cb.equal(root.get("employmentStatus"), status);
    }
}
