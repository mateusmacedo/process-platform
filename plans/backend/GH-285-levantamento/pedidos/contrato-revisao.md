# Contrato da revisão (#323)

Vale para os três agentes: o do `access`, o do `task` e `board` e o do painel. Mudança neste contrato é de quem orquestra.

## Regra

- Toda rota que altera ou remove um registro exige `If-Match` com a revisão lida, ou declara `x-revision-exempt: "<motivo>"` no contrato.
- Sem o cabeçalho: `428 precondition_required`. Formato inválido: `400 invalid_input`. Revisão velha: `412 precondition_failed`. A disputa que a gravação condicional perde no próprio registro, com `If-Match`, também sai `412`. Os `409` de regra (nome repetido, papel em uso, chave reusada) não mudam.
- `ETag` entre aspas (`"3"`) na resposta de um registro só; o cabeçalho é lido com ou sem aspas e com ou sem `W/`. Modelo: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/IfMatch.java`.
- Campo `revision` no corpo: `integer`, `int64`, obrigatório onde o vizinho do mesmo tipo é obrigatório.
- Ordem: permissão, recibo e só então o registro e a revisão, para a repetição de um pedido que deu certo receber a resposta guardada (ADR 0032). O `If-Match` fica fora do resumo da chave. A resposta guardada leva a revisão já gravada.
- No OpenAPI: o parâmetro `If-Match` como no `process` (`in: header`, `type: string`), o `412`, o `428` e o cabeçalho `ETag`, na forma que o SmallRye gera, porque o arquivo é regravado no build.

## Rotas

| Serviço | Rota                                                                                                                 | Revisão                                                                                       |
| ------- | -------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------- |
| access  | `PATCH` e `DELETE /workspaces/{id}`                                                                                  | do espaço                                                                                     |
| access  | `PUT` e `DELETE /workspaces/{id}/roles/{roleId}`                                                                     | do papel                                                                                      |
| access  | `PUT` e `DELETE /workspaces/{id}/groups/{groupId}`                                                                   | do agrupamento                                                                                |
| access  | `PUT` e `DELETE /workspaces/{id}/members/{personId}`                                                                 | do vínculo; `"0"` quando a pessoa ainda não participa                                         |
| access  | `PUT /workspaces/{id}/members/{personId}/attributes`                                                                 | do vínculo                                                                                    |
| access  | `PUT` e `DELETE /platform-admins/{personId}`, `PUT /me/recent-workspaces/{id}`                                       | dispensadas: põem ou tiram um elemento de um conjunto e não sobrescrevem a mudança de ninguém |
| task    | `PUT .../tasks/{taskId}/priority`, `DELETE .../tasks/{taskId}/claims/current`, `POST .../tasks/{taskId}/assignments` | da tarefa                                                                                     |
| board   | `DELETE .../cards/{cardId}/comments/{commentId}`                                                                     | do comentário                                                                                 |

`revision` entra em: `WorkspaceResponse`, `WorkspaceDetailsResponse`, `RoleResponse`, `GroupResponse` e `MemberResponse` (access); `TaskResponse` (task); `CommentResponse` (board). A lista também a devolve, porque o painel age a partir dela.

`PUT members` com `"0"` e vínculo que já existe responde `412`; com revisão maior que zero e vínculo que não existe, também.

O comentário do `board` segue o formato do próprio `board` (`Revisions.java`, `ETag` sem aspas, `400` sem o cabeçalho), que os outros `DELETE` dele já usam.
