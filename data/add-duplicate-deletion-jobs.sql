-- Apply once to an existing business database before deploying the persistent-job API.
-- Review the active-job check first if deploying to a database already used by a newer version.
BEGIN;

CREATE TABLE IF NOT EXISTS public.duplicate_deletion_job (
    id uuid NOT NULL PRIMARY KEY,
    course_id bigint NOT NULL,
    course_name character varying(255) NOT NULL,
    status character varying(20) NOT NULL,
    error character varying(500),
    created_at timestamp(6) with time zone NOT NULL,
    started_at timestamp(6) with time zone,
    finished_at timestamp(6) with time zone,
    history_id bigint,
    CONSTRAINT duplicate_deletion_job_status_check CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'REJECTED', 'INTERRUPTED'))
);

CREATE INDEX IF NOT EXISTS idx_duplicate_deletion_job_course_created
    ON public.duplicate_deletion_job (course_id, created_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_duplicate_deletion_job_active_course
    ON public.duplicate_deletion_job (course_id) WHERE status IN ('QUEUED', 'RUNNING');

COMMIT;
