-- Add vendor_uuid, permanent_address_id, and correspondence_address_id to eg_sv_street_vending_detail and its audit table
-- (Column order must remain identical between main and audit tables)

ALTER TABLE public.eg_sv_street_vending_detail
    ADD COLUMN IF NOT EXISTS vendor_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS permanent_address_id bigint,
    ADD COLUMN IF NOT EXISTS correspondence_address_id bigint;

ALTER TABLE public.eg_sv_street_vending_detail_auditdetails
    ADD COLUMN IF NOT EXISTS vendor_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS permanent_address_id bigint,
    ADD COLUMN IF NOT EXISTS correspondence_address_id bigint;

CREATE INDEX IF NOT EXISTS idx_sv_detail_vendor_uuid
    ON public.eg_sv_street_vending_detail (vendor_uuid);

CREATE INDEX IF NOT EXISTS idx_sv_detail_permanent_address_id
    ON public.eg_sv_street_vending_detail (permanent_address_id);

CREATE INDEX IF NOT EXISTS idx_sv_detail_correspondence_address_id
    ON public.eg_sv_street_vending_detail (correspondence_address_id);

-- Drop self-referential FK on eg_sv_vendor_detail and rename vendor_id to vendor_user_uuid
ALTER TABLE public.eg_sv_vendor_detail
    DROP CONSTRAINT IF EXISTS eg_sv_vendor_detail_vendor_id_fk;
    
ALTER TABLE public.eg_sv_vendor_detail
    RENAME COLUMN vendor_id TO vendor_user_uuid;

ALTER TABLE public.eg_sv_vendor_detail_auditdetails
    RENAME COLUMN vendor_id TO vendor_user_uuid;
