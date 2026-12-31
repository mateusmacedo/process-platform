# GH-285, passo 1.1: eventos, executor e recuperação (retorno)

Base lida: `main` em `d53da60bb`, 31/12/2026. O plano foi escrito sobre a `4dcfaefb8`; desde lá são 285 commits (`git log 4dcfaefb8..HEAD`). Só leitura: nenhum teste, build, `nx`, Gradle, Docker ou Floci rodou, nenhum arquivo de código mudou e nada mudou no GitHub. O que só se prova rodando está no fim.

Caminhos Java abreviados com `.../` ficam sob `src/main/java/dev/processplatform/` do projeto citado.

## O que mudou desde 29/12

| Mudança na `main`                                                                                                                                                                                  | Fonte                                                                                                                               | Passos afetados                                                                                                            |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| LangChain4j já é dependência: `packages/inference` (porta, determinístico, laço de ferramentas, custo, limites) e `packages/inference-langchain4j` (OpenAI e Anthropic, módulos puros 1.26.0)      | `gradle.properties:7`, `settings.gradle:106-129`, [ADR 0065](../../../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md) | 6.6, 8.2, 8.3. A entrada 14 do relatório GH-285 ("decidir na parte 8") e a parte 8 ("nenhum é dependência") ficaram velhas |
| O serviço `assistance` existe e é o vizinho mais próximo do `agent-worker`: fila SQS, consumidor, orçamento por espaço, disjuntor, segredos dos fornecedores, cliente de máquina, alertas e painel | `apps/backend/assistance/`, `infra/terraform/envs/local/data/main.tf:58` e `:411`                                                   | 6, 7, 8                                                                                                                    |
| Alerta de fila parada pela idade da mensagem mais antiga (variável `waiting_queues`), por ora só com as duas filas da assistência                                                                  | commit `787145d19` (30/12), `infra/terraform/modules/observability-stack/variables.tf:179-184`                                      | 6.9, 7, #329                                                                                                               |
| Espaço apagado passa a parar todo efeito: `workspace.deleted.v1` vai para `run`, `board`, `integration` e `assistance`                                                                             | commit `db176278e` (30/12), `infra/terraform/envs/local/data/main.tf:324`                                                           | 6 e 7. **O plano não diz que o executor precisa parar em espaço apagado** (ver Escolhas técnicas)                          |
| Teto da prova dos fornecedores decidido em US$ 20, com dois modelos (`claude-sonnet-5-6` e `gpt-6.2-sol`); Opus e Astra saíram                                                                     | GH-275, entrada 25 (29/12, 14:12)                                                                                                   | 8.1 e 8.4. O plano manda usar "o teto da #277" (linha 92); a lista de quatro modelos da parte 8 ficou velha                |
| As rotas de migração passaram a declarar `201`, `202`, `409`, `412`, `428` e `503`                                                                                                                 | commits `0234331ed`, `d8f52cd72` e `507550dac` (30/12)                                                                              | #348                                                                                                                       |
| Grupos com células em formulário mudaram linhas do `task`                                                                                                                                          | commit `a093a5870`                                                                                                                  | #329 (`DecisionFiles` passou da linha 103 para a 139)                                                                      |

O `event-bus`, os esquemas de `packages/contracts` (todos `.v1.json`, nenhum v2) e os tipos do gerador `service-java` seguem como o plano descreve.

**Sem registro no relatório:** o pedido cita "mantenedor, 31/12/2026, 11:04" (as chaves ficam para depois). A tabela do `GH-285-relatorio-de-decisoes.md` tem 11:03 (linha 17), 11:05 (linha 18) e 11:09 (linha 19), e não tem 11:04. Falta registrar (rule `decision-report`).

## O que cada passo encontra pronto

### Parte 5 (#290): autoria nos eventos

**Leitores do `actor` (primeira lista do passo 5.1):**

