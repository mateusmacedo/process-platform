# GH-285, levantamento da identidade: partes 1 (#286) e 7 (#292, lado do `access`) e correção #323

Conferido por leitura na `main` em `d53da60bb`, comparada com `4dcfaefb8`. Nada foi compilado, testado ou executado. O único arquivo gravado é este.

Abreviações: `access/` = `apps/backend/access/`; `core/` = `access/core/src/main/java/dev/processplatform/access/core/`; `app/` = `access/src/main/java/dev/processplatform/access/`; `painel/` = `apps/frontend/backoffice/src/`; `espaco/` = `painel/app/(painel)/administracao/espacos/espaco/`; `e2e/` = `apps/frontend/backoffice-e2e/src/support/`.

## Resumo

- As partes 1 e 7 continuam de pé. A base ganhou peças que o plano não previa (chave de repetição obrigatória, `access` no ECS, `access-consumer`, rotas de máquina, serviço `assistance` com chave por espaço).
- Há quatro decisões do mantenedor: rotas sem revisão a exigir na #323, a reatribuição da tarefa, os "campos e ações" do cadastro do agente e a supervisora que sai do espaço.
- A parte 7 precisa de uma fila de entrada no `access`, que não existe e não está no plano.
- Na #323, o painel guarda uma cópia do item dentro do diálogo: só acrescentar `If-Match` faria a nova tentativa repetir a revisão velha para sempre.
- O `openapi/openapi.json` do disco não é versionado e está velho (não traz `/me/recent-workspaces/{id}`). A fonte é o `openapi.yaml`.

## 1. O que mudou desde 29/12, por passo

