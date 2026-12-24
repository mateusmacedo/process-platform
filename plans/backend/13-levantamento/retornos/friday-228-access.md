# Fatia 9.2, serviço access: diretório do espaço

Nada foi compilado, formatado nem testado: a tarefa proíbe a validação. Só rodaram checagens de leitura: `javap` nos jars do cache para as assinaturas do SDK e do SmallRye, `bash -n` no smoke e um parse de YAML do OpenAPI e do `serverless.yml`.

## O que foi feito

1. **Domínio** (`access-core`): `DirectoryGroup` (grupo, cargo ou unidade, com as pessoas e a versão), `GroupKind`, `GroupId`, `MemberAttributes` (chave e valor) e `Membership.attributes`. As regras de permissão ficam em `Grants` (`requireDirectoryManagement`, `newGroup`, `changedGroup`, `memberWithAttributes`).
2. **Casos de uso**, um por classe: `CreateGroup`, `UpdateGroup`, `DeleteGroup` e `ChangeMemberAttributes`. O `RemoveMember` passou a tirar a pessoa também dos agrupamentos e devolve os que ela deixou. `ViewWorkspace`, `ViewMember` e `AssignMember` passaram a trazer os agrupamentos.
3. **Persistência**, na tabela do `access`, sem índice nem tabela nova: item `GROUP#<id>` com `version`; reserva do nome em `GROUPNAME#<tipo>#<nome>`, na mesma transação; `attributes` no item do membro (falta em quem não tem nenhum); remoção de membro numa transação com os agrupamentos.
4. **API**: 4 rotas novas e a leitura de `GET /workspaces/{id}` e `GET /workspaces/{id}/members/{personId}` estendida. `serverless.yml` com os 4 eventos, OpenAPI editado à mão.
5. **Observabilidade**: filtro `RequestCapture` e as linhas `directory_group_changed` e `directory_member_attributes_changed` (`DirectoryLog`).
6. **Documentação e smoke**: README e AGENTS.md do `access`, `docs/guides/permissoes-por-rota.md`, `docs/guides/backoffice-api.md` e `scripts/smoke-local.sh`.

A organização é o espaço inteiro (D07): não é um tipo, não tem item nem rota.

## Contrato final

Todas as rotas exigem o `Bearer`; sem token válido, `401`. Não há `If-Match`, `ETag` nem `Idempotency-Key`, como nas rotas vizinhas. O `X-Request-Id` é opcional. O corpo de erro é `{"error":{"code","message","requestId","fields?"}}`.

| Método e caminho no access                              | Caminho que o BFF deve expor                                         | Permissão            | Pedido                         | Resposta                                    |
| ------------------------------------------------------- | -------------------------------------------------------------------- | -------------------- | ------------------------------ | ------------------------------------------- |
| `POST /workspaces/{workspaceId}/groups`                 | `POST /access/workspaces/{workspaceId}/groups`                       | `workspace:manage`   | `{kind, name, members}`        | `201` com GroupResponse                     |
| `PUT /workspaces/{workspaceId}/groups/{groupId}`        | `PUT /access/workspaces/{workspaceId}/groups/{groupId}`              | `workspace:manage`   | `{name, members}`              | `200` com GroupResponse                     |
| `DELETE /workspaces/{workspaceId}/groups/{groupId}`     | `DELETE /access/workspaces/{workspaceId}/groups/{groupId}`           | `workspace:manage`   | sem corpo                      | `204`                                       |
| `PUT /workspaces/{id}/members/{personId}/attributes`    | `PUT /access/workspaces/{workspaceId}/members/{personId}/attributes` | `workspace:manage`   | `{attributes: {chave: valor}}` | `200` com MemberResponse                    |
| `DELETE /workspaces/{id}/members/{personId}` (alterada) | a mesma de hoje                                                      | `members:manage`     | sem corpo                      | `204`; tira a pessoa dos agrupamentos junto |
| `GET /workspaces/{id}` (estendida)                      | a mesma de hoje                                                      | participar do espaço | -                              | `200` com WorkspaceDetailsResponse          |
| `GET /workspaces/{id}/members/{personId}` (estendida)   | não passa pelo BFF; é a do `task`                                    | participar do espaço | -                              | `200` com MemberResponse                    |

Campos do pedido:

- `kind`: `group`, `position` ou `unit` (obrigatório na criação; não muda depois).
- `name`: texto de 1 a 80 caracteres, sem espaços nas pontas depois de gravado.
- `members`: lista de `personId`, **obrigatória** e completa (substitui a anterior); a lista vazia vale; até 1000. Todas as pessoas precisam ser membros do espaço; o convite pendente conta.
- `attributes`: objeto obrigatório e completo (o que não vem sai; `{}` tira todos). Chave `[a-z][a-z0-9_]{0,39}`; valor texto de 1 a 200 caracteres; até 20 por membro.

