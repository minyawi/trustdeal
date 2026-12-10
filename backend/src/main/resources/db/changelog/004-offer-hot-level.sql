--liquibase formatted sql

--changeset trustdeal:004-offer-hot-level
ALTER TABLE offer ADD COLUMN IF NOT EXISTS hot_level VARCHAR(20);
