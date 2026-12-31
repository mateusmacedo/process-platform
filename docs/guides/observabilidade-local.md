# Observabilidade local

Collector, Tempo, Loki, Prometheus e Grafana no Floci, para ver os traces, os logs, as medidas e os alertas do ambiente local ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)). A pilha é opcional e não sobe com o `local:provision`.

## Subir

Precisa do Floci no ar e do env `platform` aplicado, com os repositórios e o security group da pilha.

```bash
pnpm nx run infra-local-observability:validate-config
pnpm nx run infra-local-observability:apply
```

O `apply` publica antes as cinco imagens no ECR do Floci (`images:push-floci`).

Os traces, os logs e as medidas ficam guardados por 7 dias, também quando a tarefa de um componente cai e é recriada. Para outro prazo, de 1 a 30 dias, com a pilha desligada:

```bash
TF_VAR_data_retention_days=3 pnpm nx run infra-local-observability:apply
```

### Mudar o prazo com a pilha no ar

O Floci parte a tarefa nova antes de parar a velha, e as duas usariam o mesmo volume. Pare antes as tarefas do Tempo, do Loki e do Prometheus; o `apply` as sobe de novo, com os dados:

```bash
(
  export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1 AWS_ENDPOINT_URL=http://localhost:4566
  for service in tempo loki prometheus; do
    task="$(aws ecs list-tasks --cluster process-platform-local --service-name "$service" --query 'taskArns[0]' --output text)"
    aws ecs update-service --cluster process-platform-local --service "$service" --desired-count 0 --query service.desiredCount
    aws ecs wait tasks-stopped --cluster process-platform-local --tasks "$task"
  done
)
TF_VAR_data_retention_days=3 pnpm nx run infra-local-observability:apply
```

Vale para qualquer mudança na definição dessas três tarefas, como a memória ou a imagem. Pelo mesmo motivo, não use `--force-new-deployment` nelas; o Collector e o Grafana não guardam dados e não têm essa limitação.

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

Os spans têm o nome `publish <tipo>`, `process <tipo>` ou `process webhook delivery`. O que nenhuma mensagem causa abre um trace sem link: as funções `process stream`, do `run-consumer` e do `integration-consumer`, e `process delivery-sweep`, do `integration-consumer`, e as agendas do `run-worker` (`process run-reconciler`, `process run-migration-reconciler` e `process run-message-expiry`). Geram trace os cinco consumidores; o endereço é lido no deploy de cada um:

```bash
pnpm nx deploy access-consumer
pnpm nx deploy board-consumer
pnpm nx deploy integration-consumer
pnpm nx deploy run-consumer
pnpm nx deploy task-consumer
```

### Ver a duração de uma execução

A execução que termina deixa um span `run completed`, `run failed` ou `run cancelled`, do início ao fim dela, no trace da mensagem que a iniciou ([ADR 0056](../adr/0056-traces-no-temporal.md)):

```text
{ resource.service.name = "run-worker" && name =~ "run (completed|failed|cancelled)" }
```

### Ver as chamadas à AWS

Nas aplicações Java, cada chamada ao DynamoDB, ao S3, ao EventBridge, ao Secrets Manager, ao Cognito e ao SQS aparece dentro do trace com o nome da operação, como `DynamoDb.Query`. O `run-worker` não mostra as do SQS, e o `activity-worker` mostra as dele com o nome que o SDK de Go usa, como `DynamoDB.GetItem`. O BFF só chama a AWS na partida, fora de qualquer pedido.

## Consultar os logs

No Grafana, abra o dashboard **Logs**:

- **Tudo de um requestId**: digite o id na caixa `requestId`; aparecem as linhas do BFF, das APIs e dos consumidores, em ordem. Com a caixa vazia, o painel mostra todas as linhas do período.
- **Erros do serviço**: escolha o serviço na lista.

Em **Explore**, com o datasource **Loki**:

```logql
{service_name=~".+"} |= `<requestId>`
{service_name="board", level="ERROR"}
{service_name="run"} |= `request_completed` |= `"code":"invalid_input"`
{service_name="backoffice-bff"} |= `request_completed` |= `"code":"run_closed"`
```

