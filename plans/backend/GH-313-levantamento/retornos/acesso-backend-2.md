# Pacote do acesso, passo 2: a chave no `access` (backend)

**Pendente: a decisão 53 não está no código.** Li a entrada depois de escrever tudo (05:07, "a repetição respeita a permissão atual", opção 3). O `KeyedCommand` ainda devolve a resposta guardada **antes** de conferir a permissão: quem perdeu o acesso recebe o corpo por até 24 h. Não pode ir ao merge assim. O que falta: nos comandos com corpo (criar e renomear workspace, criar e alterar papel e agrupamento, atribuir membro, atributos, convite e criar pessoa), o `KeyedCommand` confere a permissão atual antes de devolver o recibo; as exclusões e os `204` seguem direto. `CreateWorkspace` não recebe `ResolveGrants` hoje, então o construtor dele muda (e o teste com ele).

**Nada foi compilado, testado nem formatado.** O Gradle é de quem orquestra. A única conferência foi uma varredura de imports e a leitura do YAML.

Caminhos relativos a `apps/backend/access`, salvo indicação.

## O que mudou

- **`packages/idempotency/src/main`**: `IdempotencyKey` (1 a 128 ASCII visíveis), `Receipt`, `Replay` (mesmo pedido ou `KEY_REUSED`) e `RequestHash` novo.
- **Núcleo (`core/`)**: `KeyedCommand` novo; os 18 casos de uso de gravação com o `execute` de chave; `PersonProvisioning` com a adoção da conta; `savedAs` em `Role` e `Workspace`; `WorkspaceMember.withoutGroupMembers()`; as formas `default` das portas removidas.
- **Persistência**: `DynamoReceipts`, `ReceiptWrites` e `ReceiptImages` novos; `AccessTable` (chaves `RECEIPT#`/`KEY#`, esquema de documento); variantes com recibo em `DynamoWorkspaces`, `DynamoRoles`, `DynamoGroups`, `DynamoMemberships` e `DynamoPeople`.
- **Identidade**: `CognitoIdentityAdministration.findByEmail`.
- **Entrada**: `KeyedRequests`, `IncomingRequest` e `BodyCapture` novos; `RequestRecording` (filtro próprio, porque o `RequestCaptureLogContextTest:31` faz `new RequestCapture()`), `RequestCapture` (só expõe `routeOf`), `ErrorMapper`, os 8 recursos com gravação, `DirectoryResolutionsResource` (`x-idempotency-exempt`) e `config/UseCases`.
- **README**: a chave e o item do recibo.
- **Contrato**: `openapi/openapi.yaml`, 18 operações com o cabeçalho obrigatório e as respostas `400` e `409`.
- **`packages/outbox/.../MetricLines.java`**: `ReplayedRequests` e `RequestsInProgress`.

Nenhum teste foi alterado. O `HEAD` da worktree avançou às 04:40 (fast-forward de `fix/GH-322-deleted-workspace-and-trace`), que em `packages/` e no `access` só trouxe teste do `board-persistence`.

## Decisões

