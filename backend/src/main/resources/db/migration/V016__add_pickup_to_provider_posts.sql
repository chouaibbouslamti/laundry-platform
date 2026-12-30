-- V016 - Add pickup column to provider_posts
ALTER TABLE provider_posts ADD COLUMN IF NOT EXISTS pickup boolean NOT NULL DEFAULT false;