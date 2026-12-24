# Fatia 9.2, serviço de tarefas: vários donos potenciais na tarefa (#228)

Nada foi compilado, testado nem formatado: a validação é da sessão que orquestra. Nenhum commit, add nem stash.

## O que foi feito

1. **Domínio** (`task-core`): `TaskCandidates` (de 1 a 20 `TaskAssignee`, sem repetição, na ordem da chave; `anyone` só sozinho) no lugar do responsável único do `HumanTask`; `TaskAssignee.Group` para grupo, cargo e unidade (`GroupRef`, com `GroupKind` e `GroupId`); `WorkspaceMember` e `Caller` com os agrupamentos. `isEligible` responde por qualquer candidato.
2. **Casos de uso**: `AssignTask` recebe a lista e confere cada pessoa (até 4 consultas de cada vez); `ListMyTasks` pede as chaves dos agrupamentos; `FindEligibleTasks` (novo) diz por quais tarefas quem pede responde; `Callers` lê os papéis e os agrupamentos só quando algum candidato depende deles.
3. **Access**: `AccessClient.Member` ganhou `groups` (lista de `{kind, id}`; nulo vale vazio) e `AccessPeople` os traduz. Os atributos de membro não são lidos (o `task` não os usa).
4. **Persistência**: `CandidateItem` (novo), um item esparso por candidato além do primeiro, no `gsi4` que já existe; a caixa junta as partições sem repetir a tarefa; a reatribuição apaga, na mesma transação, os lugares que a tarefa deixou.
5. **API**: `POST .../assignments` recebe `candidates`; toda tarefa devolvida traz `candidates` e `eligible`, montados num ponto só (`TaskReplies`), inclusive na resposta repetida pela chave.
6. **Fatos**: `task.assigned.v1` e `task.inherited.v1` levam `candidates`, a lista das chaves.
7. **Permissão**: `dynamodb:DeleteItem` nas roles do `task` e do `task-consumer` (já usado por `board` e `integration`).
8. Contrato OpenAPI à mão, READMEs do `task` e da `task-persistence`, os dois guias nas linhas do `task` e o `smoke-local.sh` do `task`.

O contrato `task.dispatched.v1` não mudou: a tarefa despachada continua com um responsável, e o consumidor segue recusando `group` nele (teste que já existia).

## Contrato final

### Pedido de reatribuição

`POST /v1/workspaces/{workspaceId}/tasks/{taskId}/assignments` (no BFF, `POST /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/assignments`), com `Idempotency-Key` e `tasks:assign`.

```json
{
  "candidates": [
    { "kind": "person", "id": "p-1" },
    { "kind": "role", "id": "role-1" },
    { "kind": "group", "id": "g-1" },
    { "kind": "position", "id": "g-2" },
    { "kind": "unit", "id": "g-3" }
  ]
}
```

- Lista completa: substitui os candidatos que a tarefa tinha e a solta de quem a assumiu. De 1 a 20 itens; os repetidos contam uma vez, mas o limite de 20 vale para o que vem no pedido.
- Qualquer membro: `{"candidates":[{"kind":"anyone"}]}`, sozinho e sem `id`.
- O corpo antigo (`{"kind","id"}` na raiz) agora responde `400 invalid_input`.
- `200` com a tarefa. Os mesmos candidatos numa tarefa livre não mudam nada.
- `400 invalid_input`: lista ausente, vazia ou com mais de 20; `kind` desconhecido; sem `id` onde precisa; `id` em `anyone`; `anyone` com outro candidato.
- `422 assignee_not_member`: alguma pessoa indicada não participa do espaço. Agora traz `error.fields`, um item por pessoa, com `name` igual ao ID da pessoa. Nada é gravado.
- Os demais iguais: `403 forbidden`, `404 not_found`, `409` `task_closed`, `task_superseded`, `task_expired`, `idempotency_key_reused` e `conflict`.
- **Nenhum `code` novo.** `not_eligible` (assumir) e `not_assignee` (decidir) valem agora também para grupo, cargo e unidade: o texto do painel precisa citá-los.

### Tarefa na resposta

Em `GET .../tasks`, `GET .../me/tasks`, `GET .../tasks/{taskId}`, assumir, devolver, reatribuir e priorizar:

- **Sai** `assignee`.
- **Entra** `candidates`: lista de `{"kind": "person"|"role"|"group"|"position"|"unit"|"anyone", "id": texto ou null}`. Nunca vazia nesta fatia; `id` nulo só em `anyone`. A ordem é a da chave gravada (grupo, pessoa, cargo, papel, unidade e, dentro de cada um, pelo ID).
- **Entra** `eligible`: booleano, sempre presente. Diz se quem pede responde pela tarefa, pela regra que assume e decide. Vale também para quem tem `tasks:assign`. Não diz se a tarefa está livre, no prazo ou pausada, nem se a pessoa tem `tasks:complete`: isso a tela continua conferindo.
- O recibo da decisão (`202`) não leva `eligible`.
- O nome do agrupamento sai de `groups` do `GET /access/workspaces/{id}`, por `kind` e `id`.

Na caixa, a tarefa que chega por mais de um candidato vem uma vez só. Uma página pode vir com menos de 20 tarefas, até nenhuma, e ainda ter `nextCursor`. Se a pessoa ganhar um papel ou agrupamento entre duas páginas, uma tarefa já entregue pode voltar: junte as páginas pelo `taskId`.

### Fatos no histórico

- `task.assigned.v1`: `{"taskId", "candidates": ["GROUP#g-1", "PERSON#p-1"]}`. Chaves: `PERSON#<id>`, `ROLE#<id>`, `GROUP#<id>`, `POSITION#<id>`, `UNIT#<id>` ou `ANYONE`.
- `task.inherited.v1`: `{"taskId", "predecessorId", "candidates": [...], "priority"}`.
- **Gravados antes**: têm `assignee`, texto com uma chave, no lugar de `candidates`; a rota os devolve como foram gravados. Quantos são: o tamanho de `candidates` quando é lista, senão 1. `ANYONE` quer dizer qualquer membro.

## Decisões

Todas foram escolha minha; as opções valem para o relatório de decisões.

1. **Tipo do conjunto.** A) `TaskCandidates`, um valor próprio no `HumanTask`; ganha regra e limite num lugar só e aceita o conjunto vazio da 9.4; perde a edição de muitos testes. B) `TaskAssignee` composto; ganha menos edição; perde uma chave que não serve ao índice. **Escolhida**: A. Fonte: D25; `TaskAssignee.java`, em que `key()` é a chave do `gsi4`.
2. **Item por candidato: referência ou cópia (D25).** A) Só as chaves do índice e o id, com leitura da tarefa ao montar a caixa; ganha transação pequena; perde até 20 leituras por página, 4 de cada vez. B) Cópia da tarefa; ganha leitura direta; perde o formulário repetido até 20 vezes, com o limite de 4 MB por transação. **Escolhida**: A. A leitura forte também descarta o lugar que o índice eventual trouxe atrasado.
3. **O primeiro candidato fica no item da tarefa.** A) Sim, e os outros em itens próprios; ganha a tarefa de um candidato gravada como antes, sem item a mais; perde dois caminhos na leitura. B) Um item por candidato, sempre; ganha uniformidade; perde escrita em toda tarefa e a leitura do que já está gravado. **Escolhida**: A.
4. **Como apagar os lugares antigos.** A) Ler os gravados na troca de candidatos e apagar na transação; ganha um núcleo que não sabe do índice; perde uma leitura por troca. B) O fato levar os candidatos anteriores; ganha nenhuma leitura; perde um dado a mais no fato só para a tabela. C) Deixar e filtrar na leitura; perde lixo no índice. **Escolhida**: A. A condição da revisão barra a disputa. Pede `DeleteItem` na role.
5. **Onde nasce o `eligible`.** A) Caso de uso próprio, chamado num ponto da API; ganha a mesma conta em toda resposta, inclusive na repetida; perde uma consulta ao `access` quando quem distribui abre tarefa de papel ou agrupamento (uma por pedido). B) Cada caso de uso devolver a tarefa com a marca; perde a mudança em seis casos de uso, e a resposta repetida ficaria de fora. **Escolhida**: A. Consequência: se o `access` cair depois da gravação, a resposta é `500` com a mudança gravada; repetir com a mesma chave devolve a tarefa.
6. **`assignee` sai da resposta e do pedido.** A) Trocar por `candidates`; ganha um campo só; perde a compatibilidade, e a tela muda na mesma entrega. B) Manter os dois; perde um `assignee` que mostraria um candidato entre vários. **Escolhida**: A. O `board`, o outro cliente, não lê o campo (`TaskClient.java`).
7. **Fatos com chaves em texto.** A) Lista das chaves; ganha o formato do `assignee` de antes; perde a separação de tipo e id. B) Lista de `{kind, id}`; ganha o formato da API; perde a igualdade com os fatos gravados. **Escolhida**: A. O `task.inherited.v1` mudou junto, porque a tarefa herda todos.
8. **Papel, grupo, cargo e unidade não são conferidos na reatribuição. Precisa do mantenedor.** A) Manter como o papel já era; ganha a convenção e nenhuma consulta nova; perde: um agrupamento apagado, ou o `kind` trocado, deixa a tarefa sem quem a assuma, e só quem distribui a vê. B) Conferir pelo `GET /workspaces/{id}` do `access`; ganha a recusa na hora; perde uma consulta maior por reatribuição, um `code` novo e uma regra diferente da abertura. **Escolhida**: A. Fonte: o comentário do `AssignTask` e o limite descrito na seção 4.11 do desenho.
9. **`assignee_not_member` diz quem.** A) `fields` com o ID de cada pessoa; ganha a marca na tela; perde o uso de `fields` fora dos campos de formulário. B) Só o `code`; perde: com 20 candidatos, ninguém sabe qual saiu. **Escolhida**: A.
10. **Tipo de agrupamento desconhecido na resposta do `access`.** A) Deixar de fora; ganha a caixa de pé se o `access` criar um tipo antes do `task`; perde o aviso. B) Falhar; perde a caixa inteira da pessoa. **Escolhida**: A, porque nenhuma tarefa pode citar um tipo que o `task` recusa.
11. **Tarefa repetida entre páginas** quando a pessoa ganha um agrupamento no meio da leitura. A) Aceitar e documentar; B) guardar no cursor o que já foi entregue, com um cursor maior e mais regra. **Escolhida**: A.