| Onde                                                                                                                                                      | O que faz hoje                                                                                                                                                                                             | Muda                                                                  |
| --------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| `apps/backend/run/worker/.../adapters/in/queue/InboxMessage.java:45,81,155-160`                                                                           | qualquer `actor` diferente de `system` vira pessoa                                                                                                                                                         | sim: três tipos                                                       |
| `.../TaskDecidedRoute.java` (mesma pasta)                                                                                                                 | só o tipo `task.decided.v1`; leva o autor à decisão                                                                                                                                                        | sim: ler v1 e v2                                                      |
| `run/core` e `run/worker`: `Actor`, `DeliverDecision.java:93-112`, `DecisionInput`, `adapters/in/engine/ActivityContexts.java:29`, `ProcessRun.java:1077` | a etapa decidida já vira `run.step-decided.v1` na linha do tempo, mas com o autor do motor (`system`): `DecisionInput` não leva autor. Só a recusa do motor (`RejectDecision`) usa o autor de quem decidiu | ver Decisão 1                                                         |
| `board/consumer`: `InboxMessage` (`actor` como texto; a decisão usa `Actor.system()`), `InboxCommands.TASK_DECIDED`                                       | não lê o agente como pessoa no caminho da decisão                                                                                                                                                          | ler v2; efeito igual                                                  |
| `board/core`: `FinishDelegatedCard`, `AutomationTrigger.java:22`                                                                                          | o gatilho `task.decided` só alcança a tarefa delegada a um cartão filho                                                                                                                                    | segue igual (entrada 3 do relatório)                                  |
| `integration` (`BusEvent`)                                                                                                                                | não lê `actor`                                                                                                                                                                                             | só o evento assinável novo                                            |
| `task/consumer/.../InboxMessage.java:43`                                                                                                                  | lê `actor` como texto                                                                                                                                                                                      | conferir os três tipos                                                |
| `packages/outbox` (`OutboxEvent`), `TimelineItem`, `TaskActivityItem`                                                                                     | gravam `actor` como texto                                                                                                                                                                                  | o tipo precisa ser gravado                                            |
| OpenAPI de `task`, `run` e `board` (`actor` como texto)                                                                                                   | o e2e confere cada resposta contra o contrato                                                                                                                                                              | campo novo opcional (`actorKind`)                                     |
| `shared/process/task-history.tsx:27-33`                                                                                                                   | todo `actor` que não é `''` nem `system` vira pessoa: o agente apareceria como pessoa                                                                                                                      | sim                                                                   |
| `app/(painel)/quadro/store/board-reading-views.ts:133-142` e `quadro/details/activity-list.tsx:25-28`                                                     | `system` é "regra"; o resto é nome de pessoa                                                                                                                                                               | sim. **A sessão jarvis trabalha em `quadro/details`: combinar antes** |
| `shared/process/task-activity-text.ts`, `shared/api/run-contract-readers.ts:313`, `shared/api/card-extras-contract.ts:148`                                | leitura e texto do autor                                                                                                                                                                                   | conferir                                                              |

As expressões só enxergam `iniciadaPor` (`packages/process-graph`, `ExecutionScope.java:15`), e não quem decidiu: mudar o autor não altera CEL.

**Contratos (5.2):**

- `task.decided.v1.json`: `actor` é texto, descrito como "o ID interno da pessoa no access" (linhas 45-49). A v2 é arquivo novo, com exemplos em `packages/contracts/examples/`.
- Webhook: `integration.webhook-event.v1.json` tem `additionalProperties: false` e `event` é um enum fechado (linhas 27-36). O evento novo toca quatro lugares: `WebhookEvent` (`integration/core/.../domain/model/`), `WebhookEventName` (REST, conferido contra o domínio por teste), o esquema e `shared/api/webhook-contract.ts:5,17` no painel.
- **Armadilha:** `WebhookEvent` casa o evento do barramento por `source + ".v" + version`, ou seja, a versão do webhook está presa à do barramento. `task.agent-decided.v1` vindo de `task.decided.v2` precisa de um campo separado para a versão do barramento.

**Infraestrutura (5.4):** regra nova por `detail-type` no mapa `message_destinations` (`data/main.tf`; hoje `task.decided.v1` vai para `run`, `board` e `integration`), com os testes de `modules/event-bus/tests/event_bus.tftest.hcl`.

**Observabilidade (5.7):** medidas por `MetricLines` e o elo pelo `MessageSpan` da `packages/outbox`; `WebhookEventNameTest` e os testes de cada consumidor são os vizinhos.

### Parte 6 (#291): executor

