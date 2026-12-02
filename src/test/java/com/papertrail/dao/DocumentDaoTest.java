package com.papertrail.dao;

import com.papertrail.dto.DocumentDetail;
import com.papertrail.entity.Document;
import com.papertrail.entity.User;
import com.papertrail.util.EntityUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for {@link DocumentDao} — the JDBC layer behind the
 * document listing, search, versioning and soft delete. Runs against a
 * private in-memory H2 database (Flyway V1/V2 applied on boot, demo data
 * seeded), so no real database or file is touched.
 */
@SpringBootTest
@TestPropertySource(properties =
        "spring.datasource.url=jdbc:h2:mem:papertrail-docdao;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1")
class DocumentDaoTest {

    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private DocumentVersionDao versionDao;
    @Autowired
    private UserDao userDao;

    @Test
    void seededDemoWorkspaceHasThreeDocuments() {
        assertEquals(3, documentDao.countActiveByDemo(true),
                "DemoSeeder inserts 3 demo documents");
        assertEquals(0, documentDao.countActiveByDemo(false),
                "the real workspace starts empty");
    }

    @Test
    void insertAndFindById() {
        User emp = userDao.findDemoByRole("employee").orElseThrow();
        long id = documentDao.insert("Test Doc", "desc", null, "t1,t2",
                emp.getId(), true, EntityUtils.nowIso());
        Document found = documentDao.findByIdAndDemo(id, true).orElseThrow();
        assertEquals("Test Doc", found.getTitle());
        assertEquals("t1,t2", found.getTags());
        assertEquals(emp.getId(), found.getOwnerId());
        assertEquals(1, found.getCurrentVersion());
        assertFalse(found.isDeleted());
    }

    @Test
    void searchFindsByTitleAndTag() {
        List<Document> byTitle = documentDao.search(true, "Financial", null, null, null, false, 10, 0);
        assertEquals(1, byTitle.size());
        assertEquals("Q3 Financial Report", byTitle.get(0).getTitle());

        List<Document> byTag = documentDao.search(true, null, null, "legal", null, false, 10, 0);
        assertEquals(1, byTag.size());
        assertEquals("Vendor Agreement — Acme Corp", byTag.get(0).getTitle());

        assertEquals(1, documentDao.countSearch(true, "Financial", null, null, null, false));
        assertTrue(documentDao.search(true, "zzz-no-match", null, null, null, false, 10, 0).isEmpty());
    }

    @Test
    void searchRespectsMineFilter() {
        User admin = userDao.findDemoByRole("admin").orElseThrow();
        User emp = userDao.findDemoByRole("employee").orElseThrow();
        // Seeded docs belong to admin (1) and employee (2).
        assertEquals(1, documentDao.search(true, null, null, null, admin.getId(), false, 10, 0).size());
        assertEquals(2, documentDao.search(true, null, null, null, emp.getId(), false, 10, 0).size());
    }

    @Test
    void findDocumentWithVersionsJoinsInOneQuery() {
        Document handbook = documentDao.search(true, "Handbook", null, null, null, false, 10, 0)
                .get(0);
        Optional<DocumentDetail> detail =
                documentDao.findDocumentWithVersions(handbook.getId(), true);
        assertTrue(detail.isPresent());
        assertEquals("Employee Handbook 2026", detail.get().document().getTitle());
        assertEquals(1, detail.get().versions().size());
        assertEquals("handbook-2026.pdf", detail.get().versions().get(0).getFileName());

        Document vendor = documentDao.search(true, "Vendor", null, null, null, false, 10, 0).get(0);
        Optional<DocumentDetail> vendorDetail =
                documentDao.findDocumentWithVersions(vendor.getId(), true);
        assertEquals(3, vendorDetail.orElseThrow().versions().size(),
                "Vendor Agreement has 3 seeded versions");
        assertEquals(3, vendorDetail.get().versions().get(0).getVersionNo(),
                "versions arrive newest-first");
    }

    @Test
    void softDeleteHidesAndRestoreBringsBack() {
        User emp = userDao.findDemoByRole("employee").orElseThrow();
        long id = documentDao.insert("Delete Me", "", null, "", emp.getId(), true, EntityUtils.nowIso());
        documentDao.softDelete(id, EntityUtils.nowIso());
        assertTrue(documentDao.findByIdAndDemo(id, true).orElseThrow().isDeleted());
        assertTrue(documentDao.search(true, "Delete Me", null, null, null, false, 10, 0).isEmpty(),
                "soft-deleted rows stay out of normal search");
        documentDao.restore(id, EntityUtils.nowIso());
        assertFalse(documentDao.findByIdAndDemo(id, true).orElseThrow().isDeleted());
        assertEquals(1, documentDao.search(true, "Delete Me", null, null, null, false, 10, 0).size());
    }

    @Test
    void updateCurrentVersionAdvances() {
        Document handbook = documentDao.search(true, "Handbook", null, null, null, false, 10, 0)
                .get(0);
        documentDao.updateCurrentVersion(handbook.getId(), 2, EntityUtils.nowIso());
        assertEquals(2, documentDao.findByIdAndDemo(handbook.getId(), true)
                .orElseThrow().getCurrentVersion());
    }

    @Test
    void duplicateDetectionFindsSameChecksumSameOwner() {
        User emp = userDao.findDemoByRole("employee").orElseThrow();
        Document vendor = documentDao.search(true, "Vendor", null, null, null, false, 10, 0).get(0);
        String checksum = versionDao.findByDocumentDesc(vendor.getId()).get(0).getChecksum();
        assertTrue(versionDao.findDuplicateDocument(true, checksum, emp.getId()).isPresent(),
                "same bytes + same owner = duplicate");
        assertTrue(versionDao.findDuplicateDocument(true, checksum, 999999L).isEmpty(),
                "same bytes, different owner = not a duplicate");
        assertTrue(versionDao.findDuplicateDocument(true, "deadbeef", emp.getId()).isEmpty());
    }
}
