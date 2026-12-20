package com.trustdeal.api;

import com.trustdeal.domain.Offer;
import com.trustdeal.repo.OfferRepository;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/alerts")
public class DealAlertStreamController {

    private final OfferRepository offerRepository;
    private final CopyOnWriteArrayList<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private volatile LocalDateTime lastSeen = LocalDateTime.now().minusHours(6);

    public DealAlertStreamController(OfferRepository offerRepository) {
        this.offerRepository = offerRepository;
        scheduler.scheduleAtFixedRate(this::pushNewDeals, 15, 30, TimeUnit.SECONDS);
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event().name("hello").data(Map.of("status", "connected")));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    private void pushNewDeals() {
        try {
            List<Offer> recent = offerRepository.findAll().stream()
                    .filter(o -> o.getSeenAt() != null && o.getSeenAt().isAfter(lastSeen))
                    .filter(o -> o.isFeatured() || "SUPER_HOT".equals(o.getHotLevel()) || "HOT".equals(o.getHotLevel()))
                    .sorted(Comparator.comparing(Offer::getSeenAt).reversed())
                    .limit(5)
                    .toList();
            if (recent.isEmpty()) return;
            lastSeen = recent.stream().map(Offer::getSeenAt).max(LocalDateTime::compareTo).orElse(lastSeen);
            for (Offer o : recent) {
                Map<String, Object> payload = Map.of(
                        "offerId", o.getId(),
                        "title", o.getProduct().getTitle(),
                        "merchant", o.getMerchant().getName(),
                        "price", o.getPrice(),
                        "hotLevel", o.getHotLevel() == null ? "" : o.getHotLevel(),
                        "url", "/deals/" + o.getId()
                );
                for (SseEmitter emitter : emitters) {
                    try {
                        emitter.send(SseEmitter.event().name("deal").data(payload));
                    } catch (Exception e) {
                        emitters.remove(emitter);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }
}
