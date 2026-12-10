CREATE TABLE locations (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    location_code VARCHAR(32) NOT NULL,
    name VARCHAR(120) NOT NULL,
    name_telugu VARCHAR(120),
    district VARCHAR(120) NOT NULL,
    location_type VARCHAR(16) NOT NULL,
    latitude NUMERIC(8,6),
    longitude NUMERIC(9,6),
    is_active BOOLEAN NOT NULL DEFAULT true,
    is_demo BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT pk_locations PRIMARY KEY (id),
    CONSTRAINT uq_locations_code UNIQUE (location_code),
    CONSTRAINT ck_locations_code_canonical CHECK (location_code COLLATE "C" ~ '^[A-Z0-9][A-Z0-9_-]{0,31}$'),
    CONSTRAINT ck_locations_name_nonblank CHECK (name ~ '[^[:space:]]'),
    CONSTRAINT ck_locations_name_telugu_nonblank CHECK (name_telugu ~ '[^[:space:]]'),
    CONSTRAINT ck_locations_district_nonblank CHECK (district ~ '[^[:space:]]'),
    CONSTRAINT ck_locations_type CHECK (location_type IN ('VILLAGE', 'TOWN', 'JUNCTION', 'BUS_STOP')),
    CONSTRAINT ck_locations_coordinate_pair CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT ck_locations_latitude_range CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_locations_longitude_range CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE routes (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    route_code VARCHAR(32) NOT NULL,
    version INTEGER NOT NULL,
    route_name VARCHAR(120) NOT NULL,
    route_type VARCHAR(16) NOT NULL,
    estimated_distance_km NUMERIC(9,3),
    estimated_duration_minutes INTEGER,
    is_active BOOLEAN NOT NULL,
    is_demo BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT pk_routes PRIMARY KEY (id),
    CONSTRAINT uq_routes_code_version UNIQUE (route_code, version),
    CONSTRAINT ck_routes_code_canonical CHECK (route_code COLLATE "C" ~ '^[A-Z0-9][A-Z0-9_-]{0,31}$'),
    CONSTRAINT ck_routes_version_positive CHECK (version >= 1),
    CONSTRAINT ck_routes_name_nonblank CHECK (route_name ~ '[^[:space:]]'),
    CONSTRAINT ck_routes_type CHECK (route_type IN ('DIRECT', 'VIA_VILLAGES')),
    CONSTRAINT ck_routes_estimated_distance_positive CHECK (
        estimated_distance_km > 0 AND estimated_distance_km <= 999999.999
    ),
    CONSTRAINT ck_routes_estimated_duration_positive CHECK (estimated_duration_minutes > 0)
);

CREATE UNIQUE INDEX idx_routes_active_family ON routes (route_code) WHERE is_active;

CREATE TABLE route_stops (
    id BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    route_id BIGINT NOT NULL,
    location_id BIGINT NOT NULL,
    stop_sequence INTEGER NOT NULL,
    distance_from_origin_km NUMERIC(9,3),
    travel_offset_minutes INTEGER NOT NULL,
    CONSTRAINT pk_route_stops PRIMARY KEY (id),
    CONSTRAINT fk_route_stops_route FOREIGN KEY (route_id) REFERENCES routes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_route_stops_location FOREIGN KEY (location_id) REFERENCES locations (id) ON DELETE RESTRICT,
    CONSTRAINT uq_route_stops_sequence UNIQUE (route_id, stop_sequence),
    CONSTRAINT uq_route_stops_location UNIQUE (route_id, location_id),
    CONSTRAINT ck_route_stops_sequence_nonnegative CHECK (stop_sequence >= 0),
    CONSTRAINT ck_route_stops_offset_nonnegative CHECK (travel_offset_minutes >= 0),
    CONSTRAINT ck_route_stops_origin_offset CHECK (stop_sequence <> 0 OR travel_offset_minutes = 0),
    CONSTRAINT ck_route_stops_distance_range CHECK (distance_from_origin_km BETWEEN 0 AND 999999.999),
    CONSTRAINT ck_route_stops_origin_distance CHECK (stop_sequence <> 0 OR distance_from_origin_km = 0)
);

CREATE INDEX idx_route_stops_location_route ON route_stops (location_id, route_id);
