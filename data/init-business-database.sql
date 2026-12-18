--
-- PostgreSQL database dump
--

\restrict ylEnrk2ebdAkMWcmcPP5nosaXK5pQGbV1nLeQU5seNU96GsYamYKnAZO342ml1e

-- Hibernate uses named sequences declared by the entities. pg_dump was scoped
-- to tables, so define those sequences explicitly for a clean installation.
CREATE SEQUENCE public.answers_reference_seq;
CREATE SEQUENCE public.archive_import_seq;
CREATE SEQUENCE public.author_seq;
CREATE SEQUENCE public.course_seq;
CREATE SEQUENCE public.dup_recompute_history_seq;
CREATE SEQUENCE public.question_bank_author_seq;
CREATE SEQUENCE public.question_bank_seq;
CREATE SEQUENCE public.question_duplicate_seq;
CREATE SEQUENCE public.question_error_seq;
CREATE SEQUENCE public.question_seq;

-- Dumped from database version 18.4 (Debian 18.4-1.pgdg13+1)
-- Dumped by pg_dump version 18.4 (Debian 18.4-1.pgdg13+1)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: answers_reference; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.answers_reference (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    reference_text character varying(2000),
    updated_at timestamp(6) with time zone,
    question_id bigint NOT NULL
);


--
-- Name: archive_import; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.archive_import (
    id bigint NOT NULL,
    file_name character varying(500) NOT NULL,
    file_size bigint NOT NULL,
    processed_at timestamp(6) with time zone NOT NULL,
    question_bank_id bigint
);


--
-- Name: author; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.author (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    initials character varying(10) NOT NULL,
    name character varying(100) NOT NULL,
    updated_at timestamp(6) with time zone
);


--
-- Name: course; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.course (
    id bigint NOT NULL,
    course character varying(200) NOT NULL,
    created_at timestamp(6) with time zone,
    description character varying(500),
    semester character varying(20),
    university_year character varying(20),
    updated_at timestamp(6) with time zone
);


--
-- Name: duplicate_recompute_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.duplicate_recompute_history (
    id bigint NOT NULL,
    author_id bigint,
    course_id bigint,
    course_name character varying(255),
    duplicate_errors_created integer,
    duplicate_errors_removed integer,
    duplicate_links_removed integer,
    duration_ms bigint,
    ended_at timestamp(6) with time zone,
    multichoice_questions integer,
    question_bank_id bigint,
    saved_at timestamp(6) with time zone,
    started_at timestamp(6) with time zone,
    strategy character varying(50) NOT NULL,
    total_questions integer,
    truefalse_questions integer
);

-- Persistent lifecycle for asynchronous duplicate deletion.
CREATE TABLE public.duplicate_deletion_job (
    id uuid NOT NULL,
    course_id bigint NOT NULL,
    course_name character varying(255) NOT NULL,
    status character varying(20) NOT NULL,
    error character varying(500),
    created_at timestamp(6) with time zone NOT NULL,
    started_at timestamp(6) with time zone,
    finished_at timestamp(6) with time zone,
    history_id bigint,
    CONSTRAINT duplicate_deletion_job_pkey PRIMARY KEY (id),
    CONSTRAINT duplicate_deletion_job_status_check CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'REJECTED', 'INTERRUPTED'))
);


--
-- Name: question; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.question (
    id bigint NOT NULL,
    chapter character varying(100),
    created_at timestamp(6) with time zone,
    crt_no integer,
    response1 character varying(2048),
    response2 character varying(2048),
    response3 character varying(2048),
    response4 character varying(2048),
    text character varying(2048),
    title character varying(500),
    type character varying(50) NOT NULL,
    updated_at timestamp(6) with time zone,
    weight_false double precision,
    weight_response1 double precision,
    weight_response2 double precision,
    weight_response3 double precision,
    weight_response4 double precision,
    weight_true double precision,
    question_bank_author_id bigint,
    CONSTRAINT question_type_check CHECK (((type)::text = ANY ((ARRAY['UNKNOWN'::character varying, 'MULTICHOICE'::character varying, 'TRUEFALSE'::character varying])::text[])))
);


--
-- Name: question_bank; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.question_bank (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    name character varying(200) NOT NULL,
    study_year character varying(20),
    updated_at timestamp(6) with time zone,
    course_id bigint,
    CONSTRAINT question_bank_study_year_check CHECK (((study_year)::text = ANY ((ARRAY['Y2020_2021'::character varying, 'Y2021_2022'::character varying, 'Y2022_2023'::character varying, 'Y2023_2024'::character varying, 'Y2024_2025'::character varying, 'Y2025_2026'::character varying, 'Y2026_2027'::character varying, 'Y2027_2028'::character varying])::text[])))
);


--
-- Name: question_bank_author; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.question_bank_author (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    source character varying(500),
    template_type character varying(50),
    updated_at timestamp(6) with time zone,
    author_id bigint,
    question_bank_id bigint,
    CONSTRAINT question_bank_author_template_type_check CHECK (((template_type)::text = ANY ((ARRAY['Template2023'::character varying, 'Template2024'::character varying, 'Other'::character varying])::text[])))
);


--
-- Name: question_duplicate; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.question_duplicate (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    duplicate_question_id bigint NOT NULL,
    question_id bigint NOT NULL,
    CONSTRAINT question_duplicate_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'RESOLVED'::character varying])::text[])))
);


--
-- Name: question_error; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.question_error (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone,
    description character varying(1000) NOT NULL,
    row_number integer,
    status character varying(20),
    question_id bigint NOT NULL
);


--
-- Name: answers_reference answers_reference_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.answers_reference
    ADD CONSTRAINT answers_reference_pkey PRIMARY KEY (id);


