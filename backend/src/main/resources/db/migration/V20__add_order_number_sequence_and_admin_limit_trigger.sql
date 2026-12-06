-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V20__add_order_number_sequence_and_admin_limit_trigger.sql
-- Description:
--   1. DB-04: Create collision-free PostgreSQL sequence public.order_number_seq
--      and advance it past any existing VAR-YYYYMMDD-<digits> order suffix.
--   2. DB-02: Enforce a hard database-level maximum of 5 ADMIN accounts on
--      public.users via advisory-locked BEFORE INSERT OR UPDATE trigger.
-- Issues: DB-04, DB-02
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

-- ============================================================================
-- 1. DB-04: Collision-free order number sequence
-- ============================================================================
CREATE SEQUENCE IF NOT EXISTS public.order_number_seq
    AS BIGINT
    START WITH 1000
    INCREMENT BY 1
    NO CYCLE;

DO $$
DECLARE
    max_suffix BIGINT;
BEGIN
    SELECT MAX((regexp_match(order_number, '^VAR-\d{8}-(\d+)$'))[1]::BIGINT)
    INTO max_suffix
    FROM public.orders
    WHERE order_number ~ '^VAR-\d{8}-\d{1,18}$';

    IF max_suffix IS NOT NULL AND max_suffix >= 1000 THEN
        PERFORM setval('public.order_number_seq', max_suffix, true);
    END IF;
END $$;

DO $$
BEGIN
    REVOKE ALL ON SEQUENCE public.order_number_seq FROM PUBLIC;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON SEQUENCE public.order_number_seq FROM anon;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON SEQUENCE public.order_number_seq FROM authenticated;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        GRANT USAGE, SELECT ON SEQUENCE public.order_number_seq TO service_role;
    END IF;
END $$;


-- ============================================================================
-- 2. DB-02: Database-level max 5 ADMIN accounts trigger on public.users
-- ============================================================================
CREATE OR REPLACE FUNCTION public.enforce_max_admins_limit()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    admin_count INTEGER;
BEGIN
    IF UPPER(TRIM(COALESCE(NEW.role, ''))) IN ('ADMIN', 'ROLE_ADMIN') THEN
        PERFORM pg_advisory_xact_lock(hashtext('public.users.max_admins_limit'));

        SELECT COUNT(*)
        INTO admin_count
        FROM public.users
        WHERE UPPER(TRIM(COALESCE(role, ''))) IN ('ADMIN', 'ROLE_ADMIN')
          AND (TG_OP = 'INSERT' OR id <> NEW.id);

        IF admin_count >= 5 THEN
            RAISE EXCEPTION 'Maximum limit of 5 ADMIN accounts reached'
                USING ERRCODE = 'P0001';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_limit_max_admins ON public.users;

CREATE TRIGGER trg_limit_max_admins
BEFORE INSERT OR UPDATE ON public.users
FOR EACH ROW
EXECUTE FUNCTION public.enforce_max_admins_limit();

DO $$
BEGIN
    IF to_regprocedure('public.enforce_max_admins_limit()') IS NOT NULL THEN
        REVOKE ALL ON FUNCTION public.enforce_max_admins_limit() FROM PUBLIC;

        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
            REVOKE ALL ON FUNCTION public.enforce_max_admins_limit() FROM anon;
        END IF;

        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
            REVOKE ALL ON FUNCTION public.enforce_max_admins_limit() FROM authenticated;
        END IF;
    END IF;
END $$;

-- Notify PostgREST to reload its schema cache immediately
DO $$
BEGIN
    PERFORM pg_notify('pgrst', 'reload schema');
EXCEPTION
    WHEN OTHERS THEN
        NULL; -- Gracefully ignore in environments where PostgREST channel is inactive
END $$;
