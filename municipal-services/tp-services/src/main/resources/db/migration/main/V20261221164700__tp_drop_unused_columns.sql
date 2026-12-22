ALTER TABLE public.upyog_rs_tree_pruning_booking_detail
    DROP COLUMN IF EXISTS user_uuid,
    DROP COLUMN IF EXISTS address_id,
    DROP COLUMN IF EXISTS alternate_mobile_no;

ALTER TABLE public.upyog_rs_tree_pruning_booking_detail_audit
    DROP COLUMN IF EXISTS user_uuid,
    DROP COLUMN IF EXISTS address_id,
    DROP COLUMN IF EXISTS alternate_mobile_no;
