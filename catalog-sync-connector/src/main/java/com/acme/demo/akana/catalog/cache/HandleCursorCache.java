/*
 * Akana Bundle: catalog-sync-connector
 * File:         src/main/java/com/lg/akana/catalog/cache/HandleCursorCache.java
 * Invariants:   INV-CS-04, INV-CS-05
 * Smells:       Java8, synchronized-blocks, HashMap-raw, verbose-try-catch, commons-logging
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.catalog.cache;

import com.acme.demo.catalog.model.CatalogCursor;
import com.acme.demo.catalog.model.SessionHandle;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Hand-rolled in-memory cache for session handles and paged cursors.
 * Implements INV-CS-05: synchronized HashMap, no external lib.
 * Implements INV-CS-04: parent-child TTL cascade.
 *
 * When a parent handle expires or is evicted, ALL child cursors derived
 * from it MUST be invalidated immediately, even if their TTL has not elapsed.
 */
public class HandleCursorCache {

    private static final Log log = LogFactory.getLog(HandleCursorCache.class);

    // INV-CS-05: hand-rolled HashMap with synchronized access
    private final Map handles = new HashMap(); // key -> SessionHandle
    private final Map cursorsByParent = new HashMap(); // parentKey -> List<CatalogCursor>

    public HandleCursorCache() {
        log.info("HandleCursorCache initialized - hand-rolled synchronized cache");
    }

    /**
     * Store a session handle in the cache.
     */
    public void putHandle(String key, SessionHandle handle) {
        if (key == null || handle == null) {
            return;
        }

        synchronized (handles) {
            handles.put(key, handle);
            log.debug("Cached session handle: " + key);
        }
    }

    /**
     * Retrieve a session handle from the cache.
     * INV-CS-04: If expired, remove the handle AND cascade-invalidate all child cursors.
     */
    public SessionHandle getHandle(String key) {
        if (key == null) {
            return null;
        }

        synchronized (handles) {
            SessionHandle handle = (SessionHandle) handles.get(key);
            if (handle == null) {
                return null;
            }

            // INV-CS-04: CASCADE — if parent expired, invalidate children
            if (handle.isExpired()) {
                log.info("Session handle expired, removing and invalidating children: " + key);
                handles.remove(key);
                invalidateChildrenOfInternal(key);
                return null;
            }

            return handle;
        }
    }

    /**
     * Store a cursor derived from a parent handle.
     */
    public void putCursor(String parentKey, CatalogCursor cursor) {
        if (parentKey == null || cursor == null) {
            return;
        }

        synchronized (cursorsByParent) {
            List cursorList = (List) cursorsByParent.get(parentKey);
            if (cursorList == null) {
                cursorList = new ArrayList();
                cursorsByParent.put(parentKey, cursorList);
            }
            cursorList.add(cursor);
            log.debug("Cached cursor: " + cursor.getCursorId() + " under parent: " + parentKey);
        }
    }

    /**
     * Retrieve a cursor by parent key and cursor ID.
     * Checks both parent existence and cursor TTL.
     */
    public CatalogCursor getCursor(String parentKey, String cursorId) {
        if (parentKey == null || cursorId == null) {
            return null;
        }

        synchronized (cursorsByParent) {
            List cursorList = (List) cursorsByParent.get(parentKey);
            if (cursorList == null) {
                return null;
            }

            Iterator it = cursorList.iterator();
            while (it.hasNext()) {
                CatalogCursor cursor = (CatalogCursor) it.next();
                if (cursorId.equals(cursor.getCursorId())) {
                    if (cursor.isExpired()) {
                        log.debug("Cursor expired, removing: " + cursorId);
                        it.remove();
                        return null;
                    }
                    return cursor;
                }
            }
        }

        return null;
    }

    /**
     * INV-CS-04: Cascade invalidation - remove all child cursors when parent is evicted.
     * PUBLIC method for explicit eviction from outside.
     */
    public void invalidateChildrenOf(String parentKey) {
        if (parentKey == null) {
            return;
        }

        synchronized (handles) {
            synchronized (cursorsByParent) {
                handles.remove(parentKey);
                invalidateChildrenOfInternal(parentKey);
            }
        }
    }

    /**
     * Internal cascade invalidation - caller must hold appropriate locks.
     */
    private void invalidateChildrenOfInternal(String parentKey) {
        List cursorList = (List) cursorsByParent.remove(parentKey);
        if (cursorList != null) {
            log.info("INV-CS-04 CASCADE: invalidated " + cursorList.size() + " child cursors for parent: " + parentKey);
        }
    }

    /**
     * Clear all cached data.
     */
    public void clear() {
        synchronized (handles) {
            synchronized (cursorsByParent) {
                handles.clear();
                cursorsByParent.clear();
                log.info("Cache cleared");
            }
        }
    }
}
