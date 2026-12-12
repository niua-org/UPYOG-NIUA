ALTER TABLE eg_user
ADD CONSTRAINT eg_user_mobilenumber_name_active_type_unique UNIQUE (mobilenumber, name, active, type);
