#!/usr/bin/env bash
set -euo pipefail

# This script runs only for a new PostgreSQL data directory. Existing volumes
# are deliberately not altered; provision them separately after a reviewed backup.
create_database() {
  local database="$1" owner="$2" login="$3" password="$4" schema_file="$5"

  psql --username "$POSTGRES_USER" --dbname postgres \
    --set ON_ERROR_STOP=1 \
    --set owner="$owner" --set login="$login" --set password="$password" \
    --set database="$database" <<'SQL'
CREATE ROLE :"owner" NOLOGIN;
CREATE ROLE :"login" LOGIN PASSWORD :'password';
CREATE DATABASE :"database" OWNER :"owner";
REVOKE CONNECT ON DATABASE :"database" FROM PUBLIC;
SQL

  psql --username "$POSTGRES_USER" --dbname "$database" \
    --set ON_ERROR_STOP=1 --set owner="$owner" --set login="$login" \
    --command "SET ROLE \"$owner\";" \
    --file "$schema_file" \
    --command "GRANT CONNECT ON DATABASE \"$database\" TO \"$login\";" \
    --command "REVOKE ALL ON SCHEMA public FROM PUBLIC;" \
    --command "GRANT USAGE ON SCHEMA public TO \"$login\";" \
    --command "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO \"$login\";" \
    --command "GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA public TO \"$login\";" \
    --command "ALTER DEFAULT PRIVILEGES FOR ROLE \"$owner\" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO \"$login\";" \
    --command "ALTER DEFAULT PRIVILEGES FOR ROLE \"$owner\" IN SCHEMA public GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO \"$login\";"
}

create_database "$BUSINESS_DB" "$BUSINESS_DB_OWNER" "$BUSINESS_DB_USER" \
  "$BUSINESS_DB_PASSWORD" /opt/myquiz-init-business.sql
create_database "$IAM_DB" "$IAM_DB_OWNER" "$IAM_DB_USER" \
  "$IAM_DB_PASSWORD" /opt/myquiz-init-iam.sql
