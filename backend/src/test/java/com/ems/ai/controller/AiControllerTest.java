package com.ems.ai.controller;

import com.ems.ai.dto.AiAskRequest;
import com.ems.ai.dto.AiAskResponse;
import com.ems.ai.dto.AiStatusResponse;
import com.ems.ai.service.AiService;
import com.ems.ai.service.DisabledAiService;
import com.ems.security.CustomUserDetails;
import com.ems.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiControllerTest {

    private final CustomUserDetails admin = new CustomUserDetails(1L, "a@example.com", "x", Role.ADMIN, true);

    @Test
    @SuppressWarnings("unchecked")
    void askDelegatesToAiServiceForAuthenticatedUser() {
        AiService service = mock(AiService.class);
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        when(service.ask(admin, "hello")).thenReturn(AiAskResponse.of("hi", "internal", List.of()));

        AiController controller = new AiController(provider);
        var response = controller.ask(new AiAskRequest(" hello "), admin);

        assertThat(response.getBody().answer()).isEqualTo("hi");
        verify(service).ask(admin, "hello");
    }

    @Test
    @SuppressWarnings("unchecked")
    void noProviderRegisteredFallsBackToSafeDisabledService() {
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        AiController controller = new AiController(provider);
        var response = controller.ask(new AiAskRequest("How many employees are currently active?"), admin);

        assertThat(response.getBody().provider()).isEqualTo("none");
        assertThat(response.getBody().answer()).contains("not configured");

        AiStatusResponse status = controller.status().getBody();
        assertThat(status.provider()).isEqualTo("none");
        assertThat(status.configured()).isFalse();
        assertThat(status.ready()).isFalse();
        assertThat(status.message()).contains("EMS_AI_PROVIDER");
    }

    @Test
    @SuppressWarnings("unchecked")
    void perUserRateLimitReturns429WithoutSendingRequests() {
        AiService service = mock(AiService.class);
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        when(service.ask(org.mockito.ArgumentMatchers.eq(admin), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(AiAskResponse.of("ok", "internal", List.of()));
        when(service.provider()).thenReturn("internal");

        AiController controller = new AiController(provider, 1, 60);
        var first = controller.ask(new AiAskRequest("hello"), admin);
        var second = controller.ask(new AiAskRequest("hello again"), admin);
        var otherUser = controller.ask(new AiAskRequest("hello"), 
                new CustomUserDetails(99L, "other@example.com", "x", Role.ADMIN, true));

        assertThat(first.getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.OK);
        assertThat(second.getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);
        assertThat(otherUser.getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.OK);
        // one rejected request was NOT forwarded; other user unaffected
        verify(service, org.mockito.Mockito.times(2)).ask(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void perUserRateLimitCanBeExplicitlyDisabled() {
        AiService service = mock(AiService.class);
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        when(service.ask(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(AiAskResponse.of("ok", "internal", List.of()));
        when(service.provider()).thenReturn("internal");
        AiController controller = new AiController(provider, 0, 60);
        for (int i = 0; i < 3; i++) controller.ask(new AiAskRequest("hello"), admin);
        verify(service, org.mockito.Mockito.times(3)).ask(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void inputLengthValidation() {
        var validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
        assertThat(validator.validate(new AiAskRequest("x".repeat(2000)))).isEmpty();
        assertThat(validator.validate(new AiAskRequest("x".repeat(2001)))).isNotEmpty();
        assertThat(validator.validate(new AiAskRequest("   "))).isNotEmpty();
        assertThat(validator.validate(new AiAskRequest(null))).isNotEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void statusReportsProviderWithoutSecrets() {
        AiService service = mock(AiService.class);
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        when(service.provider()).thenReturn("gemini");
        when(service.ready()).thenReturn(true);
        when(service.model()).thenReturn("gemini-2.5-flash");

        AiController controller = new AiController(provider);
        AiStatusResponse status = controller.status().getBody();

        assertThat(status.provider()).isEqualTo("gemini");
        assertThat(status.configured()).isTrue();
        assertThat(status.ready()).isTrue();
        assertThat(status.model()).isEqualTo("gemini-2.5-flash");
        assertThat(status.message()).doesNotContain("key=").doesNotContain("KEY=");
    }

    @Test
    @SuppressWarnings("unchecked")
    void providerNoneConfigurationMessage() {
        ObjectProvider<AiService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(new DisabledAiService());
        AiController controller = new AiController(provider);
        AiStatusResponse status = controller.status().getBody();
        assertThat(status.provider()).isEqualTo("none");
        assertThat(status.message()).contains("not configured");
    }
}
