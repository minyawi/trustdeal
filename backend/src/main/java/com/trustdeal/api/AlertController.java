package com.trustdeal.api;

import com.trustdeal.domain.Alert;
import com.trustdeal.repo.AlertRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertRepository alertRepository;

    public AlertController(AlertRepository alertRepository) {
        this.alertRepository = alertRepository;
    }

    @GetMapping
    public List<AlertDto> list(@RequestParam(defaultValue = "demo") String userId) {
        return alertRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    @PostMapping("/{id}/read")
    public AlertDto markRead(@PathVariable Long id) {
        Alert alert = alertRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alerte introuvable"));
        alert.setRead(true);
        return toDto(alertRepository.save(alert));
    }

    private AlertDto toDto(Alert alert) {
        return new AlertDto(
                alert.getId(),
                alert.getReason(),
                alert.getCreatedAt(),
                alert.isRead(),
                alert.getOffer().getProduct().getTitle(),
                alert.getOffer().getMerchant().getName(),
                alert.getOffer().getPrice(),
                alert.getOffer().getId()
        );
    }
}
