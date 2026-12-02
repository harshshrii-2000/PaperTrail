package com.papertrail.dao;

import com.papertrail.entity.Category;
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

/** JDBC data access for {@code categories}. */
@Repository
public class CategoryDao implements GenericDao<Category, Long> {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public CategoryDao(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    static final RowMapper<Category> MAPPER = (rs, n) -> {
        Category c = new Category();
        c.setId(rs.getLong("id"));
        c.setName(rs.getString("name"));
        c.setDescription(rs.getString("description"));
        c.setDemo(rs.getInt("is_demo") == 1);
        return c;
    };

    @Override
    public Optional<Category> findById(Long id) {
        List<Category> rows = jdbc.query("SELECT * FROM categories WHERE id = ?", MAPPER, id);
        return rows.stream().findFirst();
    }

    @Override
    public List<Category> findAll() {
        return jdbc.query("SELECT * FROM categories ORDER BY name", MAPPER);
    }

    @Override
    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM categories", Long.class);
        return n == null ? 0 : n;
    }

    @Override
    public void deleteById(Long id) {
        jdbc.update("DELETE FROM categories WHERE id = ?", id);
    }

    /** All categories of one workspace, alphabetical. */
    public List<Category> findAllByDemo(boolean demo) {
        return jdbc.query("SELECT * FROM categories WHERE is_demo = ? ORDER BY name",
                MAPPER, demo ? 1 : 0);
    }

    /** One category inside one workspace. */
    public Optional<Category> findByIdAndDemo(Long id, boolean demo) {
        List<Category> rows = jdbc.query("SELECT * FROM categories WHERE id = ? AND is_demo = ?",
                MAPPER, id, demo ? 1 : 0);
        return rows.stream().findFirst();
    }

    /** Name lookup inside one workspace (uniqueness check). */
    public Optional<Category> findByNameAndDemo(String name, boolean demo) {
        List<Category> rows = jdbc.query("SELECT * FROM categories WHERE name = ? AND is_demo = ?",
                MAPPER, name, demo ? 1 : 0);
        return rows.stream().findFirst();
    }

    /**
     * Named-parameter twin of {@link #findByNameAndDemo(String, boolean)} —
     * the SQL names its parameters instead of counting question marks.
     */
    public Optional<Category> findByNameAndDemoNamed(String name, boolean demo) {
        Map<String, Object> params = Map.of("name", name, "demo", demo ? 1 : 0);
        List<Category> rows = named.query(
                "SELECT * FROM categories WHERE name = :name AND is_demo = :demo",
                params, MAPPER);
        return rows.stream().findFirst();
    }

    /** Insert a category; returns the generated id. */
    public long insert(String name, String description, boolean demo) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO categories (name, description, is_demo) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setInt(3, demo ? 1 : 0);
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    /** Rename / re-describe a category. */
    public void update(Long id, String name, String description) {
        jdbc.update("UPDATE categories SET name = COALESCE(?, name), description = COALESCE(?, description) WHERE id = ?",
                name, description, id);
    }

    /** Unassign a deleted category from all documents (SET NULL semantics). */
    public void unassignFromDocuments(Long categoryId) {
        jdbc.update("UPDATE documents SET category_id = NULL WHERE category_id = ?", categoryId);
    }
}
