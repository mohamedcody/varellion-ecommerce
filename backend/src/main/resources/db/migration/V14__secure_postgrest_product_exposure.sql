-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V14__secure_postgrest_product_exposure.sql
-- Description: Revoke table-level SELECT on public.products from client roles
--              and grant column-level SELECT strictly on public catalog fields,
--              blocking public exposure of cost_price, stock_quantity, and reserved_quantity.
-- Security Issue: SEC-01 / DB-01
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

DO $$
BEGIN
    -- 1. Revoke all table-level privileges from PUBLIC pseudo-role on public.products
    REVOKE ALL ON TABLE public.products FROM PUBLIC;

    -- 2. Revoke table-level access from anon and grant strictly public catalog columns
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON TABLE public.products FROM anon;
        GRANT SELECT (
            product_id,
            category_id,
            name_ar,
            name_en,
            description_ar,
            description_en,
            price,
            sku,
            is_active,
            created_at,
            updated_at
        ) ON TABLE public.products TO anon;
    END IF;

    -- 3. Revoke table-level access from authenticated and grant strictly public catalog columns
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON TABLE public.products FROM authenticated;
        GRANT SELECT (
            product_id,
            category_id,
            name_ar,
            name_en,
            description_ar,
            description_en,
            price,
            sku,
            is_active,
            created_at,
            updated_at
        ) ON TABLE public.products TO authenticated;
    END IF;

    -- 4. Ensure service_role maintains full administrative access across all columns
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        GRANT ALL ON TABLE public.products TO service_role;
    END IF;
END $$;

-- 5. Notify PostgREST to reload its schema cache immediately
DO $$
BEGIN
    PERFORM pg_notify('pgrst', 'reload schema');
EXCEPTION
    WHEN OTHERS THEN
        NULL; -- Gracefully ignore in environments where PostgREST channel is inactive
END $$;
