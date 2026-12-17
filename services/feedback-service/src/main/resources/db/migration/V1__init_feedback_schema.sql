CREATE TABLE IF NOT EXISTS location_review_eligibility (
    target_id UUID PRIMARY KEY,
    target_entity_type VARCHAR(32) NOT NULL,
    distinct_reporter_count INT NOT NULL DEFAULT 0,
    total_report_count INT NOT NULL DEFAULT 0,
    distinct_reporters_json TEXT NOT NULL DEFAULT '[]',
    eligibility_status VARCHAR(32) NOT NULL DEFAULT 'UNDER_THRESHOLD',
    window_start_at TIMESTAMPTZ NOT NULL,
    last_reported_at TIMESTAMPTZ NOT NULL,
    flagged_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_review_eligibility_status
    ON location_review_eligibility (eligibility_status, updated_at DESC);

CREATE TABLE IF NOT EXISTS feedback_reports (
    id UUID PRIMARY KEY,
    reporter_id UUID NOT NULL,
    reporter_role VARCHAR(32) NOT NULL,
    target_id UUID NOT NULL,
    target_entity_type VARCHAR(32) NOT NULL,
    delivery_id UUID,
    destination_id UUID,
    building_id UUID,
    entrance_id UUID,
    handover_point_id UUID,
    report_category VARCHAR(64) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    review_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW',
    review_reason VARCHAR(500),
    reviewed_by UUID,
    reviewed_at TIMESTAMPTZ,
    current_latitude DOUBLE PRECISION,
    current_longitude DOUBLE PRECISION,
    current_entrance_id UUID,
    current_handover_point_id UUID,
    current_access_notes VARCHAR(500),
    proposed_latitude DOUBLE PRECISION,
    proposed_longitude DOUBLE PRECISION,
    proposed_entrance_id UUID,
    proposed_handover_point_id UUID,
    proposed_access_notes VARCHAR(500),
    supporting_media_id UUID,
    proposal_applied BOOLEAN NOT NULL DEFAULT FALSE,
    geospatial_sync_status VARCHAR(32) NOT NULL DEFAULT 'NOT_APPLICABLE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_reports_status_created
    ON feedback_reports (review_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_feedback_reports_target
    ON feedback_reports (target_id, created_at DESC);

CREATE TABLE IF NOT EXISTS feedback_audit_history (
    id UUID PRIMARY KEY,
    report_id UUID NOT NULL REFERENCES feedback_reports (id) ON DELETE RESTRICT,
    target_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    actor_role VARCHAR(32) NOT NULL,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    changed_fields_json TEXT NOT NULL DEFAULT '{}',
    reason VARCHAR(500) NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_audit_created
    ON feedback_audit_history (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_feedback_audit_report
    ON feedback_audit_history (report_id, created_at DESC);

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    event_version INT NOT NULL,
    topic VARCHAR(128) NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_feedback_outbox_status_created
    ON outbox_events (status, created_at ASC);
