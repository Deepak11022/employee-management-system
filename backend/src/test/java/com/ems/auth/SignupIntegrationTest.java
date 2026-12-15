package com.ems.auth;

import com.ems.auth.entity.User;
import com.ems.auth.repository.UserRepository;
import com.ems.designation.entity.Designation;
import com.ems.designation.repository.DesignationRepository;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.security.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SignupIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired UserRepository userRepository;
    @Autowired EmployeeRepository employeeRepository;
    @Autowired DesignationRepository designationRepository;

    private final List<String> createdEmails = new ArrayList<>();

    @BeforeEach
    void ensureDesignation() {
        if (designationRepository.findByNameIgnoreCase("Software Developer").isEmpty()) {
            Designation d = new Designation();
            d.setName("Software Developer");
            d.setActive(true);
            designationRepository.save(d);
        }
    }

    @AfterEach
    void cleanupCreatedRecords() {
        for (String email : createdEmails) {
            employeeRepository.findByEmailIgnoreCase(email).ifPresent(employeeRepository::delete);
            userRepository.findByEmailIgnoreCase(email).ifPresent(userRepository::delete);
        }
    }

    @Test
    void publicSignupCreatesEmployeeOnlyAndCanLogin() throws Exception {
        String email = "signup-" + UUID.randomUUID() + "@example.com";
        createdEmails.add(email);
        String rawPassword = "correct horse battery staple";  // test-only; never printed/returned
        Map<String, Object> payload = payload(email, rawPassword);

        // callers cannot smuggle privileged fields; unknown fields are not used
        payload.put("role", "ADMIN");
        payload.put("employeeCode", "EMP-HACK");
        payload.put("managerId", 1);
        payload.put("departmentId", 1);
        payload.put("employmentStatus", "ACTIVE");

        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Account created. You can now sign in."))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(user.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getPasswordHash()).isNotEqualTo(rawPassword).doesNotContain(rawPassword);

        Employee employee = employeeRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(employee.getEmploymentStatus().name()).isEqualTo("ACTIVE");
        assertThat(employee.getEmployeeCode()).matches("EMP-\\d{6}").isNotEqualTo("EMP-HACK");
        assertThat(employee.getEmployeeCode()).isNotBlank();
        assertThat(employee.getFirstName()).isEqualTo("Ada");
        assertThat(employee.getLastName()).isEqualTo("Lovelace");
        assertThat(employee.getDesignation()).isEqualTo("Software Developer");
        assertThat(employee.getDepartment()).isNull();   // cannot inject department; HR/admin can assign
        assertThat(employee.getManager()).isNull();

        Map<String, Object> login = new HashMap<>();
        login.put("email", email);
        login.put("password", rawPassword);
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk());

        // duplicate rejected; no role elevation on retry with forged admin field
        payload.put("role", "ADMIN");
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidSignupRejectedAndOtherRoutesRemainProtected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload("x@example.com", "short"))))
                .andExpect(status().isBadRequest());   // password min 8
        // no anonymous access to employee reads
        mockMvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());
    }

    private static Map<String, Object> payload(String email, String password) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("firstName", "Ada");
        payload.put("lastName", "Lovelace");
        payload.put("email", email);
        payload.put("password", password);
        payload.put("designation", "Software Developer");
        payload.put("joiningDate", LocalDate.now().toString());
        payload.put("employmentType", "FULL_TIME");
        return payload;
    }
}
