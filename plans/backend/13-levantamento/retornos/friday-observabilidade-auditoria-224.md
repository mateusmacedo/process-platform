# Auditoria de observabilidade do pacote do PR #227 (GH-224 e GH-225)

Base comparada: `8adf06af9..HEAD` (`HEAD` = `7044c9394`). Régua: `docs/guides/observabilidade-de-recurso-novo.md` e a rule `.agents/rules/observability-delivery.md`. Vizinhos: `assignments` (`AssignTask`) e `claims` (`ClaimTask`, `ReleaseTask`). Nada foi executado: nem teste, nem build, nem a pilha local. As linhas citadas são as da worktree depois da correção.

## Resultado

1. **Rota, comando, BFF e tela da prioridade: em paridade com os vizinhos.** Nenhum log, medida ou atributo de trace que `assignments` e `claims` tenham falta em `priority`.
2. **Faltava uma parte, no fato da migração, e foi escrita.** O pacote fez a tarefa nova herdar a prioridade e passou a gravar o `task.inherited.v1` também quando só a prioridade muda. Esse fato não dizia a prioridade herdada, e o painel o mostrava como "Registro da tarefa".
3. **F1 da parte 15 (raia): sem sinal a escrever.** É só desenho no navegador: não faz pedido, não grava fato e não trata erro.
4. **Três lacunas da base atingem o comando novo e os vizinhos por igual** e precisam do mantenedor: o motivo da recusa fora do log, o `taskId` fora do log e a repetição invisível.

## O que a base já cobria

Caminhos: `TASK` = `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest`; `LIB` = `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`; `BFF` = `apps/backend/backoffice-bff/cmd/backoffice-bff`; `CORE` = `apps/backend/task/core/src/main/java/dev/processplatform/task/core`.

| Mudança do pacote                           | Sinal que vem sozinho                                                                                                             | Fonte                                                                                                                                                                                                                                              |
| ------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `PUT .../tasks/{taskId}/priority` no `task` | `request_completed` com método, modelo da rota, status e duração                                                                  | `packages/rest-errors/src/main/resources/META-INF/microprofile-config.properties:6` (`quarkus.http.access-log.pattern=request_completed method=%m route=%{d,route} status=%s durationMs=%D`)                                                       |
|                                             | `workspaceId` e `operationId` no `mdc`; a rota nova usa o nome `{workspaceId}`                                                    | `TASK/RequestCapture.java:30` (`LogContext.fill(LogContext.ofRoute(`) e `TASK/TaskPriorityResource.java:38` (`@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/priority")`)                                                                      |
|                                             | Erro inesperado, uma vez, em `ERROR`                                                                                              | `packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java:45` (`LOG.errorf(failure, "request_failed requestId=%s", requestId);`)                                                                                  |
|                                             | Span com o modelo da rota; volume, 4xx, 5xx e p95                                                                                 | Extensão do OpenTelemetry e conector do Collector (`collector.yaml:171`, `- name: http.route`). O painel **Serviço** agrupa pelo rótulo, sem lista fixa de rotas (`grafana-dashboard-service.json:61`, `sum by (http_request_method, http_route)`) |
| Caso de uso `ChangeTaskPriority`            | Nada no núcleo, como nos vizinhos: nenhum `core` tem logger (busca por `Logger` em `apps/backend/*/core/src/main`: zero arquivos) | `CORE/application/service/ChangeTaskPriority.java:45-59` tem a mesma forma de `AssignTask.java:56-71`                                                                                                                                              |
| Fato `task.prioritized.v1`                  | Outbox e histórico na mesma transação, registro de mudanças (tempo real), correlação e `traceparent`                              | `LIB/CommandRecords.java:215` (`OutboxItem.of(workspace, facts.get(position),`) e `:221` (`TaskActivityItem.of(workspace, written.task(), facts.get(position),`)                                                                                   |
| Rota no BFF                                 | `request_completed` com `workspaceId`, span, repasse do `X-Request-Id` e `task_relay_failed`                                      | `BFF/task_routes.go:24` (`"PUT /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/priority",`) e `:43` (`logEvent: "task_relay_failed",`)                                                                                                       |
| Ação "Alterar prioridade"                   | O pedido, a partir do BFF                                                                                                         | `BFF/router.go:78`                                                                                                                                                                                                                                 |

O que o pacote já tinha escrito, e estava certo:

- o tipo e o corpo do fato (`LIB/EventBodies.java`, `case TaskPrioritized`), com teste;
- o texto do fato no histórico, com a prioridade nova ("Prioridade alterada para 0 (a mais alta)");
- a recusa do serviço dentro da janela (`use-prioritization.ts:50`, ``setProblem(`${task.stepName}: ${taskErrorMessage(result.error)}`);``), com teste (`task-inbox-priority.spec.tsx:119`);
- nenhum `code` de erro novo: os que a rota devolve já têm texto em `task-errors.ts`.

`activityState` e `actualOwner` são derivados do estado e de quem assumiu a tarefa. As mudanças deles são os fatos que já existem (`task.decided.v1`, `task.claimed.v1` e os outros).

