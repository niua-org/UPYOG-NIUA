ALTER TABLE public.eg_adv_booking_detail
    ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(150);

ALTER TABLE public.eg_adv_booking_detail_audit
    ADD COLUMN IF NOT EXISTS alternate_mobile_no CHARACTER VARYING(150);
