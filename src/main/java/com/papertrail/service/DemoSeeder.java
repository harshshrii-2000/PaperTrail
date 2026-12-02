package com.papertrail.service;

import com.papertrail.dao.AuditLogDao;
import com.papertrail.dao.CategoryDao;
import com.papertrail.dao.DocumentDao;
import com.papertrail.dao.DocumentVersionDao;
import com.papertrail.dao.UserDao;
import com.papertrail.entity.AuditEvent;
import com.papertrail.entity.Category;
import com.papertrail.entity.User;
import com.papertrail.util.FileUtil;
import com.papertrail.util.PdfUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * One-time demo seeder. Flyway (V1/V2) creates the schema, the permission
 * catalog, the role matrix, the 3 demo users, and the 5 demo categories;
 * this component then inserts the 3 demo documents with <em>real</em> sample
 * PDFs written to {@code data/uploads/seed/} (true SHA-256 checksums stored
 * per version) plus the 13 matching audit events — exactly like the reference
 * implementation.
 *
 * <p>Idempotent: when demo documents already exist, seeding is a no-op.
 * Deleting the {@code data/} directory resets everything to pristine.
 */
@Component
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    /** Characters of the SHA-256 shown in seeded audit details. */
    private static final int CHECKSUM_PREVIEW_LENGTH = 12;
    /** Seconds between seeded audit events (spreads the trail over hours). */
    private static final int SEED_EVENT_STEP_SECONDS = 3600;
    /** Seconds after an upload before its seeded DOWNLOAD event. */
    private static final int SEED_DOWNLOAD_DELAY_SECONDS = 600;

    private final UserDao userDao;
    private final CategoryDao categoryDao;
    private final DocumentDao documentDao;
    private final DocumentVersionDao versionDao;
    private final AuditLogDao auditLogDao;
    private final Path uploadDir;

    public DemoSeeder(UserDao userDao, CategoryDao categoryDao, DocumentDao documentDao,
                      DocumentVersionDao versionDao, AuditLogDao auditLogDao,
                      @Value("${app.upload.dir:./data/uploads}") String uploadDir) {
        this.userDao = userDao;
        this.categoryDao = categoryDao;
        this.documentDao = documentDao;
        this.versionDao = versionDao;
        this.auditLogDao = auditLogDao;
        this.uploadDir = Paths.get(uploadDir);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Idempotency gate: seed only once.
        if (documentDao.countActiveByDemo(true) > 0 || countAllDemo() > 0) {
            return;
        }
        try {
            seed();
            log.info("[db] seeded demo workspace: 3 users, 3 documents, versions, audit events");
        } catch (Exception e) {
            log.error("[db] demo seed failed", e);
            throw new IllegalStateException("Demo seeding failed", e);
        }
    }

    private long countAllDemo() {
        // Any demo document row at all (including soft-deleted) means seeded.
        return documentDao.findAll().stream().filter(d -> d.isDemo()).count();
    }

    private void seed() throws Exception {
        User admin = userDao.findDemoByRole("admin").orElseThrow();
        User emp = userDao.findDemoByRole("employee").orElseThrow();
        User auditor = userDao.findDemoByRole("auditor").orElseThrow();

        Path seedDir = uploadDir.resolve("seed");
        Files.createDirectories(seedDir);

        List<SeedDoc> docs = List.of(
                new SeedDoc("Q3 Financial Report",
                        "Quarterly financial summary for board review.",
                        "Finance", "finance,q3,board", emp,
                        List.of(new SeedVer(1, "q3-report-v1.pdf", "2026-09-28T09:12:00Z"),
                                new SeedVer(2, "q3-report-v2.pdf", "2026-10-02T14:40:00Z"))),
                new SeedDoc("Employee Handbook 2026",
                        "Company policies, leave rules, and code of conduct.",
                        "HR", "hr,policy,handbook", admin,
                        List.of(new SeedVer(1, "handbook-2026.pdf", "2026-08-15T10:00:00Z"))),
                new SeedDoc("Vendor Agreement — Acme Corp",
                        "Signed master services agreement.",
                        "Legal", "legal,contract,vendor", emp,
                        List.of(new SeedVer(1, "acme-msa-v1.pdf", "2026-09-10T11:30:00Z"),
                                new SeedVer(2, "acme-msa-v2.pdf", "2026-09-20T16:05:00Z"),
                                new SeedVer(3, "acme-msa-v3.pdf", "2026-10-01T09:55:00Z"))));

        Instant t = Instant.parse("2026-10-03T08:00:00Z");
        // The whole seeded trail is collected and written with ONE JDBC batch
        // (AuditLogDao.batchInsert) instead of N individual inserts.
        List<AuditEvent> trail = new ArrayList<>();
        for (SeedDoc d : docs) {
            Category cat = categoryDao.findByNameAndDemoNamed(d.category, true).orElseThrow();
            long docId = documentDao.insert(d.title, d.desc, cat.getId(), d.tags,
                    d.owner.getId(), true, t.toString());
            for (SeedVer v : d.versions) {
                // Write real sample bytes so demo downloads work; store the true checksum.
                byte[] bytes = PdfUtil.seedPdf(d.title, v.n, v.name);
                Files.write(seedDir.resolve(v.name), bytes);
                String sum = FileUtil.sha256Of(seedDir.resolve(v.name));
                versionDao.insert(docId, v.n, "seed/" + v.name, v.name,
                        bytes.length, sum, d.owner.getId(), v.at);
                trail.add(event(d.owner.getId(), d.owner.getName(), "DOCUMENT_UPLOADED",
                        "DOCUMENT", docId,
                        "{\"version\":" + v.n + ",\"checksum\":\"" + sum.substring(0, CHECKSUM_PREVIEW_LENGTH) + "…\"}",
                        "192.168.1.10", v.at));
            }
            t = t.plusSeconds(SEED_EVENT_STEP_SECONDS);
            String at = t.toString();
            trail.add(event(auditor.getId(), auditor.getName(), "DOCUMENT_VIEWED",
                    "DOCUMENT", docId, "{\"access_type\":\"VIEW\"}", "192.168.1.44", at));
            trail.add(event(emp.getId(), emp.getName(), "DOCUMENT_DOWNLOADED",
                    "DOCUMENT", docId,
                    "{\"access_type\":\"DOWNLOAD\",\"version\":" + d.versions.size() + "}",
                    "192.168.1.10", t.plusSeconds(SEED_DOWNLOAD_DELAY_SECONDS).toString()));
        }
        trail.add(event(admin.getId(), admin.getName(), "USER_CREATED",
                "USER", auditor.getId(),
                "{\"username\":\"demo-auditor@papertrail.demo\",\"role\":\"auditor\"}",
                "192.168.1.2", "2026-09-25T09:00:00Z"));
        auditLogDao.batchInsert(trail);
    }

    /** Build one seeded audit event (written later by batchInsert). */
    private static AuditEvent event(Long actorId, String actorName, String action,
                                    String entityType, Long entityId, String details,
                                    String ip, String createdAt) {
        AuditEvent e = new AuditEvent();
        e.setActorId(actorId);
        e.setActorName(actorName);
        e.setAction(action);
        e.setEntityType(entityType);
        e.setEntityId(entityId);
        e.setDetails(details);
        e.setIp(ip);
        e.setDemo(true);
        e.setCreatedAt(createdAt);
        return e;
    }

    /** One seeded document with its versions. */
    private record SeedDoc(String title, String desc, String category, String tags,
                           User owner, List<SeedVer> versions) {
    }

    /** One seeded version. */
    private record SeedVer(int n, String name, String at) {
    }
}
