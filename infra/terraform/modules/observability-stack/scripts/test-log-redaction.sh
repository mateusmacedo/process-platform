#!/usr/bin/env bash
# Passa linhas de log com credenciais falsas pelo Collector da pilha, num
# container descartável e sem rede, e falha se alguma marca sair dele ou se o que
# serve para buscar não sair intacto. Uso: test-log-redaction.sh <imagem do
# collector>
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly image="${1:?uso: test-log-redaction.sh <imagem do collector>}"
readonly container="observability-log-redaction-test-$$"
readonly deadline_seconds=60

work_dir="$(mktemp -d)"
cleanup() {
  docker stop --time 5 "${container}" >/dev/null 2>&1 || true
  trash "${work_dir}" 2>/dev/null || true
}
trap cleanup EXIT

sed -e "s/__START_NANOS__/$(date +%s)000000000/g" "${module_dir}/tests/fixtures/logs.json" |
  jq -c . >"${work_dir}/logs.json"
bash "${module_dir}/scripts/render-collector-config.sh" >"${work_dir}/collector.yaml"
chmod 755 "${work_dir}"
chmod 644 "${work_dir}/logs.json" "${work_dir}/collector.yaml"

docker run --rm --name "${container}" --network none \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e LOKI_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e PROMETHEUS_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -v "${work_dir}/collector.yaml:/etc/collector.yaml:ro" \
  -v "${module_dir}/tests/fixtures/collector-log-test-overlay.yaml:/etc/overlay.yaml:ro" \
  -v "${work_dir}:/fixtures:ro" \
  "${image}" --config=/etc/collector.yaml --config=/etc/overlay.yaml >"${work_dir}/collector.log" 2>&1 &

started="${SECONDS}"
until grep -q 'linha-intacta-da-lambda' "${work_dir}/collector.log"; do
  if ((SECONDS - started > deadline_seconds)) || ! kill -0 %1 2>/dev/null; then
    echo "O Collector não escreveu o log em ${deadline_seconds} s:" >&2
    tail -n 30 "${work_dir}/collector.log" >&2
    exit 1
  fi
  sleep 1
done
sleep 2

failures=0
for expected in 'req-intacto-1' 'trace-intacto-1' 'req-intacto-2' 'trace-intacto-2' '"statusCode":502' \
  'UPSTREAM_INTACTO' 'inbound_integration_removal_pending' 'code=automation_rule_failed' 'level: Str(WARN)' 'level: Str(ERROR)' 'level: Str(INFO)' \
  'service.name: Str(smoke-observabilidade)' 'service.name: Str(backoffice-bff)' '[redacted]'; do
  grep -qF -- "${expected}" "${work_dir}/collector.log" || {
    echo "erro: '${expected}' devia ter saído do Collector" >&2
    failures=1
  }
done
if grep -oE 'MARCA-[A-Z-]+' "${work_dir}/collector.log" | sort -u >&2; then
  echo "erro: marca falsa saiu do Collector" >&2
  failures=1
fi
((failures == 0)) || exit 1
echo "ok     o log saiu do Collector sem credencial falsa e com os ids, o nível e o serviço"
