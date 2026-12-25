# Retorno: lacunas da pilha local de observabilidade e dos serviços Go

Situação: FINAL

Fechadas, com teste escrito e documentação acertada: 3 (painéis e alertas) e 12 no Go. A 17 está fechada na retenção e **bloqueada no armazenamento**. A 13 no Go está **bloqueada por módulo novo**. A 16 está desenhada.

**Nada foi compilado, testado nem visto rodando** (proibição do pedido): nenhum `go test`, `go vet`, `terraform test` ou `validate`, e nenhuma consulta foi executada. Rodaram `gofmt -l`, `terraform fmt -check`, `bash -n` nos dois scripts alterados e a leitura dos JSON e YAML por um programa à parte.

Prefixos das citações:

- `M/` = `infra/terraform/modules/observability-stack/`
- `B/` = `apps/backend/backoffice-bff/cmd/backoffice-bff/`

## O que precisa de atenção

1. **Decisão: armazenamento do Tempo** (lacuna 17). A premissa do pedido não confere: o Loki e o Prometheus também perdem os dados com a tarefa. Perguntei durante o trabalho e não recebi resposta.
2. **Decisão: módulo `otelaws`** no `activity-worker` (lacuna 13).
3. **Defeito achado e corrigido no Collector**: ele trocava por `POST` o nome do span do SDK da AWS em Java, e `DynamoDb.Query` nunca apareceria no Tempo. Está em "Lacuna 13".
4. **Rodar `pnpm nx run infra-local-observability:validate-config`** antes de subir a pilha. É o que prova a configuração nova do Tempo e do Loki e o nome do span no Collector, e não precisa do Floci.
5. O `pnpm format` precisa passar nos Markdown e nos JSON: alinhei as tabelas à mão.

## Lacuna 3: painéis

Seis dashboards novos e quatro gráficos a mais no **Execução**, provisionados por arquivo (`M/main.tf:241`). Todas as consultas: **não executadas**. Sintaxe conferida na documentação do Loki 3.7.7 (`docs/sources/query/metric_queries.md` e `query_reference.md`) e no dashboard vizinho.

| Dashboard (`uid`)                 | Arquivo em `M/config/`                | Gráficos e o que leem                                                                                                                                                                                                                         |
| --------------------------------- | ------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quadro (`quadro`)                 | `grafana-dashboard-board.json`        | p95 e contagem de `CardMoveLatency` por status; p95 de `MilestoneToCardDelay` por tipo; `RequestRefusals` do BFF nas rotas do quadro                                                                                                          |
| Tarefas (`tarefas`)               | `grafana-dashboard-tasks.json`        | p95 e contagem de `HumanWaitTime` por etapa; `RequestRefusals` do BFF nas rotas de tarefa                                                                                                                                                     |
| Integrações (`integracoes`)       | `grafana-dashboard-integrations.json` | Linhas `Delivery attempt finished` e `failed`; pedidos em `/inbound-integrations/{integrationId}/events` por status; `RequestRefusals` do `integration`; `ConnectorFailures` (chamadas e falhas por desfecho); p95 de `ConnectorCallDuration` |
| Autorização (`autorizacao`)       | `grafana-dashboard-access.json`       | `RequestRefusals` do BFF com `unauthenticated` ou `forbidden`, por rota; `mdc.code` da `request_completed` do `access`; linhas `directory_*`                                                                                                  |
| Tempo real e BFF (`tempo-real`)   | `grafana-dashboard-realtime.json`     | As cinco medidas `Realtime*` e `RequestRefusals` do BFF por código                                                                                                                                                                            |
| Mensagens (`mensagens`)           | `grafana-dashboard-messages.json`     | Lista de alertas; `OutboxPending` por serviço; p95 de `MessageAge` por serviço e tipo; linhas de falha dos consumidores                                                                                                                       |
| Execução (`execucao`), acréscimos | `grafana-dashboard-runs.json`         | Incidentes por origem (linhas `num incidente`); `RunTransitions` por causa (contagem e p95); `RequestRefusals` do `run`. O gráfico de descartes passou a contar `MilestoneAnswerDiscarded` e `CapacityExpiryDiscarded`                        |

- **Sem medida na origem**: `integration-consumer` e `access` não escrevem medida de entrega nem de autorização. Os gráficos contam as linhas de log que já existem.
- **Do Temporal**: só as medidas que o workflow escreve. O servidor e o SDK do Temporal não expõem medida à pilha, e isso não foi acrescentado.
- **Testes**: `M/tests/observability_stack.tftest.hcl:292` (cada painel chega, é gravado, tem as medidas e lê o Loki) e novas asserções em `:238`.

