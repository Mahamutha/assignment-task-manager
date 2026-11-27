package repository;

import api.ApiResponse;

/** What the idempotency store remembers for one key: the request fingerprint and the response it produced. */
public record StoredResponse(String fingerprint, ApiResponse response) {
}
