package com.eventmesh.resource;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class LocalHashTable {
    private final Map<String, StoredValue> storage = new ConcurrentHashMap<>();

    public static class StoredValue {
        private final String value;
        private final long timestamp;

        public StoredValue(String value, long timestamp) {
            this.value = value;
            this.timestamp = timestamp;
        }

        public String getValue() {
            return value;
        }

        public long getTimestamp() {
            return timestamp;
        }
    }

    public void put(String key, String value) {
        storage.put(key, new StoredValue(value, System.currentTimeMillis()));
    }

    public Optional<StoredValue> get(String key) {
        return Optional.ofNullable(storage.get(key));
    }

    public void remove(String key) {
        storage.remove(key);
    }

    public Map<String, StoredValue> getAll() {
        return new HashMap<>(storage);
    }

    public List<String> getKeysInRange(String startId, String endId, boolean inclusive) {
        List<String> result = new ArrayList<>();

        for (String key : storage.keySet()) {
            String keyHash = HashUtil.hash(key);
            if (HashUtil.inRange(
                new java.math.BigInteger(keyHash, 16),
                new java.math.BigInteger(startId, 16),
                new java.math.BigInteger(endId, 16),
                true,
                inclusive
            )) {
                result.add(key);
            }
        }

        return result;
    }

    public int size() {
        return storage.size();
    }

    public void clear() {
        storage.clear();
    }
}
