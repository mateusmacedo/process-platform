# Retorno do qa: segunda rodada da chave do `process` (pacote 2)

Pedido: `../pedidos/simulacao-qa-2.md`. Itens 1, 2, 4 e 5 feitos. **O item 3 ficou pendente** (ver abaixo).

**Nada foi compilado nem executado.** A conferência de imports e assinaturas foi por leitura do código.

## Arquivos

Caminhos a partir de `apps/backend/process/`.

| Arquivo                                                                     | Mudança                                                                             |
| --------------------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| `src/test/java/.../adapters/out/persistence/MockedDynamo.java`              | `receiptImage(actions, kind)`: confere o recibo como última ação e devolve a imagem |
| `.../persistence/DynamoDefinitionsTest.java`                                | recibo em 5 testes e 2 casos novos de disputa do recibo                             |
| `.../persistence/DynamoConnectionsTest.java`                                | recibo em 4 testes; imagem sem o segredo                                            |
| `.../persistence/DynamoPartnersTest.java`                                   | recibo em 4 testes                                                                  |
| `.../persistence/DynamoVersionsTest.java`                                   | desativação por transação (2 testes) e imagem da publicação                         |
| `core/src/test/java/.../application/service/ConcurrentCommandsTest.java`    | novo, 14 testes de corrida e desfecho desconhecido                                  |
| `core/src/test/java/.../application/service/RepeatedSecretRemovalTest.java` | novo, 4 testes da repetição que tira o segredo                                      |
| `core/src/test/java/.../domain/model/ProcessModelTest.java`                 | saíram os 2 casos de `IdempotencyKey` e `Receipt` e o import                        |

## Item 3: pendente, depende de quem orquestra

As linhas `WARN` saem dos adaptadores da aplicação (`S3DraftDocuments.remove` e `SecretsManagerConnectionSecrets.remove`). Os testes deles, `S3DraftDocumentsTest` e `SecretsManagerConnectionSecretsTest`, estão fora da minha lista. Pedi a liberação por mensagem e não tive resposta; não editei nem criei arquivo paralelo.

Casos prontos para acrescentar, um em cada arquivo, com o `CapturedLog` de `adapters/in/rest`:

- **Rascunho**: a remoção no S3 falha; a chamada termina sem falha; há uma linha `WARN` `Orphan draft document kept` com `workspaceId`, `processId` e `revisionId`; a linha não tem chave de idempotência, nome do processo nem nome do bucket. Sabotagem: apagar o `log` em `remove`.
- **Segredo**: a remoção no cofre falha; há uma linha `WARN` `Orphan connection secret kept` com `workspaceId` e `connectionId`; a linha não tem o valor do segredo, o nome dele no cofre, a chave nem o nome da conexão. Sabotagem: apagar o `log`, ou pôr o nome do segredo na mensagem.

## Item 5: quem cobre cada caso na lib `packages/idempotency`

| Caso removido                                     | Teste da lib                                                                                                                                                                         |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `acceptsOnlyVisibleCharactersInTheIdempotencyKey` | `IdempotencyKeyTest`: `acceptsKeysFrom1To128VisibleCharacters`, `refusesAnEmptyKey`, `refusesAKeyLongerThan128Characters`, `refusesAKeyWithASpace`, `refusesAKeyOutsideVisibleAscii` |
| `answersTheSameRequestOfAReceipt`                 | `ReplayTest`: `findsTheReceiptOfTheSameRequest`, `refusesTheSameKeyWithAnotherRequest`; `ReceiptTest.givesBackTheStoredResult`                                                       |

Não há lacuna, então a lib não mudou. O `core/.../domain/model/IdempotencyKey.java` e o `core/.../domain/port/out/Receipt.java` podem sair (backend): o grep nos testes e fixtures só achava o `ProcessModelTest`.

## Falha esperada e sabotagem

### Adaptadores (item 1)

Hoje devem passar. Antes, 14 falhavam (relatórios do Gradle das 09:59): contagem de ações, o `requestHash` antigo e o `NullPointerException` da desativação.

| Testes                                                       | Sabotagem que derruba                                                                                                                 |
| ------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------- |
| Todos os que usam `receiptImage`                             | tirar o recibo da transação ou pô-lo antes das outras ações; trocar `requestHash` por `bodyHash`; mudar o prazo de 24 h ou a condição |
| Definições (criar, descrição, nome, ponteiro, duplicar)      | imagem com a revisão anterior (`read` no lugar da gravada)                                                                            |
| Conexões (criar, trocar, renomear, remover)                  | pôr o segredo ou outro atributo na imagem; `kind` errado                                                                              |
| Parceiros (criar, trocar, renomear, remover)                 | imagem do parceiro lido no lugar do trocado; imagem não vazia na remoção                                                              |
| `deactivatesTheVersionOnlyWhenItExists`                      | voltar ao `updateItem` sem recibo; tirar `attribute_exists(pk)`                                                                       |
| `refusesToDeactivateAMissingVersion`                         | recusa da primeira ação virar `412` em vez de `not_found`                                                                             |
| `publishesTheVersionTheMarkAndThePointerTogether`            | recibo com imagem diferente do item da versão                                                                                         |
| `answersConflictWhenTheSameRequestAlreadyWroteTheReceipt`    | `writeOnce` devolver sucesso quando há vencedor                                                                                       |
| `answersConflictWhileTheSameRequestIsStillWritingItsReceipt` | tratar `TransactionConflict` no recibo como `precondition_failed`                                                                     |

