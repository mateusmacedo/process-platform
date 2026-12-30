# Retorno: backend, #276 passo 1.6, três correções da API e os testes que faltavam

**Nada foi compilado, testado nem formatado.** A conferência foi estática: leitura das assinaturas, varredura de imports (sem uso ou faltando) nos arquivos Java alterados e busca das chamadas dos tipos mudados. Falta rodar `spotlessApply`, `testClasses` e os testes pelo Gradle.

## O que foi feito

### 1. Recibo da configuração

- `SettingsStore`: `receiptOf` e `save(settings, receipt)` abstratos; o `save` sem recibo saiu.
- `ChangeSettings`: `Repeat` obrigatório; saíram o ramo sem repetição e o construtor de 4 argumentos.
- `DynamoSettings`: uma gravação só, com o item e o recibo.
- Dublês (`InMemoryAssistance`, `StubStore`, `ConsumerWorld`): guardam e devolvem o recibo.
- `DynamoSettingsTest` e `DynamoClosedWorkspaceTest`: gravam com recibo. `MockedDynamo.writtenFirst()` é novo, porque o último `Put` passou a ser o do recibo.
- `SettingsUseCasesTest`: o auxiliar manda uma chave nova por chamada. As afirmações antigas não mudaram.

### 2. Permissões de quem administra a plataforma (`access`)

- `ListMemberPermissions` recebe `IdentityAdministration`. Pessoa desconhecida ou desativada: vazio, sem consulta. Membro ativo: papéis, sem consulta. Não membro ou convite pendente: `platformMembers()`; quem está no grupo recebe o que `Grants.of` dá a um `Actor` administrador.
- Falha do provedor sobe como `identity_unavailable` (503), sem recuperação.
- `UseCases` atualizado e `@APIResponse` 503 no `MemberPermissionsResource`.

### 3. `IdempotencyKey`

- O tipo do núcleo saiu com `trash`; código e testes usam o da lib. A chave inválida agora é `IdempotencyRefusal`, que o `ErrorMapper.repetition` já traduz para 400 `invalid_input`; a mensagem passa a ser a da lib.
- Da prova do tipo antigo, a lib não tinha só o caso nulo: `IdempotencyKeyTest.refusesAMissingKey`. O teste saiu do `RequestValuesTest`.

### 4. Testes novos

`PartToolTest`, `ListOpenSuggestionsTest`, `ListMemberPermissionsTest`, `MessageVisibilityTest`, `TestConversationsTest`, `ObservedSuggestionToolsTest`, e casos novos em `ReadSuggestionPartsTest`, `SettingsUseCasesTest`, `DynamoSettingsTest`, `MemberPermissionsResourceTest` e `IdempotencyKeyTest`.

- Em produção, só o `MessageVisibility` mudou por causa de teste: construtor de pacote com o intervalo da renovação, e `@Inject` no outro.

## Sabotagem que derruba cada teste novo