| Questão                                            | Opções                                     | Escolhida                            | Por quê                                                                                                                                                                                                                                                                                          |
| -------------------------------------------------- | ------------------------------------------ | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Fluxo de repetição nos 18 casos de uso             | copiar em cada um; um ajudante             | `KeyedCommand`                       | um lugar para "corrida perdida relê o recibo antes do erro de negócio" (entrada 51)                                                                                                                                                                                                              |
| Repetição e autorização                            | permissão antes do recibo; recibo antes    | recibo antes                         | o recibo é por pessoa, e a repetição da exclusão precisa responder depois de o recurso sumir (`KeyedRequestsTest.answersTheDeletionAgainInsteadOfNotFound`). **Diverge do `board`** (`Commands.java`, permissão antes), que não devolve a resposta a quem perdeu o acesso. Levar ao orquestrador |
| `execute` antigo                                   | remover; manter                            | manter                               | testes existentes o usam (lista abaixo)                                                                                                                                                                                                                                                          |
| Adoção da conta e "pendente até o primeiro acesso" | nos dois caminhos; só no caminho com chave | só com chave                         | `InvitePersonTest.reportsAPersonTheProviderAlreadyHasButTheAccessDoesNot`, `keepsThePersonWhenTheMembershipCannotBeSavedAndIncludesThemOnRetry` e dois casos do `CreatePersonTest` afirmam o comportamento antigo                                                                                |
| Métodos sem recibo dos adaptadores                 | virar transação; acrescentar variantes     | variantes                            | os `Dynamo*Test` atuais seguem valendo; os antigos saem junto com o `execute` antigo                                                                                                                                                                                                             |
| Formato da imagem                                  | nome da classe; nome fixo                  | nome fixo e só os campos da resposta | renomear classe não invalida recibo gravado                                                                                                                                                                                                                                                      |
| Nome do agrupamento na imagem do membro            | guardar; repetir o id                      | repetir o id                         | a resposta leva só tipo e id                                                                                                                                                                                                                                                                     |
| Comando sem resposta                               | imagem vazia; sem imagem                   | sem imagem (`none`)                  | a repetição responde `204`                                                                                                                                                                                                                                                                       |
| Desativar repetido                                 | só responder; refazer o provedor           | refaz se a pessoa segue inativa      | o recibo sai antes das duas chamadas (D9)                                                                                                                                                                                                                                                        |
| Revogar de quem não é administrador                | gravar recibo; não gravar                  | não gravar                           | nada mudou                                                                                                                                                                                                                                                                                       |

Fontes das decisões, na ordem da tabela (núcleo em `core/src/main/java/.../application/service`, testes na árvore `core/src/test`): `KeyedCommand.java`; `GH-313-relatorio-de-decisoes.md:407-412` (GH-322); lista de testes abaixo; `InvitePersonTest` e `CreatePersonTest`; `Dynamo*Test`; `ReceiptImages.java`; `MemberResponse.java`; `ReceiptImages.java`; `desenho-acesso.md` (D9); `RevokePlatformAdmin.java`.

**Adoção e e-mail confirmado:** o `creation` grava `email_verified=true` em toda conta criada pelo serviço (`CognitoIdentityAdministration.java:187`), então a conta que uma tentativa interrompida deixou sempre é adotada. A recusa só pega conta criada por outro caminho sem confirmação; se o pool permitir autocadastro, essa é a proteção (`desenho-acesso.md:137`, valor não conferido).

**Fakes dos testes:** os `InMemory*` das duas árvores têm as formas com recibo e o `findByEmail`; nada falta.

## Itens por transação (limite 100)

| Operação                            | Itens                                 |
| ----------------------------------- | ------------------------------------- |
| Criar workspace                     | 3                                     |
| Renomear workspace                  | 2                                     |
| Excluir workspace                   | 3 (workspace, outbox, recibo)         |
| Gravar ou excluir papel             | 2                                     |
| Criar agrupamento                   | 3                                     |
| Alterar agrupamento                 | 2, ou 4 quando o nome muda            |
| Excluir agrupamento                 | 3                                     |
| Atribuir membro, atributos, convite | 2                                     |
| Remover membro                      | 2 + agrupamentos (teto 98, total 100) |
| Registrar pessoa                    | 4 ou 5                                |
| Ativar ou desativar                 | 2                                     |
| Administração da plataforma         | 1 `PutItem`, sem transação            |

**Mudança de comportamento:** quem está em 99 agrupamentos passa a receber `409` na remoção (antes o teto era 99; o recibo ocupa uma ação).

## IAM (devops)

`infra/terraform/envs/local/access/main.tf`:

- `dynamodb:GetItem`, `PutItem`, `DeleteItem` (linhas 169 a 171) e `cognito-idp:AdminGetUser` (184) já existem.
- **Falta `dynamodb:UpdateItem`** no statement da tabela: a ativação com recibo é um `Update` dentro da transação. O código anterior já usava `updateItem` (`updateProfile`, `changeActive`), então a falta é anterior a este passo.
- **Falta também `dynamodb:Scan`** (busca de pessoas, `DynamoPeople`); entrada 54 do relatório.
- O TTL `expiresAt` da tabela já existe (`envs/local/data/main.tf:65`).

