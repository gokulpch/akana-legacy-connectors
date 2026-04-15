/*
 * Spring Boot Application: provider-fetch-service
 * File:         src/main/java/com/acme/demo/fetch/IsoExpiryParser.java
 * Invariants:   INV-PF-04
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Parses ISO-8601 timestamp strings from provider responses.
 *
 * INV-PF-04 FIX: Replaced SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ") with
 * Instant.parse() which natively handles the trailing 'Z' as UTC timezone indicator.
 * SimpleDateFormat's 'Z' pattern does not correctly handle literal 'Z' in ISO-8601.
 *
 * Instant.parse() and DateTimeFormatter are thread-safe, unlike SimpleDateFormat.
 *
 * Validates against provider's actual timestamp format: "2026-04-20T13:13:15.686Z"
 */
public final class IsoExpiryParser {

    private static final Logger log = LoggerFactory.getLogger(IsoExpiryParser.class);

    private IsoExpiryParser() {
        // Utility class - no instantiation
    }

    /**
     * Parse ISO-8601 timestamp string to Instant.
     * Example input: "2026-04-20T13:13:15.686Z"
     *
     * INV-PF-04 FIX: Uses Instant.parse() which natively handles trailing 'Z'.
     */
    public static Instant parseExpiryTimestamp(String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.isEmpty()) {
            return null;
        }

        try {
            // INV-PF-04: Instant.parse() natively handles 'Z' as UTC timezone indicator
            return Instant.parse(isoTimestamp);
        } catch (Exception e) {
            log.warn("Error parsing timestamp: {} - {}", isoTimestamp, e.getMessage());
            return null;
        }
    }

    /**
     * Check if a timestamp has expired relative to current time.
     */
    public static boolean isExpired(String isoTimestamp) {
        Instant expiryInstant = parseExpiryTimestamp(isoTimestamp);
        if (expiryInstant == null) {
            // If we can't parse, assume expired (fail-safe)
            return true;
        }

        return Instant.now().isAfter(expiryInstant);
    }
}
