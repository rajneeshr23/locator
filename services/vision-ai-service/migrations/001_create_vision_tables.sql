CREATE TABLE IF NOT EXISTS image_analyses (
    id UUID PRIMARY KEY,
    media_id UUID NOT NULL UNIQUE,
    destination_id UUID,
    entrance_id UUID,
    handover_point_id UUID,
    storage_key VARCHAR(500),
    provider VARCHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL,
    landmarks JSONB NOT NULL DEFAULT '[]'::jsonb,
    detected_text JSONB NOT NULL DEFAULT '[]'::jsonb,
    navigation_clues JSONB NOT NULL DEFAULT '[]'::jsonb,
    cv_metrics JSONB NOT NULL DEFAULT '{}'::jsonb,
    description TEXT,
    suggested_instruction TEXT,
    confidence DOUBLE PRECISION,
    error_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS processed_events (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(128) NOT NULL,
    aggregate_id UUID NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE IF NOT EXISTS vision_dlq_events (
    id UUID PRIMARY KEY,
    event_id UUID,
    image_id UUID,
    topic VARCHAR(160) NOT NULL,
    raw_event JSONB NOT NULL,
    error_reason TEXT NOT NULL,
    retry_count INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_image_analyses_destination ON image_analyses (destination_id);
CREATE INDEX IF NOT EXISTS idx_image_analyses_entrance ON image_analyses (entrance_id);
CREATE INDEX IF NOT EXISTS idx_vision_dlq_image ON vision_dlq_events (image_id, created_at);
