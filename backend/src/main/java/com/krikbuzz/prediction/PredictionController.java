package com.krikbuzz.prediction;

import com.krikbuzz.feed.LiveFeedService;
import com.krikbuzz.match.Ball;
import com.krikbuzz.match.BallStore;
import com.krikbuzz.match.MatchSummary;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/{id}")
public class PredictionController {
    public record PredictionRequest(Integer innings, Integer over, String bucket) {
    }

    private final PredictionRepository repo;
    private final LiveFeedService feed;
    private final BallStore store;

    public PredictionController(PredictionRepository repo, LiveFeedService feed, BallStore store) {
        this.repo = repo;
        this.feed = feed;
        this.store = store;
    }

    /**
     * Predict the runs bucket of an over. "over" is 1-based, the same numbering as the "over" field of a ball.
     * Allowed until the first ball of that over is bowled. One prediction per fan per over.
     */
    @PostMapping("/predictions")
    public ResponseEntity<?> predict(@PathVariable String id, @RequestBody PredictionRequest r,
                                     @AuthenticationPrincipal Jwt jwt) {
        MatchSummary match = feed.match(id).orElse(null);
        if (match == null) return error(404, "This match is not live right now.", null);
        if (match.maxOvers() == null) return error(422, "Predictions are only available for limited-overs matches.", null);
        if ("Finished".equals(match.status())) return error(409, "This match has finished.", "LOCKED");
        if (r.innings() == null || r.over() == null || r.bucket() == null)
            return error(400, "Send innings, over and bucket.", null);
        String bucket = PredictionService.normalize(r.bucket());
        if (bucket == null) return error(400, "bucket must be 0-5, 6-10 or 11+.", null);
        int innings = r.innings(), over = r.over();
        if (innings < 1 || innings > 2 || over < 1 || over > match.maxOvers())
            return error(400, "That innings or over does not exist in this match.", null);

        int currentInnings = store.last(id).map(Ball::innings).orElse(1);
        if (innings < currentInnings || store.hasBall(id, innings, over))
            return error(409, "That over has already started, so predictions for it are locked.", "LOCKED");

        try {
            repo.insert(id, UUID.fromString(jwt.getSubject()), innings, over, bucket);
        } catch (DuplicateKeyException e) {
            return error(409, "You have already predicted this over.", "ALREADY_PREDICTED");
        } catch (DataIntegrityViolationException e) {
            return error(401, "Your account no longer exists. Please log in again.", null);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("innings", innings);
        body.put("over", over);
        body.put("bucket", bucket);
        return ResponseEntity.status(201).body(body);
    }

    /** The logged-in fan's own predictions for this match, with points once scored. */
    @GetMapping("/predictions/mine")
    public Map<String, List<Map<String, Object>>> mine(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("predictions", repo.mine(id, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/leaderboard")
    public Map<String, List<Map<String, Object>>> leaderboard(@PathVariable String id) {
        return Map.of("leaderboard", repo.leaderboard(id));
    }

    private static ResponseEntity<?> error(int status, String message, String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        if (code != null) body.put("code", code);
        return ResponseEntity.status(status).body(body);
    }
}
