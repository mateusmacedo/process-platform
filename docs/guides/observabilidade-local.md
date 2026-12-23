# Observabilidade local

Collector, Tempo, Loki e Grafana no Floci, para ver os traces e os logs do ambiente local ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)). A pilha é opcional e não sobe com o `local:provision`.

## Subir

Precisa do Floci no ar e do env `platform` aplicado, com os repositórios e o security group da pilha.

```bash
pnpm nx run infra-local-observability:validate-config
pnpm nx run infra-local-observability:apply
```

O `apply` publica antes as quatro imagens no ECR do Floci (`images:push-floci`).

## Abrir

O Grafana responde em `https://localhost:8443/grafana/`, com o certificado autoassinado de `localhost`. Se o `FLOCI_ALB_HTTPS_PORT` mudar a porta, passe o endereço em `TF_VAR_grafana_root_url` no `apply`. O usuário é `admin`, e a senha está no segredo `process-platform/local/observability/grafana-admin` do Secrets Manager do Floci.

## Consultar um trace

No Grafana, em **Explore**, escolha o datasource **Tempo** e cole o id do trace na consulta **TraceQL**, ou filtre por serviço com `{ resource.service.name = "<serviço>" }`.

O endereço para os serviços enviarem (OTLP sobre HTTP) está no SSM em `/process-platform/local/us-east-1/observability/otlp/endpoint`.

Hoje geram trace o `backoffice-bff` e o `run` ([ADR 0052](../adr/0052-traces-http-com-opentelemetry-nos-servicos.md)). O endereço é lido no deploy: depois de subir ou desligar a pilha, implante de novo o que deve ligar ou desligar o tracing.

```bash
pnpm nx deploy run
pnpm nx deploy backoffice-bff
pnpm nx run infra-local-backoffice:apply
```

## Consultar os logs

No Grafana, abra o dashboard **Logs**:

- **Tudo de um requestId**: digite o id na caixa `requestId`; aparecem as linhas do BFF, das APIs e dos consumidores, em ordem. Com a caixa vazia, o painel mostra todas as linhas do período.
- **Erros do serviço**: escolha o serviço na lista.

Em **Explore**, com o datasource **Loki**:

```logql
{service_name=~".+"} |= `<requestId>`
{service_name="board", level="ERROR"}
```

Os rótulos são só `service_name` e `level`; o id é buscado dentro da linha. Na linha aberta, o campo `traceId` leva ao trace; no trace, o botão de logs do span leva às linhas com o mesmo `traceId`.

O Collector lê os grupos `/aws/lambda/*`, `/ecs/backoffice-bff`, `/ecs/run-worker` e `/ecs/activity-worker` (variável `log_group_prefixes` do módulo). O painel em desenvolvimento e a própria pilha ficam de fora. A linha chega cerca de 10 s depois de gravada.

### Perda conhecida

O Collector consulta o CloudWatch a cada 10 s, em janelas que não se sobrepõem. A linha que o CloudWatch recebe depois da consulta, com horário de dentro de uma janela já lida, não chega ao Loki. Ela continua no CloudWatch: na falta de uma linha, confira o grupo de log do serviço. Para medir no ambiente, com 20 eventos em dia e 20 atrasados de 20 s:

```bash
bash infra/terraform/envs/local/observability/scripts/measure-late-events.sh 20 20
```

Medido no Floci em 23/12/2026, duas vezes: chegaram 20 dos 20 em dia e nenhum dos 20 atrasados.

## Conferir

O smoke envia um trace com marcas falsas ao endereço publicado no SSM, lê o trace no Tempo pelo Grafana, grava uma linha de log com credencial falsa num grupo de teste, busca no Loki pelo `requestId` e confere a recusa ao anônimo. A consulta autenticada roda dentro do container do Grafana, com a senha que ele já tem:

```bash
pnpm nx run infra-local-observability:smoke
```

## Desligar

```bash
pnpm nx run infra-local-observability:destroy
```

O `infra-local:local:destroy` também a remove, antes dos outros envs.

## Limites

- Os traces somem quando a tarefa do Tempo é substituída ou a pilha é desligada; os logs, quando a do Loki é, e depois de 24 h.
- A limpeza do log reconhece formatos conhecidos de credencial (`infra/terraform/modules/observability-stack/config/collector.yaml`); não escreva segredo em log.
- Ao reiniciar, o Collector relê os grupos desde o início.
- Na linha do log, o valor de `code` ou `state` só aparece quando tem apenas minúsculas e sublinhado, o formato dos códigos de erro; qualquer outro sai como `[redacted]`, e o registro completo está no CloudWatch.
- Só os atributos da lista do Collector chegam ao Tempo (`infra/terraform/modules/observability-stack/config/collector.yaml`).
- Atributos de link de span passam sem filtro.
- O Floci guarda poucos eventos de log: não rode o Collector em `debug`.
- Sem métricas nem alarmes.