Respostas:

- **GroupResponse**: `id` texto, `kind` texto, `name` texto, `members` lista de `personId` em ordem de id.
- **MemberResponse**: os campos de antes (`personId`, `name`, `email`, `roles`, `status`, `invitedAt`) mais `groups`, lista de `{kind, id}`, e `attributes`, objeto de texto para texto. Vazios saem `[]` e `{}`, nunca `null`. Vale em todas as rotas que devolvem membro (ver, atribuir papéis, convidar, trocar atributos).
- **WorkspaceDetailsResponse**: os campos de antes mais `groups`, lista de GroupResponse, sem ordem garantida, como `roles`.

Erros:

| Status e `code`               | Quando                                                                                                                                       |
| ----------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| `400 invalid_input`           | campo ausente, nome vazio ou comprido, tipo desconhecido, pessoa que não participa do espaço, mais de 1000 pessoas, atributo fora do formato |
| `403 forbidden`               | sem a permissão ou fora do espaço, exista o que o caminho aponta ou não                                                                      |
| `404 not_found`               | agrupamento ou membro que não existe; espaço inexistente, só para quem administra a plataforma                                               |
| `409 group_name_taken` (novo) | outro agrupamento do mesmo tipo já tem o nome, sem diferenciar maiúsculas                                                                    |
| `409 conflict`                | mudou desde a leitura; na remoção de membro, também quando a pessoa está em mais de 99 agrupamentos                                          |

O tipo e os atributos são lidos antes da permissão: valor inválido responde `400` a quem não tem a permissão.

**Para o `task`:** o `GET /workspaces/{id}/members/{personId}` traz em `groups` o par tipo e id de cada agrupamento, o que basta para a chave de candidato. O record `Member` do `AccessClient` precisa ganhar `List<GroupReference> groups` (e `Map<String, String> attributes`, se for usar); trate `null` como vazio enquanto houver `access` antigo no ar.

## Decisões

**1. Rota dos atributos.** _Opções:_ A, rota própria `PUT .../members/{personId}/attributes`; ganha uma permissão por rota e não muda quem já chama o `PUT` do membro; perde uma rota a mais. B, campo opcional no `PUT` do membro, como a lista de arquivos do desenho sugere (`MemberRequest`, `AssignMember`); ganha uma rota a menos; perde porque a rota passaria a exigir `members:manage` ou `workspace:manage` conforme o corpo. _Escolhida:_ A. _Por quê:_ o desenho pede `workspace:manage` para os atributos (seção 4.10), o `PUT` do membro exige `members:manage`, e a matriz de permissões tem uma exigência por rota. _Fonte:_ `PermissionMatrixTest.java` (`record Route`), desenho, linha 780.

**2. Onde ficam as pessoas do agrupamento.** _Opções:_ A, no item do agrupamento; ganha gravação e versão únicas e a contagem da linha de log; perde porque a leitura de um membro lê os agrupamentos do espaço. B, os ids no vínculo do membro, como os papéis; ganha leitura barata; perde porque mudar um agrupamento grava N vínculos, sem atomicidade acima de 100. _Escolhida:_ A. _Por quê:_ é o agregado que o desenho descreve ("agrupamentos com membros", campo `members` da linha). _Fonte:_ desenho, D07 e linha 855.

**3. Nome repetido.** _Opções:_ A, reserva do nome num item, na mesma transação; ganha recusa segura contra dois pedidos simultâneos; perde um item a mais. B, conferir na leitura, como o `role_in_use`; ganha simplicidade; perde a corrida. _Escolhida:_ A, por tipo e sem diferenciar maiúsculas. _Por quê:_ é o que o `process` faz com o nome da conexão. _Fonte:_ `DynamoConnections.java:75`; desenho, linha 779 ("nome repetido no campo").

**4. Remover membro.** _Opções:_ A, vínculo e agrupamentos numa transação; ganha tudo ou nada; perde acima de 99 agrupamentos (recusado com `409` e o que fazer). B, só filtrar na leitura; ganha nada a gravar; perde porque quem volta ao espaço reapareceria nos agrupamentos. _Escolhida:_ A, com o filtro na leitura do espaço para a corrida que sobra. _Por quê:_ os papéis também somem com o vínculo. _Fonte:_ `Workspaces.create` e `delete`, que já gravam dois itens juntos.

**5. Formato da chave do atributo.** _Opções:_ A, o formato das chaves de dado dos processos; ganha a mesma chave no parâmetro e no atributo; perde acento e maiúscula. B, texto livre; ganha liberdade; perde porque a chave vai para o log. _Escolhida:_ A. _Fonte:_ `DataKeys.java:26`; D08 e o exemplo `regiao` do desenho. **Precisa do mantenedor**, porque o nome do parâmetro só se fecha na 9.3.

