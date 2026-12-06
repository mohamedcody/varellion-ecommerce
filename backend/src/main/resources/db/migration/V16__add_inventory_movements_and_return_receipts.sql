-- ============================================================================
-- VARELLION E-Commerce Database Migration
-- Migration: V16__add_inventory_movements_and_return_receipts.sql
-- Description: Create auditable warehouse return_receipts, return_receipt_items,
--              and append-only inventory_movements ledger with RLS and PostgREST
--              privilege hardening.
-- Issue: INV-01
-- Database: PostgreSQL 15+ (Supabase)
-- ============================================================================

-- ============================================================================
-- TABLE 1: public.return_receipts
-- Physical warehouse receipt confirming inspection of returned/post-shipped items
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.return_receipts (
    receipt_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    order_id UUID NOT NULL
        REFERENCES public.orders(order_id)
        ON DELETE RESTRICT,

    idempotency_key VARCHAR(128) NOT NULL UNIQUE
        CHECK (LENGTH(TRIM(idempotency_key)) > 0),

    received_by BIGINT NULL
        REFERENCES public.users(id)
        ON DELETE SET NULL,

    warehouse_notes TEXT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_return_receipts_order_id
    ON public.return_receipts(order_id);


-- ============================================================================
-- TABLE 2: public.return_receipt_items
-- Per-line inspection outcome separating sellable restock vs damaged units
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.return_receipt_items (
    receipt_item_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    receipt_id UUID NOT NULL
        REFERENCES public.return_receipts(receipt_id)
        ON DELETE CASCADE,

    order_item_id UUID NOT NULL
        REFERENCES public.order_items(order_item_id)
        ON DELETE RESTRICT,

    product_id UUID NULL
        REFERENCES public.products(product_id)
        ON DELETE RESTRICT,

    accepted_sellable_qty INTEGER NOT NULL
        CHECK (accepted_sellable_qty >= 0),

    damaged_qty INTEGER NOT NULL
        CHECK (damaged_qty >= 0),

    condition_notes TEXT NULL,

    CONSTRAINT chk_return_receipt_item_positive_qty
        CHECK (accepted_sellable_qty + damaged_qty > 0),

    CONSTRAINT uq_receipt_order_item
        UNIQUE (receipt_id, order_item_id)
);

CREATE INDEX IF NOT EXISTS idx_return_receipt_items_order_item_id
    ON public.return_receipt_items(order_item_id);

CREATE INDEX IF NOT EXISTS idx_return_receipt_items_receipt_id
    ON public.return_receipt_items(receipt_id);


-- ============================================================================
-- TABLE 3: public.inventory_movements
-- Append-only inventory ledger tracking every stock & reservation mutation
-- ============================================================================
CREATE TABLE IF NOT EXISTS public.inventory_movements (
    movement_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    product_id UUID NOT NULL
        REFERENCES public.products(product_id)
        ON DELETE RESTRICT,

    order_id UUID NULL
        REFERENCES public.orders(order_id)
        ON DELETE SET NULL,

    receipt_id UUID NULL
        REFERENCES public.return_receipts(receipt_id)
        ON DELETE SET NULL,

    movement_type VARCHAR(40) NOT NULL
        CHECK (movement_type IN (
            'RESERVATION_CREATED',
            'RESERVATION_RELEASED',
            'RESERVATION_EXPIRED',
            'SHIPMENT_DEDUCTED',
            'RETURN_RESTOCKED',
            'RETURN_DAMAGED',
            'ADMIN_ADJUSTMENT'
        )),

    quantity_delta INTEGER NOT NULL,
    reserved_delta INTEGER NOT NULL DEFAULT 0,
    stock_after INTEGER NOT NULL,
    reserved_after INTEGER NOT NULL,

    actor_id BIGINT NULL
        REFERENCES public.users(id)
        ON DELETE SET NULL,

    reason TEXT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_inventory_movements_product_created_at
    ON public.inventory_movements(product_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_inventory_movements_order_id
    ON public.inventory_movements(order_id);

CREATE INDEX IF NOT EXISTS idx_inventory_movements_receipt_id
    ON public.inventory_movements(receipt_id);


-- ============================================================================
-- ROW LEVEL SECURITY (RLS) & POSTGREST PRIVILEGE HARDENING
-- ============================================================================
ALTER TABLE public.return_receipts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.return_receipt_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.inventory_movements ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    REVOKE ALL ON TABLE public.return_receipts FROM PUBLIC;
    REVOKE ALL ON TABLE public.return_receipt_items FROM PUBLIC;
    REVOKE ALL ON TABLE public.inventory_movements FROM PUBLIC;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        REVOKE ALL ON TABLE public.return_receipts FROM anon;
        REVOKE ALL ON TABLE public.return_receipt_items FROM anon;
        REVOKE ALL ON TABLE public.inventory_movements FROM anon;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        REVOKE ALL ON TABLE public.return_receipts FROM authenticated;
        REVOKE ALL ON TABLE public.return_receipt_items FROM authenticated;
        REVOKE ALL ON TABLE public.inventory_movements FROM authenticated;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        GRANT ALL ON TABLE public.return_receipts TO service_role;
        GRANT ALL ON TABLE public.return_receipt_items TO service_role;
        GRANT ALL ON TABLE public.inventory_movements TO service_role;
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
