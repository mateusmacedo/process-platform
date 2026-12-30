# Retorno: caminho sem chave do `access` removido (#326, passo 8)

**Nada foi compilado nem executado.** Java só roda pelo Gradle, com quem orquestra. A conferência foi por leitura e por
busca em texto. Caminhos relativos a `apps/backend/access`.

## O que saiu

- **Casos de uso** (`core/.../application/service`): o `execute` sem chave dos 18 (`AssignMember`,
  `ChangeMemberAttributes`, `CreateGroup`, `CreatePerson`, `CreateRole`, `CreateWorkspace`, `DeactivatePerson`,
  `DeleteGroup`, `DeleteRole`, `DeleteWorkspace`, `GrantPlatformAdmin`, `InvitePerson`, `ReactivatePerson`,
  `RemoveMember`, `RenameWorkspace`, `RevokePlatformAdmin`, `UpdateGroup`, `UpdateRole`) e os construtores curtos, sem
  recibos. O recibo agora é exigido com `requireNonNull`, também no `SaveRecentWorkspace`.
- **Auxiliares que só o caminho antigo usava:** `include` e `invite` do `InvitePerson`, o `rename` de dois argumentos do
  `RenameWorkspace` e o `provision(profile, awaiting)` do `PersonProvisioning`.
- **Nomes simplificados:** `includeKeyed` virou `include`, `provisionAdopting` virou `provision`, e
  `MAX_GROUPS_LEFT_WITH_RECEIPT` virou `MAX_GROUPS_LEFT` (98, o limite que o caminho com chave já aplicava; a
  constante antiga, 99, saiu).
- **`GrantPlatformAdmin`:** o efeito, que o caminho com chave buscava no `execute` público, virou o privado `grant`.
- **Portas sem a forma sem recibo:** `Workspaces` (`create`, `save`, `delete`), `Roles` (`save`, `delete`), `Groups`
  (`add`, `replace`, `delete`), `Memberships.remove` e `People.changeActive`.
- **Ficaram, porque há outro uso:** `Memberships.save(Membership)` (usado pelo `IdentifyPerson`) e
  `People.register(person, identity)` (`IdentifyPerson` e `PersonProvisioning.invite`).
- **Adaptadores do DynamoDB:** os métodos correspondentes de `DynamoWorkspaces`, `DynamoRoles`, `DynamoGroups` (e o
  `overwrite` sem recibo), `DynamoMemberships` e `DynamoPeople`.
- **Testes:** nenhum saiu (772 métodos antes, 773 agora). Do `MockedDynamo` saíram os auxiliares `refusesUpdates` e
  `delete()`, sem uso.
- Busca em `consumer/` e `packages/`: nenhum uso das assinaturas removidas. Não existe `src/testFixtures`.

## Testes que mudaram de afirmação

