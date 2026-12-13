package com.ems.auth.service;

import com.ems.auth.dto.SignupRequest;
import com.ems.auth.dto.SignupResponse;
import com.ems.employee.dto.EmployeeCreateRequest;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.service.EmployeeService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public employee self-registration. Reuses {@link EmployeeService}; no duplicate account logic.
 * Role is always EMPLOYEE; callers cannot request ADMIN/HR, permissions, employeeCode, department,
 * manager, organization scope, or any other privileged field.
 */
@Service
public class SignupService {

    private final EmployeeService employeeService;

    public SignupService(EmployeeService employeeService) { this.employeeService = employeeService; }

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        EmployeeCreateRequest employeeRequest = new EmployeeCreateRequest(
                null,                                  // generated employee code
                request.firstName(),
                request.lastName(),
                request.email(),
                null,                                  // phone optional
                null,                                  // DOB optional
                null,                                  // gender optional
                null,                                  // address optional
                request.joiningDate(),
                request.designation(),
                null,                                  // department optional; assigned by HR/admin
                request.employmentType(),
                EmploymentStatus.ACTIVE,
                null,                                  // no manager injection
                null,                                  // no profile image injection
                request.password()
        );
        employeeService.create(employeeRequest, null); // actor=null; no password in audit details from signup
        return SignupResponse.created();
    }
}
