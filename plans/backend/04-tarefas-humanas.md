# 04. Tarefas humanas

Estado: concluída, sem commit (commit e PR aguardam o pedido do mantenedor) | Depende de: 03 | Itens do levantamento: 10, 1 (permissões `tasks:*`) | Relatório: [04-relatorio-de-decisoes.md](./04-relatorio-de-decisoes.md)

## Objetivo

A caixa de tarefas passa a ser da pessoa logada: `GET /v1/workspaces/{ws}/me/tasks` lista as tarefas elegíveis no workspace ativo, a pessoa assume (`claims`) e decide uma vez, a tarefa é atribuída por pessoa, por papel do workspace (que faz o papel de grupo, P15) ou pelo responsável do cartão, e tem prazo com caminho de vencimento definido no editor. Permissões `tasks:read`, `tasks:assign` e `tasks:complete` conferidas no backend.

## Estado atual (com evidência: caminho de arquivo)

Revisto em 12/12/2026 (04.1), depois da 03. Os inventários completos estão no relatório de decisões da 04.

- **`task`** (`apps/backend/task`, `task-core`, `task-consumer`, `packages/task-persistence`): `HumanTask` com os estados `open`, `blocked`, `decided`, `superseded` e `closed` (`core/.../domain/model/HumanTask.java:30-34`, `TaskState.java:12-16`), sem responsável, assumir nem prazo. Rotas `GET /v1/workspaces/{ws}/tasks` (`tasks:read`, filtros `state`, `boardId`, `cursor`), `GET .../tasks/{id}` e `POST .../tasks/{id}/decisions` (`tasks:complete`) (`openapi/openapi.yaml:238,301,348`). Erros: `invalid_input`, `forbidden`, `not_found`, `conflict`, `task_closed`, `run_paused`, `idempotency_key_reused` (`TaskError.java:15-22`). A porta `Grants` lê o `GET /me` do `access` (permissões, sem papéis).
- **Despacho**: o workflow do `run` calcula os valores iniciais em CEL e manda o `task.dispatched.v1` pela outbox (`run/worker/.../InterpreterWorkflow.java:297-316`, `EffectViews.java:37-55`); o `role` (texto) e o `dueIn` do nó chegam ao `RunOpenStep`, mas não viajam na mensagem (`EffectViews.java:53-55`). O workflow não tem temporizador; o `DeadlineReached` só é disparado pela simulação do `process` (`SimulationReader.java:74`).
- **Catálogo** (`packages/process-graph/.../NodeTypes.java:121-135`): tarefa humana e aprovação com `role` (texto livre ou nome da raia), `dueIn` (prazo só informativo) e `fields` (`StepField`, com `initial` em CEL). A espera por evento já tem a porta `expired`, que só existe com o `deadline` preenchido (`NodeTypes.java:72`, `Ports.java:73`).
- **Tabela** `process-platform-local-task` em `infra/terraform/envs/local/data/main.tf:96-108` (L2, `infra-local-data`): `gsi1` (workspace), `gsi2` (quadro), `gsi3` (outbox); sem índice por pessoa ou papel.
- **`access`**: `tasks:read`, `tasks:assign` e `tasks:complete` no catálogo (`Permission.java:28-30`); `GET /workspaces/{ws}/members/{personId}` devolve os papéis da pessoa e `404` para quem não é membro (`WorkspaceMembersResource.java:58-66`); o `access` recusa token de máquina.
- **Cartão**: `Card.assignee` (`board/core/.../Card.java:27`); o `board` emite o `run.start-requested.v1` (`CardRunning.java`), sem o responsável.
- **Painel**: `/processos/tarefas` lista todas as tarefas abertas do workspace (`shared/process/use-open-tasks.ts:26-29`), com filtro por quadro guardado no `localStorage` (`processos/tarefas/use-task-filter.ts`) e a ação "Decidir"; o editor tem "Papel responsável" (texto) e "Prazo de atendimento" (`processos/properties/block-fields.tsx:57-81,136-144`). `shared/process/board-tasks.ts` e `quadro/pending-steps-roles.ts` já saíram na 03 (`104d225e`).
- **BFF**: três rotas do `task` (`cmd/backoffice-bff/task_routes.go:9-13`), com teste que exige a lista igual ao OpenAPI do `task`.
- **e2e**: o `task` simulado não sabe quem chama (`support/execution/world.ts:173-178`); a sessão de teste não tem `tasks:assign` (`support/session-test.ts:57-61`).

