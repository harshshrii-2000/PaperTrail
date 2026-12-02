package com.papertrail.dao;

import com.papertrail.entity.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC data access for {@code users}.
 *
 * <p>All database access goes through Spring's {@link JdbcTemplate}, which is
 * Spring's JDBC abstraction: every call below becomes a
 * {@code java.sql.PreparedStatement} execution with the parameters bound
 * safely (no string-concatenated SQL anywhere).
 */
@Repository
public class UserDao implements GenericDao<User, Long> {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public UserDao(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    /** Maps a users row to a {@link User}. */
    static final RowMapper<User> MAPPER = (rs, n) -> {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setName(rs.getString("name"));
        u.setEmail(rs.getString("email"));
        u.setRole(rs.getString("role"));
        u.setActive(rs.getInt("active") == 1);
        u.setDemo(rs.getInt("is_demo") == 1);
        u.setCreatedAt(rs.getString("created_at"));
        return u;
    };

    @Override
    public Optional<User> findById(Long id) {
        List<User> rows = jdbc.query("SELECT * FROM users WHERE id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<User> findAll() {
        return jdbc.query("SELECT * FROM users ORDER BY created_at DESC", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM users WHERE id = ?", id);
    }

    /** Find a user by email (any workspace — emails are globally unique). */
    public Optional<User> findByEmail(String email) {
        List<User> rows = jdbc.query("SELECT * FROM users WHERE email = ?", MAPPER, email);
        return rows.stream().findFirst();
    }

    /** Find the active demo user for a role (used by demo login). */
    public Optional<User> findDemoByRole(String role) {
        List<User> rows = jdbc.query(
                "SELECT * FROM users WHERE role = ? AND is_demo = 1 AND active = 1", MAPPER, role);
        return rows.stream().findFirst();
    }

    /** Find a user inside one workspace (demo or real). */
    public Optional<User> findByIdAndDemo(Long id, boolean demo) {
        List<User> rows = jdbc.query(
                "SELECT * FROM users WHERE id = ? AND is_demo = ?", MAPPER, id, demo ? 1 : 0);
        return rows.stream().findFirst();
    }

    /** List users of one workspace, newest first. */
    public List<User> findAllByDemo(boolean demo) {
        return jdbc.query("SELECT * FROM users WHERE is_demo = ? ORDER BY created_at DESC",
                MAPPER, demo ? 1 : 0);
    }

    /**
     * Named-parameter twin of {@link #findDemoByRole(String)} — {@code :role}
     * reads better than positional {@code ?} and parameter order can never be
     * mixed up as the query grows.
     */
    public List<User> findByRoleAndDemoNamed(String role, boolean demo) {
        Map<String, Object> params = Map.of("role", role, "demo", demo ? 1 : 0);
        return named.query(
                "SELECT * FROM users WHERE role = :role AND is_demo = :demo AND active = 1 " +
                "ORDER BY created_at DESC",
                params, MAPPER);
    }

    /** Insert a user; returns the generated id. */
    public long insert(String name, String email, String role, boolean demo, String createdAt) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users (name, email, role, is_demo, created_at) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, role);
            ps.setInt(4, demo ? 1 : 0);
            ps.setString(5, createdAt);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** Change a user's role. */
    public void updateRole(Long id, String role) {
        jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, id);
    }

    /** Activate / deactivate a user. */
    public void updateActive(Long id, boolean active) {
        jdbc.update("UPDATE users SET active = ? WHERE id = ?", active ? 1 : 0, id);
    }

    /** Count users in one workspace. */
    public long countByDemo(boolean demo) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE is_demo = ?",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }

    /** Count active users in one workspace (auditor KPI). */
    public long countActiveByDemo(boolean demo) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE is_demo = ? AND active = 1",
                Long.class, demo ? 1 : 0);
        return n == null ? 0 : n;
    }
}
