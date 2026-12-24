package com.krikbuzz.chat;

import com.krikbuzz.ask.AiProperties.Provider;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Separate models from "Ask the match", so busy chat does not use up its free allowance. */
@ConfigurationProperties(prefix = "moderation")
public record ModerationProperties(Provider primary, Provider backup) {
}