| Passo                         | Pronto na `main`                                                                                                | Modelo                                                                                                                                                               | Falta                                                                                                                                                                                                                                                                                                                                                                        |
| ----------------------------- | --------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 6.1 ADR                       | ADRs 0027, 0033 e 0065                                                                                          | adendos do 0033                                                                                                                                                      | adendos do 0027 e do 0033                                                                                                                                                                                                                                                                                                                                                    |
| 6.2 gerador                   | tipos `http`, `dynamodb-stream` e `worker` (`tools/serverless/src/generators/service-java/schema.json`)         | `apps/backend/assistance/consumer/serverless.yml`                                                                                                                    | o tipo de consumidor de fila sem API (entrada 12). Todos os consumidores Java, inclusive o da assistência (commit `95d46be05`), nasceram como `dynamodb-stream` e foram adaptados à mão; `docs/guides/servico-serverless.md:263` diz que `sqs` em Java não é gerado. Os layouts `stream` e `worker` exigem um serviço dono com `-core`; o executor precisa de núcleo próprio |
| 6.3 contratos                 | `packages/contracts` com o alvo `validate`                                                                      | mensagens `task.completion-requested.v1` e `task.dispatched.v1`                                                                                                      | pedido de trabalho e resposta                                                                                                                                                                                                                                                                                                                                                |
| 6.4 Terraform                 | `modules/sqs-queue` (fila, DLQ, `maxReceiveCount` 5, visibilidade 30 s, DLQ 14 dias)                            | `module "assistance_suggestions"` (`data/main.tf:411`): fila interna **sem** policy, o envio sai da role da função; `platform/identity.tf` para o cliente de máquina | a policy de fila do módulo só libera regras do EventBridge (`Allow` com `aws:SourceArn`); como garantir que só o executor escreve está na Decisão 4                                                                                                                                                                                                                          |
| 6.5 rota de leitura do `task` | —                                                                                                               | `apps/backend/process/.../adapters/in/rest/TokenClients.java` (pessoa ou máquina por escopo)                                                                         | o `task` aceita um único `client_id` (`apps/backend/task/src/main/resources/application.properties:48`): precisa do mesmo validador, e a rota de máquina não passa pela consulta de permissão de pessoa                                                                                                                                                                      |
| 6.6 núcleo e determinístico   | `TurnInference`, `ToolLoop`, `InferenceTool`, `DeterministicTurnInference`, `TurnInferenceContract` (14 testes) | `assistance/core` e `consumer/.../adapters/out/inference/TestConversations.java` (os roteiros são do serviço)                                                        | ver o bloco "A lib serve ao executor?"                                                                                                                                                                                                                                                                                                                                       |
| 6.7 resposta no `task`        | `InboxMessages.java` com os tipos do `task-consumer`; `packages/idempotency` (chave e recibo)                   | o caminho de `task.completion-requested.v1`                                                                                                                          | o comando de resposta, com a conferência de concessão, geração e revisão dos dados (parte 3)                                                                                                                                                                                                                                                                                 |
| 6.9 observabilidade           | `MetricLines`, `packages/tracing`, `grafana-dashboard-assistance.json`, `failure_queues` e `waiting_queues`     | `assistance/AGENTS.md` (sem pessoa, pedido nem espaço nas dimensões; sem texto de pessoa ou de modelo)                                                               | painel dos agentes, filas do executor                                                                                                                                                                                                                                                                                                                                        |
| 6.10 rótulo                   | —                                                                                                               | `.github/labeler.yml` e a tabela da rule `github-tracking`                                                                                                           | `area:agent-worker` não existe                                                                                                                                                                                                                                                                                                                                               |

**A lib serve ao executor?** Sim, sem mudança na porta, com duas ressalvas:

1. A porta não tem saída estruturada sem ferramenta: `OutputShape` só descreve a entrada de ferramenta. A triagem (finalidade e citação) sai por uma ferramenta de entrega, chamada pelo modelo.
2. O que embrulha a porta mora no consumidor da assistência: `CircuitBreakingTurnInference`, `ObservedTurnInference`, `SecretsManagerProviderKeys` e a escolha `deterministic` ou `providers` (`assistance/consumer/.../config/UseCases.java:76-105`). O orçamento mensal mora no `assistance-core` e na `assistance-persistence` (`MonthlySpend`, `SpendReservations`, `DynamoSpending`), ambos do escopo da assistência. Reusar pede mover para `packages/` (rule `reuse-before-build`), e não copiar.

**Riscos da parte 6 já nomeados no plano e conferidos:** memória padrão de 256 MB (`assistance/consumer/serverless.yml` usa o mesmo valor, com LangChain4j); citação literal é regra do núcleo do executor, a lib não a faz.

### Parte 7 (#292), sem o lado do `access`

- `HumanTask` já tem `block`/`release` (linhas 455-480, presos à pausa da execução), `rejectDecision` (481-520), `withdraw` (521), `close` (536), `supersededByMigration` (232) e `inherit` (211). O bloqueio por suspensão do agente é estado novo, não é o da pausa.
- Modelo para a trava que precisa valer na gravação: `DynamoTasks.unchanged` (`packages/task-persistence/.../DynamoTasks.java:176-188`), que regrava o registro lido com a condição da revisão, porque a role não tem `ConditionCheckItem`. Serve ao bloqueio por espaço e agente com geração crescente (proposta, seção 4).
- A migração já está prevista: o passo 3.3 da parte 3 impede que a concessão passe para a sucessora, e a parte 7 diz que ela nasce sem concessão. Não há lacuna aqui.
- Alerta de suspensão sem confirmação: `grafana-alerts.yaml` (regras) e `grafana-waiting-queue-alert.yaml` (fila parada).
- Publicação da confirmação pelo `access`: fora deste levantamento.

