package com.krikbuzz.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** All SQL for the app_users table. Passwords are stored only as BCrypt hashes. */
@Repository
public class UserRepository {
    private static final RowMapper<AppUser> MAP = (rs, i) -> new AppUser(
            rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("name"),
            rs.getString("password_hash"), rs.getString("role"), rs.getBoolean("email_confirmed"));

    /** The pending email code of an account: a keyed hash (never the code), when it expires, wrong tries so far. */
    public record CodeState(String hash, Instant expires, int attempts) {
    }

    /** One row of the admin's user list. */
    public record Account(long uid, String name, String username, String email, String role, boolean verified,
                          boolean blocked, boolean online, Instant lastSeen) {
    }

    /** A user counts as online if the site heard from them this recently. The page checks in every minute. */
    private static final long ONLINE_SECONDS = 120;

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<AppUser> findByEmail(String email) {
        return jdbc.query("select * from app_users where email = ?", MAP, email).stream().findFirst();
    }

    public Optional<AppUser> findById(UUID id) {
        return jdbc.query("select * from app_users where id = ?", MAP, id).stream().findFirst();
    }

    /** Throws DuplicateKeyException when the email is already registered. */
    public void insert(AppUser u, String codeHash, Instant codeExpires) {
        Timestamp expires = codeExpires == null ? null : Timestamp.from(codeExpires);
        Long oldUid = jdbc.query("select uid from deleted_accounts where email_hash = ?",
                (rs, i) -> rs.getLong(1), emailHash(u.email())).stream().findFirst().orElse(null);
        if (oldUid == null) {
            jdbc.update("insert into app_users (id, email, name, password_hash, role, email_confirmed, "
                            + "confirm_token_hash, confirm_expires) values (?, ?, ?, ?, ?, ?, ?, ?)",
                    u.id(), u.email(), u.name(), u.passwordHash(), u.role(), u.emailConfirmed(), codeHash, expires);
        } else {
            // This email had an account before, so it gets the same player ID back.
            jdbc.update("insert into app_users (id, email, name, password_hash, role, email_confirmed, "
                            + "confirm_token_hash, confirm_expires, uid) overriding system value "
                            + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    u.id(), u.email(), u.name(), u.passwordHash(), u.role(), u.emailConfirmed(), codeHash, expires,
                    oldUid);
        }
    }

    /** Removes the account, picture and predictions (by cascade), remembering only which uid the email had. */
    @Transactional
    public void delete(AppUser u) {
        Long uid = jdbc.queryForObject("select uid from app_users where id = ?", Long.class, u.id());
        String hash = emailHash(u.email());
        jdbc.update("delete from deleted_accounts where email_hash = ?", hash);
        jdbc.update("insert into deleted_accounts (email_hash, uid) values (?, ?)", hash, uid);
        jdbc.update("delete from app_users where id = ?", u.id());
    }

    public boolean isBlocked(UUID id) {
        return jdbc.query("select blocked from app_users where id = ?", (rs, i) -> rs.getBoolean(1), id)
                .stream().findFirst().orElse(false);
    }

    /** False when the account is gone or blocked. Otherwise notes that the user is here. */
    public boolean seen(UUID id) {
        boolean allowed = !jdbc.query("select 1 from app_users where id = ? and blocked = false",
                (rs, i) -> 1, id).isEmpty();
        if (allowed) {
            Instant now = Instant.now();
            // At most one write every 30 seconds per user
            jdbc.update("update app_users set last_seen_at = ? where id = ? "
                            + "and (last_seen_at is null or last_seen_at < ?)",
                    Timestamp.from(now), id, Timestamp.from(now.minusSeconds(30)));
        }
        return allowed;
    }

    public void markOffline(UUID id) {
        jdbc.update("update app_users set last_seen_at = null where id = ?", id);
    }

    public List<Account> all() {
        Instant onlineSince = Instant.now().minus(ONLINE_SECONDS, ChronoUnit.SECONDS);
        return jdbc.query("select * from app_users order by uid", (rs, i) -> {
            Timestamp t = rs.getTimestamp("last_seen_at");
            Instant lastSeen = t == null ? null : t.toInstant();
            boolean blocked = rs.getBoolean("blocked");
            String username = rs.getString("username");
            return new Account(rs.getLong("uid"), rs.getString("name"),
                    username == null ? rs.getString("name") : username, rs.getString("email"), rs.getString("role"),
                    rs.getBoolean("email_confirmed"), blocked,
                    !blocked && lastSeen != null && lastSeen.isAfter(onlineSince), lastSeen);
        });
    }

    /** Admins cannot be blocked. Returns false when there is no such fan. */
    public boolean setBlocked(long uid, boolean blocked) {
        return jdbc.update("update app_users set blocked = ? where uid = ? and role <> 'admin'", blocked, uid) > 0;
    }

    private static String emailHash(String email) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(email.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public CodeState codeState(UUID id) {
        return jdbc.query("select confirm_token_hash, confirm_expires, confirm_attempts from app_users where id = ?",
                (rs, i) -> {
                    Timestamp t = rs.getTimestamp("confirm_expires");
                    return new CodeState(rs.getString("confirm_token_hash"), t == null ? null : t.toInstant(),
                            rs.getInt("confirm_attempts"));
                }, id).stream().findFirst().orElse(new CodeState(null, null, 0));
    }

    /** Stores a new code and resets the wrong-try counter. */
    public void setConfirmCode(UUID id, String hash, Instant expires) {
        jdbc.update("update app_users set confirm_token_hash = ?, confirm_expires = ?, confirm_attempts = 0 where id = ?",
                hash, Timestamp.from(expires), id);
    }

    public void addAttempt(UUID id) {
        jdbc.update("update app_users set confirm_attempts = confirm_attempts + 1 where id = ?", id);
    }

    public void markConfirmed(UUID id) {
        jdbc.update("update app_users set email_confirmed = true, confirm_token_hash = null, "
                + "confirm_expires = null, confirm_attempts = 0 where id = ?", id);
    }
}
