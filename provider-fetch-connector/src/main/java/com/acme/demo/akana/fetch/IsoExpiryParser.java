/*
 * Akana Bundle: provider-fetch-connector
 * File:         src/main/java/com/lg/akana/fetch/IsoExpiryParser.java
 * Invariants:   INV-PF-04
 * Smells:       Java8, SimpleDateFormat, Date-Calendar, manual-nulls, verbose-try-catch
 * NOT FOR PRODUCTION - synthetic demo asset for ATX showcase.
 */
package com.acme.demo.fetch;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Parses ISO-8601 timestamp strings from provider responses.
 *
 * INV-PF-04: Uses SimpleDateFormat with format "yyyy-MM-dd'T'HH:mm:ss.SSSZ".
 *
 * KNOWN BUG (intentional for ATX to fix):
 * This format string does NOT correctly handle the trailing 'Z' in ISO-8601.
 * The 'Z' in the pattern is interpreted as a literal character match, NOT as
 * the UTC timezone indicator. Correct parsing would require either:
 *   1. Using "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" (Z as literal), OR
 *   2. Using Java 8+ DateTimeFormatter with ISO_INSTANT
 *
 * This bug is preserved on purpose for ATX to detect and recommend modernization.
 */
public class IsoExpiryParser {

    // INV-PF-04: Intentionally buggy format string
    private static final String ISO_FORMAT = "yyyy-MM-dd'T'HH:mm:ss.SSSZ";

    /**
     * Parse ISO-8601 timestamp string to Date.
     * Example input: "2026-04-20T13:13:15.686Z"
     *
     * WARNING: This method has a known bug with 'Z' handling.
     */
    public static Date parseExpiryTimestamp(String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.length() == 0) {
            return null;
        }

        try {
            SimpleDateFormat sdf = new SimpleDateFormat(ISO_FORMAT);
            // SimpleDateFormat is not thread-safe, but we create a new instance each time (legacy smell)
            return sdf.parse(isoTimestamp);
        } catch (Exception e) {
            System.out.println("[IsoExpiryParser] ERROR parsing timestamp: " + isoTimestamp + " - " + e.getMessage());
            // Swallow exception and return null (legacy pattern)
            return null;
        }
    }

    /**
     * Check if a timestamp has expired relative to current time.
     */
    public static boolean isExpired(String isoTimestamp) {
        Date expiryDate = parseExpiryTimestamp(isoTimestamp);
        if (expiryDate == null) {
            // If we can't parse, assume expired (fail-safe)
            return true;
        }

        Date now = new Date();
        return now.after(expiryDate);
    }
}
