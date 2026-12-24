# Observabilidade local

Collector, Tempo, Loki, Prometheus e Grafana no Floci, para ver os traces, os logs e as medidas por rota do ambiente local ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)). A pilha é opcional e não sobe com o `local:provision`.

## Subir

Precisa do Floci no ar e do env `platform` aplicado, com os repositórios e o security group da pilha.

```bash
pnpm nx run infra-local-observability:validate-config
pnpm nx run infra-local-observability:apply
```

O `apply` publica antes as cinco imagens no ECR do Floci (`images:push-floci`).

## Abrir

O Grafana responde em `https://localhost:8443/grafana/`, com o certificado autoassinado de `localhost`. Se o `FLOCI_ALB_HTTPS_PORT` mudar a porta, passe o endereço em `TF_VAR_grafana_root_url` no `apply`. O usuário é `admin`, e a senha está no segredo `process-platform/local/observability/grafana-admin` do Secrets Manager do Floci.

## Consultar um trace

No Grafana, em **Explore**, escolha o datasource **Tempo** e cole o id do trace na consulta **TraceQL**, ou filtre por serviço com `{ resource.service.name = "<serviço>" }`.

O endereço para os serviços enviarem (OTLP sobre HTTP) está no SSM em `/process-platform/local/us-east-1/observability/otlp/endpoint`.

Hoje geram trace o `backoffice-bff` e as APIs Java `access`, `board`, `integration`, `process`, `run` e `task` ([ADR 0052](../adr/0052-traces-http-com-opentelemetry-nos-servicos.md)). O endereço é lido no deploy: depois de subir ou desligar a pilha, implante de novo o que deve ligar ou desligar o tracing.

```bash
pnpm nx deploy run
pnpm nx deploy backoffice-bff
pnpm nx run infra-local-backoffice:apply
```

### Seguir as mensagens pelo link

Cada publicador e consumidor abre um trace próprio, ligado por link ao de quem gravou o fato ([ADR 0055](../adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)). O clique direto só existe na volta, do consumidor para a origem. Para ir da origem (o pedido de mover um cartão, por exemplo) aos consumidores, pegue o id do trace dela e consulte:

```text
{ link:traceID = "<id do trace de origem>" }
```

Os spans têm o nome `publish <tipo>`, `process <tipo>` ou `process webhook delivery`. Geram trace os cinco consumidores; o endereço é lido no deploy de cada um:

```bash
pnpm nx deploy access-consumer
pnpm nx deploy board-consumer
pnpm nx deploy integration-consumer
pnpm nx deploy run-consumer
pnpm nx deploy task-consumer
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

## Ver latência e erro por rota

As medidas são calculadas dos spans que chegam ao Collector, sem mudar os serviços. No Grafana:

- **Serviços**: volume, erros 5xx e p95 de cada serviço no período; o nome na tabela leva ao painel do serviço.
- **Serviço**: escolha o serviço; por rota, volume, erros 4xx e 5xx, p50, p95 e p99. O link **Logs do serviço** abre o painel de logs.
- **Pilha**: estado dos componentes, spans recebidos, recusados e enviados, linhas de log enviadas e a conferência do conector.

No gráfico de p95, o ponto em forma de losango é um exemplo: passe o mouse e siga o `trace_id` até o trace. Em 4xx e 5xx, a classe vem do código HTTP da resposta. Os rótulos são só `service_name`, `http_route` (o modelo da rota), `http_request_method` e `http_response_status_class`; saúde e a consulta de mudanças do tempo real não são contadas.

As contagens e os percentis das tabelas são do período escolhido, contam desde o primeiro pedido de cada rota (a partida a frio da Lambda entra) e recomeçam quando o Collector reinicia. A linha aparece cerca de 30 s depois do pedido.

### Quando as medidas param

No painel **Pilha**, `congelado` em **Medidas por rota** quer dizer que pedidos entram no conector e nada é contado. Não há erro no log. Recrie a tarefa do Collector:

```bash
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test aws --endpoint-url http://localhost:4566 --region us-east-1 \
  ecs update-service --cluster process-platform-local --service otel-collector --force-new-deployment
```

### Quando os logs param

O Loki para de gravar quando o disco da máquina, e não o volume dele, passa de 93% de uso (`disk_full_threshold` em `config/loki.yaml` do módulo). Os traces e as medidas continuam. O sinal é o aviso no log do próprio Loki:

```bash
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test aws --endpoint-url http://localhost:4566 --region us-east-1 \
  logs filter-log-events --log-group-name /ecs/loki --filter-pattern '"disk usage exceeded threshold"'
```

Libere espaço no disco e recrie a tarefa, com o comando da seção anterior e `--service loki`. As linhas gravadas nesse intervalo ficam só no CloudWatch.

## Ver as medidas da execução

O painel **Execução** conta as linhas de medida que o `run-worker` escreve no log e que o Loki guarda: erros, escalações e sinais do BPMN por tipo de fato, as difusões de sinal e as execuções alcançadas por sinal, e os descartes por motivo. É o único painel que lê medida de negócio; os outros leem as medidas por rota, calculadas dos spans. Não há alarme: o painel serve para acompanhar no ambiente local ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)).

## Conferir

O smoke envia um trace com marcas falsas ao endereço publicado no SSM, lê o trace no Tempo e a rota com erro no Prometheus pelo Grafana, grava uma linha de log com credencial falsa num grupo de teste, busca no Loki pelo `requestId` e confere a recusa ao anônimo. A consulta autenticada roda dentro do container do Grafana, com a senha que ele já tem:

```bash
pnpm nx run infra-local-observability:smoke
```

## Desligar

```bash
pnpm nx run infra-local-observability:destroy
```

O `infra-local:local:destroy` também a remove, antes dos outros envs.

## Limites

- Os traces somem quando a tarefa do Tempo é substituída ou a pilha é desligada; os logs e as medidas, quando a do Loki ou a do Prometheus é, e depois de 24 h.
- A limpeza do log reconhece formatos conhecidos de credencial (`infra/terraform/modules/observability-stack/config/collector.yaml`); não escreva segredo em log.
- Ao reiniciar, o Collector relê os grupos desde o início.
- Na linha do log, o valor de `code` ou `state` só aparece quando tem apenas minúsculas e sublinhado, o formato dos códigos de erro; qualquer outro sai como `[redacted]`, e o registro completo está no CloudWatch.
- Só os atributos da lista do Collector chegam ao Tempo (`infra/terraform/modules/observability-stack/config/collector.yaml`).
- Atributos de link de span passam sem filtro.
- O Floci guarda poucos eventos de log: não rode o Collector em `debug`.
- Sem alarmes nem metas de serviço, e sem as medidas de negócio (EMF).
