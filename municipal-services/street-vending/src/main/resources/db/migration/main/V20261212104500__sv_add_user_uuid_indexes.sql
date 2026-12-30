-- flyway:executeInTransaction=false
-- Non-transactional index creation to avoid SHARE locks on live tables

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_sv_detail_vendor_uuid
    ON public.eg_sv_street_vending_detail (vendor_uuid);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_sv_detail_permanent_address_id
    ON public.eg_sv_street_vending_detail (permanent_address_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_sv_detail_correspondence_address_id
    ON public.eg_sv_street_vending_detail (correspondence_address_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_sv_vendor_detail_vendor_user_uuid
    ON public.eg_sv_vendor_detail (vendor_user_uuid);
