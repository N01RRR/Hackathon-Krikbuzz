package com.krikbuzz.auth;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** All SQL for the app_users table. Passwords are stored only as BCrypt hashes. */
@Repository
public class UserRepository {
    private static final RowMapper<AppUser> MAP = (rs, i) -> new AppUser(
            rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("name"),
            rs.getString("password_hash"), rs.getString("role"), rs.getBoolean("email_confirmed"));

    /** The pending email code of an account: a keyed hash (never the code), when it expires, wrong tries so far. */
    public record CodeState(String hash, Instant expires, int attempts) {
    }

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
        jdbc.update("insert into app_users (id, email, name, password_hash, role, email_confirmed, "
                        + "confirm_token_hash, confirm_expires) values (?, ?, ?, ?, ?, ?, ?, ?)",
                u.id(), u.email(), u.name(), u.passwordHash(), u.role(), u.emailConfirmed(), codeHash,
                codeExpires == null ? null : Timestamp.from(codeExpires));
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