## Observabilidade

- **Fato**: `task.assigned.v1` e `task.inherited.v1` com a lista, na outbox, no registro de mudanças e no histórico, na transação da tarefa (`EventBodies.java`).
- **Log**: nenhuma linha nova. O fato é o registro durável, e a recusa sai no status da `request_completed`. A falha do `access` vira `500`, com a causa no log uma vez, como antes.
- **Medida**: nenhuma nova. A `HumanWaitTime` continua valendo para a tarefa assumida por agrupamento. A `UnassignedTasks` é da 9.4.
- **Trace**: os spans das rotas e da consulta ao `access`, que já existem. O DynamoDB não aparece no trace; a demora da caixa se vê no p95 da rota.
- **Tela**: fica para o agente do painel (abaixo).

## Não testado

Tudo. Em especial:

- a compilação dos quatro projetos;
- a remoção e a gravação dos lugares na mesma transação no Floci, e a permissão `DeleteItem` nas roles;
- a continuação de uma partição do `gsi4` a partir de um lugar de candidato;
- o `openapi.yaml`: foi escrito à mão, e o `pnpm nx build task` o regrava. Confira o diff, principalmente a ordem de `maxItems` e `minItems` e a quebra das descrições.

## Não conferido

- Como o Floci trata a chave de início do índice quando o item da tabela já mudou (na AWS, ela não precisa existir).

## Testes que já existiam e mudaram

- `task.assignee()` virou `task.candidates()` e `reassign` recebe `TaskCandidates`: o tipo mudou, a asserção é a mesma.
- `TaskValuesTest`: `GROUP#g-1` era o exemplo de chave desconhecida e agora é válida; o exemplo passou a ser `TEAM#t-1`.
- `TaskAssignmentsResourceTest`: reescrito para o corpo novo; o caso que recusava `group` passou a recusar `organization`.
- `EventBodiesTest` e `TaskHistoryRecordsTest`: o corpo novo dos dois fatos.
- `MockedDynamo`: `puts()` ignora as remoções, e entraram `actions()` e `deletes()`.

## Necessário fora da minha lista

1. `apps/backend/run/scripts/smoke-migration.sh`, linhas 397, 447 e 448: lê `.assignee` da tarefa. Trocar por `.candidates`. Sem isso o roteiro **passa sem conferir nada**, porque compara nulo com nulo.
2. Painel e e2e (agente da tela): `task-contract.ts`, `task-contract-readers.ts`, `task-api.ts`, `task-api-fake-rules.ts`, `task-handling.ts` (usar `eligible` e apagar a regra repetida), `task-table.tsx`, `task-facts.tsx`, `reassign-dialog.tsx`, `use-reassignment.ts`, `use-task-commands.ts`, `use-step-tasks.ts`, `task-activity-text.ts` (quantos candidatos, nos dois fatos e nos antigos), `task-errors.ts` (`not_eligible`, `not_assignee` e `assignee_not_member`); no e2e, `task-handlers.ts`, `task-claims.ts`, `task-expiry.ts` e `process-task-assignment.spec.ts`.
3. `apps/frontend/backoffice/AGENTS.md`: diz que o painel repete a regra do `task` em `task-handling.ts`.
4. `infra/terraform/envs/local/data/main.tf`, comentário da tabela do `task` (linha 161): o `gsi4` é por candidato, e não só pessoa, papel ou qualquer membro. Só comentário; nenhum recurso muda.
5. `apps/backend/backoffice-bff/cmd/backoffice-bff/task_routes_test.go`, linha 225: usa o corpo antigo como exemplo. O BFF só repassa, então o teste deve continuar passando.
6. O ADR novo da parte (seção 4.9 do desenho) cobre estas decisões.

