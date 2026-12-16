-- Ensure property_id + floor_no unique index allows re-application after PERMANENTLY_DISCONNECTED or REJECTED
DROP INDEX IF EXISTS idx_ug_gc_prop_floor;
CREATE UNIQUE INDEX IF NOT EXISTS idx_ug_gc_prop_floor
    ON ug_gc_application(property_id, floor_no)
    WHERE connection_status != 'PERMANENTLY_DISCONNECTED'
      AND status != 'REJECTED';
