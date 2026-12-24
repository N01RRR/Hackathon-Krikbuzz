package com.krikbuzz.profile;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The public side of an account. The uid is made by the database and can never be updated. */
@Repository
public class ProfileRepository {
    public record Profile(long uid, String name, String username, String email, String role, Long avatar) {
    }

    public record Picture(String contentType, byte[] data) {
    }

    private final JdbcTemplate jdbc;

    public ProfileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Profile> find(UUID id) {
        return jdbc.query("select uid, name, coalesce(username, name) as username, email, role, avatar_v "
                        + "from app_users where id = ?",
                (rs, i) -> {
                    long v = rs.getLong("avatar_v");
                    Long avatar = rs.wasNull() ? null : v;
                    return new Profile(rs.getLong("uid"), rs.getString("name"), rs.getString("username"),
                            rs.getString("email"), rs.getString("role"), avatar);
                }, id).stream().findFirst();
    }

    public void setUsername(UUID id, String username) {
        jdbc.update("update app_users set username = ? where id = ?", username, id);
    }

    @Transactional
    public void setPicture(UUID id, Picture p) {
        jdbc.update("delete from user_avatars where user_id = ?", id);
        jdbc.update("insert into user_avatars (user_id, content_type, data) values (?, ?, ?)", id, p.contentType(), p.data());
        jdbc.update("update app_users set avatar_v = ? where id = ?", System.currentTimeMillis(), id);
    }

    @Transactional
    public void removePicture(UUID id) {
        jdbc.update("delete from user_avatars where user_id = ?", id);
        jdbc.update("update app_users set avatar_v = null where id = ?", id);
    }

    public Optional<Picture> picture(long uid) {
        return jdbc.query("select a.content_type, a.data from user_avatars a join app_users u on u.id = a.user_id "
                        + "where u.uid = ?",
                (rs, i) -> new Picture(rs.getString(1), rs.getBytes(2)), uid).stream().findFirst();
    }
}
