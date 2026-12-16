CREATE TABLE location_samples (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL,
    partner_id UUID NOT NULL,
    raw_latitude DOUBLE PRECISION NOT NULL,
    raw_longitude DOUBLE PRECISION NOT NULL,
    estimated_latitude DOUBLE PRECISION NOT NULL,
    estimated_longitude DOUBLE PRECISION NOT NULL,
    accuracy_meters DOUBLE PRECISION NOT NULL,
    speed_mps DOUBLE PRECISION,
    bearing_degrees DOUBLE PRECISION,
    confidence_score DOUBLE PRECISION NOT NULL,
    source VARCHAR(24) NOT NULL,
    estimation_mode VARCHAR(24) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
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

CREATE INDEX idx_location_samples_delivery_recorded ON location_samples (delivery_id, recorded_at DESC);
CREATE INDEX idx_location_samples_partner_recorded ON location_samples (partner_id, recorded_at DESC);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
