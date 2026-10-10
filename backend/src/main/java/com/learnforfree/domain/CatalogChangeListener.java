package com.learnforfree.domain;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import com.learnforfree.service.CatalogCache;

/**
 * Tells the catalogue cache that course content changed. Attached to every
 * entity the catalogue is built from, so any write path (current or future)
 * refreshes the cache without having to remember to do so.
 */
@Component
public class CatalogChangeListener {

    // Looked up lazily: the cache depends on repositories, which depend on the
    // EntityManagerFactory that creates this listener. Injecting it directly
    // would be a circular dependency at startup.
    private final ObjectProvider<CatalogCache> cache;

    public CatalogChangeListener(ObjectProvider<CatalogCache> cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void contentChanged(Object entity) {
        cache.getObject().invalidateAfterCommit();
    }
}
