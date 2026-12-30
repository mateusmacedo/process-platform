# Retorno do devops: a política e os smokes do `access` (passo 1)

Sem commit, sem `apply`, sem container, sem deploy. Nada em `apps/backend/access/src`, `core`, `consumer` nem `packages/idempotency` foi editado.

## Arquivos alterados

- `infra/terraform/envs/local/access/main.tf`: política da tarefa.
- `infra/terraform/envs/local/access/tests/access.tftest.hcl` (novo).
- `infra/terraform/envs/local/access/project.json`: o target `test` roda também o teste do env, com as entradas dele.
- Smokes: `access/scripts/{smoke-local,smoke-workspace-deletion}.sh`, `backoffice-bff`, `board`, `integration`, `process`, `run` e `task` em `scripts/smoke-local.sh`, `run/scripts/{smoke-journey,smoke-migration}.sh`, `run/worker/scripts/{prove-start,smoke-activities}.sh`.
- `README.md` da raiz: linha do `idempotency` na árvore.

## 1. Política do `access`

Chamadas em `apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/` (número da linha):

| Ação                            | Chamada                                                                                                                              | Antes             |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | ----------------- |
| `GetItem`                       | `DynamoPeople` 69, 76, 88, 103; `DynamoWorkspaces` 83; `DynamoGroups` 66; `DynamoMemberships` 63; `DynamoReceipts` 42                | tinha             |
| `PutItem` (inclui transação)    | `addPutItem` e `putItem` em `DynamoPeople`, `DynamoWorkspaces`, `DynamoGroups`, `DynamoMemberships`, `DynamoRoles`, `DynamoReceipts` | tinha             |
| `DeleteItem` (inclui transação) | `DynamoRoles` 59, 85; `DynamoGroups` 90 a 144; `DynamoMemberships` 111                                                               | tinha             |
| `UpdateItem`                    | `DynamoPeople` 165, 185, 199 e `addUpdateItem` 215                                                                                   | **faltava**       |
| `Scan` (tabela)                 | `DynamoPeople` 276                                                                                                                   | **faltava**       |
| `Query` (tabela)                | `DynamoRoles` 39; `DynamoGroups` 58; `DynamoMemberships` 73                                                                          | tinha             |
| `Query` (índice `gsi1`)         | `DynamoWorkspaces` 143, 162; `DynamoMemberships` 81                                                                                  | tinha (`index/*`) |

- `ConditionCheckItem`: nenhuma transação do `access` usa `ConditionCheck` (busca em `access/src/main` e em `outbox/TransactionActions.java`, que só monta `put`).
- Cognito: as 8 ações concedidas batem com as 8 chamadas de `CognitoIdentityAdministration` (linhas 79 a 173). Nada falta e nada sobra.
- **O que a política dava e o código não usa**: `GetItem`, `PutItem` e `DeleteItem` no índice, e qualquer índice além do `gsi1` (a tabela também tem o `gsi3`, `envs/local/data/main.tf:66-68`, que só o consumidor varre).

## 2. Teste do Terraform

`tests/access.tftest.hcl`, `run "task_policy_matches_the_calls_of_the_service"`: conjunto exato de ações por recurso (tabela, `index/gsi1`, diretório) e lista fechada de recursos.

Vermelho antes da correção (resumo):

```text
Na tabela, o access usa GetItem, PutItem, UpdateItem, DeleteItem, Query e Scan.
  - actual: DeleteItem, GetItem, PutItem, Query
  + faltavam: Scan, UpdateItem
No índice, o access só consulta.
  - actual: DeleteItem, GetItem, PutItem, Query
Failure! 0 passed, 1 failed.
```

Segundo vermelho, ao trocar `index/*` por `index/gsi1` só no teste: `Failure! 0 passed, 1 failed.`

Verde: `Success! 8 passed` (módulo `private-http-api`) e `Success! 1 passed` (env), pelo comando do target `test`; `terraform validate`, `terraform fmt -check`, `tflint` e `biome format` do `project.json` ok.

