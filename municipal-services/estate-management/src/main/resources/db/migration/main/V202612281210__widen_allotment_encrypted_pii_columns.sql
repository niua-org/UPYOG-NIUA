-- Widen alternate_contact_no and email_id to hold egov-enc-service ciphertexts
ALTER TABLE ug_em_allotment_details
    ALTER COLUMN alternate_contact_no TYPE VARCHAR(512),
    ALTER COLUMN email_id TYPE VARCHAR(512);
