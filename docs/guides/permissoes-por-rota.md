# Guia: permissões por rota

Cada serviço confere, a cada pedido, quem é a pessoa e o que ela pode fazer no workspace da rota; a checagem fica no serviço, e não no painel nem no BFF ([ADR 0033](../adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). Este guia é a matriz de todas as operações do OpenAPI de cada serviço: a permissão que libera a rota, o que recebe quem não a tem e as regras que valem além dela.

As permissões são as 17 do catálogo do `access` (`Permission.java` do `access-core`, servido em `GET /permissions`). Os serviços de domínio leem as do workspace do pedido no `GET /me` do `access` e ignoram as que não são deles.

## Como a matriz é garantida

Cada serviço Java tem um `PermissionMatrixTest` em `src/test` (no pacote `adapters/in/rest`), com a matriz numa tabela do próprio teste. Ele:

1. lê o OpenAPI que a aplicação serve (`GET /q/openapi?format=json`, o mesmo documento que o build grava em `openapi/openapi.yaml`) e falha se uma operação não tem linha na matriz, ou se uma linha não tem operação: rota nova sem linha quebra o teste;
2. chama cada rota com uma pessoa que tem todas as permissões do catálogo menos a exigida e confere o `403` com o `code` `forbidden`; quando a rota exige duas permissões, tira uma de cada vez;
3. chama cada rota com a permissão e confere que o pedido passou da barreira: a resposta não é `401`, `403` nem `500` (um `404` do item inexistente ou um `400` do corpo mínimo são esperados).

No `access`, que não tem porta `Grants` (as permissões saem dos papéis gravados nele), o teste semeia um workspace, uma pessoa alvo e um papel a cada caso, e confere também que quem administra a plataforma passa por todas as rotas.

Para incluir uma rota: escreva a operação, crie a linha na matriz do teste do serviço e a linha na tabela deste guia.

## Ordem das checagens

1. Sem token válido: `401`, em todas as rotas.
2. Entrada: o corpo (bean validation), o `Idempotency-Key` dos comandos, o `If-Match` e os valores que o recurso lê antes de chamar o caso de uso (marcados na coluna "Além da permissão") recusam com `400` ou `428` antes da permissão.
3. Permissão: sem ela, `403` com `code` `forbidden`. Nos serviços de domínio (`board`, `process`, `run` e `task`), o caso de uso confere a permissão antes de buscar o item; no `access` também, e só a administração da plataforma recebe o `404` do workspace inexistente.
4. Item: o que não existe, ou é de outro workspace, responde `404`, sem revelar que existe.

## board

Caminhos relativos a `/v1/workspaces/{workspaceId}`. No comando, a chave de idempotência que a mesma pessoa já usou devolve a resposta guardada do primeiro pedido, e essa consulta vem antes da checagem da permissão (`Commands.run`); um pedido novo passa sempre pela permissão.

| Método | Caminho                                              | Permissão                          | Sem ela         | Além da permissão                                                                                  |
| ------ | ---------------------------------------------------- | ---------------------------------- | --------------- | -------------------------------------------------------------------------------------------------- |
| GET    | `/changes`                                           | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| GET    | `/boards`                                            | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards`                                            | `boards:create`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/boards/{boardId}`                                  | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| PATCH  | `/boards/{boardId}`                                  | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/boards/{boardId}`                                  | `boards:delete`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/boards/{boardId}/archive`                          | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| GET    | `/boards/{boardId}/bindings`                         | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| PUT    | `/boards/{boardId}/bindings/{bindingKey}`            | `boards:update`                    | 403 `forbidden` | A chave do vínculo (`BindingKey`) é lida antes da permissão: fora do formato, 400                  |
| DELETE | `/boards/{boardId}/bindings/{bindingKey}`            | `boards:update`                    | 403 `forbidden` | Idem                                                                                               |
| POST   | `/boards/{boardId}/card-types`                       | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PATCH  | `/boards/{boardId}/card-types/{typeId}`              | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/boards/{boardId}/card-types/{typeId}/fields`       | `boards:update`                    | 403 `forbidden` | O esquema dos campos é lido antes da permissão: fora do recorte, 400                               |
| DELETE | `/boards/{boardId}/card-types/{typeId}`              | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/boards/{boardId}/cards`                            | `boards:read`                      | 403 `forbidden` | Exige o parâmetro `columnId` (400 sem ele, antes da permissão)                                     |
| POST   | `/boards/{boardId}/cards`                            | `boards:update`                    | 403 `forbidden` | Criar cartão é alterar o quadro: `boards:create` é só de quadro                                    |
| POST   | `/boards/{boardId}/columns`                          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PATCH  | `/boards/{boardId}/columns/{columnId}`               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/boards/{boardId}/columns/{columnId}`               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/columns/{columnId}/hide`          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/columns/{columnId}/show`          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/columns/{columnId}/lock`          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/columns/{columnId}/unlock`        | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/columns/{columnId}/moves`         | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/boards/{boardId}/columns/{columnId}/wip-limit`     | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/boards/{boardId}/columns/{columnId}/wip-limit`     | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/boards/{boardId}/done-column`                      | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/boards/{boardId}/done-column`                      | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/boards/{boardId}/labels`                           | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PATCH  | `/boards/{boardId}/labels/{labelId}`                 | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/boards/{boardId}/labels/{labelId}`                 | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/boards/{boardId}/rules/{rule}`                     | `boards:update`                    | 403 `forbidden` | O nome da regra é lido antes da permissão: regra desconhecida, 400                                 |
| DELETE | `/boards/{boardId}/rules/{rule}`                     | `boards:update`                    | 403 `forbidden` | Idem                                                                                               |
| GET    | `/cards/{cardId}`                                    | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| PATCH  | `/cards/{cardId}`                                    | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/cards/{cardId}/activity`                           | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/archive`                            | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/restore`                            | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/cards/{cardId}/assignee`                           | `boards:update`                    | 403 `forbidden` | O responsável precisa participar do workspace agora (consulta ao `access`); se não participa, 400  |
| DELETE | `/cards/{cardId}/assignee`                           | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/cards/{cardId}/attachments`                        | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/attachments`                        | `boards:update`                    | 403 `forbidden` | O conteúdo em base64 é lido antes da permissão: inválido, 400                                      |
| POST   | `/cards/{cardId}/attachments/links`                  | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/attachments/{attachmentId}`         | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/cards/{cardId}/attachments/{attachmentId}/content` | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| PUT    | `/cards/{cardId}/blockers/{blockerId}`               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/blockers/{blockerId}`               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/capacity-retries`                   | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/checklist`                          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/checklist/{itemId}`                 | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/checklist/{itemId}/check`           | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/checklist/{itemId}/uncheck`         | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/checklist/{itemId}/convert`         | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/cards/{cardId}/comments`                           | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/comments`                           | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/comments/{commentId}`               | `boards:update`                    | 403 `forbidden` | Só quem escreveu o comentário o remove: outra pessoa, 403 `forbidden` depois de achar o comentário |
| POST   | `/cards/{cardId}/copies`                             | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/delegations`                        | `boards:update` e `tasks:complete` | 403 `forbidden` | Exige as duas; falta de qualquer uma, 403                                                          |
| PUT    | `/cards/{cardId}/due`                                | `boards:update`                    | 403 `forbidden` | A data é lida antes da permissão: fora de `AAAA-MM-DD`, 400                                        |
| DELETE | `/cards/{cardId}/due`                                | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/due/complete`                       | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/due/reopen`                         | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/cards/{cardId}/labels/{labelId}`                   | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/labels/{labelId}`                   | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/moves`                              | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| PUT    | `/cards/{cardId}/parent`                             | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/parent`                             | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| GET    | `/cards/{cardId}/relations`                          | `boards:read`                      | 403 `forbidden` | -                                                                                                  |
| PUT    | `/cards/{cardId}/relations/{relatedCardId}`          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/relations/{relatedCardId}`          | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| POST   | `/cards/{cardId}/runs`                               | `executions:start`                 | 403 `forbidden` | Só `executions:start`: não pede `boards:update`                                                    |
| PUT    | `/cards/{cardId}/type`                               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |
| DELETE | `/cards/{cardId}/type`                               | `boards:update`                    | 403 `forbidden` | -                                                                                                  |

## process

Caminhos relativos a `/v1/workspaces/{workspaceId}`. O client de máquina do `run` (credenciais de cliente, escopo `playground-services/processes.read`) lê só as rotas marcadas como abertas a ele, com a leitura de processos; nas demais, o token de máquina recebe `403` antes da permissão (`MachineCallers`).

| Método | Caminho                                                 | Permissão                              | Sem ela         | Além da permissão                                                    |
| ------ | ------------------------------------------------------- | -------------------------------------- | --------------- | -------------------------------------------------------------------- |
| GET    | `/activity-types`                                       | `processes:read`                       | 403 `forbidden` | -                                                                    |
| GET    | `/connections`                                          | `processes:read` ou `workspace:manage` | 403 `forbidden` | Qualquer uma das duas libera                                         |
| POST   | `/connections`                                          | `workspace:manage`                     | 403 `forbidden` | -                                                                    |
| GET    | `/connections/{connectionId}`                           | `processes:read` ou `workspace:manage` | 403 `forbidden` | Aberta também ao client de máquina do `run`                          |
| PATCH  | `/connections/{connectionId}`                           | `workspace:manage`                     | 403 `forbidden` | `If-Match` obrigatório (428 sem ele, antes da permissão)             |
| DELETE | `/connections/{connectionId}`                           | `workspace:manage`                     | 403 `forbidden` | Idem                                                                 |
| GET    | `/node-types`                                           | `processes:read`                       | 403 `forbidden` | -                                                                    |
| GET    | `/processes`                                            | `processes:read`                       | 403 `forbidden` | -                                                                    |
| POST   | `/processes`                                            | `processes:create`                     | 403 `forbidden` | A estrutura do `document` é lida antes da permissão: malformada, 400 |
| GET    | `/processes/{processId}`                                | `processes:read`                       | 403 `forbidden` | -                                                                    |
| PATCH  | `/processes/{processId}`                                | `processes:update`                     | 403 `forbidden` | `If-Match` obrigatório (428 sem ele, antes da permissão)             |
| POST   | `/processes/{processId}/archive`                        | `processes:update`                     | 403 `forbidden` | Idem                                                                 |
| POST   | `/processes/{processId}/restore`                        | `processes:update`                     | 403 `forbidden` | Idem                                                                 |
| POST   | `/processes/{processId}/duplicates`                     | `processes:create`                     | 403 `forbidden` | -                                                                    |
| GET    | `/processes/{processId}/comparisons`                    | `processes:read`                       | 403 `forbidden` | -                                                                    |
| GET    | `/processes/{processId}/draft`                          | `processes:read`                       | 403 `forbidden` | -                                                                    |
| PUT    | `/processes/{processId}/draft`                          | `processes:update`                     | 403 `forbidden` | `If-Match` obrigatório e `document` lido antes da permissão          |
| GET    | `/processes/{processId}/draft/revisions`                | `processes:read`                       | 403 `forbidden` | -                                                                    |
| POST   | `/processes/{processId}/simulations`                    | `processes:read`                       | 403 `forbidden` | O `document` é lido antes da permissão                               |
| POST   | `/processes/{processId}/validations`                    | `processes:read`                       | 403 `forbidden` | Idem                                                                 |
| GET    | `/processes/{processId}/versions`                       | `processes:read`                       | 403 `forbidden` | Aberta também ao client de máquina do `run`                          |
| POST   | `/processes/{processId}/versions`                       | `processes:publish`                    | 403 `forbidden` | `If-Match` obrigatório (428 sem ele, antes da permissão)             |
| GET    | `/processes/{processId}/versions/{number}`              | `processes:read`                       | 403 `forbidden` | Aberta também ao client de máquina do `run`                          |
| POST   | `/processes/{processId}/versions/{number}/deactivation` | `processes:publish`                    | 403 `forbidden` | -                                                                    |

## run

Caminhos relativos a `/v1/workspaces/{workspaceId}`.

| Método | Caminho                                            | Permissão           | Sem ela         | Além da permissão |
| ------ | -------------------------------------------------- | ------------------- | --------------- | ----------------- |
| GET    | `/changes`                                         | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/cards/{cardId}/runs`                             | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/incidents`                                       | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/runs`                                            | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/runs/{runId}`                                    | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/runs/{runId}/children`                           | `executions:read`   | 403 `forbidden` | -                 |
| GET    | `/runs/{runId}/timeline`                           | `executions:read`   | 403 `forbidden` | -                 |
| POST   | `/runs/{runId}/cancellations`                      | `executions:manage` | 403 `forbidden` | -                 |
| POST   | `/runs/{runId}/pauses`                             | `executions:manage` | 403 `forbidden` | -                 |
| POST   | `/runs/{runId}/resumptions`                        | `executions:manage` | 403 `forbidden` | -                 |
| POST   | `/runs/{runId}/signals`                            | `executions:manage` | 403 `forbidden` | -                 |
| POST   | `/runs/{runId}/incidents/{incidentId}/resolutions` | `executions:manage` | 403 `forbidden` | -                 |

## task

Caminhos relativos a `/v1/workspaces/{workspaceId}`. A pessoa vê a tarefa quando responde por ela (a tarefa sem responsável, a dela ou a de um papel dela) ou quando distribui tarefas (`tasks:assign`).

| Método | Caminho                          | Permissão        | Sem ela         | Além da permissão                                                                                |
| ------ | -------------------------------- | ---------------- | --------------- | ------------------------------------------------------------------------------------------------ |
| GET    | `/changes`                       | `tasks:read`     | 403 `forbidden` | -                                                                                                |
| GET    | `/me/tasks`                      | `tasks:read`     | 403 `forbidden` | -                                                                                                |
| GET    | `/tasks`                         | `tasks:read`     | 403 `forbidden` | A lista traz só as tarefas que a pessoa vê                                                       |
| GET    | `/tasks/{taskId}`                | `tasks:read`     | 403 `forbidden` | Tarefa que a pessoa não vê responde 404                                                          |
| GET    | `/tasks/{taskId}/activity`       | `tasks:read`     | 403 `forbidden` | Idem                                                                                             |
| POST   | `/tasks/{taskId}/assignments`    | `tasks:assign`   | 403 `forbidden` | Responsável que não participa do workspace: 422 `assignee_not_member`                            |
| POST   | `/tasks/{taskId}/claims`         | `tasks:complete` | 403 `forbidden` | Só quem responde pela tarefa assume: 403 `not_eligible`                                          |
| DELETE | `/tasks/{taskId}/claims/current` | `tasks:complete` | 403 `forbidden` | Só quem assumiu solta: 403 `not_assignee`                                                        |
| POST   | `/tasks/{taskId}/decisions`      | `tasks:complete` | 403 `forbidden` | Só quem responde pela tarefa decide, e não depois que outra pessoa a assumiu: 403 `not_assignee` |

## access

Rotas na raiz do serviço. Quem administra a plataforma (o grupo do provedor de identidade em `access.platform-admin-group`, `platform-admins` por padrão) tem todas as permissões em qualquer workspace, participe dele ou não. A participação e a permissão vêm antes de buscar o workspace, a pessoa ou o membro do caminho: sem elas, 403, exista o que o caminho aponta ou não; só a administração da plataforma recebe o 404 do workspace inexistente.

| Método | Caminho                               | Exigência                           | Sem ela         | Além da exigência                                                                                                                                                                          |
| ------ | ------------------------------------- | ----------------------------------- | --------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| GET    | `/me`                                 | Só o login                          | -               | -                                                                                                                                                                                          |
| GET    | `/permissions`                        | Só o login                          | -               | -                                                                                                                                                                                          |
| GET    | `/workspaces`                         | Só o login                          | -               | A lista traz os workspaces de que a pessoa participa; a administração da plataforma vê todos                                                                                               |
| GET    | `/people`                             | `members:manage` em algum workspace | 403 `forbidden` | A administração da plataforma também busca                                                                                                                                                 |
| POST   | `/people`                             | Administração da plataforma         | 403 `forbidden` | E-mail já existente no provedor: 409 `identity_exists`; provedor fora do ar: 503 `identity_unavailable`                                                                                    |
| POST   | `/people/{personId}/deactivation`     | Administração da plataforma         | 403 `forbidden` | Pessoa que não existe: 404, depois da permissão; 409 `already_inactive`; a última pessoa ativa que administra a plataforma: 409 `last_platform_admin`                                      |
| POST   | `/people/{personId}/reactivation`     | Administração da plataforma         | 403 `forbidden` | Pessoa que não existe: 404, depois da permissão; 409 `already_active`                                                                                                                      |
| GET    | `/platform-admins`                    | Administração da plataforma         | 403 `forbidden` | -                                                                                                                                                                                          |
| PUT    | `/platform-admins/{personId}`         | Administração da plataforma         | 403 `forbidden` | Pessoa que não existe ou sem o caminho de volta ao provedor: 404; pessoa desativada: 403 `person_inactive`                                                                                 |
| DELETE | `/platform-admins/{personId}`         | Administração da plataforma         | 403 `forbidden` | Pessoa que não existe: 404; a última do grupo: 409 `last_platform_admin`                                                                                                                   |
| POST   | `/workspaces`                         | Administração da plataforma         | 403 `forbidden` | -                                                                                                                                                                                          |
| GET    | `/workspaces/{id}`                    | Participar do workspace             | 403 `forbidden` | Workspace que não existe: 403, como o de que a pessoa não participa; só a administração da plataforma recebe 404                                                                           |
| PATCH  | `/workspaces/{id}`                    | `workspace:manage`                  | 403 `forbidden` | Workspace excluído ou que não existe: 404 só para a administração da plataforma; gravação sobre leitura velha: 409 `conflict`                                                              |
| DELETE | `/workspaces/{id}`                    | `workspace:manage`                  | 403 `forbidden` | Idem; a exclusão é lógica e publica o `workspace.deleted.v1`                                                                                                                               |
| POST   | `/workspaces/{id}/invitations`        | `members:manage`                    | 403 `forbidden` | Quem convida precisa ter as permissões do papel (403); papel desconhecido: 400; 409 `already_member`, 403 `person_inactive`, 409 `identity_exists` e 503 `identity_unavailable`            |
| GET    | `/workspaces/{id}/members/{personId}` | Participar do workspace             | 403 `forbidden` | Idem                                                                                                                                                                                       |
| PUT    | `/workspaces/{id}/members/{personId}` | `members:manage`                    | 403 `forbidden` | Pessoa que não existe: 404, depois da permissão e da conferência dos papéis concedidos; quem concede precisa ter todas as permissões dos papéis concedidos e dos que o membro já tem (403) |
| DELETE | `/workspaces/{id}/members/{personId}` | `members:manage`                    | 403 `forbidden` | Membro que não existe: 404, depois da permissão; quem remove precisa ter todas as permissões do membro (403)                                                                               |
| POST   | `/workspaces/{id}/roles`              | `roles:manage`                      | 403 `forbidden` | Quem cria precisa ter todas as permissões do papel (403)                                                                                                                                   |
| PUT    | `/workspaces/{id}/roles/{roleId}`     | `roles:manage`                      | 403 `forbidden` | Papel que não existe: 404, depois da permissão; quem muda precisa ter as permissões de antes e as de depois (403)                                                                          |
| DELETE | `/workspaces/{id}/roles/{roleId}`     | `roles:manage`                      | 403 `forbidden` | Papel que não existe: 404, depois da permissão; o último papel com `roles:manage`: 409 `last_admin_role`; papel de algum membro: 409 `role_in_use`                                         |
