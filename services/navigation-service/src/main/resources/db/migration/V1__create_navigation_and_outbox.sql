CREATE TABLE navigation_routes (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL,
    partner_id UUID,
    destination_id UUID,
    target_entrance_id UUID,
    target_handover_point_id UUID,
    provider VARCHAR(32) NOT NULL,
    profile VARCHAR(24) NOT NULL,
    origin_latitude DOUBLE PRECISION NOT NULL,
    origin_longitude DOUBLE PRECISION NOT NULL,
    destination_latitude DOUBLE PRECISION NOT NULL,
    destination_longitude DOUBLE PRECISION NOT NULL,
    distance_meters DOUBLE PRECISION NOT NULL,
    duration_seconds BIGINT NOT NULL,
    encoded_polyline TEXT NOT NULL,
    steps_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    instructions_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    alternatives_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    last_50m_guidance_json JSONB,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    recalculated_from_route_id UUID,
    recalculation_reason VARCHAR(200),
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

CREATE INDEX idx_navigation_routes_delivery_active ON navigation_routes (delivery_id, active, created_at DESC);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
