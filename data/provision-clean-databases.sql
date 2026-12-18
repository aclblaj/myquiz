\set ON_ERROR_STOP on

-- Run from a trusted host with psql connected as a PostgreSQL administrator
-- to the postgres database. This is for a clean installation only.
\set business_db myquiz_business
\set business_owner myquiz_business_owner
\set business_user myquiz_business_app
\set iam_db myquiz_iam
\set iam_owner myquiz_iam_owner
\set iam_user myquiz_iam_app

CREATE ROLE :"business_owner" NOLOGIN;
CREATE ROLE :"business_user" LOGIN;
\password :business_user
CREATE DATABASE :"business_db" OWNER :"business_owner";
REVOKE CONNECT ON DATABASE :"business_db" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"business_db" TO :"business_user";

\connect :business_db
SET ROLE :"business_owner";
\ir init-business-database.sql
RESET ROLE;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO :"business_user";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO :"business_user";
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO :"business_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"business_owner" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"business_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"business_owner" IN SCHEMA public GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO :"business_user";

\connect postgres
CREATE ROLE :"iam_owner" NOLOGIN;
CREATE ROLE :"iam_user" LOGIN;
\password :iam_user
CREATE DATABASE :"iam_db" OWNER :"iam_owner";
REVOKE CONNECT ON DATABASE :"iam_db" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"iam_db" TO :"iam_user";

\connect :iam_db
SET ROLE :"iam_owner";
\ir init-iam-database.sql
RESET ROLE;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO :"iam_user";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO :"iam_user";
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO :"iam_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"iam_owner" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"iam_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"iam_owner" IN SCHEMA public GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO :"iam_user";

\echo 'Clean IAM and business databases provisioned.'