### Parte 8 (#293): o que dá para fazer sem as chaves

Os adaptadores são provados sem chave: `FakeProvider` sobe um servidor HTTP em `localhost` e `HttpTurnInferenceContract` (40 testes) exercita os dois fornecedores, além dos 14 do `TurnInferenceContract`.

| Passo                                               | Sem as chaves                                                                                                                                                                 |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 8.1 chaves, teto e amostra                          | **Bloqueado** nas chaves e na amostra, que são entrada do mantenedor. O teto é o da #277: US$ 20 (GH-275, entrada 25)                                                         |
| 8.2 ligar os adaptadores                            | Sim, o código e os testes. A compilação nativa não precisa de chave e fica a conferir. Os segredos `openai` e `anthropic` já existem no Terraform (`data/main.tf:58`), vazios |
| 8.3 mudanças na lib e contrato nos três adaptadores | Sim, com `FakeProvider`                                                                                                                                                       |
| 8.4 casos e roteiro da avaliação                    | Só os casos sintéticos e o roteiro, rodando no determinístico. A rodada com os fornecedores e a amostra revisada fica bloqueada                                               |
| 8.5 escolha dos modelos                             | **Bloqueado**                                                                                                                                                                 |
| 8.6 modo supervisionado e tela de revisão           | Sim, com o determinístico                                                                                                                                                     |
| 8.7 custo, limites e devolução em queda ou cota     | Sim, com determinístico e fornecedor de mentira; o valor do teto é configuração (ver Decisão 2)                                                                               |
| 8.8 observabilidade                                 | Sim                                                                                                                                                                           |
| 8.9 guia                                            | Sim; a retenção dos fornecedores segue como a parte 8 a registra                                                                                                              |
| 8.10 PR                                             | Sim, do que estiver pronto, sem fechar a #293                                                                                                                                 |

Critérios da #293 que continuam abertos, **sem mudar o texto deles**: roda com OpenAI e com Anthropic, relatório da avaliação por fornecedor e modelo, gasto dentro do teto. A #293 não fecha e a milestone 36 também não.

### Parte 9 (#294)

**Nada começa sem o aceite, por decisão já tomada.** Pela técnica, 9.2 (autonomia delimitada, desligada), 9.4 (reversão) e 9.5 (e2e de convivência) poderiam ser escritos e provados com o determinístico, sem chave e sem mudar critério de aceite. O que os segura é a regra do plano: a entrada 2 do relatório ("a parte 9 travada até o mantenedor aceitar a avaliação") e o risco da parte 9, linha 27 ("sem o aceite da avaliação, esta parte não começa"). Este retorno não propõe mudá-la.

**Consequência para o orquestrador:** com as chaves adiadas (31/12, 11:04), a #293 não fecha, a #294 não começa, e a milestone 36 e a #285 não fecham nesta rodada. O possível é entregar até a parte 7 e a parte sem chave da 8.

## Correções da milestone 38

Nenhum caso foi reproduzido rodando (restrição do pedido). "Confirmado na leitura" é o código de hoje.

### #329: evento, lote e gravação sem registro (antes da parte 6)

