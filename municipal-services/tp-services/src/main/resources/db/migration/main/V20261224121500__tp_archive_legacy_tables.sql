ALTER TABLE IF EXISTS public.upyog_rs_tree_pruning_applicant_details
    RENAME TO upyog_rs_tree_pruning_applicant_details_archive;

ALTER TABLE IF EXISTS public.upyog_rs_tree_pruning_address_details
    RENAME TO upyog_rs_tree_pruning_address_details_archive;
