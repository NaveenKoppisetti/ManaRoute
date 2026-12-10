ALTER TABLE driver_profiles
    ADD COLUMN revision BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_driver_profiles_revision_nonnegative CHECK (revision >= 0);

ALTER TABLE vehicles
    ADD COLUMN revision BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN has_administrative_hold BOOLEAN NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_vehicles_revision_nonnegative CHECK (revision >= 0);

CREATE TABLE audit_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    actor_user_id BIGINT,
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id BIGINT NOT NULL,
    metadata JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_audit_logs_action_nonblank CHECK (action ~ '[^[:space:]]'),
    CONSTRAINT ck_audit_logs_entity_type_nonblank CHECK (entity_type ~ '[^[:space:]]'),
    CONSTRAINT ck_audit_logs_entity_id_positive CHECK (entity_id > 0),
    CONSTRAINT ck_audit_logs_metadata_object CHECK (jsonb_typeof(metadata) = 'object')
);

CREATE INDEX idx_audit_logs_target_history
    ON audit_logs (entity_type, entity_id, created_at DESC, id DESC);

CREATE INDEX idx_audit_logs_actor_history
    ON audit_logs (actor_user_id, created_at DESC, id DESC)
    WHERE actor_user_id IS NOT NULL;
