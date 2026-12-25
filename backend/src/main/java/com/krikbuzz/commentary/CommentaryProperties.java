package com.krikbuzz.commentary;

import com.krikbuzz.ask.AiProperties.Provider;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "commentary")
public record CommentaryProperties(boolean enabled, Provider primary, Provider backup) {
}