| Caso                                                               | Situação hoje               | Causa e ponto de mudança                                                                                                                                                                                                                                                                                                                                                       |
| ------------------------------------------------------------------ | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Destino do barramento sem fila de falhas nem política de repetição | **Confirmado**              | `infra/terraform/modules/event-bus/main.tf:34-41`: o alvo só tem regra, barramento, id e ARN. `grep dead_letter\|retry_policy` em `infra/terraform` não acha nada. Mudar no módulo (vale para toda regra, inclusive as futuras), incluir as DLQs em `failure_queues` e escrever o runbook de reenvio. A checagem que reprova destino sem DLQ cabe em `modules/event-bus/tests` |
| Falha de lote de migração engolida                                 | **Confirmado**              | `ReconcileMigrations.java:92` (`recoverWithItem(Boolean.FALSE)`) e `:130` (`Outcome.FAILED`), sem log nem medida (`run/core/.../application/service/`)                                                                                                                                                                                                                         |
| Falha ao liberar arquivo ignorada                                  | **Confirmado**, linha mudou | `DecisionFiles.java:138-140` (`releaseQuietly`, `recoverWithNull`), antes na 103                                                                                                                                                                                                                                                                                               |
| Repetição por conflito sem registro                                | **Confirmado**              | `RunWrites.java:29-31`. Modelo pronto no vizinho: `TaskWrites.retrying` com `WriteDisputes` (`task/core`)                                                                                                                                                                                                                                                                      |
| Idade da mensagem só medida no consumo                             | **Em parte resolvido**      | `MessageAge` nasce no consumidor; o alerta por `ApproximateAgeOfOldestMessage` já existe (`787145d19`), mas `waiting_queues` só tem `assistance-suggestions` e `assistance-inbox`. Falta incluir as demais filas                                                                                                                                                               |
| Varredura dos outros `recoverWith...`                              | Não revisada caso a caso    | São 127 ocorrências de `recoverWith` no `main` de `apps/backend` e `packages`; muitas são tradução legítima. Candidatos a olhar primeiro: `ReconcileCapacityWaits.java:138`, `Leftovers.java:38`, `CheckTaskField.java:154`, `TemporalStartTimers.java:81`                                                                                                                     |

**Encaixe: certo.** A parte 6 cria filas e a 5.4 cria regras antes. Como a correção entra no módulo, ela cobre as regras da parte 5 sem precisar ser antecipada.

### #348: análise da migração (antes da parte 7)

| Caso                                                             | Situação hoje                           | Causa e ponto de mudança                                                                                                                                                                                                                        |
| ---------------------------------------------------------------- | --------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Análise não acusa marco sem coluna                               | **Confirmado**                          | a recusa só existe na troca: `SwapCardRun.java:127` (`MILESTONES_UNMAPPED`, `board/core`); `MigrationBlock` não tem motivo que dependa do quadro. A análise do `run` precisa ler o vínculo no `board` (leitura síncrona, ADR 0024)              |
| Tarefas afetadas não aparecem                                    | **Confirmado**                          | `AnalysisResponse` e `EntryResponse` (`run/.../adapters/in/rest/MigrationBodies.java:50-70`) têm `runId`, `verdict`, `reasons`, `cardId` e `stepRef`, sem tarefas                                                                               |
| 8 rotas declaram só `200/400/401/403`                            | **Corrigido em 30/12**, sobra uma parte | os commits `0234331ed` e `507550dac` declararam os sucessos e os erros `409/412/428`. Nenhuma rota de migração declara `404`, e o `ErrorMapper` do `run` devolve `404` para `NOT_FOUND`. Falta também a checagem que compara contrato e serviço |
| Quatro textos "continuam na versão em que começaram"             | **Confirmado**                          | `quadro/bindings/process-bindings-field.tsx:127`, `bindings-list.tsx:53` e `:57`, `binding-removal.tsx:56` (e o comentário em `shared/api/binding-api.ts:64`)                                                                                   |
| Defeito da análise fechado sem diagnóstico                       | **Não conferido**                       | a issue não cita o arquivo de origem. Busca por `diagn` em `11-*.md`, em `GH-313-levantamento/` e na issue mãe #318 não achou qual é. Precisa ser identificado antes de abrir a branch                                                          |
| Cancelar a execução nova não desfaz a antiga                     | **Confirmado como limite documentado**  | ADR 0049, linha 36, limite (a): a compensação só existe na memória do workflow. Ver Decisão 3                                                                                                                                                   |
| Recusa de espera por vaga, execução filha e subprocesso embutido | **Confirmado**                          | `run/core/.../domain/model/MigrationBlock.java`: `MILESTONE_OR_CAPACITY_WAIT`, `RUN_IS_CHILD`, `CHILD_RUN_IN_PROGRESS`, `INSIDE_BLOCK`                                                                                                          |
| Comparação já aberta nas versões escolhidas                      | Não conferido                           |                                                                                                                                                                                                                                                 |

**Encaixe: certo.** O roteiro 7.6 repete os pedidos com migração. A herança da posse do agente já está coberta pela 3.3.

### #344: hierarquia (antes da parte 9)

