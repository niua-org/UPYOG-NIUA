-- Align ug_user_income.identifier_type CHECK constraint with MDMS Family.TaxIdTypes (allowing PAN, TAN, GST, GSTIN).
DO $$
DECLARE
    constraint_rec RECORD;
BEGIN
    FOR constraint_rec IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'ug_user_income'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) ILIKE '%identifier_type%'
    LOOP
        EXECUTE format('ALTER TABLE ug_user_income DROP CONSTRAINT IF EXISTS %I', constraint_rec.conname);
    END LOOP;
END $$;

ALTER TABLE ug_user_income
    ADD CONSTRAINT chk_ug_user_income_identifier_type
    CHECK (identifier_type IS NULL OR identifier_type IN ('PAN', 'TAN', 'GST', 'GSTIN'));
