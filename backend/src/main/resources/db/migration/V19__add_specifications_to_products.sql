-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V19__add_specifications_to_products.sql
-- Description: Add data-driven specifications JSONB column to public.products
--              and grant column-level SELECT to PostgREST client roles (anon, authenticated).
-- Issue: BRAND-01
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

ALTER TABLE public.products
    ADD COLUMN IF NOT EXISTS specifications JSONB NOT NULL DEFAULT '[]'::jsonb;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        GRANT SELECT (specifications) ON TABLE public.products TO anon;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        GRANT SELECT (specifications) ON TABLE public.products TO authenticated;
    END IF;
END $$;

DO $$
BEGIN
    PERFORM pg_notify('pgrst', 'reload schema');
EXCEPTION
    WHEN OTHERS THEN
        NULL; -- Gracefully ignore in environments where PostgREST channel is inactive
END $$;
