package com.ems.employee.service;

import com.ems.employee.dto.EmployeeResponse;
import com.ems.employee.entity.Employee;
import org.springframework.stereotype.Component;

@Component
public class EmployeeMapper {

    public EmployeeResponse toResponse(Employee e) {
        Long departmentId = e.getDepartment() == null ? null : e.getDepartment().getId();
        String departmentName = e.getDepartment() == null ? null : e.getDepartment().getName();
        Long managerId = e.getManager() == null ? null : e.getManager().getId();
        String managerName = e.getManager() == null ? null : e.getManager().getFullName();
        return new EmployeeResponse(
                e.getId(),
                e.getEmployeeCode(),
                e.getFirstName(),
                e.getLastName(),
                e.getEmail(),
                e.getPhone(),
                e.getDateOfBirth(),
                e.getGender(),
                e.getAddress(),
                e.getJoiningDate(),
                e.getDesignation(),
                departmentId,
                departmentName,
                e.getEmploymentType(),
                e.getEmploymentStatus(),
                managerId,
                managerName,
                e.getProfileImage(),
                e.getUserId(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
