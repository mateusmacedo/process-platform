# Retorno: construção do `access` (#323 e #327, caso c)

**Nada em Java foi compilado nem executado** (restrição do pedido). Tudo abaixo foi conferido só por leitura. Sem Gradle, `nx`, Docker, Floci nem `git` que grave.

## Antes de dar por pronto (quem orquestra)

1. `./gradlew :access-core:spotlessApply :access:spotlessApply`: há linhas acima de 80 colunas e a ordem de imports pode precisar de ajuste.
2. Compilar e testar `access-core` e `access`. Várias edições foram feitas por script.
3. O `openapi/openapi.yaml` foi editado à mão no formato do SmallRye; o build o regrava. Conferir o diff depois.
4. Reprodução: `tmp/repro/access.patch` (testes contra o código anterior). Não foi executado, então **a falha antes e a passagem depois não estão provadas**.

## Arquivos (projeto `access` e `access-core`)

- **Núcleo**: `ExpectedRevision` (novo), `AccessError` (`precondition_failed`, `precondition_required`), `Role` (`assignmentMark`), `Memberships.saveGranting`, comandos de alteração e remoção com a revisão, `AssignMember`, `InvitePerson`, `CreateWorkspace` (devolvia versão 0 na resposta da criação).
- **Persistência**: `AccessTable`, `ReceiptWrites` (`settlingReceipt`), `DynamoRoles`, `DynamoMemberships`, `DynamoGroups`, `DynamoWorkspaces`, `DynamoRecentWorkspaces`, `RoleItem`, `RoleMarkItem` (novo), `ReceiptImages` (guarda `revision`).
- **REST**: `IfMatch`, `Revised`, `RevisionTag` (novos), `ErrorMapper` (412 e 428), recursos de espaço, papel, grupo, membro e convite, `PlatformAdminsResource` e `MeResource` (`x-revision-exempt`), respostas com `revision`.
- **Contrato e documentação**: `openapi/openapi.yaml`, `src/main/resources/META-INF/openapi.yaml` (novo, componente do cabeçalho `ETag`), `README.md`, adendo no ADR 0032.
- **Testes**: `ConcurrentEditTest` e `CurrentRevisions` (novos), fakes dos dois projetos, `AccessSeeds`, testes `Dynamo*` e HTTP.

O ADR 0033 não precisou de mudança minha. A permissão da tabela no Terraform também não: a marca usa `UpdateItem`, já concedido.

## Critérios de aceite e a prova de cada um (todas por executar)