| O que mudou                                                                                                                  | Prova                                                                                                             | Afeta                                                                                                                                        |
| ---------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| Catálogo de permissões foi de 18 para 21 (`executions:override-check`, `suggestions:read`, `suggestions:manage`)             | `git diff 4dcfaefb8..d53da60bb` em `core/domain/model/Permission.java:30,34,35`                                   | 1.1, 1.3 (nenhuma permissão nova para agente, como aprovado)                                                                                 |
| Todo comando do `access` exige `Idempotency-Key` e roda por `KeyedCommand`                                                   | commit `c817a09bd`; `app/adapters/in/rest/KeyedRequests.java`; o `openapi.yaml` não citava a chave em `4dcfaefb8` | 1.3, 1.4, 7.1; a checagem `tools/ai/check-idempotency.mjs` cobra a rota nova                                                                 |
| Rota nova `PUT /me/recent-workspaces/{id}`: as alterações do `access` são 12, e não 11                                       | `access/openapi/openapi.yaml`; `app/adapters/in/rest/MeResource.java:98`                                          | #323                                                                                                                                         |
| `access` roda em container no ECS; não há `serverless.yml`; a API publica só as rotas do `openapi.yaml`, lido pelo Terraform | [ADR 0066](../../../../docs/adr/0066-access-no-ecs.md); `access/AGENTS.md`                                        | 1.4 (rota nova entra pelo OpenAPI), 1.7, 1.9                                                                                                 |
| Nasceu o `assistance`, com a chave `assisted_operations` por espaço, tela, rota e `If-Match`                                 | ADR 0065, linha 48; `apps/backend/assistance/core/.../AssistanceSettings.java:26-45`                              | 1.1, 1.3, 1.6 (é o modelo da chave)                                                                                                          |
| `packages/inference` e `packages/inference-langchain4j` existem, com `InferenceProvider` (`anthropic`, `openai`)             | `packages/inference/src/main/java/dev/processplatform/inference/domain/model/InferenceProvider.java`              | 1.3 (fornecedor do agente)                                                                                                                   |
| O espaço ativo vai no endereço (`?espaco=`); a administração de um espaço segue em `?id=`                                    | `painel/core/session/panel-address.ts:2`; `espaco/workspace-screen.tsx:36`                                        | 1.6                                                                                                                                          |
| `workspace.deleted.v1` passou a ir também ao `assistance`                                                                    | `infra/terraform/envs/local/data/main.tf` (mapa de rotas, linha do `workspace.deleted.v1`)                        | 1.3 e 7: os agentes ficam com o espaço excluído; se o `agent-worker` (parte 6) cai na `check-workspace-deletion.mjs` é a conferir na parte 6 |
| Falha do `access` vira `503 access_unavailable` nos outros serviços (#326)                                                   | rule `services-errors`; issue #326 fechada                                                                        | parte 2 (publicação consulta o agente)                                                                                                       |

## 2. O que cada passo encontra pronto

### Parte 1 (#286)

| Passo                        | Pronto                                                                                                                                                                                 | Modelo a seguir                                                                                                                                                                            | Falta                                                                                                                                                          |
| ---------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1.1 ADR                      | Próximo número livre: 0067 (conferir na hora; outra sessão pode tomar)                                                                                                                 | `docs/adr/TEMPLATE.md`, ADR 0065                                                                                                                                                           | O ADR depende das decisões 3 e 4                                                                                                                               |
| 1.2 Catálogo de perfis       | Catálogo de atividades                                                                                                                                                                 | `packages/contracts/activities/` (meta-esquema e uma entrada por versão), `packages/contracts/src/activity-check.ts`, alvo `validate` (`packages/contracts/project.json:8`)                | Pasta, meta-esquema, checagem e leitor                                                                                                                         |
| 1.3 `access`, agente e chave | `Membership` de pessoa (`core/domain/model/Membership.java:17`, exige papel na linha 29: o agente fica fora dele); grupos como item próprio por espaço, com nome único; `KeyedCommand` | `core/application/service/CreateGroup.java` e `UpdateGroup.java:42`; a chave: `AssistanceSettings.java:26-45` (`untouched` com revisão 0, `change` confere a revisão)                      | Modelo, portas, casos de uso                                                                                                                                   |
| 1.4 Rotas e persistência     | Tabela do `access` com `AccessTable`, versão otimista pelo cliente estendido                                                                                                           | `app/adapters/out/persistence/DynamoGroups.java`, `GroupItem.java`, `app/adapters/in/rest/WorkspaceGroupsResource.java`; leitura por token de máquina: `MemberPermissionsResource.java:25` | Recursos, itens, `PermissionMatrixTest`                                                                                                                        |
| 1.5 BFF                      | O repasse já leva `If-Match`, `If-None-Match` e `Idempotency-Key` (`apps/backend/backoffice-bff/internal/relay/relay.go:69`)                                                           | `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go` (lista explícita de rotas)                                                                                               | Acrescentar as rotas do agente                                                                                                                                 |
| 1.6 Painel                   | `http-client` já tem `ifMatch` (`painel/shared/api/http-client.ts:15`); página do espaço em `?id=`                                                                                     | `espaco/assistance-card.tsx` (cartão da chave, linha 138 de `workspace-screen.tsx`), `espaco/directory-panel.tsx`                                                                          | Seção "Agentes", agente no diretório, simulado do e2e (`e2e/access-service/`), palavra `agents` em `API_WORDS` (`painel/shared/api/client-event-routes.ts:12`) |
| 1.7 Observabilidade          | `request_completed`, recusas por código e painel de acesso (ADR 0058, plano geral)                                                                                                     | `app/adapters/in/rest/DirectoryLog.java`                                                                                                                                                   | Linha de criação e alteração e medida de recusas, sem dado pessoal                                                                                             |
| 1.8 e 1.9                    | Checagens `check-idempotency`, `check-openapi-success`, `check-gateway-routes`, `check-workspace-deletion`                                                                             | `.github/workflows/ci.yml:107-125`                                                                                                                                                         | -                                                                                                                                                              |

### Parte 7 (#292), lado do `access`

| Passo                                       | Pronto                                                                                                                           | Modelo                                                                                                                                                                                                     | Falta                                                                                                                             |
| ------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| 7.1 Suspender e reativar com fato na outbox | `access-consumer` publica a outbox do `access`                                                                                   | `app/adapters/out/persistence/WorkspaceOutbox.java:31`, `DynamoWorkspaces.java:94-105`, `packages/contracts/schemas/workspace.deleted.v1.json`, mapa de rotas em `infra/terraform/envs/local/data/main.tf` | Eventos de suspensão e reativação, regra para o `task`, autorização "`workspace:manage` ou a supervisora"                         |
| 7.2 Confirmação de volta                    | **Nada**: não há fila de entrada do `access` (`inbox_queue_arns`, `data/main.tf:327`: run, task, board, integration, assistance) | Funções nomeadas por `QUARKUS_LAMBDA_HANDLER` (`apps/backend/board/consumer/serverless.yml:138-200`); `apps/backend/task/consumer/.../adapters/in/queue/InboxMessages.java`                                | Fila `access-inbox` com DLQ, regra do evento de confirmação, função no `access-consumer`, esquema do evento, gravação idempotente |
| 7.5 Painel                                  | -                                                                                                                                | cartão da chave                                                                                                                                                                                            | Situação "suspensão em andamento". O `access` não tem registro de mudanças nem tempo real (`data/main.tf:75-76`): a tela relê     |
| 7.7 Alerta                                  | DLQ e medidas das mensagens (ADR 0055)                                                                                           | painéis de mensagens                                                                                                                                                                                       | Alerta de suspensão sem confirmação                                                                                               |

O plano geral (parte 7, "o `access` publica eventos pelo consumidor dele") não diz onde a confirmação é recebida. O `access` não pode perguntar ao `task` como operação (ADR 0024), e a proposta (linha 93) manda "registrar a confirmação do `task`". A escolha técnica está na seção 8.

## 3. A chave `agent_operators` e a `assisted_operations`

|                   | `assisted_operations` (nasceu)                                                       | `agent_operators` (planejada)                                                                       |
| ----------------- | ------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------- |
| Dono              | `assistance` (ADR 0065, linha 48; GH-275, entrada 8)                                 | `access` (GH-285, entrada 8; issue #286)                                                            |
| Tela              | cartão na página do espaço, para `workspace:manage` (`workspace-screen.tsx:137-138`) | seção "Agentes" na mesma página                                                                     |
| Lê                | qualquer membro (GH-275, entrada 39)                                                 | não definido; escolha técnica: qualquer membro                                                      |
| Altera            | `workspace:manage`, com `If-Match`                                                   | `workspace:manage`                                                                                  |
| Primeira gravação | `untouched` com revisão 0, `If-Match: "0"`                                           | seguir o mesmo                                                                                      |
| No servidor       | conferida em cada pedido e antes de cada chamada                                     | conferida no cadastro, na publicação (parte 2), no encaminhamento (parte 4) e no executor (parte 6) |

Há uma tensão de justificativa: a GH-275, entrada 8, diz que "o `access` não guarda configuração de produto". A GH-285, entrada 8, aprovada pelo mantenedor às 10:56, põe a chave no `access` junto do cadastro. A decisão está tomada e não volta como pergunta. O ADR 0067 deve dizer o porquê: a identidade do agente mora no `access`, e todos os consumidores da chave já consultam o `access` (ADR 0024, sem ciclo).

## 4. Catálogo de perfis

- **Modelo**: uma entrada imutável por versão em `packages/contracts`, nome `<nome>.v<versão>.json`, com meta-esquema e `validate` (ADR 0044, linha 15; GH-285, entrada 13).
- **Leitores do catálogo de atividades hoje**:
  - Java: `apps/backend/process/build.gradle:87-108` e `apps/backend/run/worker/build.gradle:67-90` copiam as entradas e um `index.txt` para o classpath (o mesmo bloco repetido); `process/.../adapters/out/persistence/ClasspathActivityCatalog.java` e `run/worker/.../adapters/in/engine/ActivityCatalog.java` leem.
  - Go: `pnpm nx run contracts:sync-go` copia para `apps/backend/activity-worker/internal/catalog/entries`, lidas por `go:embed` (`internal/catalog/catalog.go:21-22`).
- **Perfis**: os leitores previstos são só Java (`access`, `process`, `agent-worker`). Não há leitor em Go, então não há `sync-go`. O BFF só repassa a rota de perfis do `access`.
- **A imutabilidade hoje é só convenção**: `activity-check.ts` e `check-contracts.ts` não comparam uma entrada com a versão anterior. O critério "versão nova não muda o agente" se cumpre porque o cadastro guarda o número da versão; editar a v1 no lugar passaria na esteira.

## 5. Página do espaço, diretório e BFF

- A lista de espaços é `ANY_SESSION` (`painel/layout/nav.ts:130-134`), e `GET /workspaces/{id}` devolve papéis, grupos e membros a qualquer membro (`core/application/service/ViewWorkspace.java`, `execute`, sem exigir permissão). "Quem participa vê o agente no diretório" cabe aí.
- O diretório da tela é a aba com grupos, cargos e unidades (`directory-panel.tsx`, `GROUP_KINDS`). O agente não é nenhum deles: entra como lista própria na aba, com o indicador "IA".
- O agente **não** entra em `ReferenceKind` nem em `directory-resolutions` (`core/domain/model/ReferenceKind.java`, `Directory.java`): essa resolução define os candidatos da tarefa e é usada pelo `run-worker` (`run/worker/.../adapters/out/rest/AccessClient.java`). Pôr o agente ali o tornaria candidato de tarefa de pessoa.
- O risco "limite de 400 KB do item" da parte 1 só existe se os agentes forem um item único. Com um item por agente, como os grupos, ele some.
- BFF: rotas novas em `access_routes.go`. A leitura do `openapi.yaml` do `access` pelo teste está em `access_directory_test.go:14` (rotas do diretório); não conferi que as demais rotas do `access` sejam comparadas com o contrato.

## 6. Correção #323

### 6.1 Causa, pela leitura

No `access`, a condição de gravação usa a versão lida **no mesmo pedido**, e nada do que a pessoa leu é comparado:

- `core/application/service/RenameWorkspace.java:30` resolve o estado, renomeia e grava; `Grants.java:125` (`renamedWorkspace`) parte do que acabou de ser lido.
- A versão é a do `@DynamoDbVersionAttribute` (`app/adapters/out/persistence/WorkspaceItem.java:117`, `RoleItem.java:91`) ou `AccessTable.versionIs` (`AccessTable.java:135`; `DynamoGroups.java:103`; `DynamoMemberships.java:101`).
- Nenhuma resposta leva a revisão (`WorkspaceResponse`, `WorkspaceDetailsResponse`, `RoleResponse`, `GroupResponse`, `MemberResponse` no `openapi.yaml`).

No `task`: `ChangeTaskPriority.java:45` lê e grava na mesma chamada, e `TaskResponse` não tem revisão. No `board`: `RemoveComment.java:50` só exige que o comentário exista (`DynamoComments.java`, `delete`, condição `PRESENT`), e `CommentResponse` não tem revisão.

### 6.2 Lista exata das rotas sem `If-Match` (`openapi.yaml`)

| Serviço | Rota                                                       | Caso de uso                 | Revisão existe?                                                        | Perde mudança?                                             |
| ------- | ---------------------------------------------------------- | --------------------------- | ---------------------------------------------------------------------- | ---------------------------------------------------------- |
| access  | `PATCH /workspaces/{id}`                                   | `RenameWorkspace:30`        | sim                                                                    | sim                                                        |
| access  | `DELETE /workspaces/{id}`                                  | `DeleteWorkspace:39`        | sim                                                                    | apaga sobre leitura velha                                  |
| access  | `PUT /workspaces/{id}/roles/{roleId}`                      | `UpdateRole:34`             | sim                                                                    | sim                                                        |
| access  | `DELETE /workspaces/{id}/roles/{roleId}`                   | `DeleteRole:39`             | sim                                                                    | apaga sobre leitura velha                                  |
| access  | `PUT /workspaces/{id}/groups/{groupId}`                    | `UpdateGroup:42`            | sim                                                                    | sim                                                        |
| access  | `DELETE /workspaces/{id}/groups/{groupId}`                 | `DeleteGroup:41`            | sim                                                                    | apaga sobre leitura velha                                  |
| access  | `PUT /workspaces/{id}/members/{personId}` (cria ou altera) | `AssignMember:49`           | sim, quando o vínculo existe                                           | sim                                                        |
| access  | `DELETE /workspaces/{id}/members/{personId}`               | `RemoveMember:39`           | sim                                                                    | apaga sobre leitura velha                                  |
| access  | `PUT /workspaces/{id}/members/{personId}/attributes`       | `ChangeMemberAttributes:56` | sim                                                                    | sim                                                        |
| access  | `PUT /platform-admins/{personId}`                          | `GrantPlatformAdmin:42`     | **não** (grupo do provedor; `Person` não tem versão, `Person.java:13`) | não: inclusão em conjunto                                  |
| access  | `DELETE /platform-admins/{personId}`                       | `RevokePlatformAdmin:42`    | **não**                                                                | não: retirada de conjunto                                  |
| access  | `PUT /me/recent-workspaces/{id}` (nova)                    | `SaveRecentWorkspace`       | lista da própria pessoa                                                | não                                                        |
| task    | `PUT /tasks/{taskId}/priority`                             | `ChangeTaskPriority:45`     | sim, não exposta                                                       | **sim**                                                    |
| task    | `DELETE /tasks/{taskId}/claims/current`                    | `ReleaseTask:43`            | sim, não exposta                                                       | quase não: só o titular devolve (`HumanTask.java:315-325`) |
| board   | `DELETE /cards/{cardId}/comments/{commentId}`              | `RemoveComment:50`          | sim, sempre a da criação                                               | **não reproduz**: o comentário só é criado e removido      |

`board` (36 de 37), `process` (8), `run` (1), `integration` (4) e `assistance` (1) já exigem ou conferem `If-Match` em `PUT`, `PATCH` e `DELETE`.

Pelo primeiro critério da issue, o que não se reproduz (comentário, administradores, espaços recentes e, em parte, a devolução) é registrado na issue com a prova. O segundo critério ainda pede a revisão em toda rota que altera ou remove: daí a decisão 1.

Fora da conta da issue: `POST /tasks/{taskId}/assignments` troca os candidatos e solta a posse (`AssignTask.java`, `HumanTask.reassign`), sem revisão: decisão 2.

### 6.3 O padrão dos outros serviços

| Serviço                               | Sem cabeçalho                                                   | Revisão velha             | `ETag`      | Onde                                                                                 |
| ------------------------------------- | --------------------------------------------------------------- | ------------------------- | ----------- | ------------------------------------------------------------------------------------ |
| process, run, integration, assistance | `428`                                                           | `412 precondition_failed` | entre aspas | `process/.../adapters/in/rest/IfMatch.java`; `assistance/.../RestHeaders.java:18-28` |
| board                                 | `400` (`@NotNull`) no `PATCH` e `DELETE`; opcional nos comandos | `412`                     | sem aspas   | `board/.../Revisions.java`; ADR 0037, linha 24; `CardTypesResource.java:121`         |

- Ordem no caso de uso: permissão, recibo, e só então alvo e precondição (ADR 0032, linha 54). A conferência da revisão entra no passo de execução do `KeyedCommand`, nunca antes do recibo, senão a repetição de um pedido que deu certo recebe `412`.
- O `If-Match` fica fora do resumo da chave (ADR 0032, linha 57; `IncomingRequest.hash()` usa método, caminho e corpo).
- No núcleo, o modelo é `revision.requireMatches(expected, "O quadro")` (`board/core/.../DeleteBoard.java:65`, `RemoveColumn.java:80`).

### 6.4 Pontos de mudança

1. **`access`**: `revision` nos cinco formatos de resposta e `ETag` onde o recurso é um só; `expected` nos comandos; `412` e `428` no `AccessError` e no `ErrorMapper`; `openapi.yaml`.
2. **`task`**: `revision` em `TaskResponse` (tela, lista e detalhe); conferência em `ChangeTaskPriority` e `ReleaseTask`.
3. **`board`**: `revision` em `CommentResponse` e `If-Match` no `DELETE`.
4. **Esteira**: `tools/ai/check-if-match.mjs` no molde de `check-idempotency.mjs`: todo `PUT`, `PATCH` e `DELETE` dos `openapi.yaml` declara `If-Match` ou uma dispensa `x-revision-exempt` com o motivo. Entra no `pnpm lint` e no `ci.yml`.
5. **BFF**: o repasse já leva o cabeçalho; só os testes.
6. **Painel**:
   - `ifMatch` em `painel/shared/api/access-{workspaces,roles,directory,members}-api.ts` (chamadas nas linhas 86 e 97; 55 e 66; 80, 91 e 106; 42 e 53), em `task-api.ts:290-320` e em `card-extras-api.ts:145`.
   - `espaco/stale-reading.ts` trata só `409` e `404`: falta o `412`.
   - **Armadilha**: `directory-panel.tsx:88,97` (`dialog.group`), `members-panel.tsx:46` (`dialog.member`) e `roles-panel.tsx:36` (`editing`) guardam uma **cópia** do item. Depois de reler, a nova tentativa mandaria a revisão velha para sempre (o mesmo defeito da GH-313, entrada 87, linha 632). Guardar o identificador e tirar a revisão da lista relida.
   - `stale-reading` é usado em quatro lugares (diálogos de grupo, de exclusão de grupo, de atributos e de membro). Papel e renomear ou excluir o espaço precisam do mesmo.
   - "Não perde o que foi digitado": a releitura não volta ao estado de carregando (`administracao/use-access-load.ts`), e o rascunho em `useState` se mantém. O `assistance-card.tsx` **não** serve de modelo neste ponto: o `key={load.settings.revision}` remonta o formulário e descarta o digitado.
7. **Simulado do e2e**: sai o conflito forçado (`e2e/access-service/access-world.ts:134-137` e `372-383`, chamado nas linhas 263 e 270; a issue citava `:356`, que era este bloco em `4dcfaefb8`) e entra a comparação de revisão; `task-handlers.ts:305,310` e `card-content-handlers.ts:163` passam a comparar. A exceção `undeclaredErrorSchema` (`e2e/openapi-service.ts:85,174`; `fake-access-service.ts:115`) só sai quando o `openapi.yaml` declarar todo erro que o simulado devolve.
8. **ADR e guias**: ADR 0032 ou 0033 (a regra da revisão nas APIs), `docs/guides/backoffice-api.md`, READMEs do `access`, `task` e `board`.

### 6.5 Quem mais chama essas rotas (passa a receber `428` se não mudar)

- `apps/backend/access/scripts/smoke-local.sh` (linhas 330 a 495) e `smoke-workspace-deletion.sh:287,360`.
- `PUT .../members/{personId}` ou outra alteração em: `assistance/scripts/smoke-local.sh:118`, `board/scripts/smoke-local.sh:239`, `integration/scripts/smoke-local.sh:277`, `process/scripts/smoke-local.sh:242`, `run/scripts/smoke-local.sh:157`, `smoke-journey.sh:282,298,300`, `smoke-migration.sh:257,273,275`, `task/scripts/smoke-local.sh:132,155`, `run/worker/scripts/prove-start.sh:183`, `smoke-activities.sh:203`. Os números vêm de busca por método e rota; cada linha não foi lida uma a uma.
- `backoffice-bff`: só repassa (`access_routes.go`, `task_routes.go:19,24`).
- Painel: os clientes citados em 6.4.
- Não achei chamada dessas alterações em outro serviço em tempo de execução: o `run-worker` só consulta.

## 7. Contradições

1. **Chave do espaço**: GH-275, entrada 8 ("o `access` não guarda configuração de produto") contra GH-285, entrada 8. Vale a GH-285, aprovada; registrar o porquê no ADR.
2. **"Campos e ações"**: a proposta, linha 28, manda a administradora definir no cadastro; as linhas 40 e 42 dão à identidade só ID, espaço, nome, situação e supervisão, e campos e ações ao perfil e à política da etapa. A #286 repete a linha 28. Virou a decisão 3.
3. **#323, critério contra realidade**: "toda rota que altera ou remove exige a revisão lida" não tem como valer para rotas sem revisão guardada. Virou a decisão 1.
4. **Padrão de revisão**: `board` (400, sem aspas, ADR 0037) contra os outros quatro (428, com aspas). Resolvido como escolha técnica (seção 8).
5. **Plano, parte 1**: "18 permissões" e "o `access` não tem configuração por espaço": o primeiro está desatualizado (21); o segundo segue verdadeiro para o `access`, mas já existe configuração por espaço no `assistance`.

## 8. Escolhas técnicas

| Escolha                                                                                                                                                                                                                                                                                                   | Por quê                                                                                                                                                                                                                | Fonte                                                     |
| --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------- |
| `access` e `task`: `428` sem cabeçalho, `412 precondition_failed` velho, `ETag` entre aspas, `revision` no corpo                                                                                                                                                                                          | padrão da maioria, e o painel já traduz `412` como conflito                                                                                                                                                            | `IfMatch.java`; `painel/shared/api/api-result.ts:59`      |
| Comentário: exigir o `If-Match` com a revisão dele, mesmo sem perda reproduzível                                                                                                                                                                                                                          | está no escopo da #323; custo de um campo                                                                                                                                                                              | issue #323                                                |
| Checagem nova no molde da de idempotência, com dispensa declarada no contrato                                                                                                                                                                                                                             | convenção do repositório                                                                                                                                                                                               | `tools/ai/check-idempotency.mjs`                          |
| Vínculo novo por `PUT members`: `If-Match: "0"`; vínculo existente exige a revisão                                                                                                                                                                                                                        | mesmo desenho da primeira gravação da chave do `assistance`                                                                                                                                                            | `AssistanceSettings.java:26-45`                           |
| Catálogo em `packages/contracts/agent-profiles/`, com meta-esquema, conferência no `validate` e uma lib Java que empacota e lê                                                                                                                                                                            | três leitores Java; repetir o bloco do `build.gradle` três vezes contraria o "vai para `packages/`"                                                                                                                    | `AGENTS.md` de `apps/backend`                             |
| Proposta para o passo 1.2, sem convenção anterior no repositório: a conferência recusar a alteração de uma versão publicada (por resumo gravado)                                                                                                                                                          | a imutabilidade hoje é só convenção                                                                                                                                                                                    | ADR 0044                                                  |
| Fornecedor do agente com o `InferenceProvider` de `packages/inference`                                                                                                                                                                                                                                    | reusar o que existe                                                                                                                                                                                                    | rule `process-enforcement`                                |
| Um item por agente, nome único no espaço                                                                                                                                                                                                                                                                  | molde dos grupos                                                                                                                                                                                                       | `GroupNameItem.java`                                      |
| Quem não tem `workspace:manage` vê no diretório: nome, "IA", situação, perfil e versão; o cadastro completo só com `workspace:manage`                                                                                                                                                                     | a #286 separa as duas leituras, e a modeladora (parte 2) precisa escolher o agente pelo nome                                                                                                                           | proposta, linha 29; #286                                  |
| `process`, `task` e `agent-worker` leem o agente por rota do `access`, com o token da pessoa ou o de máquina                                                                                                                                                                                              | já há rotas de máquina                                                                                                                                                                                                 | `MemberPermissionsResource.java:25`                       |
| Chave lida por qualquer membro                                                                                                                                                                                                                                                                            | mesma regra da `assisted_operations`                                                                                                                                                                                   | GH-275, entrada 39                                        |
| Confirmação da suspensão: fila `access-inbox` e função no `access-consumer`; o `access` guarda a situação "em andamento" e "suspenso". Alternativa descartada: o `task` guarda a confirmação e o BFF compõe as duas leituras (sem fila nova, mas o estado do agente fica partido e o alerta perde o dono) | o passo 7.2 já prevê "a confirmação de volta"; mudança de estado em outro serviço vai por mensagem. A fila não está detalhada no plano: quem orquestra pode levá-la ao mantenedor se quiser rever o tamanho da parte 7 | plano da parte 7, passo 7.2; ADR 0024; proposta, linha 93 |
| O painel guarda o identificador no diálogo e lê a revisão da lista relida; o aviso mostra o valor atual ao lado do digitado, e o próximo "Salvar" grava por cima, por vontade da pessoa                                                                                                                   | cumpre o critério da #323 sem tela nova                                                                                                                                                                                | `group-form-dialog.tsx:134`                               |

## 9. Decisões do mantenedor

### Decisão 1: rotas sem revisão a exigir (#323)

`PUT` e `DELETE /platform-admins/{personId}` e `PUT /me/recent-workspaces/{id}` não têm o que perder nem revisão guardada.

- **A) Dispensar as três, com o motivo no contrato e na issue.** Ganha: sem item novo na tabela, e a checagem cobra toda rota nova. Perde: o critério "toda rota" passa a ter três exceções.
- **B) Criar uma revisão para o conjunto de administradores (item novo no `access`).** Ganha: a tela de pessoas também avisa conflito. Perde: a revisão não vê mudança feita direto no grupo do provedor; mais item, rota e tela, sem perda que ela evite; `recent-workspaces` segue dispensada.
- **Recomendada: A.** Inclusão e retirada em conjunto não sobrescrevem nada.
- **Fonte**: issue #323, critério 2; `GrantPlatformAdmin.java:42`; `Person.java:13`.
- **Bloqueia**: o contrato e a checagem da #323, antes da parte 1.

