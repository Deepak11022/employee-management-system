package com.ems.ai.service;

import com.ems.ai.dto.AiAskResponse;
import com.ems.security.CustomUserDetails;

/** Independent, read-only AI assistant SPI. All data access must flow through authorized services. */
public interface AiService {

    AiAskResponse ask(CustomUserDetails user, String question);

    /** Provider name, e.g. none / internal / gemini. */
    String provider();

    /** Whether the provider has enough configuration to attempt answers. */
    default boolean ready() { return !"none".equalsIgnoreCase(provider()); }

    /** Non-secret model identifier, if any. Never returns keys or credentials. */
    default String model() { return null; }
}
