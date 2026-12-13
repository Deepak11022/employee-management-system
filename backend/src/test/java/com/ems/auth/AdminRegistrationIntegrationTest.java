package com.ems.auth;

import com.ems.auth.dto.RegistrationRequest;
import com.ems.auth.entity.AdminRegistrationLock;
import com.ems.auth.entity.User;
import com.ems.auth.repository.AdminRegistrationLockRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.auth.service.AdminRegistrationService;
import com.ems.auth.service.PasswordPolicy;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.exception.RegistrationValidationException;
import com.ems.security.CustomUserDetails;
import com.ems.security.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "ems.admin.registration-setup-token=test-setup-token",   // test-only; never printed
        "spring.datasource.url=jdbc:h2:mem:admin-registration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminRegistrationIntegrationTest {

    private static final String PASSWORD = "StrongPass1!";
    private static final String SETUP_TOKEN = "test-setup-token";
    private static final String PHONE = "+1-555-0100";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AdminRegistrationService registrationService;
    @Autowired UserRepository userRepository;
    @Autowired AdminRegistrationLockRepository lockRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private final List<String> testEmails = new ArrayList<>();

    @BeforeEach
    void prepare() {
        AdminRegistrationLock lock = lockRepository.findById(AdminRegistrationLock.SINGLETON_ID)
                .orElseGet(() -> new AdminRegistrationLock(AdminRegistrationLock.SINGLETON_ID, false));
        lock.setClaimed(false);   // test-only reset in isolated test DB; production does not reset concurrency claim
        lockRepository.save(lock); lockRepository.flush();
    }

    @AfterEach
    void removeOnlyTestCreatedUsers() { for (String email : testEmails) remove(email); }

    @Test
    void initialAdminRegistrationSuccessfulLoginDuplicateInvalidSetupAndJwtAuthorization() throws Exception {
        String email = testEmail("initial"); testEmails.add(email);
        Map<String, Object> payload = payload(email, SETUP_TOKEN);
        payload.put("role", "EMPLOYEE");     // no role accepted; server assigns ADMIN
        payload.put("organization", "x");    // no organization injection
        payload.put("passwordHash", "x");    // no hash injection

        String responseBody = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(responseBody).doesNotContain(PASSWORD).doesNotContain(SETUP_TOKEN).doesNotContain("passwordHash")
                .doesNotContain("setupToken").doesNotContain(PHONE);
        @SuppressWarnings("unchecked") Map<String, Object> safe = objectMapper.readValue(responseBody, Map.class);
        assertThat(safe.get("role")).isEqualTo("ADMIN");
        assertThat(safe).doesNotContainKeys("password", "passwordHash", "password_hash", "setupToken", "phoneNumber");

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(user.getRole()).isEqualTo(Role.ADMIN).isNotEqualTo(Role.HR);
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getPasswordHash()).isNotEqualTo(PASSWORD).doesNotContain(PASSWORD);
        assertThat(user.getPasswordHash()).matches("\\$2[aby]\\$\\d{2}\\$.{53}");   // BCrypt hash shape
        assertThat(user.getFirstName()).isEqualTo("Ada");
        assertThat(user.getLastName()).isEqualTo("Lovelace");
        assertThat(user.getPhoneNumber()).isEqualTo(PHONE);
        assertThat(userRepository.countByRole(Role.ADMIN)).isEqualTo(1);

        Map<String, Object> login = new java.util.HashMap<>();
        login.put("email", email); login.put("password", PASSWORD);
        String authBody = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(authBody).doesNotContain(PASSWORD);
        String accessToken = objectMapper.readTree(authBody).get("accessToken").asText(); assertThat(accessToken).isNotBlank();
        mockMvc.perform(get("/api/v1/employees").header("Authorization", "Bearer " + accessToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload(email, SETUP_TOKEN))))
                .andExpect(status().isConflict());   // duplicate email
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload(testEmail("second"), SETUP_TOKEN))))
                .andExpect(status().isConflict());   // second public attempt; registration already completed
    }

    @Test
    void invalidSetupTokenWeakPasswordMismatchMissingFieldsAndInvalidSetupToken() throws Exception {
        String email = testEmail("invalid"); testEmails.add(email);
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload(email, "wrong-token"))))
                .andExpect(status().isForbidden());
        assertThat(userRepository.existsByEmailIgnoreCase(email)).isFalse();

        Map<String, Object> weak = payload(email, SETUP_TOKEN); weak.put("password", "weak"); weak.put("confirmPassword", "weak");
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(weak)))
                .andExpect(status().isBadRequest());

        Map<String, Object> mismatch = payload(email, SETUP_TOKEN); mismatch.put("confirmPassword", "DifferentPass1!");
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(mismatch)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{")).andExpect(status().isBadRequest());
    }

    @Test
    void missingSetupTokenServiceValidationAndAuthenticatedAdminOnlyForSubsequentAdmin() {
        String email = testEmail("service"); testEmails.add(email);
        RegistrationRequest valid = request(email, SETUP_TOKEN);

        RegistrationRequest noSetup = new RegistrationRequest(valid.firstName(), valid.lastName(), valid.email(),
                valid.phoneNumber(), valid.password(), valid.confirmPassword(), null);
        assertThatThrownBy(() -> registrationService.register(noSetup, null)).isInstanceOf(RegistrationValidationException.class);
        RegistrationRequest badSetup = new RegistrationRequest(valid.firstName(), valid.lastName(), valid.email(),
                valid.phoneNumber(), valid.password(), valid.confirmPassword(), "wrong");
        assertThatThrownBy(() -> registrationService.register(badSetup, null)).isInstanceOf(ForbiddenOperationException.class);

        // create first admin
        var first = registrationService.register(valid, null); testEmails.add(valid.email());
        User firstUser = userRepository.findByEmailIgnoreCase(valid.email()).orElseThrow();
        CustomUserDetails admin = new CustomUserDetails(firstUser.getId(), firstUser.getEmail(), firstUser.getPasswordHash(),
                Role.ADMIN, true);
        CustomUserDetails employee = new CustomUserDetails(99L, "e@example.com", "x", Role.EMPLOYEE, true);

        String otherEmail = testEmail("additional"); testEmails.add(otherEmail);
        RegistrationRequest other = request(otherEmail, null);   // setup token not needed for authenticated admin
        assertThat(registrationService.register(other, admin).role()).isEqualTo("ADMIN");
        String forbiddenEmail = testEmail("forbidden"); testEmails.add(forbiddenEmail);
        assertThatThrownBy(() -> registrationService.register(request(forbiddenEmail, SETUP_TOKEN), employee))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> registrationService.register(request(testEmail("public"), SETUP_TOKEN), null))
                .isInstanceOf(ConflictException.class);   // public can't when admin exists
        assertThat(first.id()).isNotNull();
    }

    @Test
    void concurrentInitialRegistrationAttemptsOnlyOneAdmin() throws Exception {
        int attempts = 4;
        CountDownLatch ready = new CountDownLatch(attempts);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        List<String> emails = new ArrayList<>(); for (int i = 0; i < attempts; i++) { String e=testEmail("race" + i); emails.add(e); testEmails.add(e); }

        var unexpectedFailures = new java.util.concurrent.ConcurrentLinkedQueue<Class<? extends Throwable>>();
        List<Callable<Boolean>> calls = new ArrayList<>();
        for (String email : emails) {
            calls.add(() -> {
                ready.countDown(); start.await(10, TimeUnit.SECONDS);
                try { registrationService.register(request(email, SETUP_TOKEN), null); return true; }
                catch (ConflictException e) { return false; }
                catch (RuntimeException e) { unexpectedFailures.add(e.getClass()); return false; }
            });
        }
        List<Future<Boolean>> futures = calls.stream().map(pool::submit).toList();
        ready.await(10, TimeUnit.SECONDS); start.countDown();
        long successes = 0; for (Future<Boolean> f : futures) if (f.get(30, TimeUnit.SECONDS)) successes++;
        pool.shutdownNow();

        assertThat(successes).isEqualTo(1);
        assertThat(userRepository.countByRole(Role.ADMIN)).isEqualTo(1);
        assertThat(unexpectedFailures).isEmpty();   // losing attempts are ConflictException, not incidental failure
    }

    // ---------- helpers ----------

    private static RegistrationRequest request(String email, String setupToken) {
        return new RegistrationRequest("Ada", "Lovelace", email, PHONE, PASSWORD, PASSWORD, setupToken);
    }

    private static Map<String, Object> payload(String email, String setupToken) {
        Map<String, Object> payload = new java.util.HashMap<>();
        payload.put("firstName", "Ada"); payload.put("lastName", "Lovelace"); payload.put("email", email);
        payload.put("phoneNumber", PHONE); payload.put("password", PASSWORD); payload.put("confirmPassword", PASSWORD);
        if (setupToken != null) payload.put("setupToken", setupToken);
        return payload;
    }

    private static String testEmail(String tag) { return "reg-" + tag + "-" + UUID.randomUUID() + "@example.com"; }

    private void remove(String email) { userRepository.findByEmailIgnoreCase(email).ifPresent(userRepository::delete); }
}