Os rótulos são só `service_name` e `level`; o id é buscado dentro da linha. A terceira consulta acha os pedidos recusados por um código; a quarta, os que o painel recebeu, venha o código do BFF ou do serviço. Na linha aberta, o campo `traceId` leva ao trace; no trace, o botão de logs do span leva às linhas com o mesmo `traceId`.

O painel compilado escreve uma linha por pedido que atende, com a rota, o status, a duração e a versão. Para ver qual versão atendeu durante uma troca, e o arquivo de uma versão antiga que faltou:

```text
{service_name="backoffice"} | json | message="Pedido atendido" | line_format "{{.version}} {{.status}} {{.route}} {{.durationMs}} ms"
{service_name="backoffice"} | json | route="/_next/static" | status="404"
```

O Collector lê os grupos `/aws/lambda/*`, `/ecs/backoffice*` (o painel, `backoffice`, o modo de desenvolvimento dele, `backoffice-dev`, e o BFF, `backoffice-bff`), `/ecs/access`, `/ecs/run-worker` e `/ecs/activity-worker` (variável `log_group_prefixes` do módulo). O painel em desenvolvimento e a própria pilha ficam de fora. A linha chega cerca de 10 s depois de gravada. O log de acesso da API privada do `access` (`/aws/apigateway/process-platform-local-access`) fica vazio no Floci 2.7.0, que aceita a configuração e não grava: um `502` ou um `404` dessa API se vê no log e no trace do serviço que chamou.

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

### Quando tudo para: o disco da máquina

Com o disco da máquina em 93% de uso, a pilha para de gravar traces, logs e medidas. Um vigia na tarefa do Collector (`config/disk-guard.sh` do módulo) confere o uso a cada 15 s e, no limite, para a tarefa; o que já estava guardado continua no Grafana. O sinal é a linha dele:

```bash
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test aws --endpoint-url http://localhost:4566 --region us-east-1 \
  logs filter-log-events --log-group-name /ecs/otel-collector --filter-pattern '"disk_guard_stopped_the_collector"'
```

O Floci guarda poucos eventos de log, e a linha da parada some depois de um tempo. Se ela não aparecer, procure `"disk_guard_waiting_for_space"`, que se repete a cada 15 s enquanto falta espaço.

Libere espaço no disco: o Floci recria a tarefa, e o Collector volta sozinho quando o uso fica abaixo do limite. Até lá, o `apply` da pilha não conclui, e o Floci pode demorar mais para partir tarefas de outros serviços, porque cada tentativa espera a guarda por até um minuto. Os traces e as medidas do intervalo se perdem; os logs são relidos do CloudWatch, se ainda estiverem lá.