| Teste                                                                                                         | Antes                   | Agora                                                                           | Por quê                                                                                        |
| ------------------------------------------------------------------------------------------------------------- | ----------------------- | ------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `InvitePersonTest.reportsAPersonTheProviderAlreadyHas…`, renomeado para `adoptsAPersonTheProviderAlreadyHas…` | `identity_exists`       | a conta é adotada, o vínculo fica `PENDING` e o provedor continua com uma conta | adoção da conta confirmada sem pessoa (relatório de decisões da #313, linhas 206-207 e 437)    |
| `InvitePersonTest.refusesAnUnconfirmedAccountThatTheAccessDoesNotKnow` (novo)                                 | não existia             | `identity_exists`                                                               | guarda a recusa que o teste acima afirmava, no caso em que ela continua: e-mail não confirmado |
| `InvitePersonTest.keepsThePersonWhenTheMembershipCannotBeSaved…`                                              | a repetição dá `ACTIVE` | dá `PENDING`, com `invitedAt` igual a agora                                     | quem aguarda o primeiro acesso continua pendente (decisão 29 do `acesso-backend-2.md`)         |

Mudaram o arranjo, com a mesma afirmação:

- `CreatePersonTest.answersIdentityExistsWhenTheProviderAlreadyHasTheEmail`: a segunda criação usa outro ID de pessoa.
  Com o ID fixo, o provedor falso devolvia o mesmo ID, e o caso deixava de ser "outra pessoa com o mesmo e-mail".
- `CreatePersonTest.leavesTheProviderPersonToBeRegisteredOnFirstAccessWhenSavingFails`: a criação depois da falha usa
  outro ID, pelo mesmo motivo.
- `InvitePersonTest.rejectsMissingArguments`: passa a conferir também o recibo nulo.

Os demais passaram a chamar o caminho com chave por `Keyed.once(… , fresh())` (arquivo novo), com a mesma afirmação.
`LegalWorkspace` e `PlatformFixture` ligam os recibos aos repositórios em memória.

Nos testes do adaptador, a gravação virou sempre transação. As afirmações passaram a olhar a ação dentro dela, a contar
a ação do recibo e a receber a recusa como transação cancelada. Vale para `DynamoWorkspacesTest`, `DynamoRolesTest`,
`DynamoGroupsTest`, `DynamoMembershipsTest` e `DynamoPeopleTest`. O limite de agrupamentos passou de 99 para 98 no
teste, porque a constante antiga saiu.

Os `Floci*` (`DirectoryGroups`, `PeopleActive`, `WorkspaceDeletion`, `Invitation`) usam as formas com recibo
(`FreshReceipts.receipt()`, arquivo novo). O `FlociInvitationTest` convida com chave e com `DynamoReceipts`.

## Cobertura da adoção, da repetição e do recibo sem efeito

- Adoção: `InterruptedInvitationTest` (adota a confirmada, recusa a não confirmada, adota ao criar pessoa) e o teste
  renomeado acima.
- Repetição: `InterruptedInvitationTest.repeatsTheInvitationInsteadOfAlreadyMember`, o do perdedor e os testes de
  repetição do núcleo, que não mudaram.
- Recibo sem efeito: os testes de repetição do núcleo e o `DynamoReceiptWritesTest`, sem mudança.

## Sabotagens

Os 40 trechos `de` foram conferidos, cada um uma vez no arquivo. Só o **10** ("Passos do Cognito refeitos na repetição
da desativação") não existia, e já não existia antes deste passo: o `;` final saiu quando a chamada ganhou o `.map`.
Corrigi `de` e `para`. Não conferi se as demais ainda derrubam os testes.

## Decisões

| Questão                                                                | Opções                            | Escolhida e porquê                                                                                                        | Fonte                             |
| ---------------------------------------------------------------------- | --------------------------------- | ------------------------------------------------------------------------------------------------------------------------- | --------------------------------- |
| Métodos dos repositórios em memória que saíram das portas              | apagar; manter sem `@Override`    | manter: as formas com recibo delegam a eles, e os testes semeiam os dados por eles                                        | `InMemory*.java` das duas árvores |
| Construtores curtos                                                    | manter; tirar                     | tirar: só o caminho sem chave podia existir sem recibos                                                                   | pedido, item 2                    |
| Nomes `KeyedCommand`, `KeyedRequests`, `KeyedLegalWorkspace` e `Keyed` | renomear; manter                  | manter `Keyed*`: nomeiam a chave de repetição, que continua sendo um conceito. Renomear fica a critério de quem orquestra | pedido, item 3                    |
| Testes `Dynamo*` e `Floci*` dos métodos removidos                      | apagar; levar à forma com recibo  | levar: as afirmações de condição, versão e reserva continuam valendo                                                      | pedido, itens 1 e 2               |
| Recibo nos testes do adaptador                                         | montar em cada teste; um auxiliar | `FreshReceipts`, com chave nova por chamada                                                                               | `FreshReceipts.java`              |

## A rodar

```bash
./gradlew --no-daemon :access-core:spotlessApply :access:spotlessApply
./gradlew --no-daemon :access-core:testClasses :access:testClasses
./gradlew --no-daemon :access-core:test
./gradlew --no-daemon :access:test
./gradlew --no-daemon :access:flociTest
```

- O `spotlessApply` vem primeiro: há linhas acima de 80 colunas nos testes, que ele quebra.
- O `flociTest` precisa do Floci no ar. É o único que compila e roda de verdade os quatro `Floci*` contra a tabela.
- Há uma cópia do estado anterior em `/tmp/claude-backups/20261230_083355/access/`.
