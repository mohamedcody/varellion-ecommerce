-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V17__add_version_to_products.sql
-- Description: Add version column for optimistic concurrency control on products
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

ALTER TABLE public.products
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
