package com.papertrail.dao;

import com.papertrail.entity.OtpChallenge;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JDBC data access for {@code otp_challenges} (hashed one-time codes). */
@Repository
public class OtpChallengeDao implements GenericDao<OtpChallenge, Long> {

    private final JdbcTemplate jdbc;

    public OtpChallengeDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    static final RowMapper<OtpChallenge> MAPPER = (rs, n) -> {
        OtpChallenge c = new OtpChallenge();
        c.setId(rs.getLong("id"));
        c.setEmail(rs.getString("email"));
        c.setCodeHash(rs.getString("code_hash"));
        c.setExpiresAt(rs.getString("expires_at"));
        c.setAttempts(rs.getInt("attempts"));
        c.setConsumed(rs.getInt("consumed") == 1);
        c.setCreatedAt(rs.getString("created_at"));
        return c;
    };

    @Override
    public Optional<OtpChallenge> findById(Long id) {
        List<OtpChallenge> rows = jdbc.query("SELECT * FROM otp_challenges WHERE id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<OtpChallenge> findAll() {
        return jdbc.query("SELECT * FROM otp_challenges ORDER BY id DESC", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM otp_challenges", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM otp_challenges WHERE id = ?", id);
    }

    /** The newest still-open challenge for an email. */
    public Optional<OtpChallenge> findLatestOpen(String email) {
        List<OtpChallenge> rows = jdbc.query(
                "SELECT * FROM otp_challenges WHERE email = ? AND consumed = 0 ORDER BY id DESC LIMIT 1",
                MAPPER, email);
        return rows.stream().findFirst();
    }

    /** Store a new challenge (code stored as PBKDF2 hash only). */
    public void insert(String email, String codeHash, String expiresAt, String createdAt) {
        jdbc.update("INSERT INTO otp_challenges (email, code_hash, expires_at, created_at) VALUES (?, ?, ?, ?)",
                email, codeHash, expiresAt, createdAt);
    }

    /** Mark one challenge consumed. */
    public void consume(long id) {
        jdbc.update("UPDATE otp_challenges SET consumed = 1 WHERE id = ?", id);
    }

    /** Mark every open challenge for an email consumed (a new code replaces them). */
    public void consumeAllOpen(String email) {
        jdbc.update("UPDATE otp_challenges SET consumed = 1 WHERE email = ? AND consumed = 0", email);
    }

    /** Count one more wrong attempt. */
    public void incrementAttempts(long id) {
        jdbc.update("UPDATE otp_challenges SET attempts = attempts + 1 WHERE id = ?", id);
    }
}
