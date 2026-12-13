package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.service.AttendanceService;
import com.ems.dashboard.dto.DashboardDtos.TodayAttendanceDto;
import com.ems.dashboard.service.DashboardService;
import com.ems.department.repository.DepartmentRepository;
import com.ems.department.service.DepartmentService;
import com.ems.employee.entity.EmploymentStatus;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.employee.service.EmployeeService;
import com.ems.leave.service.LeaveService;
import com.ems.security.CustomUserDetails;
import com.ems.security.PermissionService;
import com.ems.security.Role;
import com.google.genai.errors.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Gemini provider tests with mocked Gemini responses. No real API key required. */
class GeminiAiServiceTest {

    private ChatClient.Builder chatClientBuilder;
    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec callResponseSpec;

    private DashboardService dashboardService;
    private DepartmentService departmentService;
    private LeaveService leaveService;
    private AttendanceService attendanceService;
    private EmployeeRepository employeeRepository;
    private DepartmentRepository departmentRepository;
    private AttendanceRepository attendanceRepository;
    private EmployeeService employeeService;
    private PermissionService permissionService;
    private ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;

    private GeminiAiService service;

    private final CustomUserDetails admin = new CustomUserDetails(1L, "admin@example.com", "x", Role.ADMIN, true);
    private final CustomUserDetails employee = new CustomUserDetails(3L, "emp@example.com", "x", Role.EMPLOYEE, true);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        chatClientBuilder = mock(ChatClient.Builder.class);
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);

        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);

        chatClientBuilderProvider = mock(ObjectProvider.class);
        when(chatClientBuilderProvider.getIfAvailable()).thenReturn(chatClientBuilder);

        dashboardService = mock(DashboardService.class);
        departmentService = mock(DepartmentService.class);
        leaveService = mock(LeaveService.class);
        attendanceService = mock(AttendanceService.class);
        employeeRepository = mock(EmployeeRepository.class);
        departmentRepository = mock(DepartmentRepository.class);
        attendanceRepository = mock(AttendanceRepository.class);
        employeeService = mock(EmployeeService.class);
        permissionService = new PermissionService("");

        when(departmentRepository.findAll()).thenReturn(List.of());
        when(employeeRepository.findAll()).thenReturn(List.of());
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(0L);
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(0L);
        when(dashboardService.todayAttendance()).thenReturn(new TodayAttendanceDto(0, 0, 0, 0, 0, 0, 0, 0, 0));
        when(departmentService.statistics()).thenReturn(List.of());

        service = new GeminiAiService(chatClientBuilderProvider, dashboardService, departmentService, leaveService,
                attendanceService, employeeRepository, departmentRepository, attendanceRepository, employeeService,
                permissionService);
        ReflectionTestUtils.setField(service, "model", "gemini-2.5-flash");
        ReflectionTestUtils.setField(service, "maxContextRecords", 50);
        ReflectionTestUtils.setField(service, "responseTimeout", Duration.ofSeconds(5));
        ReflectionTestUtils.setField(service, "springApiKey", "test-api-key-not-real");
        ReflectionTestUtils.setField(service, "geminiApiKey", "");
    }

    // ---------- provider init ----------

    @Test
    void providerInitialization() {
        assertThat(service.provider()).isEqualTo("gemini");
        assertThat(service.ready()).isTrue();
        assertThat(service.model()).isEqualTo("gemini-2.5-flash");
    }

    @Test
    @SuppressWarnings("unchecked")
    void providerUnavailableWhenNoChatModel() {
        ObjectProvider<ChatClient.Builder> empty = mock(ObjectProvider.class);
        when(empty.getIfAvailable()).thenReturn(null);
        GeminiAiService unavailable = new GeminiAiService(empty, dashboardService, departmentService, leaveService,
                attendanceService, employeeRepository, departmentRepository, attendanceRepository, employeeService,
                permissionService);
        assertThat(unavailable.ready()).isFalse();
        AiAskResponse r = unavailable.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("not ready").contains("GEMINI_API_KEY");
        verify(chatClientBuilder, never()).build();
    }

    // ---------- valid mocked Gemini responses ----------

    @Test
    void validGeminiResponseReturnedSanitized() {
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(5L);
        when(callResponseSpec.content()).thenReturn("There are 5 active employees.");

        AiAskResponse r = service.ask(admin, "How many employees are currently active?");

        assertThat(r.provider()).isEqualTo("gemini");
        assertThat(r.answer()).contains("5 active employees");
        assertThat(r.restricted()).isFalse();
    }

    @Test
    void geminiReceivesOnlyMinimumAuthorizedDataForQuestion() {
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(5L);
        when(employeeRepository.countByDeletedAtIsNull()).thenReturn(9L);
        when(callResponseSpec.content()).thenReturn("5");

        service.ask(admin, "How many employees are currently active?");

        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPrompt.capture());
        String prompt = userPrompt.getValue();
        assertThat(prompt).contains("ACTIVE_EMPLOYEES: 5");
        assertThat(prompt).doesNotContain("TOTAL_EMPLOYEES");
        assertThat(prompt).doesNotContain("PENDING_LEAVE_REQUESTS");
        assertThat(prompt).doesNotContain("DEPARTMENTS (name,total,active):");
        verify(employeeRepository, never()).countByDeletedAtIsNull();
        verify(leaveService, never()).search(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void secretsAreScrubbedFromProviderOutput() {
        when(callResponseSpec.content())
                .thenReturn("Contact ada@example.com or call +1 555 123 4567; password=hunter2");
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).doesNotContain("ada@example.com").doesNotContain("hunter2")
                .contains("[redacted");
    }

    @Test
    void departmentEmployeeCountQuery() {
        var it = new com.ems.department.entity.Department();
        it.setId(5L); it.setName("IT"); it.setCode("IT");
        when(departmentRepository.findAll()).thenReturn(List.of(it));
        when(employeeRepository.countByDepartment_IdAndDeletedAtIsNull(5L)).thenReturn(7L);
        when(employeeRepository.countByDepartment_IdAndEmploymentStatusAndDeletedAtIsNull(5L, EmploymentStatus.ACTIVE))
                .thenReturn(6L);
        when(callResponseSpec.content()).thenReturn("The IT department has 7 employees.");

        AiAskResponse r = service.ask(admin, "How many employees work in the IT department?");
        assertThat(r.answer()).contains("7");

        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPrompt.capture());
        String prompt = userPrompt.getValue();
        assertThat(prompt).contains("DEPARTMENT name=IT total=7 active=6");
        verify(employeeRepository).countByDepartment_IdAndDeletedAtIsNull(5L);
    }

    // ---------- invalid key ----------

    @Test
    void invalidApiKeyHandledGracefullyWithoutLeakingKey() {
        String leakedKey = "fake-secret-key-12345";
        when(callResponseSpec.content())
                .thenThrow(new ApiException(401, "UNAUTHENTICATED", "API key not valid: " + leakedKey));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);

        AiAskResponse r = service.ask(admin, "How many employees are currently active?");

        assertThat(r.answer()).contains("API key");
        assertThat(r.answer()).doesNotContain(leakedKey).doesNotContain("fake-secret-key");
        assertThat(r.answer()).doesNotContain("UNAUTHENTICATED");
    }

    @Test
    void invalidApiKey400ApiKeyNotValidRealProviderShapeHandled() {
        // Real Google GenAI invalid-key responses can use HTTP 400 + "API key not valid..."
        when(callResponseSpec.content()).thenThrow(new RuntimeException("Failed to generate content",
                new ApiException(400, "INVALID_ARGUMENT", "API key not valid. Please pass a valid API key.")));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("Gemini rejected the API key").doesNotContain("Please pass a valid API key");
    }

    @Test
    void invalidApiKey403Handled() {
        when(callResponseSpec.content()).thenThrow(new ApiException(403, "PERMISSION_DENIED", "permission denied"));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("API key").contains("permissions");
    }

    // ---------- rate limit ----------

    @Test
    void rateLimitHandledGracefully() {
        when(callResponseSpec.content()).thenThrow(new ApiException(429, "RESOURCE_EXHAUSTED", "rate limit"));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("rate limit").contains("quota");
        assertThat(r.answer()).doesNotContain("RESOURCE_EXHAUSTED");
    }

    // ---------- timeout ----------

    @Test
    void timeoutHandledGracefully() {
        when(callResponseSpec.content()).thenThrow(new RuntimeException(new TimeoutException("timed out")));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("timed out");
    }

    @Test
    void responseTimeoutConfigured() {
        // slow mocked Gemini + tiny timeout => safe timeout response
        ReflectionTestUtils.setField(service, "responseTimeout", Duration.ofMillis(50));
        when(callResponseSpec.content()).thenAnswer(invocation -> {
            Thread.sleep(5000);
            return "too late";
        });
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).contains("timed out");
    }

    @Test
    void usageTelemetryContainsTokenCountsNotContent() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(GeminiAiService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var chatResponse = mock(org.springframework.ai.chat.model.ChatResponse.class);
            var metadata = mock(org.springframework.ai.chat.metadata.ChatResponseMetadata.class);
            var usage = mock(org.springframework.ai.chat.metadata.Usage.class);
            when(callResponseSpec.chatResponse()).thenReturn(chatResponse);
            when(chatResponse.getResult()).thenReturn(
                    new org.springframework.ai.chat.model.Generation(
                            new org.springframework.ai.chat.messages.AssistantMessage("SENSITIVE-ANSWER-CONTENT")));
            when(chatResponse.getMetadata()).thenReturn(metadata);
            when(metadata.getUsage()).thenReturn(usage);
            when(usage.getPromptTokens()).thenReturn(11);
            when(usage.getCompletionTokens()).thenReturn(7);
            when(usage.getTotalTokens()).thenReturn(18);
            when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);

            service.ask(admin, "How many employees are currently active?");

            var rendered = appender.list.stream().map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertThat(rendered).contains("promptTokens=11").contains("completionTokens=7").contains("totalTokens=18");
            assertThat(rendered).doesNotContain("SENSITIVE-ANSWER-CONTENT")
                    .doesNotContain("ACTIVE_EMPLOYEES").doesNotContain("How many employees");
        } finally {
            logger.detachAppender(appender);
        }
    }

    // ---------- provider errors ----------

    @Test
    void apiErrorHandledGracefully() {
        when(callResponseSpec.content()).thenThrow(new ApiException(500, "INTERNAL", "boom sensitive detail"));
        when(employeeRepository.countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE)).thenReturn(1L);
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).doesNotContain("boom sensitive detail").isNotBlank();
    }

    // ---------- authorization / isolation ----------

    @Test
    void unauthorizedAiRequestRestrictedBeforeGeminiCall() {
        AiAskResponse r = service.ask(employee, "How many employees are currently active?");
        assertThat(r.restricted()).isTrue();
        verify(chatClientBuilder, never()).build();
        verify(departmentRepository, never()).findAll();
        verify(employeeRepository, never()).countByDeletedAtIsNull();
        verify(employeeRepository, never()).countByEmploymentStatusAndDeletedAtIsNull(EmploymentStatus.ACTIVE);
    }

    @Test
    void employeeDataIsolation() {
        // employee personal intents only ever query own employee id
        when(employeeService.findEmployeeIdByUserId(3L)).thenReturn(99L);
        when(attendanceService.monthlySummary(
                org.mockito.ArgumentMatchers.eq(99L), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new com.ems.attendance.dto.MonthlyAttendanceSummaryDto(99L, 2025, 1, 1, 1, 0, 0, 2,
                        java.math.BigDecimal.ONE, 1, 1));
        when(callResponseSpec.content()).thenReturn("ok");
        service.ask(employee, "Give me a monthly attendance summary.");
        verify(attendanceService).monthlySummary(
                org.mockito.ArgumentMatchers.eq(99L), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt());
        verify(attendanceService, never()).monthlySummary(
                org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    // ---------- empty database ----------

    @Test
    void emptyDatabaseHandling() {
        when(callResponseSpec.content()).thenReturn("No employees are currently active.");
        AiAskResponse r = service.ask(admin, "How many employees are currently active?");
        assertThat(r.answer()).isNotBlank();
        // and the retrieved context reported zeros
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(userPrompt.capture());
        assertThat(userPrompt.getValue()).contains("ACTIVE_EMPLOYEES: 0");
    }

    // ---------- unsupported ----------

    @Test
    void unsupportedQuestionNotSentToGemini() {
        AiAskResponse r = service.ask(admin, "Tell me a joke about quantum physics");
        assertThat(r.answer()).contains("not currently supported");
        verify(chatClientBuilder, never()).build();
    }
}
