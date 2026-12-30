#!/usr/bin/env bash
# Passa o trace de teste pelo Collector da pilha, num container descartável e
# sem rede, e falha se alguma marca falsa sair dele. Uso:
# test-redaction.sh <imagem do collector>
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly image="${1:?uso: test-redaction.sh <imagem do collector>}"
readonly container="observability-redaction-test-$$"
readonly deadline_seconds=60

work_dir="$(mktemp -d)"
cleanup() {
  docker stop --time 5 "${container}" >/dev/null 2>&1 || true
  trash "${work_dir}" 2>/dev/null || true
}
trap cleanup EXIT

bash "${module_dir}/scripts/render-fixture.sh" 0123456789abcdef0123456789abcdef >"${work_dir}/trace.json"
bash "${module_dir}/scripts/render-collector-config.sh" >"${work_dir}/collector.yaml"
chmod 755 "${work_dir}"
chmod 644 "${work_dir}/trace.json" "${work_dir}/collector.yaml"

docker run --rm --name "${container}" --network none \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e LOKI_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e PROMETHEUS_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -v "${work_dir}/collector.yaml:/etc/collector.yaml:ro" \
  -v "${module_dir}/tests/fixtures/collector-test-overlay.yaml:/etc/overlay.yaml:ro" \
  -v "${work_dir}:/fixtures:ro" \
  "${image}" --config=/etc/collector.yaml --config=/etc/overlay.yaml >"${work_dir}/collector.log" 2>&1 &

started="${SECONDS}"
until grep -q 'smoke-observabilidade' "${work_dir}/collector.log" && grep -q 'ler {id}' "${work_dir}/collector.log"; do
  if ((SECONDS - started > deadline_seconds)) || ! kill -0 %1 2>/dev/null; then
    echo "O Collector não escreveu o trace em ${deadline_seconds} s:" >&2
    tail -n 30 "${work_dir}/collector.log" >&2
    exit 1
  fi
  sleep 1
done

failures=0
for expected in 'GET /v1/workspaces/{workspaceId}/boards' 'java.lang.IllegalStateException' 'http.response.status_code' 'ler {id}/{id}' 'DynamoDb.Query'; do
  grep -qF -- "${expected}" "${work_dir}/collector.log" || {
    echo "erro: '${expected}' devia ter passado" >&2
    failures=1
  }
done
if grep -n 'MARCA-' "${work_dir}/collector.log" >&2; then
  echo "erro: marca falsa saiu do Collector" >&2
  failures=1
fi
for dropped in 'bbbbbbbbbbbbbbbb' 'cccccccccccccccc'; do
  if grep -qF -- "${dropped}" "${work_dir}/collector.log"; then
    echo "erro: o span ${dropped} (saúde ou consulta repetida) devia ter sido descartado" >&2
    failures=1
  fi
done
((failures == 0)) || exit 1
echo "ok     o Collector só deixou passar a lista permitida e descartou saúde e consulta repetida"
