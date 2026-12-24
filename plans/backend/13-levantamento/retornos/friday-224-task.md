# Retorno: serviço de tarefas, fatia 9.1 (issue #224)

Worktree: .. Nada foi compilado nem testado. Nenhum comando git que muda estado.

## O que foi feito

- Domínio: `TaskPriority` (0 a mais alta, 10 a mais baixa, padrão 5), `ActivityState` (active, completed, terminated, derivado de `TaskState`), `HumanTask` com `priority`, `actualOwner()`, `activityState()` e `prioritize()`; fato `task.prioritized.v1`; a migração herda a prioridade.
- Aplicação: caso de uso `ChangeTaskPriority` (permissão `tasks:assign`).
- Persistência: atributo `priority` no item (e na imagem do recibo); item sem o atributo lê como 5.
- Adapter REST: rota `PUT .../tasks/{taskId}/priority`, `TaskResponse` com `priority`, `activityState` e `actualOwner`; `UseCases`; `serverless.yml`; `openapi.yaml` (editado à mão, no formato do gerado); smoke do Floci.
- Docs: README do task e do task-persistence, `docs/guides/permissoes-por-rota.md`, `docs/guides/backoffice-api.md`.

## Arquivos por projeto

task-core (apps/backend/task/core)

- alterados: src/main/.../domain/model/HumanTask.java, TaskFact.java; src/testFixtures/.../application/service/InMemoryTasks.java
- criados: src/main/.../domain/model/TaskPriority.java, ActivityState.java; src/main/.../application/service/ChangeTaskPriority.java; src/test/.../domain/model/HumanTaskAttributesTest.java; src/test/.../application/service/ChangeTaskPriorityTest.java

task (apps/backend/task)

- alterados: openapi/openapi.yaml, serverless.yml, scripts/smoke-local.sh, README.md, src/main/.../adapters/in/rest/TaskResponse.java, src/main/.../config/UseCases.java, src/test/.../adapters/in/rest/PermissionMatrixTest.java
- criados: src/main/.../adapters/in/rest/PriorityRequest.java, TaskPriorityResource.java; src/test/.../adapters/in/rest/TaskPriorityResourceTest.java

task-persistence (packages/task-persistence)

- alterados: src/main/.../TaskItem.java, EventBodies.java, README.md; src/test/.../TaskItemTest.java, EventBodiesTest.java, TaskHistoryRecordsTest.java, TaskSamples.java

docs

- alterados: docs/guides/permissoes-por-rota.md, docs/guides/backoffice-api.md

task-consumer: nenhum arquivo (o contrato da fila não muda).

## Contrato final

Rota nova: `PUT /v1/workspaces/{workspaceId}/tasks/{taskId}/priority` (no BFF, `PUT /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/priority`).

- Cabeçalhos: `Authorization: Bearer`, `Idempotency-Key` (1 a 128 ASCII visíveis), `Content-Type: application/json`.
- Corpo: `{"priority": <inteiro de 0 a 10>}`.
- Permissão: `tasks:assign`.
- 200: a tarefa inteira (`TaskResponse`). A mesma prioridade não grava nada.
- Erros: 400 `invalid_input` (prioridade ausente, nula ou fora da escala, com `error.fields[0].name = "priority"`; sem `Idempotency-Key`), 401, 403 `forbidden`, 404 `not_found`, 409 `task_closed` | `task_superseded` | `task_expired` | `idempotency_key_reused` | `conflict`, 500 `internal`.
- Aceita tarefa `open`, `blocked` e `decided`; recusa `superseded`, `closed` e `expired`.

Campos novos em toda resposta de tarefa (listas `/tasks` e `/me/tasks`, `GET` da tarefa, claims, claims/current, assignments, priority):

- `priority`: integer, 0 a 10, sempre presente.
- `activityState`: string `active` | `completed` | `terminated`, sempre presente. `open`/`blocked` = active; `decided` = completed (volta a active se o workflow recusar); `superseded`/`closed`/`expired` = terminated.
- `actualOwner`: string ou null, ID interno de quem assumiu (inclusive ao decidir).
- `state` e `claim` não mudam. `POST .../decisions` segue respondendo o recibo.

Histórico (`GET .../activity`) e registro de mudanças (`GET .../changes`): tipo novo `task.prioritized.v1`, corpo no histórico `{"taskId":"<id>","priority":<n>}`. O fato não é publicado no barramento (sem esquema, como os demais da tarefa).

Sem parâmetro novo de filtro ou ordenação nas listas.

## Decisões

