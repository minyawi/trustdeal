--liquibase formatted sql

--changeset trustdeal:003-offer-list-price-merchant-verified
ALTER TABLE offer ADD COLUMN IF NOT EXISTS list_price NUMERIC(19,2);
ALTER TABLE merchant ADD COLUMN IF NOT EXISTS verified BOOLEAN NOT NULL DEFAULT FALSE;
