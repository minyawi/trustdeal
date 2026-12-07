package com.trustdeal.config;

import com.trustdeal.domain.*;
import com.trustdeal.repo.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(name = "trustdeal.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final MerchantRepository merchantRepository;
    private final ProductRepository productRepository;
    private final OfferRepository offerRepository;
    private final PricePointRepository pricePointRepository;
    private final UserInterestRepository interestRepository;
    private final AlertRepository alertRepository;

    public DataSeeder(MerchantRepository merchantRepository,
                      ProductRepository productRepository,
                      OfferRepository offerRepository,
                      PricePointRepository pricePointRepository,
                      UserInterestRepository interestRepository,
                      AlertRepository alertRepository) {
        this.merchantRepository = merchantRepository;
        this.productRepository = productRepository;
        this.offerRepository = offerRepository;
        this.pricePointRepository = pricePointRepository;
        this.interestRepository = interestRepository;
        this.alertRepository = alertRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (merchantRepository.count() > 0) {
            return;
        }

        Merchant techNova = merchant("TechNova", "technova.example", "TechNova SAS", "81234567800021",
                "FR", LocalDate.of(2016, 3, 12), 4.6, 1240, true, true, false,
                30, true, true, false, 0,
                "Spécialiste high-tech depuis 2016. Paiement sécurisé, retours 30 jours.");

        Merchant maisonDirect = merchant("MaisonDirect", "maison-direct.example", "Maison Direct SARL", "82345678900032",
                "FR", LocalDate.of(2018, 6, 4), 4.3, 860, true, false, false,
                14, true, true, false, 1,
                "Équipement maison et cuisine. Livraison soignée, service client réactif.");

        Merchant gameZone = merchant("GameZone", "gamezone.example", "GameZone SAS", "83456789000043",
                "FR", LocalDate.of(2021, 2, 18), 3.9, 410, true, false, false,
                14, true, true, false, 3,
                "Jeux vidéo et consoles. Prix agressifs, quelques retours signalés.");

        Merchant electroPasCher = merchant("ElectroPasCher", "electro-pas-cher.example", null, null,
                "FR", LocalDate.now().minusMonths(3), 2.1, 23, false, false, true,
                0, false, false, false, 12,
                "Offres high-tech à prix cassés. Paiement par virement uniquement.");

        Merchant bookCorner = merchant("BookCorner", "bookcorner.example", "BookCorner SAS", "84567890100054",
                "FR", LocalDate.of(2014, 9, 1), 4.7, 2100, true, true, false,
                30, true, true, false, 0,
                "Librairie en ligne indépendante. Large catalogue, retours 30 jours.");

        Merchant sportElite = merchant("SportElite", "sport-elite.example", "Sport Elite SAS", "85678901200065",
                "FR", LocalDate.of(2023, 4, 10), 3.7, 190, true, false, false,
                7, true, true, false, 2,
                "Équipement sportif. Bon rapport qualité-prix, retours 7 jours.");

        Product casque = product("4548736132657", "Casque Sony WH-1000XM5", "Sony", "High-Tech",
                "Casque Bluetooth à réduction de bruit, autonomie 30 h.");
        Product macbook = product("0194253401234", "MacBook Air M3 13 pouces", "Apple", "High-Tech",
                "Puce M3, 16 Go de RAM, 512 Go SSD.");
        Product tv = product("8806091234567", "TV OLED LG C4 55 pouces", "LG", "High-Tech",
                "4K OLED, 120 Hz, HDMI 2.1, webOS.");
        Product ps5 = product("0711719501234", "PlayStation 5 Slim", "Sony", "Gaming",
                "Édition disque, 1 To, manette DualSense.");
        Product switchOled = product("0454964512345", "Nintendo Switch OLED", "Nintendo", "Gaming",
                "Écran OLED 7 pouces, 64 Go, station d'accueil.");
        Product chaise = product("0000000000011", "Chaise ergonomique Herman Miller Aeron", "Herman Miller", "Maison",
                "Chaise de bureau ergonomique, taille B, 12 ans de garantie.");
        Product cafetiere = product("0000000000022", "Machine à café Delonghi Magnifica S", "Delonghi", "Maison",
                "Broyeur intégré, 13 réglages, carafe à lait.");
        Product aspirateur = product("0000000000033", "Aspirateur Dyson V15 Detect", "Dyson", "Maison",
                "Aspirateur balai sans fil, détection laser, 60 min d'autonomie.");
        Product petitPrince = product("9782070612758", "Le Petit Prince — édition collector", "Gallimard", "Livres",
                "Édition illustrée et reliée, texte intégral.");
        Product atomicHabits = product("9780241491234", "Atomic Habits", "James Clear", "Livres",
                "Développement personnel, best-seller international.");
        Product velo = product("0000000000044", "Vélo elliptique SportElite E500", "SportElite", "Sport",
                "Vélo elliptique pliable, 16 niveaux de résistance.");
        Product yoga = product("0000000000055", "Tapis de yoga premium", "YogaPro", "Sport",
                "Tapis antidérapant 6 mm, matière recyclée.");

        Offer casqueTech = offer(casque, techNova, "399.00", "329.00", "5.90", null,
                "https://technova.example/casque-sony-wh1000xm5");
        Offer macTech = offer(macbook, techNova, "1199.00", "999.00", "0.00", "TECH50",
                "https://technova.example/macbook-air-m3");
        Offer tvTech = offer(tv, techNova, "1499.00", "1199.00", "0.00", null,
                "https://technova.example/tv-lg-c4-55");

        Offer chaiseMaison = offer(chaise, maisonDirect, "1195.00", "899.00", "49.00", null,
                "https://maison-direct.example/chaise-aeron");
        Offer cafeMaison = offer(cafetiere, maisonDirect, "329.00", "249.00", "0.00", "CAFE10",
                "https://maison-direct.example/delonghi-magnifica-s");
        Offer aspiMaison = offer(aspirateur, maisonDirect, "549.00", "449.00", "0.00", null,
                "https://maison-direct.example/dyson-v15");

        Offer ps5Game = offer(ps5, gameZone, "549.00", "449.00", "4.90", null,
                "https://gamezone.example/ps5-slim");
        Offer switchGame = offer(switchOled, gameZone, "349.00", "299.00", "4.90", null,
                "https://gamezone.example/switch-oled");

        Offer casqueScam = offer(casque, electroPasCher, "399.00", "199.00", "9.90", null,
                "https://electro-pas-cher.example/casque-sony");
        Offer macScam = offer(macbook, electroPasCher, "1199.00", "699.00", "19.90", null,
                "https://electro-pas-cher.example/macbook-air");

        Offer petitPrinceBook = offer(petitPrince, bookCorner, "19.90", "12.90", "2.90", null,
                "https://bookcorner.example/petit-prince-collector");
        Offer atomicBook = offer(atomicHabits, bookCorner, "22.90", "14.90", "2.90", null,
                "https://bookcorner.example/atomic-habits");

        Offer veloSport = offer(velo, sportElite, "599.00", "399.00", "0.00", "SPORT20",
                "https://sport-elite.example/velo-elliptique-e500");
        Offer yogaSport = offer(yoga, sportElite, "39.90", "29.90", "4.90", null,
                "https://sport-elite.example/tapis-yoga-premium");

        interest("CATEGORY", "High-Tech", null);
        interest("BRAND", "Sony", null);
        interest("KEYWORD", "café", null);
        interest("KEYWORD", "yoga", null);

        alert(casqueTech, "Casque Sony à 329 € : -18 % vs prix médian, vendeur à risque faible.");
        alert(cafeMaison, "Machine à café à 249 € : correspond à votre intérêt « café ».");
        alert(casqueScam, "⚠️ Offre à 199 € chez un vendeur à risque élevé — vérifiez avant d'acheter.");
    }

    private Merchant merchant(String name, String domain, String legalName, String siren,
                              String country, LocalDate createdAt, double rating, int reviews,
                              boolean card, boolean paypal, boolean wireOnly, int returnDays,
                              boolean cgv, boolean contact, boolean blacklisted, int incidents,
                              String description) {
        Merchant m = new Merchant();
        m.setName(name);
        m.setDomain(domain);
        m.setLegalName(legalName);
        m.setSiren(siren);
        m.setCountry(country);
        m.setDomainCreatedAt(createdAt);
        m.setRating(rating);
        m.setReviewCount(reviews);
        m.setAcceptsCard(card);
        m.setAcceptsPaypal(paypal);
        m.setWireOnly(wireOnly);
        m.setReturnDays(returnDays);
        m.setHasCgv(cgv);
        m.setHasContactPage(contact);
        m.setBlacklisted(blacklisted);
        m.setIncidents(incidents);
        m.setDescription(description);
        return merchantRepository.save(m);
    }

    private Product product(String gtin, String title, String brand, String category, String description) {
        Product p = new Product();
        p.setGtin(gtin);
        p.setTitle(title);
        p.setBrand(brand);
        p.setCategory(category);
        p.setDescription(description);
        return productRepository.save(p);
    }

    private Offer offer(Product product, Merchant merchant, String reference, String current,
                        String shipping, String coupon, String url) {
        Offer o = new Offer();
        o.setProduct(product);
        o.setMerchant(merchant);
        o.setPrice(new BigDecimal(current));
        o.setShipping(new BigDecimal(shipping));
        o.setCurrency("EUR");
        o.setUrl(url);
        o.setInStock(true);
        o.setCouponCode(coupon);
        o.setSeenAt(LocalDateTime.now().minusHours((long) (Math.random() * 48)));
        Offer saved = offerRepository.save(o);
        addHistory(product, merchant, new BigDecimal(reference), new BigDecimal(current));
        return saved;
    }

    private void addHistory(Product product, Merchant merchant, BigDecimal reference, BigDecimal current) {
        BigDecimal[] prices = {
                reference,
                reference.multiply(new BigDecimal("0.98")),
                reference.multiply(new BigDecimal("1.02")),
                reference.multiply(new BigDecimal("0.97")),
                reference,
                current
        };
        for (int i = 0; i < prices.length; i++) {
            PricePoint point = new PricePoint();
            point.setProduct(product);
            point.setMerchant(merchant);
            point.setPrice(prices[i].setScale(2, RoundingMode.HALF_UP));
            point.setDate(LocalDate.now().minusDays(90L - i * 18L));
            pricePointRepository.save(point);
        }
    }

    private void interest(String type, String value, BigDecimal maxPrice) {
        UserInterest interest = new UserInterest();
        interest.setUserId("demo");
        interest.setType(type);
        interest.setValue(value);
        interest.setMaxPrice(maxPrice);
        interest.setActive(true);
        interestRepository.save(interest);
    }

    private void alert(Offer offer, String reason) {
        Alert alert = new Alert();
        alert.setUserId("demo");
        alert.setOffer(offer);
        alert.setReason(reason);
        alert.setCreatedAt(LocalDateTime.now().minusHours((long) (Math.random() * 24)));
        alert.setRead(false);
        alertRepository.save(alert);
    }
}
