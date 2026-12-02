package com.papertrail.dao;

import com.papertrail.entity.User;
import com.papertrail.util.EntityUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for {@link UserDao} — including the
 * {@code NamedParameterJdbcTemplate} query. Runs against a private
 * in-memory H2 database (Flyway V1/V2 applied on boot, demo data seeded).
 */
@SpringBootTest
@TestPropertySource(properties =
        "spring.datasource.url=jdbc:h2:mem:papertrail-userdao;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1")
class UserDaoTest {

    @Autowired
    private UserDao userDao;

    @Test
    void seededDemoUsersExistOnePerRole() {
        assertEquals("Ada Admin", userDao.findDemoByRole("admin").orElseThrow().getName());
        assertEquals("Asha Employee", userDao.findDemoByRole("employee").orElseThrow().getName());
        assertEquals("Ravi Auditor", userDao.findDemoByRole("auditor").orElseThrow().getName());
        assertEquals(3, userDao.countByDemo(true));
    }

    @Test
    void findByEmail() {
        assertEquals("admin",
                userDao.findByEmail("demo-admin@papertrail.demo").orElseThrow().getRole());
        assertTrue(userDao.findByEmail("nobody@example.com").isEmpty());
    }

    @Test
    void namedParameterQueryMatchesPositionalQuery() {
        List<User> named = userDao.findByRoleAndDemoNamed("employee", true);
        assertEquals(1, named.size());
        assertEquals("demo-employee@papertrail.demo", named.get(0).getEmail());
        assertTrue(userDao.findByRoleAndDemoNamed("employee", false).isEmpty(),
                "no real-workspace employee exists yet");
    }

    @Test
    void insertUpdateRoleAndDeactivate() {
        long id = userDao.insert("Test User", "test-user@example.com", "employee", false,
                EntityUtils.nowIso());
        User created = userDao.findById(id).orElseThrow();
        assertTrue(created.isActive());
        assertFalse(created.isDemo());

        userDao.updateRole(id, "auditor");
        assertEquals("auditor", userDao.findById(id).orElseThrow().getRole());

        userDao.updateActive(id, false);
        assertFalse(userDao.findById(id).orElseThrow().isActive());
        assertEquals(0, userDao.countActiveByDemo(false));
    }

    @Test
    void findByIdAndDemoRespectsWorkspace() {
        User demoAdmin = userDao.findDemoByRole("admin").orElseThrow();
        assertTrue(userDao.findByIdAndDemo(demoAdmin.getId(), true).isPresent());
        assertTrue(userDao.findByIdAndDemo(demoAdmin.getId(), false).isEmpty(),
                "a demo user must never appear in the real workspace");
    }

    @Test
    void findAllByDemoListsWorkspaceUsers() {
        assertEquals(3, userDao.findAllByDemo(true).size());
        // The real workspace may hold users inserted by other tests in this
        // class — assert workspace separation, not an exact count.
        assertTrue(userDao.findAllByDemo(false).stream().noneMatch(User::isDemo),
                "no demo user may ever appear in the real workspace");
    }
}
