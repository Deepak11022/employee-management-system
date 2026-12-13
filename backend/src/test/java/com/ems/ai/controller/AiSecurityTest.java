package com.ems.ai.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Backend authentication is enforced; no anonymous AI access. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiSecurityTest {

    @Autowired MockMvc mockMvc;

    @Test
    void unauthenticatedAskIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/ai/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How many employees are currently active?\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedStatusIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/ai/status")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBodyStillRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/ai/ask").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
