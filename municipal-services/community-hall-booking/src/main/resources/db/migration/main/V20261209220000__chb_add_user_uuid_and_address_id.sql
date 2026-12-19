-- Reference citizen identity and personal address in egov-user.
-- Column order must stay identical on the booking table and its audit table
-- because audit inserts use INSERT INTO ... SELECT *.
-- Legacy copied columns are kept. No backfill.

ALTER TABLE public.eg_chb_booking_detail
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint;

ALTER TABLE public.eg_chb_booking_detail_audit
    ADD COLUMN IF NOT EXISTS user_uuid character varying(64),
    ADD COLUMN IF NOT EXISTS address_id bigint;

CREATE INDEX IF NOT EXISTS idx_eg_chb_booking_detail_user_uuid
    ON public.eg_chb_booking_detail (user_uuid);

CREATE INDEX IF NOT EXISTS idx_eg_chb_booking_detail_address_id
    ON public.eg_chb_booking_detail (address_id);

-- New bookings leave copied identity null. Bank columns stay NOT NULL.
-- There is no eg_chb_applicant_detail_audit table to alter.
ALTER TABLE public.eg_chb_applicant_detail
    ALTER COLUMN applicant_name DROP NOT NULL,
    ALTER COLUMN applicant_email_id DROP NOT NULL,
    ALTER COLUMN applicant_mobile_no DROP NOT NULL;
