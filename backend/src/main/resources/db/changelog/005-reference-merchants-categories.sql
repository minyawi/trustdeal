--liquibase formatted sql

--changeset trustdeal:005-merchant-domain-unique
CREATE UNIQUE INDEX IF NOT EXISTS uq_merchant_domain ON merchant(domain);

--changeset trustdeal:005-reference-merchants
INSERT INTO merchant (name, domain, legal_name, siren, country, rating, review_count, accepts_card, accepts_paypal, wire_only, return_days, has_cgv, has_contact_page, incidents, verified, description)
VALUES
('Amazon', 'amazon.fr', 'Amazon France Services SAS', '421214047', 'FR', 4.5, 50000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Grande marketplace connue.'),
('Cdiscount', 'cdiscount.com', 'Cdiscount', '424059822', 'FR', 4.2, 30000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Marketplace française connue.'),
('Fnac', 'fnac.com', 'Fnac Darty', '055800296', 'FR', 4.4, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne retail connue.'),
('Darty', 'darty.com', 'Fnac Darty', '542086616', 'FR', 4.3, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne retail connue.'),
('Boulanger', 'boulanger.com', 'Boulanger', '347384570', 'FR', 4.4, 15000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne retail connue.'),
('Carrefour', 'carrefour.fr', 'Carrefour', '652014051', 'FR', 4.1, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Grande enseigne de distribution.'),
('E.Leclerc', 'e.leclerc', 'E.Leclerc', NULL, 'FR', 4.1, 15000, TRUE, FALSE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Grande enseigne de distribution.'),
('Intermarché', 'intermarche.com', 'ITM Entreprises', '341192227', 'FR', 4.0, 10000, TRUE, FALSE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Grande enseigne de distribution.'),
('Auchan', 'auchan.fr', 'Auchan Retail France', '410409460', 'FR', 4.0, 10000, TRUE, FALSE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Grande enseigne de distribution.'),
('Lidl', 'lidl.fr', 'Lidl', '343262622', 'FR', 4.0, 10000, TRUE, FALSE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne discount connue.')
ON CONFLICT (domain) DO UPDATE SET
  name = EXCLUDED.name,
  legal_name = COALESCE(EXCLUDED.legal_name, merchant.legal_name),
  siren = COALESCE(EXCLUDED.siren, merchant.siren),
  country = COALESCE(EXCLUDED.country, merchant.country),
  rating = GREATEST(merchant.rating, EXCLUDED.rating),
  review_count = GREATEST(merchant.review_count, EXCLUDED.review_count),
  accepts_card = (merchant.accepts_card OR EXCLUDED.accepts_card),
  accepts_paypal = (merchant.accepts_paypal OR EXCLUDED.accepts_paypal),
  wire_only = (merchant.wire_only AND EXCLUDED.wire_only),
  return_days = GREATEST(merchant.return_days, EXCLUDED.return_days),
  has_cgv = (merchant.has_cgv OR EXCLUDED.has_cgv),
  has_contact_page = (merchant.has_contact_page OR EXCLUDED.has_contact_page),
  verified = (merchant.verified OR EXCLUDED.verified),
  description = COALESCE(EXCLUDED.description, merchant.description);
