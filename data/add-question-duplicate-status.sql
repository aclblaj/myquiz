-- Apply before deploying the duplicate status feature to an existing business database.
-- Legacy links become OPEN; existing non-null values are preserved and validated.
BEGIN;

ALTER TABLE public.question_duplicate
    ADD COLUMN IF NOT EXISTS status character varying(20);

UPDATE public.question_duplicate
SET status = 'OPEN'
WHERE status IS NULL;

ALTER TABLE public.question_duplicate
    ALTER COLUMN status SET DEFAULT 'OPEN',
    ALTER COLUMN status SET NOT NULL;

ALTER TABLE public.question_duplicate
    DROP CONSTRAINT IF EXISTS question_duplicate_status_check;

ALTER TABLE public.question_duplicate
    ADD CONSTRAINT question_duplicate_status_check
        CHECK (status IN ('OPEN', 'RESOLVED'));

COMMIT;
