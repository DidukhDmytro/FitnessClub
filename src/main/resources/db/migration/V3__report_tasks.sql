CREATE TABLE IF NOT EXISTS report_tasks
(
    id           UUID         PRIMARY KEY,
    task_type    VARCHAR(50)  NOT NULL,
    status       VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
    period_from  DATE         NOT NULL,
    period_to    DATE         NOT NULL,
    result_json  TEXT,
    error_message TEXT,
    created_at   TIMESTAMPTZ  NOT NULL,
    started_at   TIMESTAMPTZ,
    finished_at  TIMESTAMPTZ,
    version      BIGINT       NOT NULL DEFAULT 0
);