## Escopo

### Backend (serviço, contexto, porta, adaptador, rotas /v1 com códigos de erro)

- **`task`**: `TaskAssignee` (pessoa, papel do workspace ou qualquer membro), elegibilidade e visibilidade (vê quem é elegível ou tem `tasks:assign`), `Claim`, prazo (`dueAt`) e o estado `expired`. `HumanTask.decide(...)` confere elegibilidade, quem assumiu, prazo e estado aberto; decidir assume implicitamente. Portas: `Tasks` (com o índice por responsável), `People` (membros e papéis, pelo `access`, ADR 0033), `Grants` e `Clock`.
- **`process-graph` e `process`**: campo `assignee` (papel, pessoa ou responsável do cartão) na tarefa humana e na aprovação; porta `expired` condicionada ao `dueIn`, ligada obrigatoriamente; `RunSignals.deadline` escolhe `expired` nesses nós; versão 2 do catálogo.
- **`run`**: o responsável do cartão chega pelo pedido de início e vira pessoa no despacho; `assignee` e `dueAt` no `task.dispatched.v1`; temporizador no workflow para a etapa humana com prazo, que dispara o `DeadlineReached`; o vencimento fecha a tarefa com o motivo `expired` no `task.withdrawn.v1`.
- **`board`**: `cardAssignee` no `run.start-requested.v1`.
- Rotas do `task`:

| Rota                                                                                 | Permissão                                                     | Retorno e erros                                                            |
| ------------------------------------------------------------------------------------ | ------------------------------------------------------------- | -------------------------------------------------------------------------- |
| `GET /v1/workspaces/{ws}/me/tasks?state=&cursor=`                                    | `tasks:read`                                                  | tarefas elegíveis para quem chama                                          |
| `GET /v1/workspaces/{ws}/tasks` e `GET .../tasks/{id}` (já existem)                  | `tasks:read` e elegível, ou `tasks:assign`                    | a lista passa a mostrar só o que a pessoa vê; `404` para tarefa que não vê |
| `POST /v1/workspaces/{ws}/tasks/{id}/claims`, `DELETE .../tasks/{id}/claims/current` | `tasks:complete` e elegível                                   | `409 task_already_claimed`, `403 not_eligible`, `409 task_expired`         |
| `POST /v1/workspaces/{ws}/tasks/{id}/assignments`                                    | `tasks:assign`                                                | `422 assignee_not_member`                                                  |
| `POST /v1/workspaces/{ws}/tasks/{id}/decisions` (já existe)                          | `tasks:complete`, elegível e livre ou assumida por quem chama | `409 task_expired`, `409 task_superseded`, `403 not_assignee`              |

### BFF (rotas, allowlist, o que repassa)

- Allowlist de `/panel-api/v1/workspaces/{ws}/me/tasks` e das rotas de `claims` e `assignments`, igual ao OpenAPI do `task`.

### Painel (tela, rota, item de menu, permissão, estados carregando/vazio/erro)

- `/processos/tarefas` vira "Minhas tarefas", do workspace ativo, lida de `/me/tasks`, com assumir, devolver, decidir e reatribuir (esta só com `tasks:assign`). Item de menu com `permission: 'tasks:read'`.
- Estados: carregando, vazio ("Nenhuma tarefa para você neste espaço"), erro com a mensagem do `code`, tarefa assumida por outra pessoa, tarefa vencida.
- Editor: na tarefa humana e na aprovação, o responsável (papel do workspace, pessoa entre os membros ou responsável do cartão) e o prazo, com a porta "Prazo expirado" quando há prazo.
- Cartão: a tarefa mostra responsável, quem assumiu e prazo.

### Infra (o que é Terraform e em qual camada L0-L6; o que é serverless.yml; parâmetros SSM novos no caminho canônico)

- Tabela `process-platform-local-task` (`infra-local-data`, L2): índice `gsi4` por responsável. A role da função HTTP do `task` (`apps/backend/task/serverless.yml`) ganha o índice. Sem SSM novo.

### Retirada do TypeScript (o que sai do painel nesta entrega, por D2)

Inventário do 04.2 (caminhos sob `apps/frontend/backoffice/src`, salvo os do e2e):