## O que faltava

**A prioridade herdada na migração mudava sem o registro dizer o valor.**

- `CORE/domain/model/HumanTask.java:216` (`&& priority.equals(predecessor.priority)) {`), do pacote, faz o fato ser gravado mesmo quando só a prioridade difere.
- O fato levava o responsável herdado, mas não a prioridade: `new TaskInherited(occurrence(by), predecessor.id.value(), predecessor.assignee.key())`. O vizinho mais próximo é o responsável: tem fato próprio de troca (`TaskAssigned`) e também vai no corpo do `TaskInherited`.
- A mensagem que causa a herança não deixa linha de log: `InboxMessages.java:107-112` (`case RUN_MIGRATED -> supersedeMigratedTasks`) termina em `.replaceWithVoid()`. O fato é o único registro.
- O painel não tinha texto para `task.inherited.v1` e caía em `UNKNOWN_TYPE_TEXT` ("Registro da tarefa"). O mapa pede o texto de cada fato (seção "Fato de domínio novo"). A falta do texto é anterior ao pacote; a falta do valor é do pacote.

**O teste que lista o nome de cada fato não tinha os dois últimos.** `TaskValuesTest.eachFactNamesTheTypeOfItsEnvelope` parava em `TaskExpired`.

## O que foi escrito