| Caso                                            | Situação hoje                         | Causa e ponto de mudança                                                                                                                                                                                                                                                                                           |
| ----------------------------------------------- | ------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Progresso do pai conta só os filhos diretos     | **Confirmado, com outra causa**       | o painel já soma os descendentes (`aggregateProgress`, `quadro/model/completion.ts:103`), mas `quadro/model/card-lookups.ts:46-57` sobrescreve pelo contador do serviço (`ChildCounts`, por coluna, dos filhos diretos). A mudança é a contagem de descendentes no `board` (`Card.children`, `CardMove.countedBy`) |
| Conclusão sobe um nível só                      | **Confirmado; é decisão documentada** | ADR 0047, linha 73, e `RunAutomations.java:254` (`SELF_TRIGGERED`). A issue pede uma regra que suba tudo: o ADR muda na mesma entrega, e automações já instaladas passam a subir a cadeia                                                                                                                          |
| Automação leva cartão com etapa delegada aberta | **Confirmado na leitura**             | `AutomationActions.java:200-201` monta `CardMoving.Request` sem a tarefa; `CardMoving.java:166` só confere quando ela vem; só `MoveCard.java:127-132` a lê. `ApplyMilestone.java:336` e `CapacityAdmission.java:219` também passam sem ela. Corrigir dentro do `CardMoving` cobre os caminhos de uma vez           |
| "O cenário original volta ao teste do painel"   | **Localizado**                        | o commit `57905e736` (06/12) removeu de `quadro/kanban-hierarchy.spec.tsx` o teste "conta no pai os filhos, os netos e assim por diante, no card e no painel", e ele não existe hoje em nenhum `*.spec.tsx` do quadro                                                                                              |

**Encaixe: certo.** A parte 9 confere vínculos, automações e webhooks (9.3) e testa a convivência (9.5). As partes 5 a 8 não dependem da correção: a decisão do agente no cartão filho passa pelo `FinishDelegatedCard`, depois de decidida.

## Contradições

1. **Autorização de envio da justificativa.** O plano a pede só "antes da parte 9" (`GH-285-agentes-operadores.md:93`, passo 9.1), mas os passos 8.4 (avaliação contra a amostra revisada) e 8.6 (modo supervisionado) já enviam justificativa a fornecedor. Ver Decisão 4.
2. **Política da fila de resposta x ADR 0009.** O passo 6.4 pede policy de fila "só aceitando o executor"; o ADR 0009 (linha 69) diz que a permissão em recurso compartilhado de L2 fica na role do serviço, e não em resource policy de L2. A fila é de dois serviços, logo de L2 (Terraform), e a role do executor é de L4 (Serverless). Ver Decisão 4.
3. **Recusa de quem não é o executor x Floci.** A #291 pede recusar, com teste, a mensagem que não veio do executor, e o plano manda conferir a política de fila por role no Floci. O Floci não aplica IAM por padrão (`infra/local/README.md:149`), e `infra/terraform/README.md:115` registra que a recusa nunca foi provada.
4. **#290 x código:** a issue e o passo 5.5 falam do agente como autor no histórico da execução, mas a linha de etapa decidida sai com o autor do motor (nem pessoa, nem agente), e `shared/process/process-timeline.tsx` não mostra autor. Ver Decisão 1.
5. **Parte 8 e entrada 14 x `main`:** "LangChain4j não é dependência" e "decidir o empacotamento na parte 8" estão resolvidos pela operação assistida (módulos puros 1.26.0, ADR 0065).
6. **#344 x código:** o ponto citado (`completion.ts:17`) não é a causa; o contador do serviço sobrescreve a soma que já existe.
7. **#348 x código:** as rotas já declaram os sucessos desde 30/12.
8. **Proposta x decisão:** a proposta (linha 110) propõe consumidor em Go; a decisão de 29/12 11:22 (executor em Java) a supera. Sem pergunta.
9. **Relatório GH-285** sem a decisão de 31/12 11:04 sobre as chaves.

## Decisões do mantenedor

### Decisão 1. Quem aparece como autor no histórico da execução

A linha do tempo já tem `run.step-decided.v1` por etapa decidida, mas o autor é o motor: o nome de quem decidiu não chega lá (`ProcessRun.java:1077`, `DecisionInput` sem autor), e o painel não mostra autor nenhum nessa tela.

- **A. Mostrar quem decidiu toda etapa, pessoa ou agente.** Ganha: o histórico diz quem decidiu cada uma, sem tratamento diferente. Perde: passa a aparecer nome de pessoa no histórico da execução, mais do que a #290 pede.
- **B. Mostrar só quando foi o agente.** Ganha: as decisões de pessoas aparecem como hoje. Perde: histórico assimétrico; quem lê não sabe quem decidiu as demais etapas.
- **C. Não mexer no `run`; o agente aparece só na tarefa e no cartão.** Ganha: menos código, sem tocar o workflow. Perde: contraria o escopo da #290 e o passo 5.5.

**Recomendada: A.** O leitor sabe quem decidiu sem exceção. Fonte: #290, escopo; `run/core/.../ProcessRun.java:1077` e `DeliverDecision.java:93-112`. **Primeiro passo bloqueado: 5.3** (leitor do `run`). O mecanismo é escolha técnica (item 12).

