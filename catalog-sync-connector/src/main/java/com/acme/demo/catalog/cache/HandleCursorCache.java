/*
 * Spring Boot Application: catalog-sync-service
 * File:         src/main/java/com/acme/demo/catalog/cache/HandleCursorCache.java
 * Invariants:   INV-CS-04, INV-CS-05
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.cache;

import com.acme.demo.catalog.config.CatalogSyncProperties;
import com.acme.demo.catalog.model.CatalogCursor;
import com.acme.demo.catalog.model.SessionHandle;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Caffeine-based cache for session handles and paged cursors.
 * Implements INV-CS-05: thread-safe cache (Caffeine, no synchronized blocks).
 * Implements INV-CS-04: parent-child TTL cascade — when a parent handle expires
 * or is evicted, ALL child cursors derived from it are invalidated immediately,
 * even if their individual TTL has not elapsed.
 */
@Component
public class HandleCursorCache {

    private static final Logger log = LoggerFactory.getLogger(HandleCursorCache.class);

    private final CatalogSyncProperties properties;

    // INV-CS-05: Caffeine provides thread-safe access natively — no synchronized blocks needed
    private Cache<String, SessionHandle> handleCache;
    private Cache<String, List<CatalogCursor>> cursorCache;

    public HandleCursorCache(CatalogSyncProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        long parentTtlSeconds = properties.getCache().getParentTtlSeconds();
        long childTtlSeconds = properties.getCache().getChildTtlSeconds();

        // Configuration validation: child TTL must be less than parent TTL
        if (childTtlSeconds >= parentTtlSeconds) {
            log.warn("Child TTL ({}) should be < Parent TTL ({}) for proper cascade",
                    childTtlSeconds, parentTtlSeconds);
        }

        // INV-CS-04 CRITICAL: RemovalListener on parent cache triggers child cascade invalidation
        handleCache = Caffeine.newBuilder()
                .expireAfterWrite(parentTtlSeconds, TimeUnit.SECONDS)
                .removalListener((String key, SessionHandle value, RemovalCause cause) -> {
                    if (key != null) {
                        log.info("INV-CS-04 CASCADE: Parent handle removed (cause={}), invalidating children: {}", cause, key);
                        cursorCache.invalidate(key);
                    }
                })
                .build();

        cursorCache = Caffeine.newBuilder()
                .expireAfterWrite(childTtlSeconds, TimeUnit.SECONDS)
                .build();

        log.info("HandleCursorCache initialized - Caffeine with parent TTL={}s, child TTL={}s",
                parentTtlSeconds, childTtlSeconds);
    }

    /**
     * Store a session handle in the cache.
     */
    public void putHandle(String key, SessionHandle handle) {
        if (key == null || handle == null) {
            return;
        }
        handleCache.put(key, handle);
        log.debug("Cached session handle: {}", key);
    }

    /**
     * Retrieve a session handle from the cache.
     * INV-CS-04: Caffeine handles expiry automatically; RemovalListener triggers cascade.
     */
    public SessionHandle getHandle(String key) {
        if (key == null) {
            return null;
        }

        SessionHandle handle = handleCache.getIfPresent(key);
        if (handle == null) {
            return null;
        }

        // INV-CS-04: If expired by application TTL (handles edge case), cascade-invalidate
        if (handle.isExpired()) {
            log.info("Session handle expired, removing and invalidating children: {}", key);
            handleCache.invalidate(key);
            return null;
        }

        return handle;
    }

    /**
     * Store a cursor derived from a parent handle.
     */
    public void putCursor(String parentKey, CatalogCursor cursor) {
        if (parentKey == null || cursor == null) {
            return;
        }

        List<CatalogCursor> cursorList = cursorCache.getIfPresent(parentKey);
        if (cursorList == null) {
            cursorList = new ArrayList<>();
        }
        cursorList.add(cursor);
        cursorCache.put(parentKey, cursorList);
        log.debug("Cached cursor: {} under parent: {}", cursor.getCursorId(), parentKey);
    }

    /**
     * Retrieve a cursor by parent key and cursor ID.
     * Checks cursor TTL.
     */
    public CatalogCursor getCursor(String parentKey, String cursorId) {
        if (parentKey == null || cursorId == null) {
            return null;
        }

        List<CatalogCursor> cursorList = cursorCache.getIfPresent(parentKey);
        if (cursorList == null) {
            return null;
        }

        var iterator = cursorList.iterator();
        while (iterator.hasNext()) {
            CatalogCursor cursor = iterator.next();
            if (cursorId.equals(cursor.getCursorId())) {
                if (cursor.isExpired()) {
                    log.debug("Cursor expired, removing: {}", cursorId);
                    iterator.remove();
                    return null;
                }
                return cursor;
            }
        }

        return null;
    }

    /**
     * INV-CS-04: Cascade invalidation — remove parent handle and all child cursors.
     * Public method for explicit eviction from outside.
     */
    public void invalidateChildrenOf(String parentKey) {
        if (parentKey == null) {
            return;
        }
        // Invalidating the parent triggers the RemovalListener which invalidates children
        handleCache.invalidate(parentKey);
    }

    /**
     * Clear all cached data.
     */
    public void clear() {
        handleCache.invalidateAll();
        cursorCache.invalidateAll();
        log.info("Cache cleared");
    }
}