1. Nome do estado do ciclo de vida. Opções: A `activityState` (não quebra nada; não é o nome literal do BPMN); B trocar os valores de `state` (nome literal; quebra `?state=`, painel, BFF, e2e e perde decided/blocked); C `lifecycleState` (igualmente seguro, menos ligado a "Activity"); D `lifecycle` (já é o nome do run para outro conjunto de valores). Escolhida: A. Por quê: `state` já existe com o estado da tarefa. Fonte: TaskResponse.java (enum de `state`), D23 da parte 9, `apps/backend/run/openapi/openapi.yaml` (`lifecycle`). PRECISA DO MANTENEDOR: o texto da fatia diz "state".
2. Valores em minúsculas (`active`...) em vez de `Active`, como a D23 escreve. Por quê: todo enum do contrato é minúsculo. Fonte: openapi.yaml do task. A fatia 9.5 decide como a expressão compara.
3. `Withdrawn` e os demais estados do ciclo ficam fora. Por quê: nada no task os produz hoje (Withdrawn é da parte 7). Fonte: D23.
4. `activityState` derivado, não gravado. Fonte: D23, opção A.
5. `actualOwner` derivado de `claim`, sem atributo novo no banco; `claim` continua. Opções: derivar (sem redundância); gravar à parte (duas fontes); renomear `claim` (quebra o painel). Fonte: HumanTask `claimOf`.
6. Rota `PUT .../priority`. Opções: PUT no atributo (idempotente, convenção do board em `/cards/{cardId}/assignee`, `/due`, `/wip-limit`); `POST .../priorities` (segue o POST em coleção do task, mas não há coleção). Escolhida: PUT.
7. Tarefa em estado final recusa com o erro do estado; `decided` e `blocked` aceitam. Por quê: mesma regra do reatribuir (HumanTask.reassign), que é a outra ação de `tasks:assign`.
8. Mudar a prioridade marca a tarefa como tocada (`handedOver`), e a herança da migração não a sobrescreve. Opções: marcar (a escolha recente vence; numa janela estreita, a sucessora priorizada antes da herança não herda o responsável); não marcar (a herança apaga a prioridade recém-dada); flag própria (mais um atributo gravado). Escolhida: marcar. Fonte: TaskItem.handedOverOf.
9. A tarefa da migração herda a prioridade, como o responsável e o prazo. O fato `task.inherited.v1` não muda. Fonte: HumanTask.inherit.
10. Atributo `priority` sempre gravado; ausente lê 5 (padrão na leitura). Fonte: padrão de `assigneeKey` em TaskItem.
11. Escala 0 a 10, padrão 5. Fonte: D21 da parte 9 (recomendada).
12. Sem filtro por prioridade na API: a D21 diz "A caixa mostra e filtra, sem mudar a ordem das páginas", e a fatia 9.1 não lista `ListQuery`; o filtro, se entrar, é da tela sobre a página lida. PRECISA DO MANTENEDOR se o filtro tiver de ser do servidor.
13. TaskHistoryRecordsTest: a lista "todos os fatos" não tinha `TaskInherited` (falha anterior a esta fatia); incluí junto com `TaskPrioritized`, e o README passou de "11 tipos" para "13 tipos".

## Mudanças necessárias fora da minha lista

1. apps/backend/backoffice-bff/cmd/backoffice-bff/task_routes.go: acrescentar `"PUT /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/priority",` em `taskRoutePatterns`. Sem isso, `TestTaskRoutesSeguemOContratoDoTask` FALHA, porque compara a lista com o openapi do task. O `serverless.yml` do BFF já usa `method: '*'`.
2. apps/frontend/backoffice/src/shared/process/task-activity-text.ts: texto para `task.prioritized.v1` (sugestão: "Prioridade alterada").
3. Painel (task-api.ts, task-table.tsx, use-inbox-actions.ts): campos novos, ação de priorizar (com `Idempotency-Key`), selo e filtro.
4. apps/frontend/backoffice-e2e/src/support/task-service/: simular a rota PUT, os três campos e o fato.

Observação: a worktree tem alterações não commitadas em apps/frontend e apps/frontend/backoffice-e2e (lanes-layer, process-editor, _custom.scss) que não são minhas; não toquei nelas.

Higiene (pré-existente, não alterado): apps/backend/task/scripts/smoke-local.sh L1, bloco de comentário com 7 linhas.

## Não testado

- Nada foi compilado, formatado nem executado (Java, testes, smoke, Biome).
- openapi.yaml foi escrito à mão; o `build` do task o regrava, e a ordem de chaves pode diferir.
- Smoke no Floci e a rota nova no API Gateway.

## Não conferido

- Que o Spotless aceita as quebras de linha como escrevi (rodar `spotlessApply`).
- Que o Jackson recusa `{"priority": 1.5}`: pelo padrão dele, um decimal é truncado para inteiro, como nos demais campos inteiros dos serviços; não testei.
- Os textos do WS-HumanTask e a especificação BPMN: usei a D21 e a D23 do desenho, sem reler as fontes.

## Comandos de validação (um por vez, pela trava)

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :task-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-persistence:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :task:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-core:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-persistence:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :task:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-consumer:test'
GRADLE_OPTS=-Dorg.gradle.daemon=false ~/.claude/bin/heavy-run 'pnpm nx build task'   # regrava openapi.yaml: conferir o diff
pnpm format:check
# depois da mudança do BFF:
~/.claude/bin/heavy-run 'cd apps/backend/backoffice-bff && go test ./cmd/...'
```
