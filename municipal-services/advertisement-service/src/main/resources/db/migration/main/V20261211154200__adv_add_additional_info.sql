ALTER TABLE public.eg_adv_booking_detail
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_booking_detail_audit
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_cart_detail
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_cart_detail_audit
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_document_detail
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_draft_detail
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_payment_timer
    ADD COLUMN IF NOT EXISTS additional_info JSONB;

ALTER TABLE public.eg_adv_demand_cancel_failure
    ADD COLUMN IF NOT EXISTS additional_info JSONB;