## Lacuna 3: alertas

Doze regras, avaliadas a cada minuto, sem destino externo: o receptor padrão do Grafana 13.2.1 é vazio (`pkg/setting/setting_unified_alerting.go:32`). Aparecem no dashboard **Mensagens** e em **Alerting**. **Não executadas**; formato conferido em `pkg/services/provisioning/alerting/rules_types.go` da tag `v13.2.1`.

| Alerta                                        | Condição                                                                                                                                            | Sinal                                           |
| --------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------- |
| Mensagem na fila de falha (dez, uma por fila) | `ApproximateNumberOfMessagesVisible` acima de zero                                                                                                  | Medida `AWS/SQS` que o Floci publica por minuto |
| Outbox parada                                 | `max by (service_name) (max_over_time({service_name=~".+-consumer"} \|= OutboxPending ... [2m]))`, ou a linha `Outbox sweep stopped`, por 5 minutos | Medida e linha que já existiam                  |
| Incidente aberto                              | `sum by (origem) (count_over_time({service_name="run-worker", level="WARN"} \|= "incidentId" \|= num incidente ... [15m]))` acima de zero           | As linhas `WARN` de incidente que já existiam   |

- **A DLQ tem sinal local**: o Floci 2.7.0 publica as medidas de fila no CloudWatch dele (`docs/services/sqs.md`, "CloudWatch Metrics"), e o Grafana traz o datasource do CloudWatch embutido. Nenhuma ferramenta nova.
- **Filas**: as cinco DLQ e as cinco `failed-batches` do runbook (`M/variables.tf:151`).
- **IAM**: a role da tarefa do Grafana ganhou só `cloudwatch:GetMetricData` (`M/main.tf:478`).
- **Limites**: o alerta de incidente é do momento, e não do estado. Se a varredura da outbox deixa de ser chamada, nenhum alerta dispara. As duas coisas estão no guia.
- **Testes**: `:330`, `:389`, `:408` e `:421` do `tftest`. A cópia da regra por fila acontece no shell da partida: o teste confere o modelo, a lista e o comando, e o laço foi provado à parte num `sh`.
- **Tamanho**: a definição da tarefa do Grafana ficou em cerca de 55 mil dos 65.536 caracteres (estimativa minha; o teste confere o valor real).

## Lacuna 12 no Go: o `code` da recusa

- **Linha**: a `request_completed` do BFF leva `code` no pedido respondido com erro (`B/router.go:81`), venha do BFF (`B/runtime.go:327`) ou do serviço (`B/relay_routes.go:79`).
- **Medida nova**: `RequestRefusals`, valor 1, com `code`, `status` e `route`, a mesma das APIs Java (`B/refusals.go:52`, ligada em `B/main.go:141`).
- **Privacidade**: o código do serviço só entra se for minúsculas e sublinhado, até 64 caracteres (`internal/relay/relay.go:51`).
- **Dimensão da aplicação**: as medidas do BFF e do `activity-worker` saem em `[Service]` e `[Service, Application]` (`metrics.go:91` nos dois), como em Java.
- **Testes**: `B/refusals_test.go:21`, `:92` e `:119`, `TestReplyDizOCodigoDoErroDoServico` no `relay_test.go`, e os de dimensão em `metrics_test.go` e `connector_metrics_test.go`.
- `access_routes.go`, `process_routes.go`, `run_routes.go` e os testes deles não foram tocados. O `newRouter` manteve a assinatura, porque o `access_routes_test.go` o chama.

## Lacuna 13 no Go: bloqueio

- **BFF: nada a rastrear.** A única chamada à AWS é a leitura do segredo na partida (`B/main.go:99`), fora de qualquer pedido.
- **`activity-worker`: pede módulo novo.** O `go.mod` tem o SDK do OpenTelemetry e o `otelhttp`, e nenhum instrumenta o SDK da AWS.

| Opção                                                                                                           | Ganha                                                                         | Perde                                                              |
| --------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| **`otelaws` (recomendada)**: `go.opentelemetry.io/contrib/instrumentation/github.com/aws/aws-sdk-go-v2/otelaws` | Um span por chamada com o nome `<serviço>.<operação>`, a forma que o Java usa | Módulo novo, e o `go.mod` dele cita também os módulos de SQS e SNS |
| `github.com/aws/smithy-go/tracing/smithyoteltracing`                                                            | Mantido pela própria AWS; o cliente do SDK já aceita um `TracerProvider`      | Também é módulo novo; não conferi quantos spans cria por chamada   |
| `otelhttp` no cliente HTTP do SDK                                                                               | Nenhum módulo novo                                                            | O span sai como `POST`, sem dizer a operação                       |

