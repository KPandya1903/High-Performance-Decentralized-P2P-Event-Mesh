package com.eventmesh.resource;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class HashUtil {
    private static final int KEY_SPACE_BITS = 160; // SHA-1 produces 160-bit hashes
    public static final BigInteger RING_SIZE = BigInteger.TWO.pow(KEY_SPACE_BITS);

    public static String hash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] hashBytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return new BigInteger(1, hashBytes).toString(16);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-1 not available", e);
        }
    }

    public static BigInteger hashToBigInt(String input) {
        return new BigInteger(hash(input), 16);
    }

    public static boolean inRange(BigInteger id, BigInteger start, BigInteger end, boolean includeStart, boolean includeEnd) {
        if (start.equals(end)) {
            return includeStart && includeEnd;
        }

        if (start.compareTo(end) < 0) {
            boolean afterStart = includeStart ? id.compareTo(start) >= 0 : id.compareTo(start) > 0;
            boolean beforeEnd = includeEnd ? id.compareTo(end) <= 0 : id.compareTo(end) < 0;
            return afterStart && beforeEnd;
        } else {
            boolean afterStart = includeStart ? id.compareTo(start) >= 0 : id.compareTo(start) > 0;
            boolean beforeEnd = includeEnd ? id.compareTo(end) <= 0 : id.compareTo(end) < 0;
            return afterStart || beforeEnd;
        }
    }

    public static BigInteger addToId(BigInteger id, long offset) {
        return id.add(BigInteger.valueOf(offset)).mod(RING_SIZE);
    }

    public static String formatId(String hashId) {
        if (hashId.length() > 8) {
            return hashId.substring(0, 8) + "...";
        }
        return hashId;
    }
}
