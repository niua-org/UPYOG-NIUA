-- Add user_uuid and address_id to eg_adv_booking_detail and eg_adv_booking_detail_audit
-- (Column order must remain identical between main and audit tables for INSERT INTO ... SELECT *)

ALTER TABLE public.eg_adv_booking_detail
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint,
    ADD COLUMN IF NOT EXISTS created_by_type character varying(32);

ALTER TABLE public.eg_adv_booking_detail_audit
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint,
    ADD COLUMN IF NOT EXISTS created_by_type character varying(32);

CREATE INDEX IF NOT EXISTS idx_adv_booking_user_uuid
    ON public.eg_adv_booking_detail (user_uuid);

CREATE INDEX IF NOT EXISTS idx_adv_booking_address_id
    ON public.eg_adv_booking_detail (address_id);

-- Align eg_adv_cart_detail_audit column lengths with eg_adv_cart_detail (VARCHAR(64))
ALTER TABLE public.eg_adv_cart_detail_audit
    ALTER COLUMN location TYPE character varying(64),
    ALTER COLUMN face_area TYPE character varying(64);
