package com.krikbuzz.feed;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Thin wrapper around the Sportmonks Cricket v2 API. The token never leaves the server. */
@Component
public class SportmonksClient {
    private final RestClient http;
    private final String token;
    private final AtomicLong calls = new AtomicLong();

    public SportmonksClient(SportmonksProperties props, RestClient.Builder builder) {
        this.token = props.token() == null ? "" : props.token().trim();
        this.http = builder.baseUrl(props.baseUrl()).build();
    }

    public boolean configured() {
        return !token.isBlank();
    }

    public long calls() {
        return calls.get();
    }

    public JsonNode get(String path, String include) {
        return get(path, include, Map.of());
    }

    public JsonNode get(String path, String include, Map<String, String> queryParams) {
        calls.incrementAndGet();
        return http.get()
                .uri(u -> {
                    var uri = u.path(path).queryParam("api_token", token);
                    if (include != null && !include.isBlank()) uri.queryParam("include", include);
                    queryParams.forEach((name, value) -> uri.queryParam(name, value));
                    return uri.build();
                })
                .retrieve()
                .body(JsonNode.class);
    }

    /** Removes the token from any text before it is logged or returned to a browser. */
    public String scrub(String text) {
        if (text == null) return null;
        return configured() ? text.replace(token, "***") : text;
    }
}
