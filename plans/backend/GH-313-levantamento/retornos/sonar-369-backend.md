# Retorno do backend: achados do Sonar no PR #369

Os 12 achados foram corrigidos, sem marcação nem supressão. **Nada de Java foi compilado, formatado ou testado** (sem Gradle, `nx`, `javac` e JUnit). No shell, só `bash -n` passou; o roteiro não foi executado.

## S2259: era defeito

- Onde: `DynamoFieldCheckReceipts.toReceipt`. `IdempotencyRecord.result(item)` devolve `null` quando o item não tem o atributo `result` (`packages/outbox/.../IdempotencyRecord.java:67-71`; `keptResult` em `:80-88`), e o `image.get(VERDICT)` seguinte estoura.
- Caso que prova (para o teste do qa, em `DynamoFieldCheckReceiptsTest`): item com `requestHash`, `outcome = "checked"`, `expiresAt` no futuro e **sem** `result`. `find(scope)` falhava com `NullPointerException`; agora falha com `IllegalStateException` ("O recibo de idempotência não tem a imagem do recurso.").
- Alcance: só item corrompido. Nenhum caminho de escrita gera item `checked` sem `result`: o `complete` sempre grava a imagem, e o `reserve` grava `reserved` com mapa vazio. Era, portanto, falha com mensagem ruim num dado que o código não produz, e não um erro alcançável no uso normal.
- Correção: `IdempotencyRecord.keptResult`, o mesmo que `run-persistence/ReceiptItem` e `task-persistence/ReceiptItem` e `CommandRecords` já usam.
- Não coberto: item com `result` e sem `verdict` ainda daria NPE. O Sonar não aponta, e não mudei.

## Cada achado

| Regra   | Arquivo                                                                                                                                     | Mudança                                                                                                                                     | Risco                                                               |
| ------- | ------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------- |
| `S2259` | `packages/task-persistence/.../DynamoFieldCheckReceipts.java`                                                                               | `result` → `keptResult`                                                                                                                     | Só o tipo da exceção no item corrompido                             |
| `S1192` | `apps/backend/process/scripts/smoke-local.sh`                                                                                               | constante `task_label_query`, 5 usos                                                                                                        | Baixo; só `bash -n`                                                 |
| `S6213` | `MigrationReceipts`, `DynamoMigrationReceipts`, `InMemoryMigrationReceipts`                                                                 | `record` → `save`; chamadas em `CancelMigrationBatch`, `InMemoryMigrationBatches`, `InMemoryMigrationPlans` e `DynamoMigrationReceiptsTest` | Só nome                                                             |
| `S6213` | `process/.../RequestRecording.java`                                                                                                         | `record` → `remember` (é `@ServerRequestFilter`, sem chamador no código)                                                                    | Só nome                                                             |
| `S6213` | `process/core/src/testFixtures/.../InMemorySampleSets.java`                                                                                 | método privado `record` → `keepReceipt`                                                                                                     | Só nome                                                             |
| `S5411` | `task/core/.../CheckTaskField.java`                                                                                                         | `Boolean.TRUE.equals(mine)`                                                                                                                 | Nenhum; `reserve` não emite `null`                                  |
| `S2094` | `task/core/.../FieldCheckReceipts.java`                                                                                                     | `InProgress` ganha `receipt(requestHash)`, usado pelo adaptador                                                                             | Ver decisão 3; confirmar no Sonar                                   |
| `S9358` | `process/.../ReceiptItems.java`                                                                                                             | ternário movido para dentro de `Attributes.text`                                                                                            | Nenhum                                                              |
| `S1488` | `process/.../DynamoDefinitions.java`                                                                                                        | `return List.of(...)` direto                                                                                                                | Nenhum                                                              |
| `S107`  | `process/.../ProcessesResource.java`, `config/UseCases.java`, e os novos `ProcessQueries.java` e `ProcessWriteCases.java` no `process-core` | construtor de 8 para 3 parâmetros                                                                                                           | Injeção do CDI: só o `ProcessesResourceTest` (`@QuarkusTest`) prova |

