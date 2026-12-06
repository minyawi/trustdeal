package com.trustdeal.ingest;

public record IngestionStats(
        int read,
        int created,
        int updated,
        int skipped
) {
}