| O que                                                                                                                    | Situação hoje                                              | Destino na 04                                                                         | Testes que cobrem hoje                                                                                         |
| ------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------- | ------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| `app/(painel)/processos/tarefas/use-task-filter.ts` e a chave `backoffice:processos:tarefas:filtro:v2` do `localStorage` | Guarda o quadro escolhido na caixa                         | Sai (04.16)                                                                           | `task-inbox.spec.tsx` (filtro guardado); e2e `process-tasks.spec.ts` ("Quadro" e "Limpar filtro")              |
| `app/(painel)/processos/tarefas/task-filters.tsx`                                                                        | Seletor de quadro e "Limpar filtro"                        | Sai com o filtro (relatório, 04.2)                                                    | os mesmos                                                                                                      |
| `app/(painel)/processos/tarefas/task-inbox.tsx`, `task-list.tsx`, `task-table.tsx`                                       | Lista do workspace inteiro, ação "Decidir"                 | Mudam para "Minhas tarefas" (`/me/tasks`), com assumir, devolver e reatribuir (04.13) | `task-inbox.spec.tsx`; e2e `process-tasks.spec.ts`, `process-run-access.spec.ts`, `process-subprocess.spec.ts` |
| `shared/process/use-open-tasks.ts`                                                                                       | Lista do workspace, usada pela caixa e pela visão "Etapas" | Fica só para a visão "Etapas"; a caixa ganha a leitura de `/me/tasks`                 | `quadro/pending-steps-view.spec.tsx`, `quadro/kanban-steps.spec.tsx`                                           |
| `shared/process/board-tasks.ts`                                                                                          | Saiu na 03 (`104d225e`)                                    | -                                                                                     | -                                                                                                              |
| `quadro/pending-steps-roles.ts`                                                                                          | Saiu na 03 (`104d225e`)                                    | -                                                                                     | -                                                                                                              |
| Textos "Tarefas" e "Nenhuma tarefa esperando decisão."                                                                   | Título, menu e estado vazio da caixa                       | "Minhas tarefas" e "Nenhuma tarefa para você neste espaço"                            | `layout/nav.spec.ts`, `task-inbox.spec.tsx`; e2e `process-tasks.spec.ts`                                       |

## Fora de escopo

- Notificação em tempo real de tarefa nova (08).
- Políticas de vencimento "reatribuir" e "abrir intervenção" (06): na 04, o vencimento segue o caminho `expired`.
- Grupos no provedor de identidade (P15).
- Formulário da tarefa por JSON Schema (P53, que passa a bloquear a 07).

## Passos

- [x] 04.1 Resolver a P15, a política de expiração padrão e a P53, e realinhar o plano aos quatro serviços e ao Temporal. Pronto quando as escolhas estão no relatório e no Registro e o plano foi reescrito.
- [x] 04.2 Inventário do que sai e dos testes que cobrem a tela de tarefas hoje (`task-inbox.spec.tsx`, `pending-steps-*.spec.*`). Pronto quando a seção "Retirada" virou tabela.
- [x] 04.3 Núcleo `task-core`: responsável, elegibilidade, visibilidade, assumir, prazo, estado `expired`, as conferências de `decide` e a porta `People`. Pronto quando `./gradlew -Pcoverage :task-core:test :task-core:jacocoTestCoverageVerification` passa.
- [x] 04.4 Catálogo e interpretador: `assignee` e a porta `expired` condicionada ao `dueIn` na tarefa humana e na aprovação, a regra que exige a porta ligada e o `RunSignals.deadline` desses nós; catálogo na versão 2. Pronto quando os testes de `process-graph` e `process-core` cobrem prazo, vencimento e a recusa do prazo sem caminho.
- [x] 04.5 Despacho e contrato: `cardAssignee` no pedido de início (`board`), `assignee` e `dueAt` no `task.dispatched.v1` (`run`), motivo `expired` no `task.withdrawn.v1`, e o `task-consumer` gravando. Pronto quando o teste cobre os três tipos de atribuição e `contracts` valida.
- [x] 04.6 Índice `gsi4` por responsável na tabela do `task` (L2). Pronto quando `plan` e `apply` de `infra-local-data` passam.
- [x] 04.7 `GET /v1/workspaces/{ws}/me/tasks` com elegibilidade por pessoa e pelos papéis atuais lidos do `access` (uma mudança de papel vale na leitura seguinte), e a visibilidade na lista e na leitura. Pronto quando os testes cobrem papel ganho e perdido.
- [x] 04.8 Assumir e devolver, com condição. Pronto quando o teste de duas pessoas assumindo ao mesmo tempo dá uma vitória.
- [x] 04.9 Reatribuir com `tasks:assign` e recusa de quem não é membro. Pronto quando os testes passam.
- [x] 04.10 Expiração: o temporizador do workflow dispara o vencimento, a etapa segue a porta `expired`, a tarefa fecha como vencida e a decisão tardia recebe `task_expired`. Pronto quando o teste de integração com o Floci vence uma tarefa de prazo curto.
- [x] 04.11 Contrato, implantação e smoke (pessoa A assume e decide; pessoa B não vê tarefa de papel que não tem). Pronto quando os smokes do `task` e do `run` passam no Floci.
- [x] 04.12 BFF: allowlist. Pronto quando `pnpm nx test backoffice-bff` passa.
- [x] 04.13 Painel: "Minhas tarefas" com os estados e ações. Pronto quando os testes da tela cobrem cada estado.
- [x] 04.14 Painel: responsável e prazo no editor (com a porta "Prazo expirado"; a validação vem do `process`, ADR 0028); amostra do e2e com caminho de vencimento; tarefa no cartão. Pronto quando os testes de unidade passam.
- [x] 04.15 Painel: ações conforme `tasks:*`. Pronto quando os testes cobrem quem tem e quem não tem.
- [x] 04.16 Retirada (D2) e e2e (P05): fluxo de duas pessoas, uma com o papel e outra sem. Pronto quando `rg` não acha o filtro manual e `pnpm nx e2e backoffice-e2e` passa.
- [x] 04.17 Conferência pela tela, no navegador, com o Floci e duas pessoas de teste (criadas pela administração do Cognito, ADR 0021): atribuir por papel, assumir, decidir, vencer o prazo. Pronto quando anotado no Registro e a validação de fechamento passou.

