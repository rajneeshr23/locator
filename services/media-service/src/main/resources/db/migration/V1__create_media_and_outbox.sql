CREATE TABLE reference_images (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    category VARCHAR(32) NOT NULL,
    destination_id UUID,
    entrance_id UUID,
    handover_point_id UUID,
    storage_key VARCHAR(500) NOT NULL UNIQUE,
    thumbnail_storage_key VARCHAR(500),
    content_type VARCHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    sha256_checksum VARCHAR(64),
    description VARCHAR(500),
    upload_status VARCHAR(24) NOT NULL DEFAULT 'PENDING_UPLOAD',
    analysis_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ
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

CREATE INDEX idx_reference_images_owner ON reference_images (owner_id);
CREATE INDEX idx_reference_images_destination ON reference_images (destination_id);
CREATE INDEX idx_reference_images_entrance ON reference_images (entrance_id);
CREATE INDEX idx_outbox_events_status_created ON outbox_events (status, created_at);
