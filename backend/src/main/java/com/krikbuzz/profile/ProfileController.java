package com.krikbuzz.profile;

import com.krikbuzz.chat.ModerationService;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** A fan can read their own profile and change their username and picture. Nobody can change a uid. */
@RestController
public class ProfileController {
    private static final Pattern USERNAME = Pattern.compile("[\\p{L}\\p{M}\\p{N}_. ]{3,20}");

    public record UsernameRequest(String username) {
    }

    public record PictureRequest(String image) {
    }

    private final ProfileRepository repo;
    private final ModerationService moderation;

    public ProfileController(ProfileRepository repo, ModerationService moderation) {
        this.repo = repo;
        this.moderation = moderation;
    }

    @GetMapping("/api/profile")
    public ResponseEntity<?> mine(@AuthenticationPrincipal Jwt jwt) {
        return repo.find(UUID.fromString(jwt.getSubject())).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(401, "Account no longer exists."));
    }

    /** Usernames need not be unique: the uid tells players apart. */
    @PutMapping("/api/profile")
    public ResponseEntity<?> rename(@RequestBody UsernameRequest r, @AuthenticationPrincipal Jwt jwt) {
        String username = r.username() == null ? "" : r.username().trim().replaceAll(" +", " ");
        if (!USERNAME.matcher(username).matches())
            return error(400, "Use 3 to 20 letters, numbers, spaces, dots or underscores.");
        if (moderation.abusive(username)) return error(422, "That username is not allowed.");
        repo.setUsername(UUID.fromString(jwt.getSubject()), username);
        return mine(jwt);
    }

    @PutMapping("/api/profile/avatar")
    public ResponseEntity<?> upload(@RequestBody PictureRequest r, @AuthenticationPrincipal Jwt jwt) {
        var picture = PictureCheck.read(r.image());
        if (picture.isEmpty()) return error(400, "Send a JPEG or PNG of at most 20 KB and 128 x 128 pixels.");
        repo.setPicture(UUID.fromString(jwt.getSubject()), picture.get());
        return mine(jwt);
    }

    @DeleteMapping("/api/profile/avatar")
    public ResponseEntity<?> remove(@AuthenticationPrincipal Jwt jwt) {
        repo.removePicture(UUID.fromString(jwt.getSubject()));
        return mine(jwt);
    }

    /** Public, as pictures show in chat and on leaderboards. The page adds ?v= so a new picture loads at once. */
    @GetMapping("/api/users/{uid}/avatar")
    public ResponseEntity<byte[]> picture(@PathVariable long uid) {
        return repo.picture(uid)
                .map(p -> ResponseEntity.ok().header("Content-Type", p.contentType())
                        .header("Cache-Control", "public, max-age=86400").body(p.data()))
                .orElseGet(() -> ResponseEntity.status(404).build());
    }

    private static ResponseEntity<?> error(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
