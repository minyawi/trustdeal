package com.trustdeal.ingest;

import java.time.LocalDate;

/**
 * Informations vendeur telles que fournies par un flux partenaire.
 * Tous les champs sont optionnels : un flux incomplet ne doit pas casser la collecte.
 */
public record RawMerchant(
        String name,
        String domain,
        String legalName,
        String siren,
        String country,
        LocalDate domainCreatedAt,
        Double rating,
        Integer reviewCount,
        Boolean acceptsCard,
        Boolean acceptsPaypal,
        Boolean wireOnly,
        Integer returnDays,
        Boolean hasCgv,
        Boolean hasContactPage,
        Integer incidents
) {
}
