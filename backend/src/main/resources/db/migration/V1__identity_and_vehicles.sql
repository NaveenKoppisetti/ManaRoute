CREATE TABLE users (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    phone VARCHAR(32),
    role VARCHAR(16) NOT NULL,
    is_active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_normalized CHECK (
        email <> '' AND email = lower(btrim(email, E' \t\n\r\f\013'))
    ),
    CONSTRAINT ck_users_role CHECK (role IN ('PASSENGER', 'DRIVER', 'ADMIN'))
);

CREATE TABLE driver_profiles (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    user_id BIGINT NOT NULL,
    approval_status VARCHAR(16) NOT NULL,
    is_available BOOLEAN NOT NULL,
    approved_by_user_id BIGINT,
    approved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_driver_profiles PRIMARY KEY (id),
    CONSTRAINT uq_driver_profiles_user UNIQUE (user_id),
    CONSTRAINT fk_driver_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_driver_profiles_approver FOREIGN KEY (approved_by_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_driver_profiles_approval_status CHECK (
        approval_status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')
    )
);

CREATE TABLE vehicles (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    driver_id BIGINT NOT NULL,
    registration_number VARCHAR(32) NOT NULL,
    vehicle_type VARCHAR(16) NOT NULL,
    passenger_capacity INTEGER NOT NULL,
    verification_status VARCHAR(16) NOT NULL,
    is_active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_vehicles PRIMARY KEY (id),
    CONSTRAINT uq_vehicles_registration UNIQUE (registration_number),
    CONSTRAINT uq_vehicles_id_driver UNIQUE (id, driver_id),
    CONSTRAINT fk_vehicles_driver FOREIGN KEY (driver_id) REFERENCES driver_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT ck_vehicles_registration_normalized CHECK (
        registration_number <> '' AND registration_number = upper(btrim(registration_number, E' \t\n\r\f\013'))
    ),
    CONSTRAINT ck_vehicles_type CHECK (vehicle_type = 'AUTO'),
    CONSTRAINT ck_vehicles_passenger_capacity CHECK (passenger_capacity > 0),
    CONSTRAINT ck_vehicles_verification_status CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED'))
);

CREATE INDEX idx_driver_profiles_approver
    ON driver_profiles (approved_by_user_id) WHERE approved_by_user_id IS NOT NULL;

CREATE INDEX idx_vehicles_driver_id ON vehicles (driver_id, id);
