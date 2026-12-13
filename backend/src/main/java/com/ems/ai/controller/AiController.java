package com.ems.ai.controller;

import com.ems.ai.dto.AiAskRequest;
import com.ems.ai.dto.AiAskResponse;
import com.ems.ai.dto.AiStatusResponse;
import com.ems.ai.service.AiService;
import com.ems.ai.service.DisabledAiService;
import com.ems.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1/ai")
@Tag(name = "AI Assistant", description = "Optional read-only AI assistant; authorization enforced; no secrets exposed")
public class AiController {

    /** Safe no-op used when no provider bean is registered (e.g. provider=gemini without the Gemini build). */
    private static final AiService NO_PROVIDER = new DisabledAiService();

    private static final String RATE_LIMITED =
            "You've reached the AI request rate limit. Please wait a moment and try again.";

    private final ObjectProvider<AiService> aiServiceProvider;

    /** Per-user fixed-window throttle (per application instance). No request content is stored or logged. */
    private final ConcurrentHashMap<String, FixedWindow> requestWindows = new ConcurrentHashMap<>();
    private final int maxRequestsPerWindow;
    private final long windowMillis;

    public AiController(ObjectProvider<AiService> aiServiceProvider) {
        this(aiServiceProvider, 20, 60);
    }

    @Autowired
    public AiController(ObjectProvider<AiService> aiServiceProvider,
                        @Value("${ems.ai.rate-limit.max-requests:20}") int maxRequestsPerWindow,
                        @Value("${ems.ai.rate-limit.window-seconds:60}") int windowSeconds) {
        this.aiServiceProvider = aiServiceProvider;
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowMillis = Math.max(1, windowSeconds) * 1000L;
    }

    @PostMapping("/ask")
    public ResponseEntity<AiAskResponse> ask(@Valid @RequestBody AiAskRequest request,
                                             @AuthenticationPrincipal CustomUserDetails user) {
        // AI operates strictly as the authenticated user; it cannot elevate privileges or bypass checks.
        AiService aiService = current();

        if (!tryAcquireRateLimit(user)) {
            AiAskResponse body = AiAskResponse.of(RATE_LIMITED, aiService.provider(), List.of());
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(body);
        }

        String question = request.question() == null ? "" : request.question().trim();
        return ResponseEntity.ok(aiService.ask(user, question));
    }

    /** Provider status for the UI. Never exposes API keys, tokens, or secrets. */
    @GetMapping("/status")
    public ResponseEntity<AiStatusResponse> status() {
        AiService aiService = current();
        String provider = aiService.provider();
        boolean configured = !"none".equalsIgnoreCase(provider);
        boolean ready = configured && aiService.ready();
        String message;
        if ("none".equalsIgnoreCase(provider)) {
            message = "AI assistant is not configured. Set EMS_AI_PROVIDER=internal or "
                    + "EMS_AI_PROVIDER=gemini (and GEMINI_API_KEY for Gemini; build with the 'gemini' "
                    + "Maven profile / production Docker image).";
        } else if ("gemini".equalsIgnoreCase(provider) && !ready) {
            message = "Gemini provider selected but not ready. Set GEMINI_API_KEY (or legacy "
                    + "SPRING_AI_GOOGLE_GENAI_API_KEY) and restart; Gemini integration must be built with "
                    + "the 'gemini' Maven profile. No API key is sent to the browser.";
        } else if ("internal".equalsIgnoreCase(provider)) {
            message = "Internal read-only AI provider is active, grounded in authorized employee data.";
        } else if ("gemini".equalsIgnoreCase(provider)) {
            message = "Gemini AI provider is active (read-only). Answers are grounded in authorized, "
                    + "minimized employee data.";
        } else {
            message = "AI provider '" + provider + "' selected.";
        }
        String model = aiService.model();
        return ResponseEntity.ok(new AiStatusResponse(provider, configured, ready, model, message));
    }

    private boolean tryAcquireRateLimit(CustomUserDetails user) {
        if (maxRequestsPerWindow <= 0) return true;   // explicitly disabled; documented
        String key = rateLimitKey(user);
        long now = System.currentTimeMillis();
        if (requestWindows.size() > 1000) {   // bound memory; stale per-user windows only
            requestWindows.entrySet().removeIf(entry -> now - entry.getValue().windowStartMillis > windowMillis);
        }
        FixedWindow window = requestWindows.computeIfAbsent(key, k -> new FixedWindow(now));
        synchronized (window) {
            if (now - window.windowStartMillis >= windowMillis) {
                window.windowStartMillis = now;
                window.count = 0;
            }
            if (window.count >= maxRequestsPerWindow) return false;
            window.count++;
            return true;
        }
    }

    /** Prune stale per-user windows opportunistically; never stores question/answer/secrets. */
    private static String rateLimitKey(CustomUserDetails user) {
        if (user != null && user.getId() != null) return "user-id:" + user.getId();
        if (user != null && user.getUsername() != null) return "user-name:" + user.getUsername();
        return "anonymous";   // Spring Security requires authentication; safe shared bucket for tests
    }

    private AiService current() {
        AiService service = aiServiceProvider.getIfAvailable();
        return service == null ? NO_PROVIDER : service;
    }

    private static final class FixedWindow {
        long windowStartMillis;
        int count;
        FixedWindow(long windowStartMillis) { this.windowStartMillis = windowStartMillis; }
    }
}
