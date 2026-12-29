#!/usr/bin/env bash
# Confere o access no ECS do Floci (ADR 0066): o mínimo de instâncias saudáveis, o
# endereço do SSM atendido por elas, a recusa de quem chega sem token e o /health
# fora da API.
# Uso: pnpm nx run infra-local-access:smoke
set -euo pipefail

# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

api_url="$(ssm_value access/api/base-url)"
target_group="$(output_of target_group_arn)"
min_instances="$(output_of min_instances)"
traffic_target="$(output_of traffic_target)"
readonly api_url target_group min_instances traffic_target

[[ "${api_url}" == "$(output_of api_url)" ]] || fail "o endereço do SSM não é o da API deste ambiente: ${api_url}"
echo "ok     o SSM traz o endereço da API privada"

wait_for_healthy "${target_group}" "${min_instances}" || fail "o access não chegou a ${min_instances} instâncias saudáveis em ${healthy_wait_seconds} s"
healthy="$(healthy_instances "${target_group}")"
echo "ok     ${healthy} instâncias saudáveis"

response="$(curl -sS --max-time 10 -D - -o /dev/null "${api_url}/me" | tr -d '\r')"
grep -qE '^HTTP/[0-9.]+ 401' <<<"${response}" || fail "sem token, GET /me deveria responder 401 e respondeu: $(head -1 <<<"${response}")"
grep -qi '^www-authenticate: bearer' <<<"${response}" || fail "o 401 não veio do access: falta o WWW-Authenticate"
echo "ok     sem token, o access recusa (destino: ${traffic_target})"

received="$(status_of "${api_url}/health/ready")"
[[ "${received}" == "404" ]] || fail "a saúde do container não é da API, e GET /health/ready respondeu ${received}"
echo "ok     a saúde do container fica fora da API"