### `ConcurrentCommandsTest` (item 2)

| Testes                                                                                                                          | Sabotagem que derruba                                                              |
| ------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| `createsOneProcess…`, `editsTheProcessOnce`, `savesOneDraft…`, `createsOneConnection…`, `createsOnePartner`, `deactivatesOnce…` | tirar a releitura do recibo em `KeyedCommand.execute`                              |
| `createsOneProcess…`, `savesOneDraft…` (documentos)                                                                             | tirar o descarte em `onFailure` de `Leftovers`                                     |
| `duplicatesOnce…`                                                                                                               | tirar o segundo descarte de `Leftovers` (cópia de outra revisão) ou `noticeReplay` |
| `createsOneConnection…` (segredo)                                                                                               | tirar o `SecretRollback` de `CreateConnection.save`                                |
| `keepsTheDocumentWhenTheOutcomeOf…` (3)                                                                                         | descartar em qualquer falha, e não só em `ProcessError`                            |
| `answersTheCreationThatWasWrittenBeforeTheFailure`                                                                              | descartar em qualquer falha, ou não reler o recibo                                 |
| `keepsTheSecretWhenTheOutcomeOfTheConnectionIsUnknown`                                                                          | desfazer o segredo em qualquer falha                                               |
| `keepsTheNewSecretWhenTheOutcomeOfTheChangeIsUnknown`                                                                           | idem em `ChangeConnection.forgetNew`                                               |
| `keepsTheNewSecretWhileTheSameChangeIsStillBeingWritten`                                                                        | tirar a exceção do código `CONFLICT` em `forgetNew`                                |

### `RepeatedSecretRemovalTest` (item 4)

| Teste                                                       | Sabotagem que derruba                    |
| ----------------------------------------------------------- | ---------------------------------------- |
| `removesTheSecretAgainWhenTheRemovalIsRepeated`             | tirar `removeSecretAgain`                |
| `removesTheSecretAgainWhenTheChangeThatDroppedItIsRepeated` | `repeated` devolver o recibo sem remover |
| `keepsTheSecretTheConnectionGainedAfterTheDrop`             | remover sem olhar a conexão atual        |
| `removesTheSecretAgainWhenTheConnectionIsGone`              | exigir `current != null` para remover    |

## Decisões

1. **Como conferir o recibo.** Opções: asserções repetidas em cada teste; um auxiliar no `MockedDynamo`. Escolhida: o auxiliar, porque `kind`, resumos, prazo e condição são iguais em todos. Fonte: `ReceiptItems.write` e `DynamoTransactions.writeOnce`.
2. **Imagem de conexão sem o segredo.** Opções: só `assertFalse(containsKey("secret"))`; igualdade com `ConnectionItems.connection` mais a checagem. Escolhida: a segunda, que pega qualquer atributo a mais. Fonte: pedido, item 1; `ConnectionItems.connection`.
3. **Disputa do recibo no `writeOnce`.** Opções: confiar nas rotas; 2 casos no adaptador. Escolhida: os casos, que fixam o `409` da entrada 79 (o `412` dos itens já tinha teste). Fonte: entrada 79 (`plans/backend/GH-313-relatorio-de-decisoes.md:542`); `DynamoTransactions.settle`.
4. **Como provocar a corrida.** Opções: threads; fakes que rodam a vencedora dentro da gravação da perdedora. Escolhida: a segunda, determinística. Os fakes originais nunca perdem a corrida (`InMemoryReceipts.store` sobrescreve), então as subclasses cumprem o contrato das portas (`conflict` com recibo já gravado; duplicação devolve a cópia vencedora). Ficaram no próprio teste porque os fixtures são do backend. Fonte: `InMemoryReceipts.store`; contrato em `KeyedCommand` e `DuplicateProcess.noticeReplay`.
5. **Onde pôr a repetição do segredo.** Opções: no `ConnectionsTest`; arquivo novo. Escolhida: novo, porque o pedido me dá só testes novos no núcleo. Fonte: pedido, seção "Arquivos".
6. **Segredo que sobra, na repetição.** Opções: `failNextRemove`; gravar o segredo de novo depois da primeira resposta. Escolhida: gravar, porque a falha única de remoção é recuperada no mesmo pedido. Fonte: `ChangeConnection.repeated`; `RemoveConnection.removeSecretAgain`.
7. **Item 3.** Opções: editar os dois testes fora da lista; arquivo novo na aplicação; pedir liberação. Escolhida: pedir, pela regra de não contornar restrição. Fonte: `regras-comuns.md` e o pedido, seção "Arquivos".

## Não testado e divergências

- Nada rodou. Os testes de corrida usam fakes: a atomicidade real é a condição do recibo, coberta só pelo cliente simulado, não pelo Floci.
- O fake de desativação grava `VersionSummary` no recibo; o adaptador grava imagem vazia. Os testes não dependem disso.
- A corrida de conexão com segredo compartilha o nome no cofre só na troca; na criação, cada tentativa tem o próprio id.

## Para quem orquestra rodar

Um por vez: `:process-core:testClasses`, `:process:testClasses`, `spotlessApply` dos dois, `:process-core:test`, `:process:test`.
