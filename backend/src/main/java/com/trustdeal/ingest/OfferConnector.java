package com.trustdeal.ingest;

import java.util.List;

/**
 * Contrat d'une source d'offres.
 *
 * Une implémentation = un format et/ou un partenaire :
 * flux affilié XML/CSV/JSON, API marchande, connecteur maison, etc.
 * Le reste du pipeline ne connaît que {@link RawOffer}.
 */
public interface OfferConnector {

    /** Identifiant stable de la source, journalisé dans les exécutions. */
    String sourceId();

    /** Récupère et parse les offres brutes. Peut lever une exception : elle sera journalisée. */
    List<RawOffer> fetch();
}
