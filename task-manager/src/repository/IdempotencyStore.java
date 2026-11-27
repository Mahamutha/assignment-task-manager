package repository;

import api.ApiResponse;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Remembers successful responses by idempotency key. A Singleton, like the task store.
 * TaskApi holds the lock on this object while it checks, runs and saves, so two requests with one key cannot both run.
 */
public final class IdempotencyStore {

    private static final IdempotencyStore INSTANCE = new IdempotencyStore();

    private final Map<String, StoredResponse> records = new HashMap<>();

    private IdempotencyStore() {
    }

    public static IdempotencyStore getInstance() {
        return INSTANCE;
    }

    public synchronized Optional<StoredResponse> find(String key) {
        return Optional.ofNullable(records.get(key));
    }

    public synchronized void save(String key, String fingerprint, ApiResponse response) {
        records.put(key, new StoredResponse(fingerprint, response));
    }

    /** Forgets every key. Used by the tests. */
    public synchronized void clear() {
        records.clear();
    }

    /**
     * Joins the parts into one String so that two different requests never produce the same text.
     * Each part is written as its length, then a colon, the text and a semicolon, so "a|b" + "c"
     * and "a" + "b|c" stay different. A null part is written as "-;".
     */
    public static String fingerprint(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null) {
                sb.append("-;");
            } else {
                sb.append(part.length()).append(':').append(part).append(';');
            }
        }
        return sb.toString();
    }
}
