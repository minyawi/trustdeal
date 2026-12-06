package com.trustdeal.api;

import com.trustdeal.domain.IngestionRun;
import com.trustdeal.ingest.IngestionOrchestrator;
import com.trustdeal.repo.IngestionRunRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ingestion")
public class IngestionController {

    private final IngestionOrchestrator orchestrator;
    private final IngestionRunRepository runRepository;

    public IngestionController(IngestionOrchestrator orchestrator,
                               IngestionRunRepository runRepository) {
        this.orchestrator = orchestrator;
        this.runRepository = runRepository;
    }

    /** Déclenche une collecte manuelle de toutes les sources. */
    @PostMapping("/run")
    public List<IngestionRun> run() {
        return orchestrator.runAll();
    }

    /** Historique des 20 dernières collectes. */
    @GetMapping("/runs")
    public List<IngestionRun> runs() {
        return runRepository.findTop20ByOrderByStartedAtDesc();
    }

    /** Sources actuellement chargées par l'application. */
    @GetMapping("/sources")
    public List<String> sources() {
        return orchestrator.sources();
    }
}
