CREATE TABLE destinations (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    address VARCHAR(500) NOT NULL,
    building_id UUID,
    building_name VARCHAR(160),
    tower VARCHAR(60),
    floor VARCHAR(30),
    flat_number VARCHAR(40),
    landmark_notes VARCHAR(500),
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location_accuracy DOUBLE PRECISION,
    preferred_entrance_id UUID,
    preferred_handover_point_id UUID,
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    event_version INT NOT NULL,
    topic VARCHAR(160) NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_destinations_customer_id ON destinations (customer_id);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
