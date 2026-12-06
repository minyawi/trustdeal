package com.trustdeal.ingest;

import java.util.List;

record FeedPayload(String source, List<RawOffer> offers) {
}
