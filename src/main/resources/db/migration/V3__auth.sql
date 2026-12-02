ALTER TABLE _user
    ADD COLUMN keycloak_id UUID;

ALTER TABLE _user
    ADD CONSTRAINT uq_user_phone UNIQUE (phone);

ALTER TABLE _user
    ADD CONSTRAINT uq_user_keycloak_id UNIQUE NOT NULL(keycloak_id);