## 3. Outros serviços (só leitura): nenhuma ação faltando nas chamadas rastreadas

| Role                                                                                    | Concedido                                                                                 | Chamadas conferidas                                                                                                                                                                                                                                     | Falta   |
| --------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------- |
| `board` API (`board/serverless.yml:87-99`)                                              | Get, Put, Update, Delete, ConditionCheck, Query; S3 Put, Get, Delete                      | `board-persistence`; `S3AttachmentFiles` 46, 56, 66. O `Scan` (`DynamoCapacityWaits` 96, `DynamoStartOccurrences` 206) só é chamado pelas reconciliações do consumidor                                                                                  | nenhuma |
| `board` consumer (`board/consumer/serverless.yml:66-112`)                               | Get, Query, Put, Delete, ConditionCheck, Update, Scan `gsi2` e `gsi3`                     | `Scan` no `gsi2` (`BY_NAME_INDEX`) e no `gsi3` (`OutboxSweep` 80)                                                                                                                                                                                       | nenhuma |
| `process` (`process/serverless.yml:89-108`)                                             | Get, Put, Update, Delete, ConditionCheck, Query; S3 Put, Get; segredo Create, Put, Delete | `S3DraftDocuments` 55, 67; `SecretsManagerConnectionSecrets` 40, 50, 58; sem `Scan`                                                                                                                                                                     | nenhuma |
| `run` API (`run/serverless.yml:72-75`)                                                  | Get, Put, Delete, Query                                                                   | o único `ConditionCheck` do `run-persistence` é `CommandRecords:148`, alcançado só por `DynamoRuns.create` (129), chamado por `RecordRunStart`, `RecordChildRun` e `MigrationConductor`, montados só no worker                                          | nenhuma |
| `run` worker (`services.auto.tfvars:75-79`)                                             | Get, Put, Delete, ConditionCheck, Query; SQS                                              | `run-persistence` sem `UpdateItem`; `InboxPoller` 165, 201, 308                                                                                                                                                                                         | nenhuma |
| `task` API (`task/serverless.yml:84-102`)                                               | Get, Put, Delete, Query, Update; S3 Put, Get, PutObjectTagging; segredo Get               | `task-persistence` sem `ConditionCheck` (`DynamoTasks:179`); `S3TaskFileContents` 71, 114, 121                                                                                                                                                          | nenhuma |
| `task` consumer (`task/consumer/serverless.yml:56-90`)                                  | Get, Put, Delete, Query, Update, Scan `gsi3`, PutEvents, SQS                              | `task-persistence` e `outbox`                                                                                                                                                                                                                           | nenhuma |
| `integration` API (`integration/serverless.yml:85-112`)                                 | Get, Put, Update, Delete, ConditionCheck, Query; segredos; Cognito                        | `integration-persistence`; `CognitoMachineClients` 49, 67, 83                                                                                                                                                                                           | nenhuma |
| `integration` consumer (`integration/consumer/serverless.yml:68-131`)                   | Get, Put, Query, Update, Scan `gsi3`, SQS, segredo Get, Cognito Delete e Describe         | casos de uso: `FanOutEvent`, `AttemptDelivery`, `ShutDownWorkspace`, `SweepDueDeliveries`. `disable` é `PutItem` simples (`DynamoInboundIntegrations` 196, `DynamoWebhookSubscriptions` 126); não chega a `delete`, `conditionCheck` nem `deleteSecret` | nenhuma |
| `run` e `access` consumers (`serverless.yml:53-76`)                                     | Update, Scan `gsi3`, PutEvents, stream, SQS                                               | só `outbox`                                                                                                                                                                                                                                             | nenhuma |
| `activity-worker` (ECS: `services.auto.tfvars:115-128`; Lambda: `serverless.yml:79-91`) | Get, Put, Update, Delete; segredo Get; SES                                                | `internal/dynamo/*.go`; `connector.go:67`                                                                                                                                                                                                               | nenhuma |

