package com.trustdeal.ingest;

import com.trustdeal.deals.DealCurationService;
import com.trustdeal.domain.IngestionRun;
import com.trustdeal.domain.IngestionStatus;
import com.trustdeal.repo.IngestionRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Orchestre les connecteurs et journalise chaque exécution.
 * Une collecte concurrente est refusée pour éviter les doublons de relevés.
 */
@Service
public class IngestionOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(IngestionOrchestrator.class);

    private final List<OfferConnector> connectors;
    private final OfferIngestionService ingestionService;
    private final IngestionRunRepository runRepository;
    private final CacheManager cacheManager;
    private final DealCurationService curationService;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Value("${trustdeal.ingestion.scheduled-enabled:false}")
    private boolean scheduledEnabled;

    public IngestionOrchestrator(List<OfferConnector> connectors,
                                 OfferIngestionService ingestionService,
                                 IngestionRunRepository runRepository,
                                 CacheManager cacheManager,
                                 DealCurationService curationService) {
        this.connectors = connectors;
        this.ingestionService = ingestionService;
        this.runRepository = runRepository;
        this.cacheManager = cacheManager;
        this.curationService = curationService;
    }

    public List<IngestionRun> runAll() {
        if (!running.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Une collecte est déjà en cours");
        }
        try {
            List<IngestionRun> runs = connectors.stream().map(this::runOne).toList();
            curationService.curate();
            evictDealCaches();
            return runs;
        } finally {
            running.set(false);
        }
    }

    public void runAllAsync() {
        if (!running.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Une collecte est déjà en cours");
        }
        CompletableFuture.runAsync(() -> {
            try {
                connectors.forEach(this::runOne);
                curationService.curate();
                evictDealCaches();
            } catch (Exception e) {
                log.warn("Collecte async échouée : {}", e.getMessage());
            } finally {
                running.set(false);
            }
        });
    }

    public boolean isRunning() {
        return running.get();
    }

    private void evictDealCaches() {
        if (cacheManager.getCache("deals") != null) {
            cacheManager.getCache("deals").clear();
        }
        if (cacheManager.getCache("dealDetail") != null) {
            cacheManager.getCache("dealDetail").clear();
        }
    }

    public List<String> sources() {
        return connectors.stream()
                .map(OfferConnector::sourceId)
                .sorted()
                .toList();
    }

    @Scheduled(cron = "${trustdeal.ingestion.cron:0 0 */6 * * *}")
    public void scheduledRun() {
        if (!scheduledEnabled) {
            return;
        }
        try {
            runAll();
        } catch (Exception e) {
            log.warn("Collecte planifiée ignorée : {}", e.getMessage());
        }
    }

    private IngestionRun runOne(OfferConnector connector) {
        IngestionRun run = new IngestionRun();
        run.setSource(connector.sourceId());
        run.setStartedAt(LocalDateTime.now());
        run.setStatus(IngestionStatus.RUNNING);
        run.setMessage("Collecte en cours");
        run = runRepository.save(run);

        try {
            // Le téléchargement réseau reste hors transaction base de données.
            List<RawOffer> rawOffers = connector.fetch();
            IngestionStats stats = ingestionService.ingest(rawOffers, connector.sourceId());
            run.setItemsRead(stats.read());
            run.setItemsCreated(stats.created());
            run.setItemsUpdated(stats.updated());
            run.setItemsSkipped(stats.skipped());
            run.setStatus(IngestionStatus.SUCCESS);
            run.setMessage("Collecte terminée");
        } catch (Exception e) {
            run.setStatus(IngestionStatus.FAILED);
            run.setMessage(truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            log.warn("Échec de la collecte {} : {}", connector.sourceId(), e.getMessage());
        }

        run.setFinishedAt(LocalDateTime.now());
        return runRepository.save(run);
    }

    private String truncate(String message) {
        return message.length() <= 900 ? message : message.substring(0, 900);
    }
}
