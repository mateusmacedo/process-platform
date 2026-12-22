#!/usr/bin/env bash
# Imprime o endereço (ip:porta) do servidor do Temporal no ECS do Floci, para
# quem roda no host ou num container comum: o nome do contrato
# (temporal/frontend/address, no Cloud Map) só resolve pelo DNS da VPC, que as
# tarefas usam e o host não. O IP vem do registro da tarefa no Cloud Map; o host
# Linux alcança as redes do Docker.
set -euo pipefail

readonly region="${AWS_REGION:-us-east-1}"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"

die() {
  echo "temporal-address: $*" >&2
  exit 1
}

case "${endpoint}" in
http://localhost:* | http://127.0.0.1:*) ;;
*) die "endpoint '${endpoint}' não é o Floci local (esperado http://localhost:<porta>)" ;;
esac

floci_aws() {
  AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_SESSION_TOKEN="" AWS_PAGER="" \
    aws --cli-connect-timeout 5 --cli-read-timeout 30 \
    --endpoint-url "${endpoint}" --region "${region}" --output text "$@"
}

# WHY: o Floci não autentica, e qualquer container da rede process-platform-floci grava
# no SSM e no Cloud Map; o que vem de lá só entra num comando depois de casar com
# o formato esperado, e o IP e a porta chegam ao bash -c como argumentos.
readonly dns_label='[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?'
readonly ipv4='^([0-9]{1,3}\.){3}[0-9]{1,3}$'
# shellcheck disable=SC2016 # o $1 e o $2 são do bash -c, que recebe o IP e a porta por argumento.
readonly tcp_probe='exec 3<>"/dev/tcp/$1/$2"'

# WHY: o Floci 2.6.0 pode deixar no Cloud Map o registro de uma tarefa que caiu
# sozinha; vale o primeiro endereço que aceita conexão na porta.
first_reachable() {
  local port="$1" ip
  shift
  for ip in "$@"; do
    [[ "${ip}" =~ ${ipv4} ]] || continue
    if timeout 2 bash -c "${tcp_probe}" _ "${ip}" "${port}" 2>/dev/null; then
      printf '%s:%s\n' "${ip}" "${port}"
      return 0
    fi
  done
  return 1
}

address="$(floci_aws ssm get-parameter --name "/process-platform/local/${region}/temporal/frontend/address" \
  --query Parameter.Value)" ||
  die "sem temporal/frontend/address no SSM; aplique o infra-local-temporal (pnpm nx run infra-local:local:provision)"
host="${address%:*}"
port="${address##*:}"
service="${host%%.*}"
namespace="${host#*.}"
[[ "${port}" =~ ^[0-9]{1,5}$ && "${service}" =~ ^${dns_label}$ && "${namespace}" =~ ^(${dns_label}\.)+${dns_label}$ ]] ||
  die "temporal/frontend/address fora do formato <serviço>.<namespace>:<porta>: '${address}'"

namespace_id="$(floci_aws servicediscovery list-namespaces \
  --query "Namespaces[?Name=='${namespace}'].Id | [0]")"
[[ -n "${namespace_id}" && "${namespace_id}" != "None" ]] ||
  die "namespace '${namespace}' do Cloud Map não existe; aplique o infra-local-platform"

service_id="$(floci_aws servicediscovery list-services \
  --filters "Name=NAMESPACE_ID,Values=${namespace_id},Condition=EQ" \
  --query "Services[?Name=='${service}'].Id | [0]")"
[[ -n "${service_id}" && "${service_id}" != "None" ]] ||
  die "serviço '${service}' não existe no namespace '${namespace}'; aplique o infra-local-temporal"

read -r -a instances <<<"$(floci_aws servicediscovery list-instances --service-id "${service_id}" \
  --query 'Instances[].Attributes.AWS_INSTANCE_IPV4')"
[[ "${#instances[@]}" -gt 0 && "${instances[0]}" != "None" ]] ||
  die "nenhuma tarefa do servidor registrada em ${host}; confira o serviço ECS '${service}'"

first_reachable "${port}" "${instances[@]}" ||
  die "nenhuma tarefa registrada em ${host} aceitou conexão na ${port} (${instances[*]})"
