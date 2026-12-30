ALTER TABLE IF EXISTS public.eg_adv_applicant_detail
    RENAME TO eg_adv_applicant_detail_archive;

ALTER TABLE IF EXISTS public.eg_adv_address_detail
    RENAME TO eg_adv_address_detail_archive;
