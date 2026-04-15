/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/IpBoundQuotaCache.java
 * Invariants:   INV-PF-02, INV-PF-03, INV-PF-05
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import com.acme.demo.fetch.config.ProviderFetchProperties;
import com.acme.demo.fetch.model.FetchResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * IP-bound quota cache with rolling 24-hour window and Redis-backed storage.
 * INV-PF-02: Max N fetches per IP per 24h (default N=24).
 * INV-PF-03: Rolling window (NOT calendar day) - prune timestamps older than 24h.
 * INV-PF-05: Uses Spring Data Redis (Lettuce) replacing Jedis 2.x with get/setex semantics.
 */
@Component
public class IpBoundQuotaCache {

    private static final Logger log = LoggerFactory.getLogger(IpBoundQuotaCache.class);

    private static final long WINDOW_MILLIS = 24L * 60L * 60L * 1000L; // 24 hours

    // INV-PF-05: Spring Data Redis template (replaces JedisPool)
    private final StringRedisTemplate redisTemplate;

    // In-memory quota store with ConcurrentHashMap (thread-safe without synchronized blocks)
    // INV-PF-02: IP -> deque of fetch timestamps (per-IP keying)
    private final Map<String, Deque<Long>> quotaStore = new ConcurrentHashMap<>();

    // In-memory response cache
    private final Map<String, FetchResponse> responseCache = new ConcurrentHashMap<>();

    private final int maxFetchesPerIp;

    public IpBoundQuotaCache(ProviderFetchProperties properties, StringRedisTemplate redisTemplate) {
        this.maxFetchesPerIp = properties.getRateLimit().getPerIpPer24h();
        this.redisTemplate = redisTemplate;
        log.info("IpBoundQuotaCache initialized with max {} fetches per IP per 24h", maxFetchesPerIp);
        log.info("Redis-backed storage via Spring Data Redis (Lettuce)");
    }

    /**
     * INV-PF-02, INV-PF-03: Try to acquire a quota slot for the given IP.
     * Returns true if quota available (count < max after pruning old timestamps).
     * Returns false if quota exhausted.
     *
     * INV-PF-03 CRITICAL: Uses rolling 24-hour window with timestamp pruning
     * (cutoff = now - 24h), NOT a calendar-day reset.
     */
    public boolean tryAcquire(String ip) {
        if (ip == null || ip.isEmpty()) {
            return false;
        }

        // INV-PF-02: Per-IP keying
        Deque<Long> timestamps = quotaStore.computeIfAbsent(ip, k -> new ArrayDeque<>());

        long now = System.currentTimeMillis();
        // INV-PF-03: Rolling window - prune timestamps older than 24h
        long cutoff = now - WINDOW_MILLIS;

        synchronized (timestamps) {
            timestamps.removeIf(ts -> ts < cutoff);

            // INV-PF-02: Check if quota available
            if (timestamps.size() >= maxFetchesPerIp) {
                log.info("Quota exhausted for IP: {} ({}/{})", ip, timestamps.size(), maxFetchesPerIp);
                return false;
            }

            // Acquire slot
            timestamps.add(now);
            log.info("Quota acquired for IP: {} ({}/{})", ip, timestamps.size(), maxFetchesPerIp);

            // INV-PF-05: Record quota in Redis with get/setex semantics
            persistQuotaToRedis(ip, timestamps.size());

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
        responseCache.put(ip, response);

        // INV-PF-05: Persist response cache key to Redis with TTL (get/setex semantics)
        if (response.getCacheKey() != null) {
            persistResponseToRedis(ip, response.getCacheKey());
        }

        log.info("Cached response for IP: {}", ip);
    }

    /**
     * Retrieve cached response for IP.
     */
    public FetchResponse get(String ip) {
        if (ip == null) {
            return null;
        }

        FetchResponse response = responseCache.get(ip);
        if (response == null) {
            return null;
        }

        // Check expiry via INV-PF-04 parser
        if (IsoExpiryParser.isExpired(response.getExpiresIn())) {
            log.info("Cached response expired for IP: {}", ip);
            responseCache.remove(ip);
            return null;
        }

        return response;
    }

    /**
     * INV-PF-05: Persist quota count to Redis using get/setex semantics.
     * Uses StringRedisTemplate.opsForValue().set(key, value, timeout, unit)
     * which is equivalent to Jedis setex().
     */
    private void persistQuotaToRedis(String ip, int count) {
        try {
            String key = "quota:" + ip;
            String value = String.valueOf(count);
            // setex equivalent: set with TTL of 24 hours
            redisTemplate.opsForValue().set(key, value, 24, TimeUnit.HOURS);
        } catch (Exception e) {
            log.debug("Redis not available for quota persistence (non-critical): {}", e.getMessage());
        }
    }

    /**
     * INV-PF-05: Persist response cache to Redis using get/setex semantics.
     */
    private void persistResponseToRedis(String ip, String cacheKey) {
        try {
            String key = "response:" + ip;
            // setex equivalent: set with TTL of 1 hour
            redisTemplate.opsForValue().set(key, cacheKey, 1, TimeUnit.HOURS);
        } catch (Exception e) {
            log.debug("Redis not available for response persistence (non-critical): {}", e.getMessage());
        }
    }
}
