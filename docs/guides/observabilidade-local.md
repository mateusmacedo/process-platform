# Observabilidade local

Collector, Tempo e Grafana no Floci, para ver os traces do ambiente local ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)). A pilha é opcional e não sobe com o `local:provision`.

## Subir

Precisa do Floci no ar e do env `platform` aplicado, com os repositórios e o security group da pilha.

```bash
pnpm nx run infra-local-observability:validate-config
pnpm nx run infra-local-observability:apply
```

O `apply` publica antes as três imagens no ECR do Floci (`images:push-floci`).

## Abrir

O Grafana responde em `https://localhost:8443/grafana/`, com o certificado autoassinado de `localhost`. Se o `FLOCI_ALB_HTTPS_PORT` mudar a porta, passe o endereço em `TF_VAR_grafana_root_url` no `apply`. O usuário é `admin`, e a senha está no segredo `process-platform/local/observability/grafana-admin` do Secrets Manager do Floci.

## Consultar um trace

No Grafana, em **Explore**, escolha o datasource **Tempo** e cole o id do trace na consulta **TraceQL**, ou filtre por serviço com `{ resource.service.name = "<serviço>" }`.

O endereço para os serviços enviarem (OTLP sobre HTTP) está no SSM em `/process-platform/local/us-east-1/observability/otlp/endpoint`.

## Conferir

O smoke envia um trace com marcas falsas ao endereço publicado no SSM, lê o trace no Tempo pelo Grafana e confere a recusa ao anônimo. A consulta autenticada roda dentro do container do Grafana, com a senha que ele já tem:

```bash
pnpm nx run infra-local-observability:smoke
```

## Desligar

```bash
pnpm nx run infra-local-observability:destroy
```

O `infra-local:local:destroy` também a remove, antes dos outros envs.

## Limites

- Os traces somem quando a tarefa do Tempo é substituída ou a pilha é desligada.
- Só os atributos da lista do Collector chegam ao Tempo (`infra/terraform/modules/observability-stack/config/collector.yaml`).
- Atributos de link de span passam sem filtro.
- O Floci guarda poucos eventos de log: não rode o Collector em `debug`.
- Sem métricas, logs no Grafana nem alarmes.
