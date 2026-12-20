#!/bin/sh
# Cria os bancos `temporal` e `temporal_visibility` e aplica o schema do
# Temporal no Postgres, no container `schema` da tarefa do servidor (imagem
# temporalio/admin-tools). Idempotente: o create de um banco que existe e o
# setup de um schema já aplicado não mudam nada, e o update só aplica as versões
# que faltam. Segue o setup-postgres.sh do temporalio/samples-server.
set -eu

: "${POSTGRES_SEEDS:?defina POSTGRES_SEEDS}"
: "${DB_PORT:?defina DB_PORT}"
: "${POSTGRES_USER:?defina POSTGRES_USER}"
: "${SQL_PASSWORD:?defina SQL_PASSWORD}"

readonly schema_root=/etc/temporal/schema/postgresql/v12
readonly max_attempts=60

attempt=1
until nc -z -w 5 "${POSTGRES_SEEDS}" "${DB_PORT}"; do
  if [ "${attempt}" -ge "${max_attempts}" ]; then
    echo "schema: o Postgres em ${POSTGRES_SEEDS}:${DB_PORT} não respondeu em ${max_attempts} tentativas" >&2
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep 2
done

sql_tool() {
  temporal-sql-tool --plugin postgres12 --ep "${POSTGRES_SEEDS}" -p "${DB_PORT}" \
    -u "${POSTGRES_USER}" "$@"
}

for database in temporal temporal_visibility; do
  case "${database}" in
  temporal) schema_dir="${schema_root}/temporal/versioned" ;;
  *) schema_dir="${schema_root}/visibility/versioned" ;;
  esac
  sql_tool --db "${database}" create
  sql_tool --db "${database}" setup-schema -v 0.0
  sql_tool --db "${database}" update-schema -d "${schema_dir}"
done

echo "schema: bancos temporal e temporal_visibility prontos em ${POSTGRES_SEEDS}:${DB_PORT}"
