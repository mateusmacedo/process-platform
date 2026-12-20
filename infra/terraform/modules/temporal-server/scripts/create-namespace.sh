#!/bin/sh
# Cria o namespace do ambiente e os atributos de busca no servidor da mesma
# tarefa, no container `namespace` (imagem temporalio/admin-tools). Idempotente:
# o namespace só é criado se o describe não o acha, e criar um atributo que
# existe não muda nada. TEMPORAL_SEARCH_ATTRIBUTES é a lista nome=Tipo
# separada por espaço (por exemplo, "workspaceId=Keyword").
set -eu

: "${TEMPORAL_ADDRESS:?defina TEMPORAL_ADDRESS}"
: "${TEMPORAL_NAMESPACE:?defina TEMPORAL_NAMESPACE}"
: "${TEMPORAL_NAMESPACE_RETENTION:?defina TEMPORAL_NAMESPACE_RETENTION}"

readonly max_attempts=150

operator() {
  temporal operator "$@" --address "${TEMPORAL_ADDRESS}"
}

namespace_exists() {
  operator namespace describe -n "${TEMPORAL_NAMESPACE}" >/dev/null 2>&1
}

attempt=1
until operator cluster health >/dev/null 2>&1; do
  if [ "${attempt}" -ge "${max_attempts}" ]; then
    echo "namespace: o servidor em ${TEMPORAL_ADDRESS} não ficou saudável em ${max_attempts} tentativas" >&2
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep 2
done

if namespace_exists; then
  echo "namespace: ${TEMPORAL_NAMESPACE} já existe"
elif operator namespace create -n "${TEMPORAL_NAMESPACE}" --retention "${TEMPORAL_NAMESPACE_RETENTION}" ||
  namespace_exists; then
  echo "namespace: ${TEMPORAL_NAMESPACE} criado, retenção ${TEMPORAL_NAMESPACE_RETENTION}"
else
  echo "namespace: falha ao criar ${TEMPORAL_NAMESPACE}" >&2
  exit 1
fi

# WHY: o namespace recém-criado demora alguns segundos para entrar no cache do
# servidor, e o atributo pedido antes disso falha com "not found".
create_search_attribute() {
  name="$1"
  type="$2"
  attempt=1
  until operator search-attribute create -n "${TEMPORAL_NAMESPACE}" --name "${name}" --type "${type}"; do
    if [ "${attempt}" -ge "${max_attempts}" ]; then
      echo "namespace: falha ao criar o atributo ${name} em ${max_attempts} tentativas" >&2
      exit 1
    fi
    attempt=$((attempt + 1))
    sleep 2
  done
}

for attribute in ${TEMPORAL_SEARCH_ATTRIBUTES:-}; do
  create_search_attribute "${attribute%%=*}" "${attribute#*=}"
done

echo "namespace: atributos de busca prontos em ${TEMPORAL_NAMESPACE}: ${TEMPORAL_SEARCH_ATTRIBUTES:-nenhum}"