### Decisão 2: a reatribuição da tarefa entra na #323?

`POST /tasks/{taskId}/assignments` troca os candidatos e solta a posse. Dois gestores: o último vence, e a posse de alguém cai sem aviso. A issue conta só prioridade e devolução.

- **A) Entra, com `If-Match` opcional no serviço e sempre enviado pelo painel.** Ganha: fecha a mesma falha onde ela mais pesa; segue o padrão dos comandos do `board` (ADR 0037, linha 24). Perde: escopo maior (serviço, painel, simulado); quem chama sem cabeçalho continua sem proteção.
- **B) Fica fora, registrada na issue.** Ganha: o escopo estimado. Perde: a perda silenciosa continua, e o agente (partes 3 e 4) mexe na posse.
- **Recomendada: A.**
- **Fonte**: `AssignTask.java`; `HumanTask.reassign`; escopo da #323.
- **Bloqueia**: o trabalho do `task` na #323.

### Decisão 3: o que a administradora escolhe em "campos e ações" no cadastro

O `access` não pode conferir campos de um processo (ADR 0024).

- **A) Um recorte do que o perfil declara** (leitura `justificativa`; escrita `finalidade` e `evidencia`; ações contribuir, pedir revisão, concluir). A política da etapa (parte 2) liga cada dado a um campo do processo. Ganha: cumpre a #286 e a interseção de autoridade, sem consultar o `process`; um agente pode ser mais restrito que o perfil. Perde: mais uma camada a configurar; o catálogo precisa de nomes lógicos de dados.
- **B) Nada no cadastro**: campos e ações vêm do perfil e da política. Ganha: cadastro mais simples, igual às linhas 40 e 42 da proposta. Perde: muda o escopo e o critério 1 da #286; não há restrição por agente.
- **C) Texto livre com os identificadores dos campos do processo.** Ganha: segue a linha 28 ao pé da letra. Perde: sem conferência no cadastro; vale para um processo só; erro aparece apenas na publicação.
- **Recomendada: A.**
- **Fonte**: proposta, linhas 28, 40, 42, 46 e 56; issue #286.
- **Bloqueia**: 1.1 (ADR) e 1.2 (formato do perfil).

