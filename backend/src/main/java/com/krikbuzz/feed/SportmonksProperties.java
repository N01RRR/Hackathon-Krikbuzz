package com.krikbuzz.feed;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sportmonks")
public record SportmonksProperties(String token, String baseUrl) {
}