## Decisões

1. **Molde do `S107`**. Opções: records de casos de uso no núcleo, produzidos na config (`board`: `AutomationUseCases.java:70-84` e `AutomationsResource.java:84`); classe no `adapters/in/rest` (`board`: `CardCommands`), que agrupa intenção de comando e não casos de uso. Escolhida: a primeira. Porquê: é o mesmo problema (construtor de recurso) já resolvido, e o produtor fica sem escopo, como no `board`.
2. **Nomes do `S6213`**. `save` (opções: `keep`, `record…`), porque o contrato diz "Grava o recibo"; `remember`, o nome do filtro de mesmo papel no `access` (`apps/backend/access/.../in/rest/RequestRecording.java:18`); `keepReceipt`, porque chama `receipts.store`.
3. **`S2094`**. Opções: (a) `enum` de instância única ou `interface`, que obrigam a mudar `new InProgress()` no `InMemoryFieldCheckReceipts`, do qa; (b) interface marcadora só para calar a regra, que é contorno; (c) dar ao record a fábrica do recibo da reserva. Escolhida: (c). Mantém o `new InProgress()`, a igualdade do record (o dublê usa `receipts.remove(scope, new Receipt(...))`) e o `InProgress.class` do teste.
4. **`S2259`**. Opções: `keptResult`; checagem própria no adaptador. Escolhida: `keptResult`, já existente.
5. **`scripts/`**. As regras comuns o dão ao devops, mas o pedido lista o achado para mim. Segui o pedido, que é o mais específico.

## O que rodar (quem orquestra)

1. `./gradlew --no-daemon spotlessApply` em `task-core`, `task-persistence`, `run-core`, `run-persistence`, `process-core` e `process`. A troca por `save` encurta linhas e o formatador pode reagrupar; `run` e `outbox` não mudaram.
2. `testClasses` e testes de `task-core`, `task-persistence`, `task`, `run-core`, `run-persistence`, `run`, `process-core` e `process`, incluindo o `ProcessesResourceTest`.
3. `smoke-local.sh` do `process` na conferência final no Floci.
4. Nova análise do Sonar no PR, para confirmar o `S2094`, o `S107` e o `S2259` (a linha tinha dois acessos, e tratei o de `image`).

## Depende de outro papel

- qa: o teste do caso do `S2259`, acima.
- qa (opcional): usar `InProgress.receipt(...)` no `InMemoryFieldCheckReceipts` (linhas 68 e 88). Hoje o `task-core` não chama o método novo, e não conferi se a cobertura conta a execução vinda do `task-persistence`.
- Sobreposição: `DynamoMigrationReceiptsTest.java` está na lista do qa (`S1612`, linha 238). Mudei só o nome nas linhas 80 e 173; ao terminar, conferir que as duas edições ficaram.

## Arquivos alterados

- `packages/task-persistence`: `DynamoFieldCheckReceipts.java`
- `packages/run-persistence`: `DynamoMigrationReceipts.java`, `DynamoMigrationReceiptsTest.java`
- `apps/backend/task/core`: `CheckTaskField.java`, `FieldCheckReceipts.java`
- `apps/backend/run/core`: `MigrationReceipts.java`, `CancelMigrationBatch.java`, `InMemoryMigrationReceipts.java`, `InMemoryMigrationBatches.java`, `InMemoryMigrationPlans.java`
- `apps/backend/process`: `ProcessesResource.java`, `RequestRecording.java`, `DynamoDefinitions.java`, `ReceiptItems.java`, `config/UseCases.java`, `scripts/smoke-local.sh`
- `apps/backend/process/core`: `ProcessQueries.java` (novo), `ProcessWriteCases.java` (novo), `InMemorySampleSets.java`