**6. Limites**: 1000 pessoas por agrupamento, 20 atributos por membro, 200 caracteres por valor. _Opções:_ A, com teto; ganha item longe dos 400 KB do DynamoDB; perde quem passar dele. B, sem teto; ganha nada a explicar; perde com erro 500 no limite do banco. _Escolhida:_ A. _Fonte:_ nenhuma no desenho; números meus. **Precisa do mantenedor.**

**7. Quem vê os atributos.** _Opções:_ A, qualquer membro, como nome e e-mail; ganha a leitura do `task` com o token de quem chama; perde sigilo dentro do espaço. B, só quem administra; perde porque o `task` não leria com o token da pessoa. _Escolhida:_ A. _Fonte:_ desenho, linha 779 ("membros do espaço veem"), que fala dos grupos; para os atributos a linha 780 só diz `workspace:manage`. **Precisa do mantenedor.**

**8. O que a linha dos atributos diz.** _Opções:_ A, as chaves que entraram, saíram ou mudaram; ganha ver o atributo que saiu; B, todas as chaves depois da mudança; perde a que saiu. _Escolhida:_ A. _Fonte:_ D38 e desenho, linha 856 ("só com as chaves").

**9. Linha na remoção de membro.** Uma `directory_group_changed` por agrupamento que a pessoa deixou, com `change=member_removed`. _Opções:_ registrar ou não. _Por quê:_ o agrupamento mudou, e a rule `observability-delivery` proíbe mudança em silêncio.

**10. Nome do parâmetro no caminho.** Recurso novo com `{workspaceId}`; a rota dos atributos fica em `{id}`, porque está dentro do recurso de membros. _Opções:_ `{id}` em tudo (vizinhos) ou `{workspaceId}` no novo. _Fonte:_ D37, opção A.

**11. Excluir agrupamento com pessoas ou citado por tarefa:** permitido. _Opções:_ recusar em uso, como o papel, ou permitir. O `access` não sabe das tarefas (ADR 0024), e o desenho já trata a referência que sumiu (linha 904).

**12. `DirectoryLog` em vez de duas linhas soltas nos recursos.** O desenho põe cada linha no recurso; as duas saem das mesmas rotas, mas o texto e as chaves ficam numa classe só, porque a remoção de membro também escreve a do agrupamento.

## O que a fatia registra

| Sinal                    | O quê                                                                                                                 | Onde                  |
| ------------------------ | --------------------------------------------------------------------------------------------------------------------- | --------------------- |
| Log                      | `mdc.workspaceId` e `mdc.operationId` nas linhas escritas durante o pedido, em toda rota do `access`                  | `RequestCapture.java` |
| Log `INFO`               | `directory_group_changed groupId kind change members`; `change` é `created`, `updated`, `deleted` ou `member_removed` | `DirectoryLog.java`   |
| Log `INFO`               | `directory_member_attributes_changed attributes=[chaves]`                                                             | `DirectoryLog.java`   |
| Trace e medidas por rota | vêm da base; os nomes dos spans novos estão no `TracingTest`                                                          | `TracingTest.java`    |
| Fato                     | nenhum, por decisão (D38, opção A)                                                                                    | -                     |

Pela leitura do código, a linha `request_completed` sai depois de o filtro limpar o MDC, como no `task`, e por isso não leva o espaço; não vi isso rodando.

## Testes existentes que mudaram, e por quê

- `RemoveMemberTest`, `ViewMemberTest`, `ViewWorkspaceTest`, `AssignMemberTest`: construtor com a porta `Groups`; casos novos.
- `DeleteRoleTest`, `PermissionMatrixTest`: `Memberships.remove` recebe os agrupamentos que a pessoa deixou.
- `DynamoMembershipsTest`: a remoção virou transação, então as conferências olham a transação, e não o `DeleteItem`.
- `DynamoWorkspacesTest`: só o auxiliar `canceled` foi para o `MockedDynamo`, que os outros testes usam.
- `ValueObjectsTest`: caso do id em branco ampliado e renomeado.

## Não testado

Tudo: compilação, Spotless, testes do núcleo e da aplicação, cobertura, `FlociDirectoryGroupsTest`, smoke, implantação e os sinais no Grafana.

## Não conferido

- Se o API Gateway do Floci aceita, na mesma posição do caminho, `{id}` em rotas antigas e `{workspaceId}` nas novas. Na aplicação os recursos são separados e não há conflito.
- O OpenAPI à mão contra o gerado: ordem das operações, quebra de linhas e `summary` são estimativa. Regerar no build.
- Se o build nativo registra os itens novos do DynamoDB; seguem a forma do `RoleItem`.
- O custo da leitura dos agrupamentos em cada `GET` de membro num espaço com muitos agrupamentos; não foi medido.