| Critério                                                                   | Prova                                                                                                                                                                                                                                                                                                                                                                           |
| -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Segunda edição com leitura velha é recusada (espaço, papel, grupo, membro) | `ConcurrentEditTest.refusesASecond*`, `refusesToDeleteAWorkspaceThatChanged`                                                                                                                                                                                                                                                                                                    |
| Sem revisão, 428; formato inválido, 400                                    | `requiresTheRevisionThatWasRead`                                                                                                                                                                                                                                                                                                                                                |
| `ETag` da criação serve para a primeira edição                             | `acceptsTheRevisionReturnedByEachCreation` (espaço e papel)                                                                                                                                                                                                                                                                                                                     |
| Recusa em medida                                                           | `countsTheRefusedRevisionInTheMeasure`. A medida `RequestRefusals` e o `code` na linha do pedido já estavam ligados no `access` (`UseCases.java:70`, `RefusedRequests`)                                                                                                                                                                                                         |
| Papel atribuído durante a exclusão (#327c)                                 | `keepsARoleAssignedWhileItWasBeingDeleted`, `DynamoRolesTest.refusesDeletingARoleAssignedSinceItWasRead`, `DynamoMembershipsTest.marksEveryGrantedRoleInTheTransaction` e `refusesGrantingARoleDeletedSinceItWasRead`; convite: `keepsARoleGivenByAnInvitationWhileItWasBeingDeleted`; só os papéis novos são marcados: `AssignMemberTest` e `InvitePersonTest` (`lastGranted`) |
| Repetição com a mesma chave não dá 412 e leva a revisão gravada            | `answersARepeatedChangeWithTheSameRevision` (recibo em memória) e `ReceiptImagesTest.keepsTheRevisionOfAGroup` (imagem na tabela, só o agrupamento)                                                                                                                                                                                                                             |
| Disputa e versão velha na transação                                        | `DynamoReceiptWritesTest` (inclui `grantRole`)                                                                                                                                                                                                                                                                                                                                  |
| Rota nova sem revisão é reprovada                                          | `node tools/ai/check-if-match.mjs` (de outro agente): não aponta nada no `access`; aponta 1 problema no `board`                                                                                                                                                                                                                                                                 |

## Testes existentes que mudaram por contrato

- `DynamoRolesTest`, `DynamoGroupsTest`, `DynamoWorkspacesTest`, `DynamoMembershipsTest`, `DynamoReceiptWritesTest`: gravação transacional com versão velha ou disputada no próprio item passou de `conflict` para `precondition_failed`. A exclusão de papel ganhou a condição da marca.
- `CreateWorkspaceTest`: a criação devolve o espaço com versão 1.
- Testes do núcleo: os comandos ganharam a revisão (`LegalWorkspace.*Revision`).
- Testes HTTP: o filtro `CurrentRevisions` acrescenta o `If-Match` atual a quem não o manda; `TracingTest` manda um valor fixo.

## Decisões (para o relatório de decisões)

| Questão                                      | Opções                                                                                                | Escolhida e porquê                                                                                                                                                                                          | Fonte                                                         |
| -------------------------------------------- | ----------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| #327c: impedir excluir papel recém-atribuído | `ConditionCheck` no papel; subir a versão do papel; item de contagem separado; marca no item do papel | Marca `assignmentMark` por `UpdateItem` sem versão, e exclusão condicionada a versão e marca. `ConditionCheck` não pega atribuição entre leitura e exclusão; subir a versão daria 412 ao editor sem mudança | `DeleteRole`, `DynamoRoles`                                   |
| Disputa de transação com `If-Match`          | manter 409; todo 412; 412 só no item com versão                                                       | 412 no item versionado, 409 nos demais (índice, outbox, marca), como diz o contrato                                                                                                                         | `contrato-revisao.md`, `AccessTable.refusingStaleTransaction` |
| Disputa na criação e no convite              | 412; 409                                                                                              | 409: não levam `If-Match`                                                                                                                                                                                   | `disputedCreationAsConflict`, `InvitePerson`                  |
| `ETag` na resposta                           | cada recurso montar `RestResponse`; filtro                                                            | Filtro `RevisionTag` sobre `Revised`: um lugar só                                                                                                                                                           | `RevisionTag`                                                 |
| `ETag` nas criações e no `GET` do espaço     | só nas alterações; também nelas                                                                       | Também: é o registro único devolvido                                                                                                                                                                        | `contrato-revisao.md`                                         |
| `If-Match` nos testes antigos                | editar cada chamada; filtro                                                                           | Filtro por teste, acrescentado depois do `IdempotencyKeys`                                                                                                                                                  | `CurrentRevisions`                                            |

## Limites e o que ficou de fora

- Leitura de espaço, papel e grupo é eventual: um comando logo após uma gravação pode dar 412 sem outra edição (está no ADR).
- Atribuição e exclusão ou edição do mesmo papel no mesmo instante podem dar uma recusa transitória.
- O `code` do 412 na linha `request_completed` não tem teste próprio: fica pela lib `rest-errors` (`RefusedRequests` põe o `code` no MDC e conta a medida, no mesmo ponto).
- `GET /workspaces/{id}/members/{personId}` também passou a devolver `ETag` (declarado na anotação e no contrato).
- A tabela de rotas do README não repete 412 e 428 por linha; a seção "Revisão lida" diz para quais rotas valem.
- O fake `InMemoryWorkspaces` do núcleo continua guardando versão 0 na criação (o do projeto `access` guarda 1).
- Os fakes em memória ainda respondem `conflict` na gravação velha; o núcleo confere a revisão antes, e a resposta da persistência real está coberta pelos testes `Dynamo*`.
- Os recibos gravados antes desta mudança respondem `revision` 0 na repetição (janela de 24 h).
- Fora da minha lista: `apps/backend/*/scripts/smoke*.sh` que alteram o `access` passam a receber 428 sem `If-Match` (inclui `access/scripts`, excluído do pedido); painel e BFF; `plans`, linha 419 do relatório 09.