## Validação (comandos exatos do repo, um por vez; smoke no Floci; e2e)

```bash
~/.claude/bin/heavy-run 'pnpm nx affected -t lint'
~/.claude/bin/heavy-run 'pnpm nx affected -t test'
~/.claude/bin/heavy-run 'pnpm nx affected -t typecheck'
~/.claude/bin/heavy-run 'pnpm nx affected -t build'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :task-core:test :task-core:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :task:test :task:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run './gradlew --no-daemon -Pcoverage :process-graph:test :process-graph:jacocoTestCoverageVerification'
~/.claude/bin/heavy-run 'pnpm nx run-many -t spotlessCheck -p task task-core task-consumer task-persistence process-graph process process-core run run-core run-worker board board-core'
~/.claude/bin/heavy-run 'pnpm format:check'
pnpm nx run infra-local:local:provision
pnpm nx deploy task
pnpm nx smoke task
pnpm nx run run:smoke:journey
~/.claude/bin/heavy-run 'pnpm nx e2e backoffice-e2e'
```

## Critérios de aceite (ligados à seção 9 da proposta quando couber)

- A tarefa aparece no cartão e na caixa de trabalho da pessoa ou do papel responsável, com dados de entrada, prazo e ações permitidas (proposta, seção 1, "Para quem revisa").
- Duas pessoas decidem ao mesmo tempo: uma decisão vale; a decisão tardia aparece como vencida ou superada (proposta, seção 7).
- Acesso por papel validado: quem não tem o papel não vê a tarefa (parte da entrega 4 da seção 9).

## Riscos e como voltar atrás

- **Temporizador novo no workflow**: muda o código do interpretador, e execuções em andamento precisam continuar reproduzíveis; o temporizador entra atrás de uma versão do código do workflow (Temporal).
- **Índice por responsável** pode concentrar escrita em papéis grandes: medir na 08.
- **Responsável do cartão** é lido no início da execução; a troca durante a execução não alcança a tarefa (a reatribuição manual cobre).
- Voltar atrás: `git revert`; o índice novo pode ficar sem uso.

## Decisões pendentes (com recomendação)

- **P15** grupo: decidida em 12/12/2026 pela recomendação: o papel do workspace, pelo ID (relatório de decisões da 04).
- Política de expiração padrão: decidida em 12/12/2026 pela recomendação: seguir o caminho de vencimento (porta `expired`), obrigatório quando há prazo; "reatribuir" passou para a 06.
- **P53** formulário da tarefa: deixa de bloquear a 04 (o formulário saiu na 03.28c e a 04 não o muda) e passa a bloquear a 07; a premissa da CEL no painel caiu com a revisão do ADR 0019 (relatório de decisões da 04).

