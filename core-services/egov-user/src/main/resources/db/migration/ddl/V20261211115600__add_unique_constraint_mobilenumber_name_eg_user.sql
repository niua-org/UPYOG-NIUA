ALTER TABLE eg_user
ADD CONSTRAINT eg_user_mobilenumber_name_unique UNIQUE (mobilenumber, name);
