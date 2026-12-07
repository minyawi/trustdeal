package com.trustdeal.ingest;

public record AwinFeedListEntry(
        String advertiserId,
        String advertiserName,
        String primaryRegion,
        String membershipStatus,
        String feedId,
        String feedName,
        String language,
        String vertical,
        String lastImported,
        int productCount,
        String url
) {}
