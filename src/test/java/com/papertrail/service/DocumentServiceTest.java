package com.papertrail.service;

import com.papertrail.dao.CategoryDao;
import com.papertrail.dao.UserDao;
import com.papertrail.dto.DocumentDto;
import com.papertrail.entity.User;
import com.papertrail.exception.DuplicateDocumentException;
import com.papertrail.exception.PaperTrailException;
import com.papertrail.exception.ResourceNotFoundException;
import com.papertrail.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for {@link DocumentServiceImpl} — upload validation,
 * SHA-256 duplicate detection, versioning, soft delete/restore. Runs against
 * a private in-memory H2 database with uploads written to a temp directory.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:papertrail-docsvc;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1",
        "app.upload.dir=${java.io.tmpdir}/papertrail-test-uploads-docsvc"})
class DocumentServiceTest {

    @Autowired
    private DocumentService documents;
    @Autowired
    private UserDao userDao;
    @Autowired
    private CategoryDao categoryDao;

    private User employee() {
        return userDao.findDemoByRole("employee").orElseThrow();
    }

    private MockMultipartFile pdf(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "application/pdf", bytes);
    }

    @Test
    void createStoresVersionOne() {
        Long financeId = categoryDao.findByNameAndDemoNamed("Finance", true)
                .orElseThrow().getId();
        DocumentDto created = documents.create(employee(), pdf("q1.pdf", "hello pdf".getBytes()),
                "Q1 Report", "first quarter", financeId, "Finance,Q1", "127.0.0.1");
        assertEquals("Q1 Report", created.title());
        assertEquals(1, created.current_version());
        assertEquals("Finance", created.category());
        assertEquals(List.of("finance", "q1"), created.tags(),
                "tags are lowercased and split");
        assertFalse(created.deleted());
    }

    @Test
    void duplicateBytesRejectedWith409() {
        byte[] bytes = "same bytes twice".getBytes();
        documents.create(employee(), pdf("a.pdf", bytes), "First", "", null, "", "127.0.0.1");
        DuplicateDocumentException ex = assertThrows(DuplicateDocumentException.class,
                () -> documents.create(employee(), pdf("b.pdf", bytes),
                        "Second", "", null, "", "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void emptyFileAndBadTypeRejected() {
        assertThrows(ValidationException.class,
                () -> documents.create(employee(), pdf("empty.pdf", new byte[0]),
                        "Empty", "", null, "", "127.0.0.1"));
        assertThrows(ValidationException.class,
                () -> documents.create(employee(), pdf("no-title.pdf", "x".getBytes()),
                        "   ", "", null, "", "127.0.0.1"),
                "blank title is rejected");
        PaperTrailException typeEx = assertThrows(PaperTrailException.class,
                () -> documents.create(employee(),
                        new MockMultipartFile("file", "evil.exe",
                                "application/octet-stream", "x".getBytes()),
                        "Evil", "", null, "", "127.0.0.1"));
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, typeEx.getStatus(),
                "disallowed extension answers 415");
    }

    @Test
    void addVersionAppendsWithoutTouchingVersionOne() {
        DocumentDto created = documents.create(employee(), pdf("v.pdf", "v1 bytes".getBytes()),
                "Versioned", "", null, "", "127.0.0.1");
        DocumentDto v2 = documents.addVersion(employee(), created.id(),
                pdf("v.pdf", "v2 bytes".getBytes()), "127.0.0.1");
        assertEquals(2, v2.current_version());
        assertEquals(2, documents.listVersions(employee(), created.id()).size());
        assertEquals("v1 bytes".length(),
                documents.listVersions(employee(), created.id()).get(1).file_size(),
                "version 1 bytes are untouched (immutable versions)");
    }

    @Test
    void softDeleteHidesAndRestoreBringsBack() {
        DocumentDto created = documents.create(employee(), pdf("d.pdf", "x".getBytes()),
                "Doomed", "", null, "", "127.0.0.1");
        documents.softDelete(employee(), created.id(), "127.0.0.1");
        assertTrue(documents.search(employee(), "Doomed", null, null, false, false, 0, 10)
                        .content().isEmpty(),
                "soft-deleted documents stay out of search");
        // Note: get() by id still returns a soft-deleted document (the
        // reference behaviour — only search/download/edit hide it); the
        // deleted flag is what the UI uses to show it as deleted.
        assertTrue(documents.get(employee(), created.id(), "127.0.0.1").deleted());
        DocumentDto restored = documents.restore(employee(), created.id(), "127.0.0.1");
        assertFalse(restored.deleted());
        assertEquals("Doomed", documents.get(employee(), created.id(), "127.0.0.1").title());
    }

    @Test
    void unknownDocumentReadsAs404() {
        assertThrows(ResourceNotFoundException.class,
                () -> documents.get(employee(), 999999L, "127.0.0.1"));
    }

    @Test
    void unknownCategoryRejected() {
        assertThrows(ValidationException.class,
                () -> documents.create(employee(), pdf("c.pdf", "x".getBytes()),
                        "Bad Cat", "", 999999L, "", "127.0.0.1"));
    }
}
