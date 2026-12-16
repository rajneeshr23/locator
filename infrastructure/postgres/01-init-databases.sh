#!/usr/bin/env bash
set -euo pipefail

# Creates one isolated database and dedicated user per microservice.
# Credentials are supplied via environment variables from .env.

create_service_db() {
  local db_name="$1"
  local db_user="$2"
  local db_password="$3"
  local enable_postgis="$4"

  echo "Provisioning database '${db_name}' owned by '${db_user}' (postgis=${enable_postgis})..."

  psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname postgres <<-EOSQL
    DO \$\$
    BEGIN
      IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '${db_user}') THEN
        CREATE ROLE "${db_user}" WITH LOGIN PASSWORD '${db_password}';
      END IF;
    END
    \$\$;

    SELECT 'CREATE DATABASE "${db_name}" OWNER "${db_user}"'
    WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = '${db_name}')\gexec

    REVOKE ALL ON DATABASE "${db_name}" FROM PUBLIC;
    GRANT ALL PRIVILEGES ON DATABASE "${db_name}" TO "${db_user}";
EOSQL

  if [ "${enable_postgis}" = "true" ]; then
    psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${db_name}" <<-EOSQL
      CREATE EXTENSION IF NOT EXISTS postgis;
      CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
EOSQL
  else
    psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${db_name}" <<-EOSQL
      CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
EOSQL
  fi
}

create_service_db "${IDENTITY_DB_NAME}" "${IDENTITY_DB_USER}" "${IDENTITY_DB_PASSWORD}" "false"
create_service_db "${DESTINATION_DB_NAME}" "${DESTINATION_DB_USER}" "${DESTINATION_DB_PASSWORD}" "false"
create_service_db "${DELIVERY_DB_NAME}" "${DELIVERY_DB_USER}" "${DELIVERY_DB_PASSWORD}" "false"
create_service_db "${GEOSPATIAL_DB_NAME}" "${GEOSPATIAL_DB_USER}" "${GEOSPATIAL_DB_PASSWORD}" "true"
create_service_db "${LOCATION_DB_NAME}" "${LOCATION_DB_USER}" "${LOCATION_DB_PASSWORD}" "false"
create_service_db "${MEDIA_DB_NAME}" "${MEDIA_DB_USER}" "${MEDIA_DB_PASSWORD}" "false"
create_service_db "${HANDOVER_DB_NAME}" "${HANDOVER_DB_USER}" "${HANDOVER_DB_PASSWORD}" "true"
create_service_db "${COMMUNICATION_DB_NAME}" "${COMMUNICATION_DB_USER}" "${COMMUNICATION_DB_PASSWORD}" "false"
create_service_db "${FEEDBACK_DB_NAME}" "${FEEDBACK_DB_USER}" "${FEEDBACK_DB_PASSWORD}" "false"
create_service_db "${VISION_DB_NAME:-locator_vision}" "${VISION_DB_USER:-vision_user}" "${VISION_DB_PASSWORD:-vision_local_pw}" "false"
create_service_db "${NAVIGATION_DB_NAME:-locator_navigation}" "${NAVIGATION_DB_USER:-navigation_user}" "${NAVIGATION_DB_PASSWORD:-navigation_local_pw}" "false"

echo "All Locator service databases provisioned."
