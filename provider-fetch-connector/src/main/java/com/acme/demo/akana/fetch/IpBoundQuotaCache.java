/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/IpBoundQuotaCache.java
 * Invariants:   INV-PF-02, INV-PF-03, INV-PF-05
 * Smells:       Java8, synchronized-blocks, raw-types, Jedis-2.x-import-not-connected, manual-nulls
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.model.FetchResponse;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * IP-bound quota cache with rolling 24-hour window.
 * INV-PF-02: Max N fetches per IP per 24h (default N=24).
 * INV-PF-03: Rolling window (NOT calendar day) - prune timestamps older than 24h.
 * INV-PF-05: Imports Jedis 2.x and declares JedisPool field, but does NOT actually connect.
 *            Actual store is synchronized HashMap for demo purposes.
 */
public class IpBoundQuotaCache {

    private static final long WINDOW_MILLIS = 24L * 60L * 60L * 1000L; // 24 hours

    // INV-PF-05: Jedis reference - wired but not connected (synthetic)
    private JedisPool jedisPool = null; // Would be initialized from config.properties in real system

    // Actual storage: IP -> deque of fetch timestamps
    private final Map quotaStore = new HashMap(); // raw type - legacy smell

    // Response cache: IP -> FetchResponse
    private final Map responseCache = new HashMap(); // raw type

    private int maxFetchesPerIp;

    public IpBoundQuotaCache(int maxFetchesPerIp) {
        this.maxFetchesPerIp = maxFetchesPerIp;
        System.out.println("[IpBoundQuotaCache] Initialized with max " + maxFetchesPerIp + " fetches per IP per 24h");

        // INV-PF-05: Jedis pool initialization stub (not actually connecting)
        System.out.println("[IpBoundQuotaCache] Jedis pool reference created but NOT connected (synthetic demo)");
        // Real code would do: jedisPool = new JedisPool(config); jedis.get(); jedis.setex(); etc.
    }

    /**
     * INV-PF-02, INV-PF-03: Try to acquire a quota slot for the given IP.
     * Returns true if quota available (count < max after pruning old timestamps).
     * Returns false if quota exhausted.
     */
    public boolean tryAcquire(String ip) {
        if (ip == null || ip.length() == 0) {
            return false;
        }

        synchronized (quotaStore) {
            // Get or create timestamp deque for this IP
            Deque timestamps = (Deque) quotaStore.get(ip);
            if (timestamps == null) {
                timestamps = new ArrayDeque();
                quotaStore.put(ip, timestamps);
            }

            // INV-PF-03: Prune timestamps older than 24h (rolling window)
            long now = System.currentTimeMillis();
            long cutoff = now - WINDOW_MILLIS;

            Iterator it = timestamps.iterator();
            while (it.hasNext()) {
                Long timestamp = (Long) it.next();
                if (timestamp.longValue() < cutoff) {
                    it.remove();
                }
            }

            // INV-PF-02: Check if quota available
            if (timestamps.size() >= maxFetchesPerIp) {
                System.out.println("[IpBoundQuotaCache] Quota exhausted for IP: " + ip + " (" + timestamps.size() + "/" + maxFetchesPerIp + ")");
                return false;
            }

            // Acquire slot
            timestamps.add(new Long(now));
            System.out.println("[IpBoundQuotaCache] Quota acquired for IP: " + ip + " (" + timestamps.size() + "/" + maxFetchesPerIp + ")");
            return true;
        }
    }

    /**
     * Record a successful fetch response in cache.
     */
    public void recordFetch(String ip, FetchResponse response) {
        if (ip == null || response == null) {
            return;
        }

        synchronized (responseCache) {
            responseCache.put(ip, response);
            System.out.println("[IpBoundQuotaCache] Cached response for IP: " + ip);
        }
    }

    /**
     * Retrieve cached response for IP.
     */
    public FetchResponse get(String ip) {
        if (ip == null) {
            return null;
        }

        synchronized (responseCache) {
            FetchResponse response = (FetchResponse) responseCache.get(ip);
            if (response == null) {
                return null;
            }

            // Check expiry via INV-PF-04 parser
            if (IsoExpiryParser.isExpired(response.getExpiresIn())) {
                System.out.println("[IpBoundQuotaCache] Cached response expired for IP: " + ip);
                responseCache.remove(ip);
                return null;
            }

            return response;
        }
    }

    /**
     * INV-PF-05: Jedis interaction stubs (shape visible for ATX reasoning, but no actual calls).
     */
    public void demonstrateJedisShape() {
        // This method is never called - it exists purely to show ATX what Jedis usage would look like
        Jedis jedis = null;
        try {
            if (jedisPool != null) {
                jedis = jedisPool.getResource();
                String value = jedis.get("some-key");
                jedis.setex("some-key", 3600, "some-value");
            }
        } finally {
            if (jedis != null) {
                jedis.close();
            }
        }
    }
}
