package com.krikbuzz.ask;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Two OpenAI-compatible providers: the backup is used when the primary fails or runs out of free requests. */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(Provider primary, Provider backup, int questionsPerMinute) {
    public record Provider(String baseUrl, String apiKey, String model) {
        public boolean configured() {
            return apiKey != null && !apiKey.isBlank() && baseUrl != null && !baseUrl.isBlank()
                    && model != null && !model.isBlank();
        }
    }
}