## Mudanças necessárias fora da lista

1. `apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go`: as 4 rotas da tabela, com `{workspaceId}` (D37). O guia `backoffice-api.md` já diz 24 rotas, contando com elas; hoje a lista tem 20.
2. `apps/backend/task/.../adapters/out/rest/AccessClient.java` e `AccessPeople.java`: ler `groups` (e `attributes`).
3. `apps/frontend/backoffice/src/shared/api/access-api.ts`: tipos, chamadas e texto de `group_name_taken`.
4. `apps/frontend/backoffice-e2e/src/support/access-service/access-handlers.ts`: as rotas novas e os campos `groups` e `attributes`.
5. `docs/guides/observabilidade-de-recurso-novo.md`, linhas 65, 184 e 530: o `access` já tem o filtro (lacuna 4). O desenho pede essa mudança.
6. ADRs 0021 e 0033 e o ADR novo previstos no desenho (seção 4.9): não conferi o texto deles.
7. Terraform: nada.

## Limites conhecidos

- A conferência de que a pessoa participa do espaço, ao mudar um agrupamento, não é atômica com a gravação. Quem é removido no meio dela pode ficar no item; a leitura do espaço não o mostra, mas, se voltar ao espaço, ele reaparece no agrupamento. Está no README.

## Validação que a sessão deve rodar, uma por vez

```bash
./gradlew --no-daemon :access-core:spotlessApply :access:spotlessApply
./gradlew --no-daemon :access-core:testClasses :access:testClasses
./gradlew --no-daemon -Pcoverage :access-core:test
./gradlew --no-daemon -Pcoverage :access:test
./gradlew --no-daemon :access:quarkusBuild
git diff apps/backend/access/openapi/openapi.yaml
pnpm format:check
node tools/ai/check-instructions.mjs
```

Os nomes de projeto do Gradle (`access`, `access-core`) vêm do `access/build.gradle` e do README. No fim da entrega, com o Floci no ar: `./gradlew -Pruntime=container :access:flociTest`, `pnpm nx deploy access` e `pnpm nx smoke access`.

## Arquivos

### Alterados

- apps/backend/access/AGENTS.md
- apps/backend/access/README.md
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/AccessError.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/AssignMember.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/InvitePerson.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/RemoveMember.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/ViewMember.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/ViewWorkspace.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/WorkspaceMember.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/WorkspaceView.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Grants.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Membership.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/port/out/Memberships.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/AssignMemberTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/DeleteRoleTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/InMemoryMemberships.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/LegalWorkspace.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/RemoveMemberTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/ViewMemberTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/ViewWorkspaceTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/AccessErrorTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/GrantsTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/PendingMembershipTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/ValueObjectsTest.java
- apps/backend/access/openapi/openapi.yaml
- apps/backend/access/scripts/smoke-local.sh
- apps/backend/access/serverless.yml
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/ErrorMapper.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/MemberResponse.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceDetailsResponse.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceMembersResource.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspacesResource.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/AccessTable.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/DynamoMemberships.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/MembershipItem.java
- apps/backend/access/src/main/java/dev/processplatform/access/config/UseCases.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/AccessSeeds.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/ErrorMapperTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/PermissionMatrixTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/TracingTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/DynamoMembershipsTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/DynamoWorkspacesTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/InMemoryMemberships.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/MockedDynamo.java
- docs/guides/backoffice-api.md
- docs/guides/permissoes-por-rota.md

### Criados

- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/ChangeMemberAttributes.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/CreateGroup.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/DeleteGroup.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/UpdateGroup.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/DirectoryGroup.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/GroupId.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/GroupKind.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/MemberAttributes.java
- apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/port/out/Groups.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/ChangeMemberAttributesTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/CreateGroupTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/DeleteGroupTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/InMemoryGroups.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/application/service/UpdateGroupTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/DirectoryGroupTest.java
- apps/backend/access/core/src/test/java/dev/processplatform/access/core/domain/model/MemberAttributesTest.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/DirectoryLog.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/GroupChangesRequest.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/GroupReference.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/GroupRequest.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/GroupResponse.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/MemberAttributesRequest.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/RequestCapture.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceGroupsResource.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/DynamoGroups.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/GroupItem.java
- apps/backend/access/src/main/java/dev/processplatform/access/adapters/out/persistence/GroupNameItem.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/CapturedLog.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/RequestCaptureLogContextTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceGroupsResourceTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/WorkspaceMemberAttributesTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/DynamoGroupsTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/FlociDirectoryGroupsTest.java
- apps/backend/access/src/test/java/dev/processplatform/access/adapters/out/persistence/InMemoryGroups.java
