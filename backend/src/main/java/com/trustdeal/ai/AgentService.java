package com.trustdeal.ai;

import com.trustdeal.deals.DealDto;
import com.trustdeal.deals.DealService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AgentService {

    private static final Pattern BUDGET = Pattern.compile("(\\d{1,6})\\s*(?:€|euros?)");

    private final DealService dealService;
    private final AiAdvisor aiAdvisor;

    public AgentService(DealService dealService, AiAdvisor aiAdvisor) {
        this.dealService = dealService;
        this.aiAdvisor = aiAdvisor;
    }

    public AgentResponse ask(String message, String userId) {
        String safeMessage = message == null ? "" : message;
        String safeUser = userId == null || userId.isBlank() ? "demo" : userId;

        List<String> steps = new ArrayList<>();
        steps.add("Analyse de la demande et détection du budget");
        BigDecimal budget = extractBudget(safeMessage);
        if (budget != null) {
            steps.add("Budget détecté : " + budget + " €");
        }

        steps.add("Recherche des offres correspondantes");
        List<DealDto> deals = dealService.recommend(safeMessage, budget);

        steps.add("Vérification de la confiance de chaque marchand");
        steps.add("Calcul du prix médian 90 jours et du score de deal");
        steps.add("Classement et génération de la recommandation");

        String answer = aiAdvisor.answer(safeMessage, deals, safeUser);
        return new AgentResponse(answer, deals.stream().limit(5).toList(), steps);
    }

    private BigDecimal extractBudget(String message) {
        Matcher matcher = BUDGET.matcher(message);
        if (matcher.find()) {
            return new BigDecimal(matcher.group(1));
        }
        return null;
    }
}
