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

-- Drop self-referential FK on eg_sv_vendor_detail and rename vendor_id to vendor_user_uuid
ALTER TABLE public.eg_sv_vendor_detail
    DROP CONSTRAINT IF EXISTS eg_sv_vendor_detail_vendor_id_fk;
    
ALTER TABLE public.eg_sv_vendor_detail
    RENAME COLUMN vendor_id TO vendor_user_uuid;

ALTER TABLE public.eg_sv_vendor_detail_auditdetails
    RENAME COLUMN vendor_id TO vendor_user_uuid;