### Decisão 2. Teto mensal dos agentes por espaço

A assistência tem US$ 10 por espaço por mês (GH-275, entrada 65). O passo 8.7 pede "custo e limites por espaço" para o agente e não diz se o teto é o mesmo.

- **A. Teto próprio do agente, com contador próprio.** Ganha: a triagem não para as sugestões do painel, nem o contrário; cada serviço é dono do seu dado. Perde: o gasto máximo do espaço é a soma dos dois.
- **B. Um teto só para os dois.** Ganha: um número para controlar. Perde: os serviços passam a dividir um contador (acoplamento novo entre `agent-worker` e `assistance`) e o uso de um para o outro.
- **C. Sem teto por espaço, só o do ambiente.** Ganha: menos código. Perde: contraria o passo 8.7.

**Recomendada: A, com US$ 10** (o mesmo da assistência, até haver medida da triagem). Fonte: parte 8, passo 8.7; GH-275, entrada 65. **Primeiro passo bloqueado: 8.7** (se a escolha for B, o desenho da 6.4 muda). Não bloqueia o começo.

### Decisão 3. Cancelar a execução migrada e o que a antiga já fez (#348)

A #348 pede "regra para desfazer o que a execução antiga fez"; o ADR 0049 assume como limite que a compensação não migra.

- **A. Manter o limite e avisar antes de confirmar:** a análise lista as etapas concluídas com compensação que o cancelamento não desfará, e o histórico registra. Ganha: sem mudar o motor; a pessoa decide sabendo. Perde: o cancelamento continua sem desfazer.
- **B. Gravar a compensação fora do workflow e levá-la para a execução nova.** Ganha: cancelar desfaz tudo. Perde: muda o workflow e o que ele persiste, com compatibilidade de histórico; é bem maior do que o resto da correção (esforço não estimado).
- **C. Recusar a migração de execução com compensação pendente.** Ganha: nada fica sem desfazer. Perde: reduz o que se pode migrar, contra o objetivo da #348.