| Arquivo                                                                                          | Mudança                                                                                    |
| ------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/TaskFact.java`  | `TaskInherited` ganha `int priority`                                                       |
| `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/HumanTask.java` | `inherit` passa `predecessor.priority.value()` ao fato                                     |
| `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/EventBodies.java`  | O corpo de `task.inherited.v1` leva `priority`                                             |
| `apps/frontend/backoffice/src/shared/process/task-activity-text.ts`                              | Texto "Tarefa herdada da execução migrada", com ", com prioridade N" quando o corpo a traz |
| `apps/backend/task/README.md`                                                                    | A frase da herança diz que o valor vai no fato `task.inherited.v1`                         |

Testes:

| Arquivo                        | Mudança                                                                         |
| ------------------------------ | ------------------------------------------------------------------------------- |
| `HumanTaskAttributesTest.java` | `theMigratedTaskInheritsThePriority` confere o valor no fato                    |
| `TaskValuesTest.java`          | A lista dos nomes ganha `task.inherited.v1` e `task.prioritized.v1`             |
| `EventBodiesTest.java`         | Teste novo `writesWhatTheTaskInheritsFromTheOldOne`; esse corpo não tinha teste |
| `TaskHistoryRecordsTest.java`  | Só o argumento novo do construtor                                               |
| `task-activity-text.spec.ts`   | Caso com a prioridade e caso sem ela (o registro gravado antes)                 |

`docs/guides/observabilidade-local.md`, os READMEs do BFF e da `task-persistence` e os painéis ficaram como estavam: nenhum enumera comando ou fato de tarefa. Não há alarme versionado (busca por `aws_cloudwatch_metric_alarm` e `alert` em `infra`: nada).

## Decisões

### 1. O valor herdado vai no corpo do fato

- **Opções**: (a) pôr `priority` no `TaskInherited`: o histórico explica por que a tarefa nova não está na prioridade padrão, ao custo de um campo novo num fato que já existe; (b) só dar texto ao fato no painel: menor, mas o valor herdado continua sem registro; (c) não mexer.
- **Escolhida**: (a), com o texto.
- **Por quê**: é o único caminho em que a prioridade muda sem o registro dizer para quanto, e o responsável já segue esse padrão. O tipo não tem esquema em `packages/contracts/schemas`, então fica dentro do serviço (`packages/outbox/.../Messages.java`, `published`), e nenhum outro código o lê (busca por `task.inherited` e `TaskInherited`).
- **Atenção**: muda a escolha 9 do agente da fatia ("O fato `task.inherited.v1` não muda", em `plans/backend/13-levantamento/retornos/friday-224-task.md:61`). Precisa entrar no relatório de decisões da entrega, que está fora da minha lista.

### 2. O registro antigo mostra só o texto, sem prioridade

- **Opções**: (a) sem o campo, mostrar só "Tarefa herdada da execução migrada"; (b) supor a prioridade padrão.
- **Escolhida**: (a). O registro antigo não diz o valor, e o painel não o inventa.

### 3. Sem medida nova para o comando

- **Opções**: (a) nenhuma; (b) contar trocas de prioridade e recusas por código; (c) pôr `priority` como propriedade da `HumanWaitTime`.
- **Escolhida**: (a).
- **Por quê**: a troca não fecha um intervalo, que é o critério do mapa; volume, 4xx e 5xx da rota já saem do trace; e nenhum vizinho tem medida própria. A única medida do serviço é a `HumanWaitTime` (`DynamoTasks.java:169`), e ela não leva responsável, dono nem prazo. A (c) ajudaria a responder se a tarefa urgente é decidida antes, mas seria sinal novo sem quem o tenha pedido.

### 4. Sem linha de log própria para a recusa

- **Opções**: (a) seguir os vizinhos, sem linha; (b) logar a recusa só na rota nova.
- **Escolhida**: (a), e o ponto vai ao mantenedor (abaixo).
- **Por quê**: a skill de erros manda não logar, e só esta rota ficaria diferente das outras do serviço.

### 5. Sem teste de `request_completed` ou de span por rota

- **Opções**: (a) manter os testes genéricos do serviço; (b) repetir para a rota nova.
- **Escolhida**: (a). O comportamento é da lib, e `assignments` e `claims` não têm teste próprio (`RequestCorrelationTest.java:72` e `TracingTest.java:64` do `task` cobrem o mecanismo).

## Precisam do mantenedor

### A. O motivo da recusa não aparece no log (contradição entre fontes)

- A rule nova proíbe "descartar em silêncio o que o código recusa, ignora ou repete" (`observability-delivery.md:12`). A skill diz "`domain`: erro esperado, sem log" (`skill-error-handling/SKILL.md:104`). É a lacuna 12 do mapa.
- **Efeito**: a troca de prioridade recusada aparece como `409` na rota, sem dizer se a tarefa fechou, venceu ou foi superada.
- **Recomendada**: pôr o `code` na própria `request_completed`, na lib `rest-errors`, para todas as APIs Java de uma vez, sem linha nova. Pontos: `ErrorReplies.java:19` e `:25` guardam o `code` no pedido, como o `RequestRoutes.java:29` faz com a rota, e o padrão de `microprofile-config.properties:6` ganha o campo.
- **Cuidados**: o Collector corta o valor de `code=` que não seja só minúsculas e sublinhado (`collector.yaml:143`), então o marcador de "sem erro" sairia como `[redacted]`; outro nome de campo evita isso. O teste que confere a linha inteira muda (`RequestCorrelationTest.java:77` do `task`, o único que a busca por `request_completed method` achou nos serviços e na lib). Não conferi como o Quarkus escreve o campo ausente.

### B. O log não diz de qual tarefa é o pedido

- `taskId` não está nas chaves do Java (`packages/outbox/.../LogContext.java:37` e `:89`) nem nas do BFF (`BFF/router.go:87`), e o teste `BFF/router_test.go:183` fixa que a rota de tarefa leva só o `workspaceId`. É a lacuna 18 do mapa.
- **Efeito**: no sucesso, o fato liga pedido e tarefa pelo `correlationId`; na recusa, nada diz qual era a tarefa.
- **Recomendada**: acrescentar `taskId` às duas listas e às chaves seguras do BFF (`BFF/runtime.go:58`). Vale para todas as rotas de tarefa.

### C. Repetição e pedido sem efeito são invisíveis

- A gravação que perde a disputa tenta de novo até 3 vezes sem registro (`CORE/application/service/TaskWrites.java:30-33`). O mesmo desenho está no `board` (`WriteAttempts.java:34`) e no `run` (`RunWrites.java:31`). **Esta não está nas lacunas do mapa.**
- A resposta que sai do recibo (`TASK/Commands.java:76`) e a prioridade que já era a mesma (`HumanTask.prioritize`) respondem `200` sem fato, iguais a um sucesso no log.
- **Recomendada**: uma medida de conflito de gravação nas libs de persistência, onde a disputa é reconhecida (`LIB/CommandRecords.java`, `disputedOr`), porque o núcleo não loga e o evento pode ser frequente. O nome novo entra no `MetricLines`, da lib `outbox`. Para a repetição e o pedido sem efeito, aceitar o `200`.

A, B e C mudam libs comuns e todos os serviços: recomendo uma issue própria, e não este PR.

## Não testado

- Nenhum teste, compilação, formatação ou lint foi executado.
- O Spotless pode quebrar de outro jeito a linha do `record TaskInherited`: rode o `spotlessApply`.

## Não conferido

- Nenhum sinal foi visto na pilha local, que está parada. Falta conferir, no fim da entrega, a linha, o trace e a rota no dashboard **Serviço**, e o histórico de uma tarefa migrada.
- O `traceparent` no item gravado por esta rota: o mecanismo é o da lib `outbox`, sem teste específico da rota.

## Comandos de validação para a sessão

Um por vez, pela trava e pelo `heavy-run` nos pesados:

```bash
./gradlew --no-daemon :task-core:spotlessApply :task-persistence:spotlessApply
./gradlew --no-daemon :task-core:testClasses :task-persistence:testClasses :task:testClasses :task-consumer:testClasses
./gradlew --no-daemon :task-core:test --tests '*HumanTaskAttributesTest' --tests '*TaskValuesTest' --tests '*SupersedeMigratedTasksTest'
./gradlew --no-daemon :task-persistence:test --tests '*EventBodiesTest' --tests '*TaskHistoryRecordsTest'
pnpm nx test backoffice -- src/shared/process/task-activity-text.spec.ts
pnpm format:check
```

O painel não tem alvo `typecheck`: a checagem de tipos dele é a do `next build`, na esteira. O OpenAPI não muda, porque o `body` do histórico é livre no contrato.
