--liquibase formatted sql

--changeset trustdeal:009-offer-url-verification
ALTER TABLE offer ADD COLUMN IF NOT EXISTS url_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE offer ADD COLUMN IF NOT EXISTS fallback_url VARCHAR(1000);
