#!/usr/bin/env bash
# Funções dos scripts que conferem a pilha aplicada no Floci. A consulta
# autenticada roda dentro do container do Grafana, com a senha que o ECS injetou
# nele: o valor não sai de lá nem passa pelo script que chama.
# Uso: source, depois de definir `set -euo pipefail`.

readonly grafana_url="${GRAFANA_URL:-https://localhost:8443/grafana}"
readonly deadline_seconds="${SMOKE_TIMEOUT_SECONDS:-120}"
readonly floci_alb_url="https://floci/grafana"
readonly floci_endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"

fail() {
  echo "erro: $*" >&2
  exit 1
}

[[ "${floci_endpoint}" =~ ^http://(localhost|127\.0\.0\.1)(:[0-9]+)?$ ]] ||
  fail "o script só fala com o Floci em loopback, e não ${floci_endpoint}"
[[ "${grafana_url}" =~ ^https://(localhost|127\.0\.0\.1)(:[0-9]+)?/ ]] ||
  fail "o script só fala com o Grafana do Floci em loopback, e não ${grafana_url}"

grafana_container="$(docker ps --format '{{.Names}}' | grep -E '^floci-aws-process-platform-ecs-.*-grafana$' | head -n 1 || true)"
readonly grafana_container
[[ -n "${grafana_container}" ]] || fail "o container do Grafana não está no ar; aplique o infra-local-observability"

# WHY: o nome do Cloud Map só resolve em container criado pelo Floci, que usa o
# DNS dele; por isso o cliente é o próprio container do Grafana.
in_floci_network() {
  docker exec -i "${grafana_container}" curl --silent --show-error --max-time 10 "$@"
}

# WHY: a senha vai pelo arquivo de configuração do curl na entrada padrão, para
# não aparecer na lista de processos; o certificado do listener é o autoassinado
# de localhost.
grafana_get() {
  local url="$1"
  docker exec "${grafana_container}" sh -c '
    printf "user = \"admin:%s\"\n" "${GF_SECURITY_ADMIN_PASSWORD}" |
      curl --insecure --silent --show-error --fail --max-time 30 --config - "$1"
  ' sh "${url}"
}

anonymous_status() {
  local url="$1"
  curl --insecure --silent --output /dev/null --max-time 10 -w '%{http_code}' "${url}" || true
}

# NOTE: o Grafana leva cerca de um minuto para partir; até lá o ALB devolve 502.
wait_for_grafana() {
  local started="${SECONDS}"
  until [[ "$(anonymous_status "${grafana_url}/api/health")" == "200" ]]; do
    ((SECONDS - started <= deadline_seconds)) || fail "o Grafana não ficou saudável em ${deadline_seconds} s"
    sleep 3
  done
}

# NOTE: CLI de uso único, com as credenciais fictícias do Floci.
aws_floci() {
  AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER="" \
    aws --endpoint-url "${floci_endpoint}" --region "${region}" "$@"
}

ssm_value() {
  local name="$1"
  aws_floci ssm get-parameter --name "/process-platform/local/${region}/${name}" \
    --query Parameter.Value --output text
}

create_log_group() {
  local group="$1" stream="$2"
  aws_floci logs create-log-group --log-group-name "${group}" >/dev/null
  aws_floci logs create-log-stream --log-group-name "${group}" --log-stream-name "${stream}" >/dev/null
}

# NOTE: recebe o horário em milissegundos e uma linha por evento, na entrada.
put_log_lines() {
  local group="$1" stream="$2" millis="$3"
  aws_floci logs put-log-events --log-group-name "${group}" --log-stream-name "${stream}" \
    --log-events "$(jq -Rnc --argjson start "${millis}" \
      '[inputs] | to_entries | map({timestamp: ($start + .key), message: .value})')" >/dev/null
}

loki_get() {
  local path="$1"
  grafana_get "${floci_alb_url}/api/datasources/proxy/uid/loki/loki/api/v1/${path}"
}

# NOTE: devolve as linhas da última hora que casam com a consulta LogQL.
loki_lines() {
  local query="$1"
  loki_get "query_range?limit=5000&query=$(jq -rn --arg q "${query}" '$q | @uri')" |
    jq -r '.data.result[].values[][1]'
}

prometheus_get() {
  local path="$1"
  grafana_get "${floci_alb_url}/api/datasources/proxy/uid/prometheus/api/v1/${path}"
}
