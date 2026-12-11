--liquibase formatted sql

--changeset trustdeal:006-more-known-merchants
INSERT INTO merchant (name, domain, legal_name, siren, country, rating, review_count, accepts_card, accepts_paypal, wire_only, return_days, has_cgv, has_contact_page, incidents, verified, description)
VALUES
('Decathlon', 'decathlon.fr', 'Decathlon SE', '500569405', 'FR', 4.4, 25000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne sport connue.'),
('Leroy Merlin', 'leroymerlin.fr', 'Leroy Merlin France', '384560942', 'FR', 4.2, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne bricolage/jardin connue.'),
('Back Market', 'backmarket.fr', 'Jung SAS (Back Market)', '808251304', 'FR', 4.3, 30000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Marketplace reconditionné connue.'),
('LDLC', 'ldlc.com', 'Groupe LDLC', '403554181', 'FR', 4.5, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Spécialiste high-tech connu.'),
('La Redoute', 'laredoute.fr', 'La Redoute', '477180186', 'FR', 4.1, 15000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne mode/maison connue.'),
('Monoprix', 'monoprix.fr', 'Monoprix', '552083297', 'FR', 4.0, 8000, TRUE, FALSE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne distribution connue.'),
('Castorama', 'castorama.fr', 'Castorama France', '303524941', 'FR', 4.0, 12000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne bricolage connue.'),
('Conforama', 'conforama.fr', 'Conforama France', '414948695', 'FR', 3.9, 12000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne maison connue.'),
('Micromania', 'micromania.fr', 'Micromania-Zing', '420669538', 'FR', 4.0, 8000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne gaming connue.'),
('Sephora', 'sephora.fr', 'Sephora', '393712286', 'FR', 4.2, 15000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne beauté connue.'),
('Rue du Commerce', 'rueducommerce.fr', 'Rue du Commerce', '422797720', 'FR', 4.1, 10000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Marketplace high-tech/maison connue.'),
('Materiel.net', 'materiel.net', 'Materiel.net', '438509105', 'FR', 4.7, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Spécialiste high-tech connu.'),
('Galeries Lafayette', 'galerieslafayette.com', 'Galeries Lafayette', '572062594', 'FR', 4.1, 10000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Enseigne mode/maison connue.'),
('Showroomprivé', 'showroomprive.com', 'Showroomprive.com', '479389035', 'FR', 3.9, 15000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Vente privée en ligne connue.'),
('Veepee', 'veepee.fr', 'Veepee', '434317293', 'FR', 4.0, 20000, TRUE, TRUE, FALSE, 30, TRUE, TRUE, 0, TRUE, 'Vente privée en ligne connue.')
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
