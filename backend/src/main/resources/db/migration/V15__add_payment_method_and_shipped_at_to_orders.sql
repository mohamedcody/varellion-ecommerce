-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V15__add_payment_method_and_shipped_at_to_orders.sql
-- Description: Add persistent payment_method and shipped_at columns to
--              public.orders with honest historical backfill (never fabricating
--              COD for unverified legacy rows) and lifecycle shipped_at backfill.
-- Issues: ORD-02, INV-01
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

-- 1. Add columns (nullable initially for safe historical backfill)
ALTER TABLE public.orders
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(30);

ALTER TABLE public.orders
    ADD COLUMN IF NOT EXISTS shipped_at TIMESTAMPTZ NULL;

-- 2. Honest historical backfill for payment_method
--    Only rows with explicit evidence in admin_notes are classified;
--    all unverified historical rows are recorded as 'UNKNOWN'.
UPDATE public.orders
SET payment_method = CASE
    WHEN admin_notes LIKE '%طريقة الدفع: CASH_ON_DELIVERY%' THEN 'CASH_ON_DELIVERY'
    WHEN admin_notes LIKE '%طريقة الدفع المطلوبة: CARD%' THEN 'CARD'
    WHEN admin_notes LIKE '%طريقة الدفع المطلوبة: INSTAPAY%' THEN 'INSTAPAY'
    WHEN admin_notes LIKE '%طريقة الدفع المطلوبة: VODAFONE_CASH%' THEN 'VODAFONE_CASH'
    WHEN admin_notes LIKE '%طريقة الدفع المطلوبة: CASH_ON_DELIVERY%' THEN 'CASH_ON_DELIVERY'
    ELSE 'UNKNOWN'
END
WHERE payment_method IS NULL;

-- 3. Enforce default, NOT NULL, and CHECK constraint on payment_method
ALTER TABLE public.orders
    ALTER COLUMN payment_method SET DEFAULT 'CASH_ON_DELIVERY';

ALTER TABLE public.orders
    ALTER COLUMN payment_method SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'chk_orders_payment_method'
          AND conrelid = 'public.orders'::regclass
    ) THEN
        ALTER TABLE public.orders
            ADD CONSTRAINT chk_orders_payment_method
            CHECK (payment_method IN ('CASH_ON_DELIVERY', 'CARD', 'INSTAPAY', 'VODAFONE_CASH', 'UNKNOWN'));
    END IF;
END $$;

-- 4. Backfill shipped_at from earliest SHIPPED transition in order_status_history
UPDATE public.orders o
SET shipped_at = h.first_shipped_at
FROM (
    SELECT order_id, MIN(created_at) AS first_shipped_at
    FROM public.order_status_history
    WHERE new_status = 'SHIPPED'
    GROUP BY order_id
) h
WHERE o.order_id = h.order_id
  AND o.shipped_at IS NULL;

-- Fallback to updated_at ONLY for post-shipment rows still missing shipped_at
UPDATE public.orders
SET shipped_at = updated_at
WHERE shipped_at IS NULL
  AND order_status IN ('SHIPPED', 'DELIVERED', 'DELIVERY_FAILED', 'RETURNED', 'EXCHANGED');