## Validação a rodar

Pela trava e pelo `heavy-run`, uma por vez:

```bash
./gradlew --no-daemon :task-core:spotlessApply :task-persistence:spotlessApply :task:spotlessApply :task-consumer:spotlessApply
./gradlew --no-daemon :task-core:testClasses :task-persistence:testClasses :task:testClasses :task-consumer:testClasses
./gradlew --no-daemon -Pcoverage :task-core:test :task-persistence:test :task:test :task-consumer:test
GRADLE_OPTS=-Dorg.gradle.daemon=false pnpm nx build task   # regrava o openapi.yaml: conferir o diff
pnpm format:check
```

No fim da entrega, com o Floci: `pnpm nx deploy access`, `pnpm nx deploy task-consumer`, `pnpm nx deploy task` (as roles ganham `DeleteItem`) e `pnpm nx smoke task`. Pela tela: reatribuir a um grupo e a duas pessoas, ver a tarefa uma vez só na caixa de quem está nos dois, assumir, reatribuir de novo e ver que ela some da caixa de quem saiu.

## Arquivos criados

- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/FindEligibleTasks.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/GroupId.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/GroupKind.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/GroupRef.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/TaskCandidates.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/FindEligibleTasksTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/domain/model/TaskCandidatesTest.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskReplies.java`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/CandidateItem.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/CandidateItemTest.java`

## Arquivos alterados

Em `docs/guides/` só mexi nas linhas do `task`; as do `access` são do outro agente.

- `apps/backend/task/README.md`
- `apps/backend/task/consumer/serverless.yml`
- `apps/backend/task/consumer/src/test/java/dev/processplatform/task/consumer/adapters/in/queue/CommandsHandlerTest.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/TaskError.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/AssignTask.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/Callers.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/ListMyTasks.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/SupersedeMigratedTasks.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/Caller.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/HumanTask.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/TaskAssignee.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/TaskFact.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/model/WorkspaceMember.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/port/out/People.java`
- `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/port/out/Tasks.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/TaskErrorTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/TaskSamples.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/AssignTaskTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/ClaimTaskTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/ListMyTasksTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/ListTasksTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/OpenTaskTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/SupersedeMigratedTasksTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/TaskFileUseCasesTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/application/service/ViewTaskTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/domain/model/HumanTaskAttributesTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/domain/model/HumanTaskClaimsTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/domain/model/HumanTaskTest.java`
- `apps/backend/task/core/src/test/java/dev/processplatform/task/core/domain/model/TaskValuesTest.java`
- `apps/backend/task/core/src/testFixtures/java/dev/processplatform/task/core/application/service/FakePeople.java`
- `apps/backend/task/core/src/testFixtures/java/dev/processplatform/task/core/application/service/InMemoryTasks.java`
- `apps/backend/task/openapi/openapi.yaml`
- `apps/backend/task/scripts/smoke-local.sh`
- `apps/backend/task/serverless.yml`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/AssignmentRequest.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/MyTasksResource.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskAssignmentsResource.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskClaimsResource.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskPriorityResource.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TaskResponse.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TasksResource.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/in/rest/TasksResponse.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/out/rest/AccessClient.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/adapters/out/rest/AccessPeople.java`
- `apps/backend/task/src/main/java/dev/processplatform/task/config/UseCases.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/AuthenticationTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/ErrorMapperTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/FakeAccessServer.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/MyTasksResourceTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/PermissionMatrixTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/ResourceTestBase.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/TaskAssignmentsResourceTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/TaskClaimsResourceTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/in/rest/TasksResourceTest.java`
- `apps/backend/task/src/test/java/dev/processplatform/task/adapters/out/rest/AccessPeopleTest.java`
- `docs/guides/backoffice-api.md`
- `docs/guides/permissoes-por-rota.md`
- `packages/task-persistence/README.md`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoTasks.java`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/EventBodies.java`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/TaskInbox.java`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/TaskItem.java`
- `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/TaskTable.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTaskActivitiesTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTaskInboxTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoTasksTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/EventBodiesTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/MockedDynamo.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/TaskHistoryRecordsTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/TaskItemTest.java`
- `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/TaskSamples.java`
