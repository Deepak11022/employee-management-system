package com.ems.integration;

import com.ems.auth.entity.User;
import com.ems.auth.repository.UserRepository;
import com.ems.designation.entity.Designation;
import com.ems.designation.repository.DesignationRepository;
import com.ems.leave.entity.LeaveType;
import com.ems.leave.repository.LeaveTypeRepository;
import com.ems.security.JwtService;
import com.ems.security.Role;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmsIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired LeaveTypeRepository leaveTypeRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtService jwtService;
    @Autowired DesignationRepository designationRepository;

    private static final String ADMIN_EMAIL = "admin@example.com";
    private static final String ADMIN_PASSWORD = "admin-password-123";

    @BeforeEach
    void reset() {
        userRepository.deleteAll();   // other repos cleaned per test transactionally? not @Transactional; keep simple
        // clean attendance/leave etc.
        if (designationRepository.findByNameIgnoreCase("Software Developer").isEmpty()) {
            Designation d = new Designation();
            d.setName("Software Developer");
            d.setActive(true);
            designationRepository.save(d);
        }
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return json(result).get("accessToken").asText();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void createAdmin() {
        User admin = new User();
        admin.setEmail(ADMIN_EMAIL);
        admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
    }

    private String auth(String token) { return "Bearer " + token; }

    @Test
    void full_end_to_end_employee_attendance_leave_dashboard_reports_and_rbac() throws Exception {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        createAdmin();
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        // unauthorized
        mockMvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());
        // expired JWT
        CustomUserDetailsProbe probe = null;
        // create expired token for admin id 1
        var admin = userRepository.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow();
        String expired = jwtService.generateExpiredToken(new com.ems.security.CustomUserDetails(
                admin.getId(), admin.getEmail(), "x", admin.getRole(), true));
        mockMvc.perform(get("/api/v1/employees").header("Authorization", auth(expired)))
                .andExpect(status().isUnauthorized());

        // create department
        MvcResult deptResult = mockMvc.perform(post("/api/v1/departments").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Engineering", "code", "ENG"))))
                .andExpect(status().isCreated()).andReturn();
        long departmentId = json(deptResult).get("id").asLong();

        // create employee
        String employeeEmail = "ada@example.com";
        String employeePassword = "employee-password-123";
        MvcResult empResult = mockMvc.perform(post("/api/v1/employees").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("firstName", "Ada"), Map.entry("lastName", "Lovelace"),
                                Map.entry("email", employeeEmail), Map.entry("joiningDate", LocalDate.now().toString()),
                                Map.entry("designation", "Software Developer"), Map.entry("departmentId", departmentId),
                                Map.entry("employmentType", "FULL_TIME"), Map.entry("employmentStatus", "ACTIVE"),
                                Map.entry("password", employeePassword)))))
                .andExpect(status().isCreated()).andReturn();
        long employeeId = json(empResult).get("id").asLong();
        assertThat(json(empResult).get("employeeCode").asText()).matches("EMP-\\d{6}");
        assertThat(json(empResult).get("departmentName").asText()).isEqualTo("Engineering");

        // duplicate employee email rejected
        mockMvc.perform(post("/api/v1/employees").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("firstName", "Ada"), Map.entry("lastName", "X"),
                                Map.entry("email", employeeEmail), Map.entry("joiningDate", LocalDate.now().toString()),
                                Map.entry("designation", "Software Developer"), Map.entry("employmentType", "FULL_TIME"),
                                Map.entry("password", employeePassword)))))
                .andExpect(status().isConflict());

        // employee login
        String employeeToken = login(employeeEmail, employeePassword);

        // RBAC: employee can't list all employees
        mockMvc.perform(get("/api/v1/employees").header("Authorization", auth(employeeToken)))
                .andExpect(status().isForbidden());
        // employee can view self
        mockMvc.perform(get("/api/v1/employees/me").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/employees/" + employeeId).header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk());
        // employee can't view others
        mockMvc.perform(get("/api/v1/employees/99999").header("Authorization", auth(employeeToken)))
                .andExpect(status().isForbidden());

        // check-in / check-out own attendance
        mockMvc.perform(post("/api/v1/attendance/check-in").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated());
        // duplicate attendance rejected
        mockMvc.perform(post("/api/v1/attendance/check-in").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/attendance/check-out").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        // my attendance
        mockMvc.perform(get("/api/v1/attendance/my").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk());

        // leave type
        LeaveType type = new LeaveType();
        type.setName("Casual Leave"); type.setPaid(true); type.setActive(true); type.setAnnualQuota(java.math.BigDecimal.valueOf(12));
        type = leaveTypeRepository.save(type);

        // apply leave (tomorrow + 1 day)
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = LocalDate.now().plusDays(2);
        MvcResult leaveResult = mockMvc.perform(post("/api/v1/leaves").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveTypeId", type.getId(), "startDate", start.toString(),
                                "endDate", end.toString(), "reason", "trip"))))
                .andExpect(status().isCreated()).andReturn();
        long leaveId = json(leaveResult).get("id").asLong();
        assertThat(json(leaveResult).get("numberOfDays").asDouble()).isEqualTo(2.0);
        assertThat(json(leaveResult).get("status").asText()).isEqualTo("PENDING");

        // overlapping leave rejected
        mockMvc.perform(post("/api/v1/leaves").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveTypeId", type.getId(), "startDate", start.plusDays(1).toString(),
                                "endDate", start.plusDays(1).toString()))))
                .andExpect(status().isConflict());

        // invalid date rejected
        mockMvc.perform(post("/api/v1/leaves").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "leaveTypeId", type.getId(), "startDate", end.toString(),
                                "endDate", start.toString()))))
                .andExpect(status().isUnprocessableEntity());   // BusinessRuleException; overlap check runs after date check

        // employee cancels own pending
        // (approve first path tested with admin; separate test covers cancel)

        // employee cannot approve own
        mockMvc.perform(put("/api/v1/leaves/" + leaveId + "/approve").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        // admin approves
        mockMvc.perform(put("/api/v1/leaves/" + leaveId + "/approve").header("Authorization", auth(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("remarks", "ok"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // approved leave reflected in attendance for those dates
        MvcResult myAttendance = mockMvc.perform(get("/api/v1/attendance/my").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk()).andReturn();
        JsonNode attendanceNode = json(myAttendance);
        // /attendance/my defaults to current month; fetch explicitly
        MvcResult range = mockMvc.perform(get("/api/v1/attendance/my")
                        .param("from", start.toString()).param("to", end.toString())
                        .header("Authorization", auth(employeeToken))).andReturn();
        JsonNode leaveAttendance = json(range);
        assertThat(leaveAttendance.toString()).contains("LEAVE");

        // leave balance
        MvcResult balance = mockMvc.perform(get("/api/v1/leaves/balance").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk()).andReturn();
        assertThat(json(balance).toString()).contains("Casual Leave");

        // dashboards
        mockMvc.perform(get("/api/v1/dashboard/admin").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmployees").value(1))
                .andExpect(jsonPath("$.activeEmployees").value(1))
                .andExpect(jsonPath("$.totalDepartments").value(1));
        mockMvc.perform(get("/api/v1/dashboard/hr").header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/dashboard/employee").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk());

        // notifications
        MvcResult notifications = mockMvc.perform(get("/api/v1/notifications").header("Authorization", auth(employeeToken)))
                .andExpect(status().isOk()).andReturn();
        assertThat(json(notifications).get("totalElements").asLong()).isGreaterThan(0);

        // reports CSV + JSON
        MvcResult csv = mockMvc.perform(get("/api/v1/reports/employees").param("format", "csv")
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk()).andReturn();
        String csvBody = csv.getResponse().getContentAsString();
        assertThat(csvBody).contains("Employee Code").contains("EMP-");
        mockMvc.perform(get("/api/v1/reports/attendance").param("format", "excel")
                        .header("Authorization", auth(adminToken))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reports/leaves").param("format", "csv").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reports/employees/department-wise").header("Authorization", auth(adminToken)))
                .andExpect(status().isOk());

        // employee can't see reports
        mockMvc.perform(get("/api/v1/reports/employees").header("Authorization", auth(employeeToken)))
                .andExpect(status().isForbidden());

        // AI (disabled provider) - authorized endpoint works, returns informative answer
        mockMvc.perform(post("/api/v1/ai/ask").header("Authorization", auth(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("question", "How many employees are currently active?"))))
                .andExpect(status().isOk());
    }

    static class CustomUserDetailsProbe { }
}
