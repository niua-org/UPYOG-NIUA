-- Add additional_info (jsonb) to all active SV tables and their audit tables
-- (excludes eg_sv_address_detail_archive)

ALTER TABLE public.eg_sv_street_vending_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_street_vending_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_vendor_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_vendor_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_document_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_document_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_bank_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_bank_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_operation_time_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_operation_time_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_beneficiary_schemes_detail
    ADD COLUMN IF NOT EXISTS additional_info jsonb;

ALTER TABLE public.eg_sv_beneficiary_schemes_detail_auditdetails
    ADD COLUMN IF NOT EXISTS additional_info jsonb;