Evidência, de 25/12/2026: `otelaws` v0.73.0, publicada em 05/12/2026 (`go list -m`), mantida pelo projeto OpenTelemetry (`CODEOWNERS`: `@open-telemetry/go-approvers`, `@srprash` e `@wangzlei`). O `go.mod` dela pede as versões que o worker já usa: `otel` 1.48.0, `aws-sdk-go-v2` 1.49.1, `smithy-go` 1.29.0 e `dynamodb` 1.75.1. `smithyoteltracing` v1.0.50, de 23/12/2026.

**Defeito corrigido no caminho.** A instrumentação Java grava os atributos HTTP no span do SDK (`TracingExecutionInterceptor.onHttpRequestAvailable`, lido com `javap` no jar 2.28.1-alpha), e o Collector renomeia para o método todo span com `http.request.method` e sem rota. A regra passou a poupar o span com `rpc.method` (`M/config/collector.yaml:48`). O `test-redaction.sh` ganhou o caso, com uma marca falsa no atributo.

## Lacuna 17: retenção e armazenamento

**Feito: retenção por variável**, `data_retention_days`, 7 dias por padrão, de 1 a 30, para os três (`M/variables.tf:190`, exposta no env):

- Tempo: `block_retention` (`M/config/tempo.yaml:30`). Antes valia o padrão dele, 14 dias.
- Loki: `retention_period` (`M/config/loki.yaml:56`). O `max_chunk_age` acompanha, com o dobro da retenção (`:46`), senão o Loki recusaria na partida as linhas mais velhas.
- Prometheus: prazo e teto de 1 GB (`M/main.tf:160`).
- Testes: `:450`, `:478` e `:501` do `tftest`.

**Bloqueado: armazenamento que sobreviva à tarefa.** Os três gravam no disco do container (`M/config/loki.yaml:1`, `M/main.tf:151`), então não há modelo do Loki e do Prometheus a copiar. O ADR 0051 descarta o EFS.

