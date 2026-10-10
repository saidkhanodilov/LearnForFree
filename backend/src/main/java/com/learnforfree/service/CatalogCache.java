package com.learnforfree.service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.learnforfree.repo.LessonRepository;
import com.learnforfree.repo.SkillRepository;
import com.learnforfree.repo.UnitRepository;

/**
 * The course catalogue, kept in memory between requests.
 *
 * Learners read the catalogue on almost every page, while admins change it
 * rarely, so pages should not re-read every skill, unit and lesson each time.
 * The snapshot is dropped when a content change commits (see
 * {@link com.learnforfree.domain.CatalogChangeListener}) and, as a backstop for
 * other app instances, after a short TTL. One load serves both views: learners
 * see published skills only, admins see everything.
 */
@Component
public class CatalogCache {

    private record Snapshot(CatalogTree all, CatalogTree published, long loadedAtNanos) {
    }

    private final SkillRepository skills;
    private final UnitRepository units;
    private final LessonRepository lessons;
    private final long ttlNanos;

    /** Bumped on every invalidation, so a load that started before a change is never cached. */
    private final AtomicLong generation = new AtomicLong();
    private volatile Snapshot snapshot;

    public CatalogCache(SkillRepository skills, UnitRepository units, LessonRepository lessons,
                        @Value("${lff.catalog.cache-ttl:PT1M}") Duration ttl) {
        this.skills = skills;
        this.units = units;
        this.lessons = lessons;
        this.ttlNanos = ttl.toNanos();
    }

    /** The catalogue as a learner (published only) or an admin (everything) should see it. */
    CatalogTree tree(boolean includeUnpublished) {
        Snapshot current = current();
        return includeUnpublished ? current.all() : current.published();
    }

    /** Forgets the snapshot, so the next read reloads it from the database. */
    public void invalidate() {
        generation.incrementAndGet();
        snapshot = null;
    }

    /**
     * Like {@link #invalidate()}, but waits for the surrounding transaction to
     * commit. Otherwise a read that starts in between could reload the old rows
     * and cache them until the TTL expires.
     */
    public void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate();
                }
            });
        } else {
            invalidate();
        }
    }

    private Snapshot current() {
        Snapshot s = snapshot;
        if (fresh(s)) return s;
        // One loader at a time, so a cold cache does not trigger a burst of identical queries.
        synchronized (this) {
            s = snapshot;
            if (fresh(s)) return s;
            long startGeneration = generation.get();
            Snapshot loaded = load();
            if (generation.get() == startGeneration) {
                snapshot = loaded;
            }
            // If a change was committed during the load, serve this request from the loaded data but do not keep it.
            return loaded;
        }
    }

    private boolean fresh(Snapshot s) {
        return s != null && System.nanoTime() - s.loadedAtNanos() < ttlNanos;
    }

    private Snapshot load() {
        CatalogTree all = CatalogTree.load(skills, units, lessons, true);
        return new Snapshot(all, all.publishedOnly(), System.nanoTime());
    }
}
