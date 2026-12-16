CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE buildings (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    address VARCHAR(500) NOT NULL,
    category VARCHAR(64) NOT NULL,
    centroid geometry(Point, 4326) NOT NULL,
    boundary geometry(Polygon, 4326),
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE entrances (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    entrance_type VARCHAR(40) NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    accessibility_metadata JSONB,
    access_restrictions JSONB,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    confidence_score DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE handover_points (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    point_type VARCHAR(40) NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    accessibility_metadata JSONB,
    navigation_instructions VARCHAR(500),
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    confidence_score DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE landmarks (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    name VARCHAR(160) NOT NULL,
    landmark_type VARCHAR(64) NOT NULL,
    description VARCHAR(500),
    location geometry(Point, 4326) NOT NULL,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE access_paths (
    id UUID PRIMARY KEY,
    building_id UUID NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    source_node_id UUID NOT NULL,
    destination_node_id UUID NOT NULL,
    path_geometry geometry(LineString, 4326) NOT NULL,
    path_type VARCHAR(40) NOT NULL,
    accessibility_metadata JSONB,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE location_verifications (
    id UUID PRIMARY KEY,
    entity_type VARCHAR(32) NOT NULL,
    entity_id UUID NOT NULL,
    previous_status VARCHAR(32) NOT NULL,
    new_status VARCHAR(32) NOT NULL,
    verified_by UUID NOT NULL,
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(128) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
);

-- PostGIS GIST spatial indexes (both geometry and geography-cast for metric queries)
CREATE INDEX idx_buildings_centroid_geom ON buildings USING GIST (centroid);
CREATE INDEX idx_buildings_boundary_geom ON buildings USING GIST (boundary);
CREATE INDEX idx_entrances_building_id ON entrances (building_id);
CREATE INDEX idx_entrances_location_geom ON entrances USING GIST (location);
CREATE INDEX idx_entrances_location_geog ON entrances USING GIST ((location::geography));
CREATE INDEX idx_handover_points_building_id ON handover_points (building_id);
CREATE INDEX idx_handover_points_location_geom ON handover_points USING GIST (location);
CREATE INDEX idx_handover_points_location_geog ON handover_points USING GIST ((location::geography));
CREATE INDEX idx_landmarks_building_id ON landmarks (building_id);
CREATE INDEX idx_landmarks_location_geog ON landmarks USING GIST ((location::geography));
CREATE INDEX idx_access_paths_building_id ON access_paths (building_id);
CREATE INDEX idx_access_paths_geom ON access_paths USING GIST (path_geometry);
CREATE INDEX idx_location_verifications_entity ON location_verifications (entity_type, entity_id, created_at DESC);
