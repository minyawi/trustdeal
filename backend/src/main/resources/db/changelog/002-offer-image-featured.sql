--liquibase formatted sql

--changeset trustdeal:002-offer-image-featured
ALTER TABLE offer ADD COLUMN IF NOT EXISTS image_url VARCHAR(2000);
ALTER TABLE offer ADD COLUMN IF NOT EXISTS featured BOOLEAN NOT NULL DEFAULT TRUE;
