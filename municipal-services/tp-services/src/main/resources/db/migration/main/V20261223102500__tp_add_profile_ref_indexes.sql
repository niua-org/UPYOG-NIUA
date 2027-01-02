CREATE INDEX IF NOT EXISTS idx_upyog_rs_applicant_uuid
    ON public.upyog_rs_tree_pruning_booking_detail(applicant_uuid);

CREATE INDEX IF NOT EXISTS idx_upyog_rs_address_detail_id
    ON public.upyog_rs_tree_pruning_booking_detail(address_detail_id);