### Decisão 4: a supervisora sai do espaço ou é desativada

`RemoveMember` hoje tira a pessoa do espaço e dos grupos, e nenhuma fonte diz o que acontece com o agente que ela supervisiona.

- **A) Recusar a remoção (`409`) enquanto ela supervisiona um agente; a desativação da pessoa segue, e o agente sem supervisora ativa não recebe tarefa até a troca.** Ganha: a regra "supervisora é membro ativo" vale sempre; segue o padrão de `ROLE_IN_USE`; desativação, que é de segurança, nunca trava. Perde: um passo a mais para remover a pessoa.
- **B) Suspender o agente automaticamente.** Ganha: remoção sem trava. Perde: interrompe trabalho sem pedido de ninguém; até a parte 7 não existe suspensão.
- **C) Deixar o agente ativo sem supervisora, só sinalizado.** Ganha: nada trava. Perde: agente operando sem responsável, contra a proposta.
- **Recomendada: A.**
- **Fonte**: critério 2 da #286; `RemoveMember.java:39`; `ErrorMapper.java` (`ROLE_IN_USE`).
- **Bloqueia**: 1.3 (regra do núcleo) e a medida de recusas (1.7).

## 10. Riscos

- **Ordem com a sessão jarvis**: a #323 no `board` toca `painel/app/(painel)/quadro/details/comments-section.tsx:98`, na pasta em que ela trabalha, além de `board-commands.ts` e `card-extras-api.ts`. Combinar antes de abrir o agente.
- **Ordem no pacote**: a #323 muda contrato de três serviços e o painel; os roteiros do Floci da lista 6.5 quebram se não forem junto.
- **`412` por mudança alheia no `task`**: a revisão da tarefa muda também com conferência de campo, prioridade e pausa. Quem devolve a própria tarefa pode receber `412` sem ter disputa real; a tela precisa reler e repetir com um clique.
- **`revision` nova nas respostas**: o conferidor do e2e e o BFF validam contra o `openapi.yaml`; o campo entra no contrato junto.
- **Agente e exclusão do espaço**: os agentes ficam guardados com o espaço excluído; a leitura por máquina precisa negar espaço excluído.
- **Fila nova na parte 7**: não está no plano nem nos pontos da #292.
- **Catálogo editável no lugar**: sem a conferência por resumo, uma edição da v1 muda agentes já cadastrados.

