package com.krikbuzz.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final SecureRandom RANDOM = new SecureRandom();

    public record SignupRequest(String email, String password, String name, boolean remember) {
    }

    public record LoginRequest(String email, String password, boolean remember) {
    }

    public record EmailRequest(String email) {
    }

    public record VerifyRequest(String email, String code, boolean remember) {
    }

    public record DeleteRequest(String password) {
    }

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final MailService mail;
    private final AuthProperties props;
    private final String dummyHash;

    public AuthController(UserRepository users, PasswordEncoder encoder, TokenService tokens, MailService mail,
                          AuthProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.mail = mail;
        this.props = props;
        this.dummyHash = encoder.encode("not-a-real-password"); // keeps login timing the same for unknown emails
    }

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody SignupRequest r) {
        String email = clean(r.email()).toLowerCase();
        String name = clean(r.name());
        if (!EMAIL.matcher(email).matches()) return error(400, "Enter a valid email address.", null);
        if (name.isEmpty() || name.length() > 60) return error(400, "Enter your name (up to 60 characters).", null);
        if (r.password() == null || r.password().length() < 8 || r.password().length() > 72)
            return error(400, "Password must be 8 to 72 characters.", null);

        boolean needsCode = props.requireEmailConfirmation();
        String code = needsCode ? newCode() : null;
        AppUser u = new AppUser(UUID.randomUUID(), email, name, encoder.encode(r.password()), "fan", !needsCode);
        try {
            users.insert(u, code == null ? null : hashCode(u.id(), code), needsCode ? codeExpiry() : null);
        } catch (DuplicateKeyException e) {
            return error(409, "An account with this email already exists.", null);
        }
        if (needsCode) {
            boolean sent = mail.sendCode(u, code);
            String msg = sent
                    ? "We emailed a 6-digit code to " + email + ". Enter it to finish signing up."
                    : "Your account was created, but we could not send the email. Use “Send a new code”.";
            return ResponseEntity.status(202).body(Map.of("message", msg, "needsVerification", true, "user", view(u)));
        }
        return ResponseEntity.status(201).body(Map.of("token", tokens.issue(u, r.remember()), "user", view(u)));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest r) {
        String email = clean(r.email()).toLowerCase();
        AppUser u = users.findByEmail(email).orElse(null);
        boolean ok = encoder.matches(r.password() == null ? "" : r.password(), u == null ? dummyHash : u.passwordHash());
        if (u == null || !ok) return error(401, "Wrong email or password.", null);
        if (!u.emailConfirmed()) return error(403, "Please verify your email first.", "EMAIL_NOT_CONFIRMED");
        if (users.isBlocked(u.id())) return blocked();
        return ResponseEntity.ok(Map.of("token", tokens.issue(u, r.remember()), "user", view(u)));
    }

    /** Checks the emailed code. On success the account is verified and the user is logged in. */
    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody VerifyRequest r) {
        String email = clean(r.email()).toLowerCase();
        String code = clean(r.code());
        AppUser u = users.findByEmail(email).orElse(null);
        if (u == null || u.emailConfirmed() || !code.matches("\\d{6}"))
            return error(400, "That code is not valid.", "INVALID_CODE");

        UserRepository.CodeState st = users.codeState(u.id());
        if (st.hash() == null || st.expires() == null || st.expires().isBefore(Instant.now()))
            return error(400, "That code has expired. Ask for a new one.", "CODE_EXPIRED");
        if (st.attempts() >= props.maxCodeAttempts())
            return error(429, "Too many wrong tries. Ask for a new code.", "TOO_MANY_ATTEMPTS");

        boolean match = MessageDigest.isEqual(hashCode(u.id(), code).getBytes(StandardCharsets.UTF_8),
                st.hash().getBytes(StandardCharsets.UTF_8));
        if (!match) {
            users.addAttempt(u.id());
            return error(400, "That code is not correct.", "INVALID_CODE");
        }
        users.markConfirmed(u.id());
        if (users.isBlocked(u.id())) return blocked();
        AppUser confirmed = new AppUser(u.id(), u.email(), u.name(), u.passwordHash(), u.role(), true);
        return ResponseEntity.ok(Map.of("token", tokens.issue(confirmed, r.remember()), "user", view(confirmed)));
    }

    /** Sends a fresh code. Always answers the same way, so it cannot reveal which emails are registered. */
    @PostMapping("/resend-confirmation")
    public ResponseEntity<?> resend(@RequestBody EmailRequest r) {
        users.findByEmail(clean(r.email()).toLowerCase()).filter(u -> !u.emailConfirmed()).ifPresent(u -> {
            Instant expires = users.codeState(u.id()).expires();
            boolean tooSoon = expires != null && expires.minus(props.codeMinutes(), ChronoUnit.MINUTES)
                    .plusSeconds(props.resendSeconds()).isAfter(Instant.now());
            if (tooSoon) return;
            String code = newCode();
            users.setConfirmCode(u.id(), hashCode(u.id(), code), codeExpiry());
            mail.sendCode(u, code);
        });
        return ResponseEntity.status(202).body(Map.of("message",
                "If that account needs verifying, we have sent a new code. Wait " + props.resendSeconds()
                        + " seconds before asking again."));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal Jwt jwt) {
        return users.findById(UUID.fromString(jwt.getSubject()))
                .<ResponseEntity<?>>map(u -> ResponseEntity.ok(view(u)))
                .orElse(error(401, "Account no longer exists.", null));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@AuthenticationPrincipal Jwt jwt) {
        users.markOffline(UUID.fromString(jwt.getSubject()));
        return ResponseEntity.ok(Map.of("message", "Logged out."));
    }

    /** Asks for the password again. A wrong one is a 403, because a 401 would make the page log out. */
    @PostMapping("/delete-account")
    public ResponseEntity<?> deleteAccount(@RequestBody DeleteRequest r, @AuthenticationPrincipal Jwt jwt) {
        AppUser u = users.findById(UUID.fromString(jwt.getSubject())).orElse(null);
        if (u == null) return error(401, "Account no longer exists.", null);
        if (u.role().equals("admin")) return error(400, "Admin accounts cannot be deleted here.", null);
        if (r.password() == null || !encoder.matches(r.password(), u.passwordHash()))
            return error(403, "Wrong password.", null);
        users.delete(u);
        return ResponseEntity.ok(Map.of("message", "Account deleted."));
    }

    private static ResponseEntity<?> blocked() {
        return error(403, "This account has been blocked.", "BLOCKED");
    }

    private Instant codeExpiry() {
        return Instant.now().plus(props.codeMinutes(), ChronoUnit.MINUTES);
    }

    private static Map<String, Object> view(AppUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id().toString());
        m.put("email", u.email());
        m.put("name", u.name());
        m.put("role", u.role());
        return m;
    }

    private static ResponseEntity<?> error(int status, String message, String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        if (code != null) body.put("code", code);
        return ResponseEntity.status(status).body(body);
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /** Keyed hash (HMAC) of the code, so a leaked database does not reveal the short codes. */
    private String hashCode(UUID userId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(props.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