## Registro

- 01/12/2026: plano criado.
- 01/12/2026: P53 (formulário por JSON Schema, RJSF ou JSON Forms) anotada como candidata da pesquisa; nenhum passo mudou.
- 12/12/2026: entrega começada na branch `feat/GH-7-human-tasks` (issue #7 em `In Progress`), pelo caminho recomendado, com as escolhas no [relatório de decisões](./04-relatorio-de-decisoes.md).
- 12/12/2026: 04.1 concluído. P15 e a política de expiração padrão decididas pela recomendação; a P53 deixa de bloquear a 04 e passa à 07; "reatribuir" no vencimento passou para a 06. Plano reescrito para o `task`, o `process-graph`, o `process`, o `run` e o `board`, com o temporizador no workflow do Temporal no lugar da ASL e as rotas sob o workspace (P04). Validação: só Markdown. Próximo: 04.2.
- 12/12/2026: 04.2 concluído. A seção "Retirada" virou tabela, com os testes de unidade e do e2e que cobrem cada parte; o seletor de quadro sai junto do filtro guardado no navegador (relatório). Validação: só Markdown. Próximo: 04.3.
- 12/12/2026: 04.6 concluído (feito enquanto os agentes do 04.3 e do 04.4 trabalhavam). Índice `gsi4` (`gsi4pk`, `gsi4sk`) na tabela `process-platform-local-task` (`infra/terraform/envs/local/data/main.tf`) e a linha do índice na role do `task` (`apps/backend/task/serverless.yml`, vale no deploy do 04.11). Validação: `fmt`, `validate`, `lint`, `test`, `plan` (1 a mudar) e `apply` de `infra-local-data` passaram; o Floci aceitou o índice novo na tabela existente (`describe-table`: `gsi4` `ACTIVE`). Próximo: 04.3 e 04.4 (agentes), depois 04.5.
- 12/12/2026: 04.4 concluído por um agente (decisões D1 a D19 e C1 a C6 no relatório). `process-graph`: `Assignee` e `StepAssignee`, campo `assignee` opcional na tarefa humana e na aprovação (`invalid-assignee`), porta `expired` condicionada ao `dueIn` (a falta de ligação é o `port-unlinked:expired`, erro que impede publicar), `RunActions.expire` no vencimento (espera, tarefa humana e aprovação), `RunOpenStep` com o responsável, catálogo na versão 2. `process-document` lê e grava o campo; testes do `process` e a paridade de validação atualizados (OpenAPI sem mudança). Validação: `process-graph` (0,9958/0,9648), `process-core` (0,9973/0,9771), `process-document` (0,9912/0,9112) e `process` (0,9914/0,9810), sem falha; `run-core` e `run-worker` compilam. Pendente para o 04.14: demos e amostra do e2e com caminho de vencimento e a mesma regra no validador do painel.
- 12/12/2026: 04.3 concluído por um agente (decisões D1 a D25 no relatório). `task-core`: `TaskAssignee` (pessoa, papel, qualquer membro), `Caller` com os papéis de quem chama, claim, `dueAt`, estado `expired`, assumir, devolver (`releaseClaim`), reatribuir, decidir com elegibilidade e assunção implícita, visibilidade (elegível ou `tasks:assign`), porta `People`, casos de uso `ClaimTask`, `ReleaseTask`, `AssignTask` e `ListMyTasks`, e os seis erros novos (com o `ErrorMapper`). `task-persistence`: atributos novos, chaves do `gsi4` e a junção ordenada das partições (`TaskInbox`). Validação: `task-core` 157 testes (100%/100%), `task-persistence` 74 testes (100%/99,26%); `task` e `task-consumer` compilam. Pendente para o 04.7: ligar a `People` e os casos novos no `UseCases`, o adaptador REST da `People`, o teste da aplicação que esperava `task_closed` na tarefa superada e o README do `task`.
- 12/12/2026: 04.5 concluído. Contrato (orquestrador): `cardAssignee` no `run.start-requested.v1`, `assignee` e `dueAt` no `task.dispatched.v1` e o motivo `expired` no `task.withdrawn.v1`, com exemplos (`contracts:validate`: 13 esquemas e 153 exemplos). `board` (orquestrador): o pedido de início leva o responsável do cartão, e o corpo das mensagens deixa de fora os campos nulos (`board-core` e `board-persistence` com cobertura, sem falha). `run` (agente; decisões R1 a R11): o responsável do cartão vai do pedido ao `RunInput`, e o despacho resolve o responsável (papel, pessoa, responsável do cartão) e calcula o `dueAt` no relógio do workflow (`run-core` 0,9990/0,9915, `run-persistence` 1,0000/0,9806, `run-worker` 0,9677/0,9329; replay dos históricos gravados passou). `task-consumer` (agente; decisões F1 a F14): lê `assignee`, `dueAt` e o motivo `expired` (37 testes, 95,77%/93,15%).
- 12/12/2026: 04.7, 04.8 e 04.9 concluídos por um agente (decisões F1 a F14). Adaptador `AccessPeople` (membros e papéis pelo `access`), `UseCases` com os casos novos, rotas `GET /v1/workspaces/{ws}/me/tasks`, `POST .../tasks/{id}/claims`, `DELETE .../tasks/{id}/claims/current` e `POST .../tasks/{id}/assignments` (com `Idempotency-Key`, `200` com a tarefa), resposta com `assignee`, `claim`, `dueAt` e o estado `expired`, rotas no `serverless.yml`, OpenAPI regenerado e READMEs do `task` e do consumidor. Testes: papel ganho e perdido entre duas leituras, duas pessoas assumindo ao mesmo tempo (uma vitória, um `409 task_already_claimed`), reatribuição com e sem `tasks:assign` e `422 assignee_not_member`. Validação: `task-core` 155 (100%/100%), `task-persistence` 74 (100%/99,26%), `task` 92 (98,61%/95,89%), `task-consumer` 37 (95,77%/93,15%), sem falha. O teste de rotas do BFF falha até o 04.12.
- 12/12/2026: 04.10 implementado por um agente (decisões E1 a E12): temporizador no `InterpreterWorkflow` atrás de `Workflow.getVersion("deadline-timers")`, vencimento pela porta `expired`, `task.withdrawn.v1` com `expired`, pausa segura o vencimento até a retomada, decisão já na fila vence o prazo; ADR 0040 atualizado. Validação: `run-core` 124 (0,9990/0,9915), `run-persistence` 66 (1,0000/0,9806), `run-worker` 130 (0,9647/0,9321), replay ok. Falta o `FlociExpiryTest` no Floci, depois da implantação do 04.11; o passo fica desmarcado até lá.
- 12/12/2026: 04.12 concluído por um agente (decisões G1 a G5). Allowlist do BFF com `me/tasks`, `claims`, `claims/current` (`DELETE`) e `assignments`, na ordem do OpenAPI do `task`; o `Idempotency-Key` já era repassado; testes de repasse, de não colisão e de 404 vizinhos; README do BFF. Validação: `pnpm nx run backoffice-bff:test` e `:lint` passaram.
- 12/12/2026: 04.11 em curso. Implantados no Floci, na ordem do README do `run` e um alvo por vez: `process`, `run`, `run-consumer`, imagem do `run-worker` (`docker:build`, `docker:push-floci`, `apply` do `infra-local-services`, `promote`), `task`, `task-consumer`, `board`, `board-consumer` e `backoffice-bff`, todos sem erro (cerca de 7 min). `pnpm nx smoke task` passou (18 conferências, inclusive a caixa, assumir e reatribuir). `pnpm nx run run:smoke:journey` passou com o cenário das duas pessoas: a tarefa do papel `Aprovadores` na caixa de A e não na de B, `403 not_eligible` para B, A assume e decide, cartão no marco e execução encerrada (percurso de 51,5 s). Falta o `prove-start.sh` (com o `FlociExpiryTest` do 04.10).
- 12/12/2026: 04.10 e 04.11 concluídos. `bash apps/backend/run/worker/scripts/prove-start.sh` passou no Floci (16 testes, sem falha): `FlociExpiryTest` (a tarefa de prazo de 1 minuto venceu e a etapa seguiu a porta `expired`, 67 s), `FlociInterventionsTest` (2), `FlociRecoveryTest` (7), `FlociRunStartTest` (2), `FlociReconcilerTest` (2) e `FlociMachineTokenTest` (2). Com os smokes do `task` e do `run` (registro anterior), o backend da entrega está implantado e conferido no Floci. Próximo: 04.13 a 04.16 (painel e e2e) e 04.17.
- 12/12/2026: 04.13, 04.14 e 04.15 concluídos por um agente (decisões D1 a D12 do editor e E1 a E14 do painel). Editor: campo "Responsável" (qualquer membro, papel, pessoa entre os membros, responsável do cartão), porta "Prazo expirado" com o prazo, "Prazo vencido" na simulação; a validação vem do `process` (ADR 0028). Caixa "Minhas tarefas" lida de `me/tasks`, com responsável, com quem está e prazo, assumir, devolver, decidir e reatribuir, e os estados (carregando, vazio, erro pelo `code`, com outra pessoa, vencida); `use-task-filter.ts` e `task-filters.tsx` na lixeira; `workspace-directory` em `src/shared/process`. Cartão e visão "Etapas" com "Responde · Com · Prazo" e as ações pela elegibilidade; ações por `tasks:complete` e `tasks:assign`. Validação: 162 + 206 testes dos specs afetados, sem falha; `tsc` sem erro novo; Biome limpo. Falta o e2e (04.16) e a documentação do painel.
- 12/12/2026: lote de validação de quem orquestra, um alvo por vez, pela trava e pelo `heavy-run`: `pnpm nx affected -t lint` (5 projetos), `-t test` (22 projetos; painel com 2.927 testes em 357 arquivos; antes, o `contracts:test` falhou pela contagem fixa de exemplos, corrigida de 146 para 153), `-t typecheck` (2 projetos), `-t build` (22 projetos; só o OpenAPI do `task` mudou), `spotlessCheck` dos 17 projetos Java alterados, `pnpm nx sync:check` e `pnpm format:check` (1.641 arquivos, depois de formatar o ADR 0040 e o relatório), todos sem falha. `rg` não acha mais o filtro guardado no navegador (`use-task-filter`, `filtro:v2`, `task-filters`). O e2e completo roda em seguida.
- 12/12/2026: conferência pela tela (04.17), por um agente com o Playwright, contra o Floci, com o BFF local (4020) e o painel em `localhost:3000`, e três pessoas criadas pela administração do Cognito (Ana, que administra; Duda, com o papel "Compras"; Edu, com "Conferentes"), capturas em `/tmp/claude-1000/s/325280143504/scratchpad/04/tela/`. Pela tela: espaço, papéis e membros; processo com a tarefa humana atribuída ao papel "Compras", prazo e a saída "Prazo expirado" (publicação recusada sem a ligação, aceita com ela); quadro, vínculo e cartões; a caixa de Duda com o papel, prazo e com quem está; Duda assume e decide, cartão "Concluído"; a tarefa vencida aparece como "Vencida" e o fim "Vencido" no cartão e no diagrama; Edu não vê as tarefas do papel que não tem (caixa vazia, etapa "de outra pessoa", sem "Decidir"); Ana reatribui pelo cartão para Edu, que vê, assume e decide. A primeira rodada achou um defeito (quem tem `tasks:assign` não achava onde reatribuir), corrigido pondo "Reatribuir" no cartão e na visão "Etapas"; o e2e completo achou uma regressão (o "Decidir" sumia na execução pausada), corrigida no painel. Falta a validação de fechamento depois dos últimos ajustes do painel.
- 12/12/2026: 04.16 e 04.17 concluídos, e a entrega 04 concluída, sem commit. Depois dos últimos ajustes do painel ("Reatribuir" no cartão e na visão "Etapas", "Decidir" desabilitado na pausa, "Delegar" pela regra de quem responde ou distribui, o spec da seção do cartão dividido), a validação de fechamento passou, um alvo por vez, pela trava e pelo `heavy-run`: `pnpm nx affected -t lint` (5 projetos), `-t test` (22 projetos; painel com 2.943 testes), `-t typecheck` (2), `-t build` (22), `pnpm format:check` (1.645 arquivos), `pnpm nx sync:check` e `pnpm nx e2e backoffice-e2e` (160 de 160, com a spec nova `process-task-assignment.spec.ts`). O backend implantado no Floci é o desta versão (a implantação foi depois do último ajuste de código Java e do BFF). O relatório foi conferido contra a sessão e os 12 retornos dos agentes (162 decisões transcritas; a G4 da conferência e duas escolhas do orquestrador entraram na conferência, com a ressalva). Commit e PR aguardam o pedido do mantenedor; a #7 segue `In Progress` até o merge.