**Não conferido** no item 3: o índice de cada `Query` contra os ARNs de `index/` das roles (conferi só os de `Scan`); os ARNs e prefixos de S3, segredos, filas e barramento; o `backoffice-bff` (sem DynamoDB; vi só que há uma chamada de `AdminInitiateAuth`, `AdminRespondToAuthChallenge` e `AdminUserGlobalSignOut`, as três concedidas). O rastreio foi por busca textual e leitura dos chamadores, não por análise de bytecode.

## 4. Chaves nos smokes

Toda gravação no `access` leva `Idempotency-Key`; busca final por `POST`, `PUT`, `PATCH` e `DELETE` ao `access` sem chave: nenhuma. `bash -n` ok nos 12 scripts alterados.

- `access/scripts/smoke-local.sh`: helper `write <método> <caminho> <nome>`; `send_json` passa a receber o nome. Um nome por pedido; as 5 renomeações em paralelo têm uma chave cada.
- **Repetição**: passo novo que repete `criar workspace` com a mesma chave e o mesmo corpo e exige `201` e o mesmo `id`. Fonte do `201` na repetição: `WorkspacesResource.java:84-94` (`@ResponseStatus(CREATED)` fixo).
- BFF: usa o `write_panel` que já existia; a rota `/access/workspaces` passa pelo `accessRelay`, e o `relay.go:69` repassa o cabeçalho.
- A conta de administração local não passa por rota do `access`: é `aws_cognito_user` em `envs/local/backoffice/admin.tf:9-24`.

## Decisões

1. **Índice da política**. Opções: a) só acrescentar `UpdateItem` e `Scan` e relatar a sobra; b) separar o índice com `Query` em `index/*`; c) `Query` só em `index/gsi1`. **Escolhida: c**. Porquê: "cada uma só no recurso que usa" (pedido) e "vence a mais segura" (`acesso-regras.md`); `GetItem`, `PutItem` e `DeleteItem` não existem sobre índice, e `AccessTable.INDEX` é `gsi1` (`AccessTable.java:54`). Custo: índice novo consultado pelo `access` exige mudar a política.
2. **`Scan`**. Opções: a) junto das ações da tabela; b) statement próprio. **Escolhida: a**, mesmo recurso.
3. **Onde fica o teste**. Opções: a) `tests/` no env; b) mover a política para um módulo; c) teste em `tools/`. **Escolhida: a**: a política é do env, e o pedido aponta "o teste dele". É o primeiro `tftest` fora de `modules/`.
4. **Prova da repetição no smoke**. Opções: a) um caso em `criar workspace`; b) nenhum. **Escolhida: a** (o pedido cita "o caso que prova a repetição", e não havia um).
5. **Nome das chaves**. Padrão de cada script (`<prefixo>-<run_id>-access-<nome>`); `run` e `task` `smoke-local` não têm `run_id` e usam o e-mail único da rodada.

## Sem prova

- Nenhum smoke rodou (rodam no fim da entrega).
- A política nunca é cobrada pelo Floci; só o `tftest` a confere.
- O teste compara com uma lista escrita à mão: uma chamada nova do SDK no código não o derruba (a entrada 54 fala em comparar com o código).
- `pnpm nx` não rodou (é de quem orquestra).

## Para quem orquestra

- Rodar: `pnpm nx test infra-local-access`, `pnpm format:check`, `pnpm lint`.
- `node tools/ai/check-legacy-name.mjs` acusa o nome antigo (caminho absoluto) em `plans/backend/GH-313-levantamento/pedidos/{acesso-backend-2,acesso-devops-1,acesso-qa-2}.md:3`. Se esses arquivos forem commitados, o `pnpm lint` falha.
- Fora do meu escopo: `infra/terraform/README.md:54` diz que o `test` do `access` roda só o `private-http-api`; agora roda também o teste do env. A seção "Smoke" de `apps/backend/access/README.md` pode citar o passo da repetição.
