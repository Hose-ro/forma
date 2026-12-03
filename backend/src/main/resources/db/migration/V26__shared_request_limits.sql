-- Rate-limit counters shared by every API instance (fixed windows; expired rows are swept by the app).
CREATE TABLE request_limits (
    key        TEXT PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL,
    hits       INTEGER     NOT NULL
);
CREATE INDEX ix_request_limits_expires_at ON request_limits (expires_at);

DO $$
BEGIN
    IF '${runtimeRole}' <> current_user AND EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${runtimeRole}') THEN
        EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE request_limits TO %I', '${runtimeRole}');
    END IF;
END $$;
