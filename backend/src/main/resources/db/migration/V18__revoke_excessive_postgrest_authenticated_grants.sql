-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V18__revoke_excessive_postgrest_authenticated_grants.sql
-- Description: Revoke all PostgREST table privileges on public.customers,
--              public.customer_addresses, public.orders, and public.order_items
--              from PUBLIC, anon, and authenticated roles, plus revoke direct
--              EXECUTE on public.set_updated_at() from client roles.
--              Preserves existing ENABLE ROW LEVEL SECURITY and service_role /
--              table-owner (postgres) access used by the Spring Boot backend.
-- Security Issue: SEC-05
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================
--
-- PRE-FLIGHT CHECK (run on target DB before applying if datasource role is unverified):
--   SELECT current_user,
--          session_user,
--          pg_has_role(current_user, 'authenticated', 'member') AS inherits_authenticated,
--          pg_has_role(current_user, 'anon', 'member')          AS inherits_anon;
--   -- Expected: inherits_authenticated = false, inherits_anon = false
-- ============================================================================

DO $$
BEGIN
    -- 1. Revoke all table-level privileges from PUBLIC pseudo-role
    REVOKE ALL ON TABLE public.customers FROM PUBLIC;
    REVOKE ALL ON TABLE public.customer_addresses FROM PUBLIC;
    REVOKE ALL ON TABLE public.orders FROM PUBLIC;
    REVOKE ALL ON TABLE public.order_items FROM PUBLIC;

    -- 2. Revoke all table-level privileges from anon (idempotent role check)
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON TABLE public.customers FROM anon;
        REVOKE ALL ON TABLE public.customer_addresses FROM anon;
        REVOKE ALL ON TABLE public.orders FROM anon;
        REVOKE ALL ON TABLE public.order_items FROM anon;
    END IF;

    -- 3. Revoke all table-level privileges from authenticated (idempotent role check)
    --    Removes legacy V1 (SELECT, UPDATE on customers; ALL on customer_addresses)
    --    and V5 (SELECT on orders, order_items) PostgREST grants.
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON TABLE public.customers FROM authenticated;
        REVOKE ALL ON TABLE public.customer_addresses FROM authenticated;
        REVOKE ALL ON TABLE public.orders FROM authenticated;
        REVOKE ALL ON TABLE public.order_items FROM authenticated;
    END IF;

    -- 4. Ensure service_role maintains full administrative access (matches V14)
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        GRANT ALL ON TABLE public.customers TO service_role;
        GRANT ALL ON TABLE public.customer_addresses TO service_role;
        GRANT ALL ON TABLE public.orders TO service_role;
        GRANT ALL ON TABLE public.order_items TO service_role;
    END IF;

    -- 5. Revoke direct execution of shared trigger function public.set_updated_at()
    --    from client roles (matching V1 hardening on set_customer_updated_at()).
    --    Existing BEFORE UPDATE triggers continue firing normally.
    IF to_regprocedure('public.set_updated_at()') IS NOT NULL THEN
        REVOKE ALL ON FUNCTION public.set_updated_at() FROM PUBLIC;

        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
            REVOKE ALL ON FUNCTION public.set_updated_at() FROM anon;
        END IF;

        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
            REVOKE ALL ON FUNCTION public.set_updated_at() FROM authenticated;
        END IF;
    END IF;
END $$;

-- 6. Notify PostgREST to reload its schema cache immediately
DO $$
BEGIN
    PERFORM pg_notify('pgrst', 'reload schema');
EXCEPTION
    WHEN OTHERS THEN
        NULL; -- Gracefully ignore in environments where PostgREST channel is inactive
END $$;

-- ============================================================================
-- POST-MIGRATION VERIFICATION SQL
-- ============================================================================
-- 1. Verify zero table privileges remain for PUBLIC, anon, or authenticated:
--   SELECT grantee, table_name, privilege_type
--   FROM information_schema.role_table_grants
--   WHERE table_schema = 'public'
--     AND table_name IN ('customers', 'customer_addresses', 'orders', 'order_items')
--     AND grantee IN ('PUBLIC', 'anon', 'authenticated');
--   -- Expected: 0 rows
--
-- 2. Verify effective privileges for anon and authenticated return false:
--   SELECT t.table_name,
--          has_table_privilege('anon',          format('public.%I', t.table_name), 'SELECT') AS anon_select,
--          has_table_privilege('authenticated', format('public.%I', t.table_name), 'SELECT') AS auth_select,
--          has_table_privilege('authenticated', format('public.%I', t.table_name), 'INSERT') AS auth_insert,
--          has_table_privilege('authenticated', format('public.%I', t.table_name), 'UPDATE') AS auth_update,
--          has_table_privilege('authenticated', format('public.%I', t.table_name), 'DELETE') AS auth_delete
--   FROM (VALUES ('customers'), ('customer_addresses'), ('orders'), ('order_items')) AS t(table_name);
--   -- Expected: all boolean columns = false
--
-- 3. Verify RLS remains enabled on all four tables:
--   SELECT tablename, rowsecurity
--   FROM pg_tables
--   WHERE schemaname = 'public'
--     AND tablename IN ('customers', 'customer_addresses', 'orders', 'order_items');
--   -- Expected: rowsecurity = true for all 4 rows
--
-- 4. Verify public.set_updated_at() is not directly executable by anon/authenticated:
--   SELECT has_function_privilege('anon',          'public.set_updated_at()', 'EXECUTE') AS anon_exec,
--          has_function_privilege('authenticated', 'public.set_updated_at()', 'EXECUTE') AS auth_exec;
--   -- Expected: anon_exec = false, auth_exec = false
-- ============================================================================