| Opção                              | Ganha                                                                                          | Perde                                                                                                                                                                                        |
| ---------------------------------- | ---------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **EFS para os três (recomendada)** | Os 7 dias valem mesmo com a tarefa recriada. A prova da #117 mostrou que o Floci mantém o dado | O Floci não apaga o volume Docker com o EFS (`EfsService.deleteFileSystem`, 2.7.0): cada `destroy` deixa volumes órfãos. O Prometheus não aceita EFS real, só o do Floci, que é volume local |
| EFS só no Tempo                    | Atende ao texto do pedido                                                                      | Logs e medidas continuam sumindo, e o volume órfão também existe                                                                                                                             |
| S3 do Floci para o Tempo           | O `destroy` apaga os dados                                                                     | Não provado, e põe carga no container do Floci                                                                                                                                               |
| Volume nomeado do ECS              | O mais simples                                                                                 | O Floci o ignora (prova da #117)                                                                                                                                                             |

As duas do EFS e a do S3 exigem uma linha em `envs/local/observability/providers.tf` (`efs` ou `s3` em `endpoints`), sem a qual o provider chamaria a AWS real. O pedido só libera esse env por variável nova, e por isso não a escrevi. No guia, a lacuna ficou com o título "Os dados da pilha local somem com a tarefa".

**Custo em disco**, por leitura:

- **Prometheus**: no máximo cerca de 1 GB, com folga curta durante a compactação. A 2 bytes por amostra, 1 GB em 7 dias comporta cerca de 827 amostras por segundo, ou 12 mil séries a cada 15 s.
- **Loki**: até 7 vezes o que ocupava com 24 h. A guarda de 93% do disco continua.
- **Tempo**: o prazo caiu de 14 para 7 dias, então o teto teórico cai à metade. **Ele não tem guarda de disco**: a documentação da 3.0.0 não oferece limite por tamanho.
- **Não medido**: o tamanho real de cada um e a memória do Loki com `max_chunk_age` de 14 dias (o teto do container é 256 MiB; com 48 h, ele ficou em 96 MiB).

## Lacuna 16: desenho do registro do navegador

**Hoje**: a tela de erro mostra só o `digest` (`apps/frontend/backoffice/src/app/error-screen.tsx:36`), o cliente HTTP descarta o `X-Request-Id` da resposta (`src/shared/api/http-client.ts:165`) e o `requestId` do corpo não é lido (`src/shared/api/problem.ts:67`).

**Parte 1, sem rota nova: o `requestId` à vista da pessoa.** O cliente lê o `X-Request-Id` de toda resposta com erro e o guarda no `ApiResult`. O `ErrorState` mostra "Código do atendimento: `<id>`", com botão de copiar, só em falha 5xx ou inesperada: a recusa de regra já tem texto próprio. O id é o do BFF, que acha a cadeia inteira no dashboard **Logs**.

**Parte 2: o relato do navegador ao BFF.**

| O quê                                                | Campos enviados                                                                             |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| Erro de tela (`error.tsx`, `global-error.tsx`)       | `kind=screen_error`, modelo da rota, nome do erro (`TypeError`), `digest`, versão do painel |
| Erro fora do React (`error` e `unhandledrejection`)  | `kind=script_error`, os mesmos                                                              |
| Pedido que não chegou ao BFF (`network` e `timeout`) | `kind=request_failed`, método, modelo da rota da API, motivo e duração                      |

- **Rota**: `POST /panel-api/v1/client-events`, própria do BFF como o canal de tempo real, com sessão, proteção de origem e resposta `204`. Fica no OpenAPI do BFF.
- **O que o BFF escreve**: a linha `client_event`, em `WARN`, com `kind`, rota, `requestId` e `workspaceId`, e a medida `ClientEvents` com `kind`. Um gráfico entra no dashboard **Tempo real e BFF**.
- **Limites**: corpo de até 4 KiB; até 10 eventos por envio; no navegador, o mesmo erro uma vez por minuto e 20 por aba; no BFF, um teto por sessão, e o que passa dele é contado, e não escrito.
- **Privacidade**: esquema fechado, com campo desconhecido recusado. Nunca vão a mensagem do erro, a pilha, o endereço com ids, a query, o texto de tela nem o valor de campo. A rota vai como modelo (`/quadro/[boardId]`).
- **Fora do alcance**: o erro na tela `/entrar`, que não tem sessão, e o painel que nem carregou o JavaScript.

| Decisão a tomar            | Opções                                                                                                                                                                                                                            | Recomendação                        |
| -------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- |
| Como o navegador registra  | (a) só a parte 1: barata, e o erro que a pessoa não relata continua invisível; (b) partes 1 e 2; (c) SDK de OpenTelemetry no navegador: trace desde o clique, com biblioteca nova no pacote e o Collector exposto por alguma rota | (b), com a parte 1 primeiro         |
| Pilha do erro              | (a) não enviar: seguro, e só diz que tela quebrou; (b) enviar arquivo e linha, sem mensagem: ajuda mais, e pede guardar os mapas de código de cada versão                                                                         | (a); a (b) depois, se fizer falta   |
| Teto por sessão no BFF     | (a) em memória, por processo: simples, e na Lambda cada instância conta o seu; (b) em tabela: exato, e o BFF hoje não guarda estado                                                                                               | (a)                                 |
| Lentidão e ação abandonada | (a) fora; (b) Web Vitals pela mesma rota                                                                                                                                                                                          | (a): sem quem acompanhe, vira ruído |

**O que pede de cada lado**: no painel, o cliente HTTP, o `ApiResult`, o `ErrorState`, as duas telas de erro e o módulo do relato, com os testes; no BFF, a rota, o contrato, a linha, a medida e os testes; na pilha, um gráfico. O e2e precisa simular a rota.

## Decisões

1. **3, onde pôr as medidas de mensagem.** Opções: (a) repetir em cada domínio; (b) um dashboard **Mensagens** para todos. **(b)**: a outbox e a idade da mensagem são o mesmo sinal em todo serviço, e os alertas precisam de um lugar.
2. **3, tamanho.** Opções: (a) JSON como está no arquivo; (b) sem espaços; (c) comprimido. **(b)**: a (a) passa do limite de 64 KiB do ECS, e a (c) dependeria de ferramentas da imagem que não pude conferir e esconderia o conteúdo dos testes.
3. **3, sinal da DLQ.** Opções: (a) contar nas linhas as entregas repetidas; (b) a profundidade, pelo CloudWatch do Floci. **(b)**: a (a) não sabe quando a fila foi esvaziada.
4. **3, uma regra por fila.** Opções: (a) uma regra com as dez filas; (b) dez regras. **(b)**: na (a), a fila sem dado faz a regra inteira virar "sem dado" (`pkg/expr/classic/classic.go:115`). Por extenso as dez não deixam folga no limite; a partida copia um modelo.
5. **3, falta de dado.** Opções: (a) alertar; (b) normal. **(b)**: a pilha sobe sem os serviços.
6. **12, onde guardar a recusa.** Opções: (a) no `ResponseWriter`; (b) no contexto do pedido. **(b)**: não se perde se um middleware embrulhar o `ResponseWriter`, e o `newRouter` fica igual.
7. **12, recusa do serviço.** Opções: (a) contar só as do BFF; (b) contar também as repassadas. **(b)**: `access`, `board`, `process` e `task` não têm a medida.
8. **17, como a retenção chega ao Tempo e ao Loki.** Opções: (a) modelo do Terraform; (b) expansão de variável do próprio processo. **(b)**: o arquivo continua YAML válido, como o do Collector, e o cache do `test` já o cobre.
9. **13, o nome do span.** Opções: (a) só relatar; (b) corrigir. **(b)**: o arquivo é do módulo, a mudança é uma condição, e sem ela o que o guia afirma sobre o SDK em Java não aconteceria.

## Documentação

- **Guia `observabilidade-de-recurso-novo.md`**: saíram as lacunas dos painéis e alertas e a da execução longa; a do `code` e a do SDK da AWS ficaram no que resta; entrou a dos dados que somem com a tarefa. A do navegador continua. O guia diz que os alarmes da CloudWatch não existem por decisão. As 354 citações `arquivo:linha` batem, conferidas por programa.
- **`observabilidade-local.md`**: retenção, dashboards e alertas. **ADRs** 0051, 0011 e 0014. **READMEs** do módulo, do BFF e do `activity-worker`.
- **Fora da minha lista, por acertar**: ADR 0052 (linha 23, dizer que o BFF também leva o `code`) e `docs/guides/desempenho-e-recursos.md:153` (só cita `Service` e diz que painéis esperam o ADR 0011).

## Notado e não mexido

- O cache do alvo `test` do env não cobre os dashboards nem os `.tftpl` (`envs/local/observability/project.json:23` lista só `config/*.yaml`): mudar só um JSON devolve o resultado antigo. Rode este `test` depois de mudar o `tftest` ou o `main.tf`, como agora.

## Desvios do pedido

- Três comandos usaram `cd`: dois para a própria raiz ou para a pasta temporária, e um para a pasta do módulo, só de leitura.
- Em `envs/local/observability`, além da variável, mudei o `validate-config.sh`: o Loki precisa da expansão de variável para ler o prazo, e o Tempo passou a ser conferido.
- Baixei para a pasta temporária fontes públicas do Grafana, do Tempo, do Loki, do Floci e do `otelaws`, só para leitura.

## Arquivos por lacuna e por projeto

- **3** (`infra-local-observability`): `M/config/grafana-dashboard-{board,tasks,integrations,access,realtime,messages}.json`, `M/config/grafana-alerts.yaml` e `M/config/grafana-queue-alert.yaml` (novos); `M/config/grafana-dashboard-runs.json`.
- **12** (`backoffice-bff`): `B/refusals.go` e `B/refusals_test.go` (novos), `B/router.go`, `B/runtime.go`, `B/relay_routes.go`, `B/main.go`, `internal/relay/relay.go`, `internal/relay/relay_test.go`.
- **Dimensão `Application`**: `B/metrics.go` e `B/metrics_test.go` (`backoffice-bff`); `metrics.go`, `connector_metrics_test.go` e `README.md` (`activity-worker`).
- **13** (`infra-local-observability`): `M/config/collector.yaml`, `M/scripts/test-redaction.sh`, `M/tests/fixtures/trace.json`.
- **17** (`infra-local-observability`): `M/config/loki.yaml`, `M/config/tempo.yaml`, e em `envs/local/observability` o `main.tf`, o `variables.tf` e o `scripts/validate-config.sh`.
- **3 e 17, separar por trecho**: `M/main.tf`, `M/variables.tf`, `M/tests/observability_stack.tftest.hcl` e `M/README.md`.
- **12 e dimensão**: `README.md` do `backoffice-bff`.
- **Documentação das quatro**: os dois guias e os ADRs 0051, 0011 e 0014. O guia de recurso novo também tem mudança do agente das lacunas Java.
