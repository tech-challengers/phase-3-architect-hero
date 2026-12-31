package br.com.architecthero.commons.domain.model;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Generates monotonically increasing, time-ordered UUID version 7 identifiers.
 */
public final class UuidGenerator {

    private static final long TIMESTAMP_MASK = 0x0000_FFFF_FFFF_FFFFL;
    private static final int RANDOM_A_MASK = 0x0FFF;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static long lastTimestamp = -1;
    private static int sequence;

    private UuidGenerator() {
    }

    public static synchronized UUID generate() {
        long timestamp = Math.max(System.currentTimeMillis(), lastTimestamp);
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & RANDOM_A_MASK;
            if (sequence == 0) {
                timestamp++;
            }
        } else {
            sequence = RANDOM.nextInt(RANDOM_A_MASK + 1);
        }
        lastTimestamp = timestamp;

        long mostSignificantBits = ((timestamp & TIMESTAMP_MASK) << 16)
                | 0x7000L
                | sequence;
        long leastSignificantBits = (RANDOM.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL)
                | 0x8000_0000_0000_0000L;

        return new UUID(mostSignificantBits, leastSignificantBits);
    }
}
