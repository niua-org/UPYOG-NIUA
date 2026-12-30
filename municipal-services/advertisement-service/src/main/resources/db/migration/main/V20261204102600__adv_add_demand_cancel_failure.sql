CREATE TABLE IF NOT EXISTS public.eg_adv_demand_cancel_failure (
    id                 BIGSERIAL PRIMARY KEY,
    booking_id         CHARACTER VARYING(64) NOT NULL,
    tenant_id          CHARACTER VARYING(64),
    booking_no         CHARACTER VARYING(64),
    error_message      TEXT,
    status             CHARACTER VARYING(32) NOT NULL DEFAULT 'PENDING',
    created_time       BIGINT NOT NULL,
    last_modified_time BIGINT
);

CREATE INDEX IF NOT EXISTS idx_adv_demand_cancel_failure_status
    ON public.eg_adv_demand_cancel_failure (status);