--
-- Name: archive_import archive_import_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.archive_import
    ADD CONSTRAINT archive_import_pkey PRIMARY KEY (id);


--
-- Name: author author_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.author
    ADD CONSTRAINT author_pkey PRIMARY KEY (id);


--
-- Name: course course_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.course
    ADD CONSTRAINT course_pkey PRIMARY KEY (id);


--
-- Name: duplicate_recompute_history duplicate_recompute_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.duplicate_recompute_history
    ADD CONSTRAINT duplicate_recompute_history_pkey PRIMARY KEY (id);


--
-- Name: question_bank_author question_bank_author_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_bank_author
    ADD CONSTRAINT question_bank_author_pkey PRIMARY KEY (id);


--
-- Name: question_bank question_bank_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_bank
    ADD CONSTRAINT question_bank_pkey PRIMARY KEY (id);


--
-- Name: question_duplicate question_duplicate_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_duplicate
    ADD CONSTRAINT question_duplicate_pkey PRIMARY KEY (id);


--
-- Name: question_error question_error_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_error
    ADD CONSTRAINT question_error_pkey PRIMARY KEY (id);


--
-- Name: question question_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question
    ADD CONSTRAINT question_pkey PRIMARY KEY (id);


--
-- Name: answers_reference uk_answers_reference_question_id; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.answers_reference
    ADD CONSTRAINT uk_answers_reference_question_id UNIQUE (question_id);


--
-- Name: question_duplicate uk_question_duplicate_pair; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_duplicate
    ADD CONSTRAINT uk_question_duplicate_pair UNIQUE (question_id, duplicate_question_id);


--
-- Name: idx_answers_reference_question_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_answers_reference_question_id ON public.answers_reference USING btree (question_id);


--
-- Name: idx_archive_import_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_archive_import_created_at ON public.archive_import USING btree (processed_at);


--
-- Name: idx_archive_import_size; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_archive_import_size ON public.archive_import USING btree (file_size);


--
-- Name: idx_dup_recompute_hist_course_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dup_recompute_hist_course_id ON public.duplicate_recompute_history USING btree (course_id);

CREATE INDEX idx_duplicate_deletion_job_course_created ON public.duplicate_deletion_job USING btree (course_id, created_at DESC);
CREATE UNIQUE INDEX uq_duplicate_deletion_job_active_course ON public.duplicate_deletion_job USING btree (course_id) WHERE status IN ('QUEUED', 'RUNNING');


--
-- Name: idx_dup_recompute_hist_saved_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dup_recompute_hist_saved_at ON public.duplicate_recompute_history USING btree (saved_at);


--
-- Name: idx_qbi_question_bank_author_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qbi_question_bank_author_id ON public.question USING btree (question_bank_author_id);


--
-- Name: idx_qbi_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qbi_type ON public.question USING btree (type);


--
-- Name: idx_question_duplicate_duplicate_question_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_question_duplicate_duplicate_question_id ON public.question_duplicate USING btree (duplicate_question_id);


--
-- Name: idx_question_duplicate_question_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_question_duplicate_question_id ON public.question_duplicate USING btree (question_id);


--
-- Name: question_bank fk4biebo1ls20v6kdrlvxtrk2my; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_bank
    ADD CONSTRAINT fk4biebo1ls20v6kdrlvxtrk2my FOREIGN KEY (course_id) REFERENCES public.course(id);


--
-- Name: question_error fk692wtvrbtt3unjd42ob8gljdh; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_error
    ADD CONSTRAINT fk692wtvrbtt3unjd42ob8gljdh FOREIGN KEY (question_id) REFERENCES public.question(id);


--
-- Name: question_duplicate fk9lys1o5fceqx5t12t195lw7rt; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_duplicate
    ADD CONSTRAINT fk9lys1o5fceqx5t12t195lw7rt FOREIGN KEY (question_id) REFERENCES public.question(id);


--
-- Name: archive_import fka884incp4jwd5dvku9exx78fx; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.archive_import
    ADD CONSTRAINT fka884incp4jwd5dvku9exx78fx FOREIGN KEY (question_bank_id) REFERENCES public.question_bank(id);


--
-- Name: answers_reference fkd5h9j5u6fw6mxqqnebq1rp1ya; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.answers_reference
    ADD CONSTRAINT fkd5h9j5u6fw6mxqqnebq1rp1ya FOREIGN KEY (question_id) REFERENCES public.question(id);


--
-- Name: question_bank_author fkfh4q7nsc0a7k70fpaj3wxsesy; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_bank_author
    ADD CONSTRAINT fkfh4q7nsc0a7k70fpaj3wxsesy FOREIGN KEY (question_bank_id) REFERENCES public.question_bank(id);


--
-- Name: question_duplicate fki10hnmv4h42wwopgkqm680usr; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_duplicate
    ADD CONSTRAINT fki10hnmv4h42wwopgkqm680usr FOREIGN KEY (duplicate_question_id) REFERENCES public.question(id);


--
-- Name: question fklolij2fnucvpj9870tgx32ubp; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question
    ADD CONSTRAINT fklolij2fnucvpj9870tgx32ubp FOREIGN KEY (question_bank_author_id) REFERENCES public.question_bank_author(id);


--
-- Name: question_bank_author fkt74c8bcn5olifqn8emvenrys2; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.question_bank_author
    ADD CONSTRAINT fkt74c8bcn5olifqn8emvenrys2 FOREIGN KEY (author_id) REFERENCES public.author(id);


--
-- PostgreSQL database dump complete
--

\unrestrict ylEnrk2ebdAkMWcmcPP5nosaXK5pQGbV1nLeQU5seNU96GsYamYKnAZO342ml1e

