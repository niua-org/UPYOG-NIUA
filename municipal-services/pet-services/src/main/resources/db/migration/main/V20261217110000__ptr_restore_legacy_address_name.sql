DO $$
BEGIN
    IF to_regclass('eg_ptr_address') IS NULL
       AND to_regclass('eg_ptr_address_archive') IS NOT NULL THEN
        ALTER TABLE eg_ptr_address_archive RENAME TO eg_ptr_address;
    END IF;
END
$$;