| Teste                                                                                    | Sabotagem                                                                                                      |
| ---------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| `refusesAMissingKey`                                                                     | a lib aceitar `null`                                                                                           |
| `answersARepeatedChangeWithWhatTheFirstOneSaved`                                         | ignorar o recibo em `changeOnce`, ou o dublê não o guardar                                                     |
| `refusesTheKeyOfAnotherChange`                                                           | usar hash fixo no recibo                                                                                       |
| `savesOnlyOneOfTwoDisputingChanges`                                                      | o dublê gravar sem conferir a revisão                                                                          |
| `writesTheReceiptWithTheChangeAndOnlyOnce`                                               | tirar a condição `attribute_not_exists(pk)`, o TTL ou o hash do `Put` do recibo, ou gravá-lo fora da transação |
| `readsBackTheReceiptItWrote`                                                             | `toReceipt` perder o hash, ou leitura sem `consistentRead`                                                     |
| `findsNoReceiptForAKeyNeverUsed`                                                         | devolver recibo para item ausente                                                                              |
| `offersOnlyTheOperationOfAnEditingIntent`                                                | oferecer todas as operações a qualquer intenção                                                                |
| `offersEveryOperationToWhoeverDescribesAProcess`                                         | omitir uma operação ou uma ferramenta fixa                                                                     |
| `asksTheModelForTheOperationWithoutItsType`                                              | não remover `type` da forma                                                                                    |
| `turnsTheArgumentsOfAnOperationIntoItsPart`                                              | não recolocar o `type` em `operationPart`                                                                      |
| `turnsTheUnderstandingIntoAPartWithItsExcerpt`                                           | trocar entendimento e trecho                                                                                   |
| `turnsAQuestionIntoItsPart`, `turnsAnExplanationIntoItsPart`                             | montar o campo errado do contrato                                                                              |
| `listsThePendingOnesOfTheWorkspace`                                                      | devolver lista vazia                                                                                           |
| `listsOnlyThoseOfTheAskedProcess`                                                        | tirar o filtro de processo                                                                                     |
| `leavesOutWhatWhoAsksMayNotRead`                                                         | tirar o `isReadableBy`                                                                                         |
| `leavesOutWhatNoLongerWaits`                                                             | tirar o `seenAt` ou o `isPending`                                                                              |
| `showsNoPartOfACancelledSuggestion`                                                      | tirar `CANCELLED` de `isWithheld`                                                                              |
| `givesEveryPermissionToAnAdministratorWhoIsNotAMember`                                   | voltar a contar só a participação                                                                              |
| `...WithAPendingInvitation`                                                              | tratar o pendente como membro                                                                                  |
| `answersAMemberWithoutAskingTheProvider` (núcleo e HTTP)                                 | consultar o grupo antes do vínculo                                                                             |
| `givesNothingToSomeoneRemovedFromTheGroup`, `answersNothingToSomeoneRemovedFromTheGroup` | dar tudo a todo não membro                                                                                     |
| `failsInsteadOfAnsweringNothingWhenTheProviderIsDown`, `answersUnavailable...`           | recuperar a falha com conjunto vazio                                                                           |
| `givesNothingToADeactivatedAdministrator`                                                | consultar o grupo antes de conferir `active`                                                                   |
| `answersEveryPermissionToAnAdministratorWhoIsNotAMember`                                 | produtor sem a consulta ao grupo                                                                               |
| `hidesTheMessageForOneMinuteAtOnce`                                                      | mudar os 60 s, ou só esconder no primeiro intervalo                                                            |
| `keepsRenewingUntilCancelled`                                                            | tirar os ticks, ou ignorar o cancelamento                                                                      |
| `goesOnWhenTheQueueRefusesTheRenewal`                                                    | tirar o `recoverWithNull`                                                                                      |
| `hasOneScriptForEachIntent`                                                              | faltar roteiro de uma intenção                                                                                 |
| `saysItIsATestAndAsksWithoutProposingAChange`                                            | roteiro propor operação, mudar o aviso ou citar ferramenta inexistente                                         |
| `offersTheReadingsAndThePartsOfTheIntent`                                                | trocar as leituras da intenção                                                                                 |
| `measuresTheTimeToTheFirstPartOnlyOnce`                                                  | tirar o `compareAndSet`                                                                                        |
| `countsARefusedPartWithItsReasonAndNotAsTheFirstOne`                                     | contar a recusa como primeira parte, ou perder o `Reason`                                                      |

## Decisões (para o relatório)

| Questão                              | Opções                                                     | Escolhida e porquê                                                                                                                                                                          |
| ------------------------------------ | ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `save` sem recibo                    | manter; remover com `Repeat` obrigatório                   | remover: nenhum `src/main` monta `Command` sem `Repeat` (`SettingsResource.java:93`), e o pedido manda sair se ninguém usa                                                                  |
| Teste do recibo no `MockedDynamo`    | reordenar os `Put` em produção; auxiliar que lê o primeiro | auxiliar: a produção não muda por causa do teste                                                                                                                                            |
| Como saber se a pessoa administra    | `identityOf` mais `contains`; `PlatformMember.inGroup`     | `inGroup`: já existe e resolve pessoa sem identidade ligada                                                                                                                                 |
| Permissões do administrador          | `Permission.all()` no caso de uso; `Grants.of`             | `Grants.of`: a regra fica num lugar só (pedido)                                                                                                                                             |
| Observabilidade da consulta ao grupo | log ou medida nova; o que a base registra                  | a base: a linha `request_completed` e o 503 do `ErrorMapper`. Não há log dizendo que a resposta veio por administrador (o núcleo não loga); decidir se a rule `observability-delivery` pede |
| Teste da renovação da visibilidade   | esperar 20 s; intervalo injetável                          | intervalo injetável, por construtor de pacote                                                                                                                                               |
| Dublê do progresso no consumidor     | dublê novo; `ConsumerWorld`                                | `ConsumerWorld`: o `InMemoryProgress` é privado do pacote nos fixtures                                                                                                                      |

## Não testado e pendências

- Nada rodou.
- `ChangeSettings` com duas gravações simultâneas da **mesma** chave: a segunda leva `precondition_failed` pela condição do recibo ou da revisão, sem releitura do recibo; não há teste.
- `MessageVisibility`: a linha `Message visibility not renewed` não é conferida.
- `ObservedSuggestionTools`: o span de cada chamada não é conferido.
- A rota de permissões agora chama o Cognito para não membro. A role do `access` já tem `ListUsersInGroup` (`apps/backend/access/README.md`); não conferi o Terraform.
- A descrição da rota no `openapi/` (503 novo) é do outro agente ou do build.