## Testes que o `qa` ajusta ou cria

- **Nenhum `Dynamo*Test` deve quebrar**: os métodos sem recibo não mudaram.
- **Falta cobrir** as variantes com recibo dos cinco adaptadores (ordem das ações, posição do recibo, `ReceiptContended`, disputa em outro item), `DynamoReceipts`, `ReceiptImages` (ida e volta de cada formato) e `findByEmail` do Cognito.
- **Usam o `execute` antigo** e precisam migrar antes de ele sair: `CreateWorkspaceTest`, `RenameWorkspaceTest`, `DeleteWorkspaceTest`, `CreateRoleTest`, `UpdateRoleTest`, `DeleteRoleTest`, `CreateGroupTest`, `UpdateGroupTest`, `DeleteGroupTest`, `AssignMemberTest`, `ChangeMemberAttributesTest`, `RemoveMemberTest`, `InvitePersonTest`, `CreatePersonTest`, `DeactivatePersonTest`, `ReactivatePersonTest`, `GrantPlatformAdminTest`, `RevokePlatformAdminTest` e `FlociInvitationTest`. A lista saiu de quem constrói os casos de uso; os `*ReplayTest` e o `InterruptedInvitationTest` também aparecem nela, por causa do preparo.

## Outros chamadores e observabilidade

- `apps/backend/access/scripts/smoke-local.sh` e `smoke-workspace-deletion.sh` gravam sem a chave e passam a receber `400`. Não os alterei. A criação da conta de administração local: **não conferido**.
- `ReplayedRequests` e `RequestsInProgress`: coletor, painel (`infra/terraform/modules/observability-stack/config/grafana-dashboard-access.json`) e checagem ficam com o devops; o filtro de medidas do coletor, **não conferido**.

## Volta atrás e painel antigo

- **Rollback desta versão:** a anterior ignora os itens `RECEIPT#` e o TTL os apaga em até 24 h (mais o atraso do TTL). A busca de pessoas filtra `sk = PROFILE`, mas os recibos ocupam posições do `Scan` limitado (`MAX_SCANS = 10`), e uma página pode vir com menos resultados. Os recibos entram no stream da tabela; o publicador escolhe itens pela marca `#OUTBOX#` (`OutboxItem.java:34`), e **não conferi** o filtro dele.
- **Painel antigo, sem a chave:** as 18 gravações respondem `400 invalid_input`. Painel e BFF sobem antes do `access` (entrada 35).
- **Os métodos sem recibo** não são mais chamados pelas rotas.

## Não conferido e riscos

- Compilação, testes, Spotless e a geração do OpenAPI. O `openapi.yaml` foi editado à mão; o build o regenera (`store-schema-directory=openapi`) e o diff precisa ir junto. O teste Go do BFF (`access_directory_test.go`) e o `entry.tf` leem esse arquivo.
- O caminho sem corpo: o `BodyCapture` só roda quando a rota lê corpo; nas demais o hash é de método e caminho.
- `findByEmail` usa o e-mail como nome de usuário, como o `creation` faz. Em pool real com e-mail como apelido, **não conferi**.
- As linhas novas saem pelo `LogContext` da rota; conferir na pilha local se `workspaceId` e `requestId` aparecem.

## O que rodar

```bash
./gradlew --no-daemon :idempotency:spotlessApply :outbox:spotlessApply :access-core:spotlessApply :access:spotlessApply
./gradlew --no-daemon :access-core:testClasses :access:testClasses
./gradlew --no-daemon :idempotency:test
./gradlew --no-daemon --continue :access-core:test
./gradlew --no-daemon :access:test
./gradlew --no-daemon :access:quarkusBuild
```

Se faltar lockfile: `./gradlew resolveAndLockAll --write-locks`. Depois, `go test` do `backoffice-bff`. O teste do `board` que o passo 1 deixou vermelho é do passo 3.
