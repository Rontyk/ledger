ALTER TABLE _user
    ADD COLUMN keycloak_id UUID NOT NULL;

ALTER TABLE _user
    ADD CONSTRAINT uq_user_keycloak_id UNIQUE (keycloak_id);

ALTER TABLE _user
    ADD CONSTRAINT uq_user_phone UNIQUE (phone);