## 11. A conferir rodando

- O `access` hoje responde `200` a duas edições seguidas do mesmo papel com leitura velha (o teste que deve falhar antes da correção). A causa está lida no código; o comportamento não foi executado.
- Duas mudanças de prioridade da mesma tarefa com leitura velha.
- Se o e2e passa sem `undeclaredErrorSchema` depois de o contrato declarar os erros.
- Se o diálogo do painel mantém o rascunho e manda a revisão nova depois de um `412`.
- Rota nova do agente publicada pela API do `access` no Floci (ADR 0066) e alcançada pelo BFF.
- Fila `access-inbox` com o `access-consumer` no Floci.
- A lista de linhas dos roteiros de 6.5.

## 12. Não conferido

- O corpo completo de `ErrorMapper` dos serviços `board` e `run` e os testes do `access` (só os nomes).
- Os detalhes de posse, contrato de execução e mensagens das seções 4 e 5 da proposta ficam com os levantamentos da posse e da execução. A linha do `access` (linha 102) confere com o desenho daqui: cadastro com supervisora e perfil, vínculo humano preservado e permissão separada da elegibilidade.
- O levantamento da GH-313 (`desenho-acesso.md`, `pedidos/` e `retornos/`) foi só pesquisado por `If-Match`, `assignments` e `platform-admins`, sem achado que decida as questões 1 e 2.
- Os planos das partes 3 a 6, 8 e 9, que são dos outros pedidos.
