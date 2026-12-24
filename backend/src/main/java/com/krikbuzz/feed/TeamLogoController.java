package com.krikbuzz.feed;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Team name (lower case) to logo address, from Sportmonks. Matching by name also covers matches archived
 * before logos existed, and the demo. Read once a day, so page views do not use up the API allowance.
 */
@RestController
public class TeamLogoController {
    private static final Logger log = LoggerFactory.getLogger(TeamLogoController.class);

    private final SportmonksClient client;
    private Map<String, String> logos = Map.of();
    private Instant nextRead = Instant.EPOCH;

    public TeamLogoController(SportmonksClient client) {
        this.client = client;
    }

    @GetMapping("/api/teams/logos")
    public synchronized Map<String, String> logos() {
        if (!client.configured() || Instant.now().isBefore(nextRead)) return logos;
        try {
            Map<String, String> found = new HashMap<>();
            int page = 1, last;
            do {
                JsonNode root = client.get("/teams", null, Map.of("page", String.valueOf(page)));
                for (JsonNode team : SportmonksMapper.items(root)) {
                    String name = team.path("name").asText("").trim().toLowerCase(Locale.ROOT);
                    String url = team.path("image_path").asText("");
                    if (!name.isEmpty() && url.startsWith("https://") && !url.contains("placeholder"))
                        found.put(name, url);
                }
                last = root.path("meta").path("last_page").asInt(1);
            } while (++page <= Math.min(last, 20));
            logos = Map.copyOf(found);
            nextRead = Instant.now().plusSeconds(86_400);
            log.info("Loaded {} team logos.", logos.size());
        } catch (Exception e) {
            nextRead = Instant.now().plusSeconds(300);
            log.warn("Could not load team logos: {}", client.scrub(e.getMessage()));
        }
        return logos;
    }
}
