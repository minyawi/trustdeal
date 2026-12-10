package com.trustdeal.ai;

import com.trustdeal.deals.DealDto;
import com.trustdeal.trust.TrustScoreDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AiAdvisor {

    private final RestClient restClient;
    private final AiBudgetGuard budgetGuard;

    @Value("${trustdeal.ai.api-key:}")
    private String apiKey;

    @Value("${trustdeal.ai.base-url:https://api.openai.com/v1}")
    private String baseUrl;

    @Value("${trustdeal.ai.model:gpt-4o-mini}")
    private String model;

    @Value("${trustdeal.ai.max-output-tokens:300}")
    private int maxOutputTokens;

    public AiAdvisor(RestClient.Builder builder, AiBudgetGuard budgetGuard) {
        this.restClient = builder.build();
        this.budgetGuard = budgetGuard;
    }

    public String explain(com.trustdeal.domain.Product product,
                          String merchantName,
                          BigDecimal price,
                          BigDecimal totalPrice,
                          BigDecimal reference,
                          double discountPct,
                          String promoType,
                          TrustScoreDto trust,
                          boolean suspicious,
                          List<String> flags) {

        StringBuilder sb = new StringBuilder();
        if (suspicious) {
            sb.append("⚠️ Méfiance : ");
        } else if ("CODE_PROMO".equals(promoType)) {
            sb.append("🏷️ Code promo : ");
        } else if (promoType != null) {
            sb.append("✅ Promotion vérifiée : ");
        } else {
            sb.append("ℹ️ Offre au prix catalogue : ");
        }

        if (discountPct > 0 && reference != null) {
            String base = "PRIX_BARRE".equals(promoType) ? "prix barré" : "prix habituel";
            sb.append(String.format(Locale.FRANCE, "%.0f %% sous le %s (%.2f €). ",
                    discountPct, base, reference));
        } else if ("CODE_PROMO".equals(promoType)) {
            sb.append("un code de réduction est disponible sur cette offre. ");
        } else {
            sb.append("aucune promotion vérifiée n'est disponible sur cette offre. ");
        }
        sb.append("Vendeur ").append(merchantName)
                .append(" — risque ").append(trust.level().toLowerCase(Locale.FRANCE))
                .append(" (").append(trust.score()).append("/100). ");
        sb.append(String.format(Locale.FRANCE, "Prix total %.2f € (livraison incluse).", totalPrice));

        if (!flags.isEmpty()) {
            sb.append(" Points d'attention : ").append(String.join(", ", flags)).append(".");
        }
        return sb.toString();
    }

    public String answer(String question, List<DealDto> deals, String userId) {
        if (apiKey == null || apiKey.isBlank()) {
            return localAnswer(deals);
        }

        AiBudgetGuard.Decision decision = budgetGuard.check(userId);
        if (!decision.allowed()) {
            return localAnswer(deals)
                    + "\n\n(IA distante non utilisée : " + decision.reason()
                    + ". Réponse locale gratuite.)";
        }

        try {
            String prompt = buildPrompt(question, deals);
            Map<?, ?> response = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", model,
                            "temperature", 0.3,
                            "max_tokens", maxOutputTokens,
                            "messages", List.of(
                                    Map.of("role", "system", "content",
                                            "Tu es un conseiller d'achat. Tu réponds en français, en 4 phrases maximum. "
                                                    + "Tu ne disposes que des offres fournies : tu n'inventes aucune offre, aucun prix. "
                                                    + "Tu recommandes uniquement des offres dont le niveau de risque est FAIBLE ou MOYEN, jamais ÉLEVÉ. "
                                                    + "Tu signales les risques et tu ne promets jamais qu'un vendeur est sans risque."),
                                    Map.of("role", "user", "content", prompt)
                            )
                    ))
                    .retrieve()
                    .body(Map.class);

            if (response != null) {
                recordUsage(response, userId);

                if (response.get("choices") instanceof List<?> choices && !choices.isEmpty()) {
                    Object first = choices.get(0);
                    if (first instanceof Map<?, ?> choice && choice.get("message") instanceof Map<?, ?> message) {
                        Object content = message.get("content");
                        if (content != null) {
                            return content.toString();
                        }
                    }
                }
            }
            return localAnswer(deals);
        } catch (Exception e) {
            return localAnswer(deals) + "\n\n(IA distante indisponible : réponse générée localement.)";
        }
    }

    private void recordUsage(Map<?, ?> response, String userId) {
        if (response.get("usage") instanceof Map<?, ?> usage) {
            budgetGuard.record(
                    userId,
                    toLong(usage.get("prompt_tokens")),
                    toLong(usage.get("completion_tokens"))
            );
        }
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private String buildPrompt(String question, List<DealDto> deals) {
        StringBuilder sb = new StringBuilder();
        sb.append("Question de l'utilisateur : ").append(question).append("\n\n");
        sb.append("Offres vérifiées (triées par score) :\n");
        int index = 1;
        for (DealDto d : deals.stream().limit(5).toList()) {
            sb.append(index++).append(". ")
                    .append(d.title()).append(" — ")
                    .append(d.price()).append(" € chez ").append(d.merchantName())
                    .append(" | confiance ").append(d.trustLevel())
                    .append(" (").append(d.trustScore()).append("/100)")
                    .append(" | remise ").append(d.discountPct()).append(" %")
                    .append(" | prix total ").append(d.totalPrice()).append(" €");
            if (d.suspicious()) {
                sb.append(" | ⚠️ RISQUE");
            }
            sb.append("\n");
        }
        sb.append("\nDonne un conseil clair et signale les risques.");
        return sb.toString();
    }

    private String localAnswer(List<DealDto> deals) {
        if (deals.isEmpty()) {
            return "Je n'ai trouvé aucune offre correspondant à votre demande. "
                    + "Essayez d'élargir le budget, la catégorie ou de retirer un filtre.";
        }

        StringBuilder sb = new StringBuilder("Voici ce que j'ai trouvé pour vous :\n\n");
        int index = 1;
        for (DealDto d : deals.stream().limit(3).toList()) {
            sb.append(index++).append(". ")
                    .append(d.title()).append(" — ")
                    .append(d.price()).append(" € chez ").append(d.merchantName())
                    .append(" (confiance ").append(d.trustLevel().toLowerCase(Locale.FRANCE))
                    .append(", ").append(d.trustScore()).append("/100)");
            if (d.suspicious()) {
                sb.append(" ⚠️ risque élevé");
            }
            sb.append("\n");
        }
        sb.append("\nConseil : privilégiez les offres avec un score de confiance ≥ 80 "
                + "et vérifiez le prix total (livraison incluse).");
        return sb.toString();
    }
}
