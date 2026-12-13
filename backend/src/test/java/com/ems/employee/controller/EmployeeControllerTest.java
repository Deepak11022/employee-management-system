package com.ems.employee.controller;

import com.ems.common.exception.ConflictException;
import com.ems.common.exception.GlobalExceptionHandler;
import com.ems.common.response.PageResponse;
import com.ems.employee.dto.EmployeeCreateRequest;
import com.ems.employee.dto.EmployeeResponse;
import com.ems.employee.service.EmployeeService;
import com.ems.security.CustomUserDetails;
import com.ems.security.PermissionService;
import com.ems.security.Role;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmployeeControllerTest {

    private EmployeeService employeeService;
    private PermissionService permissionService;
    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @BeforeEach
    void setUp() {
        employeeService = mock(EmployeeService.class);
        permissionService = mock(PermissionService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new EmployeeController(employeeService, permissionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        authenticate(Role.ADMIN);
    }

    private void authenticate(Role role) {
        CustomUserDetails user = new CustomUserDetails(1L, "user@example.com", "x", role, true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private String validCreateJson() throws Exception {
        EmployeeCreateRequest req = new EmployeeCreateRequest(null, "Ada", "Lovelace", "ada@example.com",
                null, null, null, null, LocalDate.now().minusYears(1), "Engineer", null,
                com.ems.employee.entity.EmploymentType.FULL_TIME, null, null, null, "password123");
        return objectMapper.writeValueAsString(req);
    }

    private String validUpdateJson() throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode node =
                (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(validCreateJson());
        node.remove("password");
        return objectMapper.writeValueAsString(node);
    }

    private String jsonWithDate(String operation, String field, String value) throws Exception {
        String json = operation.equals("create") ? validCreateJson() : validUpdateJson();
        com.fasterxml.jackson.databind.node.ObjectNode node =
                (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(json);
        node.put(field, value);
        return objectMapper.writeValueAsString(node);
    }

    @Test
    void create_valid_request_returns_201() throws Exception {
        when(employeeService.create(any(), any())).thenReturn(sample());
        mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(validCreateJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ada@example.com"));
    }

    @Test
    void create_rejects_invalid_input_with_field_violations() throws Exception {
        String bad = """
                {"firstName":"","lastName":"X","email":"not-an-email","joiningDate":null,"designation":"",
                 "employmentType":null,"password":"short"}
                """;
        mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details[0].field").exists());
    }

    @Test
    void create_rejects_invalid_calendar_dates_extended_years_and_future_dob_with_400() throws Exception {
        java.util.List<String> invalidDates = java.util.List.of(
                "275760-01-11", "222222-01-05", "10000-01-01", "0000-01-01",
                "2023-02-29", "2024-13-01", "2024-00-10", "2024-01-32",
                "01-05-2024", "malformed", LocalDate.now().plusDays(1).toString());
        for (String invalidDate : invalidDates) {
            mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("create", "dateOfBirth", invalidDate)))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(employeeService);
    }

    @Test
    void create_rejects_extended_and_invalid_joining_years_with_400() throws Exception {
        java.util.List<String> invalidDates = java.util.List.of(
                "275760-01-11", "222222-01-05", "10000-01-01", "0000-01-01",
                "2023-02-29", "2024-13-01", "2024-00-10", "2024-01-32",
                "01-05-2024", "malformed");
        for (String invalidDate : invalidDates) {
            mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("create", "joiningDate", invalidDate)))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(employeeService);
    }

    @Test
    void create_and_update_accept_valid_calendar_dates_and_four_digit_boundaries() throws Exception {
        when(employeeService.create(any(), any())).thenReturn(sample());
        when(employeeService.update(any(), any(), any())).thenReturn(sample());

        for (String validDate : java.util.List.of("1998-05-15", "2000-02-29", "2020-12-31")) {
            mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("create", "joiningDate", validDate)))
                    .andExpect(status().isCreated());
        }
        for (String boundary : java.util.List.of("0001-01-01", "9999-12-31")) {
            mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("create", "joiningDate", boundary)))
                    .andExpect(status().isCreated());
            mockMvc.perform(put("/api/v1/employees/1").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("update", "joiningDate", boundary)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(put("/api/v1/employees/1").contentType(MediaType.APPLICATION_JSON)
                        .content(jsonWithDate("update", "joiningDate", LocalDate.now().plusDays(1).toString())))
                .andExpect(status().isOk());
    }

    @Test
    void update_rejects_invalid_dates_extended_years_and_future_dob_with_400() throws Exception {
        java.util.List<String> invalidDates = java.util.List.of(
                "275760-01-11", "222222-01-05", "10000-01-01", "2023-02-29",
                "2024-13-01", "2024-00-10", "malformed", LocalDate.now().plusDays(1).toString());
        for (String invalidDate : invalidDates) {
            mockMvc.perform(put("/api/v1/employees/1").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("update", "dateOfBirth", invalidDate)))
                    .andExpect(status().isBadRequest());
        }
        java.util.List<String> invalidJoiningDates = java.util.List.of(
                "275760-01-11", "222222-01-05", "10000-01-01", "2023-02-29",
                "2024-13-01", "2024-00-10", "malformed");
        for (String invalidDate : invalidJoiningDates) {
            mockMvc.perform(put("/api/v1/employees/1").contentType(MediaType.APPLICATION_JSON)
                            .content(jsonWithDate("update", "joiningDate", invalidDate)))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(employeeService);
    }

    @Test
    void create_maps_conflict_to_409() throws Exception {
        when(employeeService.create(any(), any())).thenThrow(new ConflictException("Email already in use"));
        mockMvc.perform(post("/api/v1/employees").contentType(MediaType.APPLICATION_JSON).content(validCreateJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void list_pagination_sorting_and_filters() throws Exception {
        PageResponse<EmployeeResponse> page = new PageResponse<>(List.of(sample()), 0, 20, 1, 1, true, true, "id,ASC");
        when(employeeService.search(any(), any(), any(), any(), anyString())).thenReturn(page);
        mockMvc.perform(get("/api/v1/employees")
                        .param("search", "ada").param("departmentId", "1").param("employmentStatus", "ACTIVE")
                        .param("page", "0").param("size", "20").param("sort", "firstName").param("direction", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].employeeCode").value("EMP-000001"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void employee_cannot_view_others_record() throws Exception {
        authenticate(Role.EMPLOYEE);
        when(permissionService.isAllowed(anyString())).thenReturn(false);
        when(employeeService.findEmployeeIdByUserId(1L)).thenReturn(5L);   // own employee id = 5; target = 6
        mockMvc.perform(get("/api/v1/employees/6")).andExpect(status().isForbidden());
    }

    @Test
    void get_by_id_returns_details() throws Exception {
        when(permissionService.isAllowed(PermissionService.EMPLOYEE_READ)).thenReturn(true);
        when(employeeService.get(1L)).thenReturn(sample());
        mockMvc.perform(get("/api/v1/employees/1")).andExpect(status().isOk());
    }

    private EmployeeResponse sample() {
        return new EmployeeResponse(1L, "EMP-000001", "Ada", "Lovelace", "ada@example.com", null, null, null,
                null, LocalDate.now(), "Engineer", null, null, null, null, null, null, null, 1L, null, null);
    }
}
