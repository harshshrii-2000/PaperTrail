package com.papertrail.dao;

import com.papertrail.entity.Session;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JDBC data access for {@code sessions} (opaque server-side tokens). */
@Repository
public class SessionDao implements GenericDao<Session, Long> {

    private final JdbcTemplate jdbc;

    public SessionDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static final RowMapper<Session> MAPPER = (rs, n) -> {
        Session s = new Session();
        s.setId(rs.getLong("id"));
        s.setUserId(rs.getLong("user_id"));
        s.setToken(rs.getString("token"));
        s.setExpiresAt(rs.getString("expires_at"));
        s.setCreatedAt(rs.getString("created_at"));
        return s;
    };

    @Override
    public Optional<Session> findById(Long id) {
        List<Session> rows = jdbc.query("SELECT * FROM sessions WHERE id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<Session> findAll() {
        return jdbc.query("SELECT * FROM sessions", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM sessions", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM sessions WHERE id = ?", id);
    }

    /** Find a session by its token. */
    public Optional<Session> findByToken(String token) {
        List<Session> rows = jdbc.query("SELECT * FROM sessions WHERE token = ?", MAPPER, token);
        return rows.stream().findFirst();
    }

    /** Insert a session row. */
    public void insert(Long userId, String token, String expiresAt, String createdAt) {
        jdbc.update("INSERT INTO sessions (user_id, token, expires_at, created_at) VALUES (?, ?, ?, ?)",
                userId, token, expiresAt, createdAt);
    }

    /** Revoke one session. */
    public void deleteByToken(String token) {
        jdbc.update("DELETE FROM sessions WHERE token = ?", token);
    }

    /** Revoke all sessions of a user (single active session per user). */
    public void deleteByUserId(Long userId) {
        jdbc.update("DELETE FROM sessions WHERE user_id = ?", userId);
    }
}