O Loki tem o mesmo limite para ele (`disk_full_threshold` em `config/loki.yaml`). A versão fixada confere o uso a cada 10 s e deve voltar a gravar sozinha. Se os logs não voltarem, pare a tarefa dele como em [Mudar o prazo com a pilha no ar](#mudar-o-prazo-com-a-pilha-no-ar), só para o `loki`, e rode o `apply`.

## Ver a borda do painel

A borda (`infra-local-edge`, opcional) aparece em dois lugares, os dois fora do Grafana.

- **Acesso direto recusado**: no registro de acesso do balanceador, no S3, com o status 403, a ação `fixed-response` e nenhum destino. Os arquivos chegam alguns minutos depois do pedido. Para ver os do dia:

  ```bash
  export AWS_ENDPOINT_URL=http://localhost:4566 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
  mkdir -p tmp/alb-logs
  aws s3 sync "s3://process-platform-local-alb-access-logs/process-platform-local/AWSLogs/000000000000/elasticloadbalancing/us-east-1/$(date -u +%Y/%m/%d)" tmp/alb-logs
  gunzip -c tmp/alb-logs/*.gz | grep '"fixed-response"' | grep ' 403 - ' | tail
  ```

- **Publicação dos arquivos estáticos**: cada `docker:run` e `docker:rollback` do painel escreve no terminal uma linha em JSON por passo, com a versão e quantos arquivos foram enviados (`sent`), mantidos (`kept`), aposentados (`retired`) e limpos do cache da borda (`clearedFromEdge`).

O registro da distribuição (bucket `process-platform-local-panel-edge-logs`) fica vazio no Floci e só se prova na AWS.

## Ver as medidas de negócio

Os serviços escrevem as medidas de negócio como linhas no log, e o Loki as guarda. Um dashboard por domínio conta essas linhas e, onde não há medida, as linhas de log do serviço:

| Dashboard            | O que mostra                                                                                                                                                                                                                                                                                |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Execução**         | Erros, escalações, sinais e mensagens do BPMN, descartes por motivo, incidentes por origem, execuções encerradas por causa, transições até encerrar e recusas da API                                                                                                                        |
| **Quadro**           | Tempo e resultado do movimento de cartão, demora do marco ao cartão atualizado, recusas nas rotas do quadro e o que o quadro fez com cada início por evento                                                                                                                                 |
| **Tarefas**          | Espera por uma pessoa, tarefas decididas e recusas nas rotas de tarefa                                                                                                                                                                                                                      |
| **Integrações**      | Tentativas de entrega de webhook por resultado, eventos de entrada por status, recusas por código e chamadas, falhas e duração dos conectores do `activity-worker`                                                                                                                          |
| **Autorização**      | Pedidos sem sessão ou sem permissão por rota, recusas da API de autorização por código, mudanças no diretório, instâncias do `access` no ar, CPU e memória de cada                                                                                                                          |
| **Tempo real e BFF** | Conexões abertas, encerradas por motivo e a duração delas, consultas aos serviços e eventos enviados, recusas do BFF por código, erros vistos só pelo navegador e, medidos no navegador, carga e resposta das telas (LCP e INP), estabilidade visual (CLS), tela pronta e ações abandonadas |
| **Mensagens**        | Alertas, outbox parada, idade da mensagem ao chegar ao consumidor e mensagens que falharam                                                                                                                                                                                                  |

**Espaço excluído** ([ADR 0046](../adr/0046-exclusao-de-workspace-e-evento-do-access.md)): **Quadro**, **Integrações** e **Execução** têm dois gráficos, os dois por `effect`. **Recusas por espaço excluído** conta a medida `DeletedWorkspaceRefusals`, que é recusa esperada. **Situação do espaço sem resposta** conta a `WorkspaceStatusUnavailable`: a consulta ao `access` ficou sem resposta, e a linha do mesmo serviço no painel **Logs** diz o `workspaceId`.

**Autorização sem resposta** ([ADR 0033](../adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)): **Quadro**, **Integrações**, **Tarefas** e **Execução** têm o gráfico **Sem resposta do access**, por `reason` (`status_503`, o nome da exceção e, no `run-worker`, `timeout` ou `network`). A **Autorização** junta todos os serviços, inclusive o `process`, e mostra as repetições com a mesma chave (`ReplayedRequests` do `access`, do `process`, do `run` e do `task`, por serviço e `operation`, e `RequestsInProgress` do `access`) e as trocas de espaço (`WorkspaceSwitches`).

**Medidas do navegador**: o painel as relata ao BFF, que escreve `ClientWebVital` (por `Route` e `Name`), `ClientScreenReady` (por `Route`) e `ClientActionAbandoned` (por `Action` e `Reason`), sem linha de log por aviso, e também `ClientSimulationVerified` (por `Boundary` e `Origin`) e `ClientRecheckBlocked` (por `Stage` e `Reason`), as duas com uma linha `INFO`. O aviso que passa do teto por pessoa conta só em `ClientMeasuresUnrecorded`, por `Kind`. Os limites dos dois alertas de tela lenta são os que o [web.dev](https://web.dev/articles/defining-core-web-vitals-thresholds) classifica como ruins. No modo de desenvolvimento (`pnpm nx dev backoffice`), a compilação sob demanda pode fazer o alerta de carga tocar.

## Ver os alertas

O Grafana avalia as regras a cada minuto. Não há aviso por e-mail nem por outro canal: o alerta aparece no dashboard **Mensagens** e em **Alerting**.

| Alerta                                    | Quando dispara                                                                                                                                        | O que fazer                                                                                                                  |
| ----------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| **Mensagem na fila de falha**             | Uma DLQ de fila de entrada ou uma fila de lotes do stream tem mensagem. Um alerta por fila, pela profundidade que o Floci publica por minuto          | [Runbook de reprocessamento](../runbooks/reprocessar-dlq-e-falhas-de-lote.md)                                                |
| **Outbox parada**                         | A varredura de um consumidor acha evento fora do prazo, ou para no meio, por mais de 5 minutos                                                        | Ver no **Logs** o aviso `Outbox event overdue` ou `Outbox sweep stopped` do serviço                                          |
| **Incidente aberto**                      | Uma execução parou num incidente nos últimos 15 minutos                                                                                               | Resolver na tela de intervenções do painel, que lista os abertos; o alerta volta ao normal sozinho                           |
| **Erro no servidor do painel**            | O servidor do painel registrou uma linha `ERROR` nos últimos 15 minutos                                                                               | Ver no **Logs** a linha do serviço `backoffice`, com a rota, o `requestId` e o `digest` que a pessoa vê na tela              |
| **Autorização sem instância no ar**       | O `access` ficou mais de 2 minutos sem nenhuma instância mandando medidas, tendo estado no ar na última hora                                          | [Runbook do access no ECS](../runbooks/access-no-ecs.md)                                                                     |
| **Autorização sem resposta aos serviços** | Um serviço ficou sem resposta do `access` nos últimos 10 minutos. A API respondeu `503 access_unavailable`; o `run-worker` não recusa, a etapa espera | Ver no **Logs** a linha `Access unavailable` do serviço, com o motivo, e o [runbook do access](../runbooks/access-no-ecs.md) |
| **Tela do painel lenta para carregar**    | O LCP de uma rota passou de 4 segundos (percentil 75 de 15 minutos) por mais de 5 minutos                                                             | Ver em **Tempo real e BFF** a rota e, em **Ver latência e erro por rota**, a API que ela chama                               |
| **Tela do painel lenta para responder**   | O INP de uma rota passou de 500 ms (percentil 75 de 15 minutos) por mais de 5 minutos                                                                 | Ver em **Tempo real e BFF** a rota; a demora é do navegador, e não da API                                                    |

Sem dado, o alerta fica normal: a pilha pode estar no ar sem os serviços. Se a própria varredura deixa de ser chamada, nenhum alerta dispara.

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

### Volumes que o `destroy` deixa

Os dados do Tempo, do Loki e do Prometheus ficam em volumes Docker que o Floci cria para o EFS e não apaga com ele: cada `destroy` deixa três volumes sem uso, com até o prazo de retenção em dados. Para listá-los, com a pilha no ar ou desligada:

```bash
docker volume ls --filter dangling=true --filter name=floci-aws-process-platform-efs-
```

A lista traz só os volumes que nenhum container usa. Com a pilha no ar, os três dela não aparecem; com as tarefas paradas para mudar o prazo, aparecem e têm os dados atuais. Remover um volume apaga os dados de vez, e nenhum comando da pilha faz isso: confira a lista e decida você. O `infra-local:reset`, que recria o Floci do zero, apaga todos os volumes dele, inclusive os três que estão em uso.

## Limites

- Os traces, os logs e as medidas somem depois de 7 dias (`TF_VAR_data_retention_days`) e com o `destroy`: a pilha aplicada de novo começa vazia. Eles sobrevivem à tarefa recriada, mas a parada abrupta pode perder o que ainda estava na memória. As medidas mais velhas saem antes do prazo se passarem de 1 GB.
- A limpeza do log reconhece formatos conhecidos de credencial (`infra/terraform/modules/observability-stack/config/collector.yaml`); não escreva segredo em log.
- Ao reiniciar, o Collector relê os grupos desde o início: as linhas que o Floci ainda guarda entram de novo, e as contagens daquele trecho ficam maiores.
- Na linha do log, o valor de `code` ou `state` só aparece quando tem apenas minúsculas e sublinhado, o formato dos códigos de erro; qualquer outro sai como `[redacted]`, e o registro completo está no CloudWatch.
- Só os atributos da lista do Collector chegam ao Tempo (`infra/terraform/modules/observability-stack/config/collector.yaml`).
- Atributos de link de span passam sem filtro.
- O Floci guarda poucos eventos de log: não rode o Collector em `debug`.
- Sem metas de serviço e sem aviso fora do Grafana. As medidas de negócio não chegam ao Prometheus: os dashboards contam as linhas delas no Loki.