As issues de compensação abertas (#168, #197 e #222, da milestone de BPMN) não citam migração: a opção B não tem outro dono.

**Recomendada: A.** Entrega o que a pessoa precisa antes de uma ação sem volta sem mexer na arquitetura do motor. Fonte: #348, escopo; `docs/adr/0049-*.md:36`. **Primeiro passo bloqueado: o plano da #348** (antes da parte 7).

### Decisão 4. Como garantir que só o executor escreve na fila de resposta

O passo 6.4 pede policy de fila; o ADR 0009 (linha 69) manda a permissão ficar na role do serviço.

- **A. Seguir o ADR 0009:** a permissão `sqs:SendMessage` fica só na role do executor, sem policy na fila, e o `task-consumer` recusa resposta sem a concessão, a geração e a revisão vigentes. Ganha: segue a convenção e o precedente das filas da assistência (`data/main.tf:409-411`). Perde: a recusa de um remetente indevido depende de nenhuma outra role ter a permissão e da conferência no consumidor; quem tivesse a permissão e uma concessão válida passaria.
- **B. Exceção ao ADR 0009:** policy na fila com `Deny` para quem não é a role do executor, por nome determinístico. Ganha: a AWS recusa o remetente indevido. Perde: a camada L2 passa a depender do nome de uma role de L4, pede adendo ao ADR, e a recusa não se prova no Floci.

**Recomendada: A.** A concessão já é a autorização de cada resposta, e a convenção fica inteira. Fonte: `docs/adr/0009-camadas-e-ordem-de-implantacao.md:69`; parte 6, passo 6.4; #291, critério da mensagem que não veio do executor. **Primeiro passo bloqueado: 6.4.**

### Decisão 5. Quando vem a autorização de enviar a justificativa aos fornecedores

- **A. Junto das chaves, no passo 8.1;** até lá, só caso sintético. Ganha: nenhum texto sai sem autorização. Perde: a decisão precisa sair antes.
- **B. Só no 9.1, como está;** a parte 8 usa fornecedor real apenas com texto sintético, inclusive a amostra revisada. Ganha: o plano não muda de ordem. Perde: a avaliação não usa justificativa real, e o supervisionado não opera com dado de verdade.
- **C. Tratar a entrega das chaves e da amostra como autorização.** Ganha: um passo a menos. Perde: consentimento implícito para dado que sai da plataforma, com retenção de até 30 dias no fornecedor (parte 8, "Retenção").

**Recomendada: A.** Fonte: `GH-285-agentes-operadores.md:92-93`; parte 8, passos 8.4 e 8.6; parte 9, passo 9.1. **Primeiro passo bloqueado: 8.4.** Não bloqueia o começo.

## Escolhas técnicas

Seguem convenção ou decisão já tomada; não voltam como pergunta.

1. **Tipo de consumidor de fila no gerador** (entrada 12), tendo `assistance/consumer` como modelo, e núcleo próprio para o `agent-worker`.
2. **Executor para em espaço apagado**, como os demais serviços desde `db176278e`: confere o estado do espaço (`packages/machine-client`, `WorkspaceStatusClient`) antes de chamar o fornecedor, ou assina `workspace.deleted.v1`. Precisa entrar no passo 6.6 com teste.
3. **Triagem por uma ferramenta de entrega** sobre a porta atual, sem mudar a porta.
4. **Mover para `packages/`** o disjuntor, a observação do turno, a leitura das chaves e o orçamento quando o executor precisar deles. Como toca o `assistance`, entra em commit próprio.
5. **Mesmos segredos dos fornecedores** ("as mesmas contas e chaves da #277"), com a role do executor lendo os dois ARNs já publicados no SSM.
6. **Prova da fila de resposta** (vale nas duas opções da Decisão 4): teste do consumidor para cada recusa e teste do Terraform para a permissão; o relato diz que a recusa pela AWS não foi provada. Não ligar `FLOCI_SERVICES_IAM_ENFORCEMENT_ENABLED`, que mudaria o ambiente inteiro (documentação do Floci: desligado por padrão).
7. **Autor no contrato e nas APIs:** campo de tipo opcional ao lado do `actor` (ADR 0031), v2 só na decisão (entrada 9), nome do agente tirado do catálogo de perfis (entrada 7).
8. **Webhook:** versão do barramento separada da versão do evento em `WebhookEvent`.
9. **`board` com a decisão v2:** mesmo efeito da v1 no cartão filho e nas automações (entrada 3).
10. **Ordem da parte 5:** leitores e regras do barramento num PR, produtor no seguinte.
11. **#344:** a barreira da etapa delegada dentro do `CardMoving`; **#329:** DLQ e repetição no módulo `event-bus`.
12. **Autor na etapa decidida** (conforme a Decisão 1): preencher o autor da linha `run.step-decided.v1` que já existe, levando-o como campo opcional pela entrega da decisão ao workflow; se a compatibilidade do histórico do Temporal não permitir, gravar no `DeliverDecision`, no aceite.

## Riscos

- **Produtor antes do leitor** (5.8): o `run` de hoje leria o agente como pessoa.
- **Agente como pessoa no painel:** `task-history.tsx` faz isso por padrão; o teste precisa cobrir os quatro lugares de histórico.
- **Sessão jarvis** em `quadro/details` e `processos/description`: a parte 5 toca `quadro/details/activity-list.tsx` e a #348 toca `quadro/bindings`.
- **Transação da #344:** contar descendentes no serviço alarga a transação do movimento (limite de itens do DynamoDB) em hierarquias fundas; desenhar antes.
- **Partes 8 e 9 sem chaves:** código na `main` que só o determinístico exercitou pode precisar de ajuste na primeira rodada real.
- **#348 tem 13 pontos** e junta migração de três casos novos, análise, tarefas afetadas e contrato; é candidata a sair em mais de um PR.
- **Parte 7 depende da confirmação do `access`**, fora deste levantamento.
- **Teto de US$ 20:** a entrada 25 estima US$ 9 por rodada da #277 e diz que duas cabem. A avaliação da triagem sai do mesmo teto e pode pedir novo aval quando a hora chegar (o teto não é ultrapassado sem ele).
- **Workflow:** levar o autor pela entrega da decisão mexe no que o workflow recebe; a compatibilidade com execuções em andamento não foi conferida.

## A conferir rodando

1. Reproduzir os casos da #329, da #348 e da #344 com teste que falha antes (critério das três).
2. O Floci aceita `dead_letter_config` e `retry_policy` no alvo do EventBridge e entrega na DLQ?
3. O Floci aceita a policy com `Deny` na fila, e o que ele manda em `SenderId`?
4. Saída para a internet de dentro da função no Floci (para OpenAI e Anthropic).
5. Compilação nativa do `agent-worker` com LangChain4j 1.26.0 e o Jackson do Quarkus.
6. Se 256 MB bastam, e o tempo e o custo de uma triagem real.
7. As respostas novas dos OpenAPI de `task`, `run` e `board` contra o e2e.
8. O `404` das rotas de migração no serviço de pé.
