package com.papertrail.service;

import com.papertrail.dao.AuditLogDao;
import com.papertrail.entity.User;
import com.papertrail.util.EntityUtils;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Asynchronous audit writer (multithreading).
 *
 * <p>Audit + access logging runs on a dedicated fixed thread pool, so API
 * responses never block on log writes. The pool is bounded (4 threads) and
 * shuts down gracefully on application stop ({@code @PreDestroy} drains the
 * queue for up to 10 seconds before terminating).
 *
 * <p>Thread-safety: each log call builds an immutable snapshot of its
 * arguments and hands it to the pool — no shared mutable state, so no races.
 * {@link AuditLogDao#insert} itself never throws to the caller.
 */
@Service
public class AsyncAuditService implements AuditService {

    private static final Logger log = LoggerFactory.getLogger(AsyncAuditService.class);

    private final AuditLogDao auditLogDao;
    private final ExecutorService pool;

    public AsyncAuditService(AuditLogDao auditLogDao) {
        this.auditLogDao = auditLogDao;
        this.pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "papertrail-audit");
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public void log(User actor, String action, String entityType, Long entityId,
                    String detailsJson, String ip, boolean demo) {
        // Snapshot everything now — the caller may mutate its objects later.
        final Long actorId = actor == null ? null : actor.getId();
        final String actorName = actor == null ? "system" : actor.getName();
        final String at = EntityUtils.nowIso();
        pool.submit(() -> {
            try {
                auditLogDao.insert(actorId, actorName, action, entityType, entityId,
                        detailsJson == null ? "{}" : detailsJson,
                        ip == null ? "" : ip, demo, at);
            } catch (Exception e) {
                // Must never break the audited action.
                log.error("[audit] async write failed", e);
            }
        });
    }

    /** Graceful shutdown: drain queued writes, then terminate. */
    @PreDestroy
    @Override
    public void shutdown() {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
