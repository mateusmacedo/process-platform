# GH-275: achados do Sonar na operação assistida (backend)

**Java não compilado nem testado** (nada de Gradle, `javac` ou JUnit). No painel: `use-suggestion.spec.tsx` com 49 de 49 testes e `biome check` sem correção.

## Um por achado (97)

| Arquivo:linha                           | Regra | O que mudou                                                                                                        |
| --------------------------------------- | ----- | ------------------------------------------------------------------------------------------------------------------ |
| `InboxHandler.java:130`                 | S6213 | `record` virou `delivery`                                                                                          |
| `InboxHandler.java:60`                  | S6213 | `record` virou `delivery`                                                                                          |
| `InboxHandler.java:68`                  | S6213 | `record` virou `delivery`                                                                                          |
| `MessageVisibility.java:33`             | S1845 | campo `renewal` virou `renewalInterval`                                                                            |
| `SuggestionsHandler.java:114`           | S6213 | `record` virou `delivery`                                                                                          |
| `SuggestionsHandler.java:122`           | S6213 | `record` virou `delivery`                                                                                          |
| `SuggestionsHandler.java:63`            | S6213 | `record` virou `delivery`                                                                                          |
| `SuggestionsHandler.java:71`            | S6213 | `record` virou `delivery`                                                                                          |
| `SuggestionsHandler.java:89`            | S6213 | `record` virou `delivery`                                                                                          |
| `ObservedSuggestionTools.java:173`      | S1612 | `span::end`                                                                                                        |
| `ObservedTurnInference.java:59`         | S1612 | `span::end` por variável `Runnable closeSpan` (no `Multi` a referência direta seria ambígua)                       |
| `Answering.java:52`                     | S107  | recebe `AnswerSuggestion.Stores` (5 parâmetros), produzido em `consumer/config/UseCases`                           |
| `MessageVisibilityTest.java:43`         | S2925 | sem `sleep`: `Semaphore` liberado a cada renovação; `awaitQuiet` espera uma janela sem pedido, com prazo           |
| `MessageVisibilityTest.java:45`         | S2925 | sem `sleep`: `Semaphore` liberado a cada renovação; `awaitQuiet` espera uma janela sem pedido, com prazo           |
| `MessageVisibilityTest.java:68`         | S2925 | sem `sleep`: `Semaphore` liberado a cada renovação; `awaitQuiet` espera uma janela sem pedido, com prazo           |
| `MessageVisibilityTest.java:91`         | S1186 | `close()` lança `UnsupportedOperationException` com o motivo                                                       |
| `ObservedTurnInferenceTest.java:53`     | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |
| `AnswerSuggestion.java:135`             | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `AnswerSuggestion.java:158`             | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `AnswerSuggestion.java:162`             | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `AnswerSuggestion.java:182`             | S6878 | padrão de record                                                                                                   |
| `AnswerSuggestion.java:186`             | S6878 | padrão de record                                                                                                   |
| `AnswerSuggestion.java:187`             | S6878 | padrão de record                                                                                                   |
| `AnswerSuggestion.java:222`             | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `AnswerSuggestion.java:225`             | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `AnswerSuggestion.java:44`              | S1135 | frase sem a palavra "todo"                                                                                         |
| `AnswerSuggestion.java:89`              | S107  | record `Stores` com as sete portas de estado guardado (6 parâmetros)                                               |
| `CancelSuggestion.java:65`              | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `CloseWorkspaceSuggestions.java:50`     | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `DeliverPart.java:53`                   | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `MemberCheck.java:37`                   | S6878 | padrão de record                                                                                                   |
| `ReleaseRequestSlot.java:66`            | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `RequestSuggestion.java:126`            | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `ReserveRequestSlot.java:62`            | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `StageTrail.java:30`                    | S3077 | `AtomicReference<Mark>` no lugar de `volatile` (ver abaixo)                                                        |
| `StageTrail.java:61`                    | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `StopSuggestion.java:62`                | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `SuggestionTurnGate.java:140`           | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `SuggestionTurnGate.java:143`           | S3358 | ternário interno virou o método `reserveCeiling`                                                                   |
| `SuggestionTurnGate.java:143`           | S5411 | `.booleanValue()` (mantém o comportamento: nulo continua falhando)                                                 |
| `OpenQuestion.java:8`                   | S1135 | frase sem a palavra "todo"                                                                                         |
| `PartTool.java:57`                      | S1905 | cast removido                                                                                                      |
| `ProposalContract.java:55`              | S1135 | frase sem a palavra "todo"                                                                                         |
| `ProposedOperation.java:7`              | S1135 | frase sem a palavra "todo"                                                                                         |
| `InMemoryAssistance.java:166`           | S1172 | método morto `add` removido do fixture (a porta `Spending` não o declara mais)                                     |
| `Purchase.java:50`                      | S1135 | frase sem a palavra "todo"                                                                                         |
| `AnswerSuggestionTest.java:308`         | S1612 | referência de método no lugar da lambda                                                                            |
| `AnswerSuggestionTest.java:349`         | S1612 | referência de método no lugar da lambda                                                                            |
| `AnswerSuggestionTest.java:748`         | S1612 | referência de método no lugar da lambda                                                                            |
| `ReadToolsTest.java:91`                 | S5785 | `assertEquals`                                                                                                     |
| `RequestSlotWiringTest.java:84`         | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |
| `RequestSuggestionTest.java:192`        | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |
| `ErrorMapper.java:60`                   | S6213 | método `record` virou `observe`                                                                                    |
| `SuggestionsResource.java:67`           | S107  | record `Reads` (abertas, uma, partes), produzido em `config/UseCases` (6 parâmetros)                               |
| `ProcessDraftsAdapter.java:40`          | S1905 | cast removido (`ProcessDraftsAdapter::translated`)                                                                 |
| `UseCases.java:66`                      | S107  | usa o `RequestSuggestion.Ports` já existente, agora produzido como bean (3 parâmetros)                             |
| `SuggestionsResourceTest.java:54`       | S1612 | referência de método no lugar da lambda                                                                            |
| `use-suggestion.spec.tsx:174`           | S5906 | `toHaveLength`                                                                                                     |
| `use-suggestion.spec.tsx:200`           | S5906 | `toHaveLength`                                                                                                     |
| `use-suggestion.spec.tsx:204`           | S5906 | `toHaveLength`                                                                                                     |
| `use-suggestion.spec.tsx:303`           | S5906 | `toHaveLength`                                                                                                     |
| `AssistanceTable.java:96`               | S1135 | frase sem a palavra "todo"                                                                                         |
| `DynamoSpending.java:126`               | S6213 | `record` saiu junto com o método `callClosed`                                                                      |
| `DynamoSpending.java:136`               | S6244 | builder com consumer                                                                                               |
| `DynamoSpending.java:137`               | S6244 | builder com consumer                                                                                               |
| `DynamoSpending.java:175`               | S6244 | builder com consumer                                                                                               |
| `DynamoSpending.java:191`               | S6244 | builder com consumer                                                                                               |
| `DynamoSuggestions.java:139`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:139`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:160`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:207`            | S6244 | builder com consumer                                                                                               |
| `DynamoSuggestions.java:262`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:263`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:288`            | S1192 | constante em `DynamoSuggestions`                                                                                   |
| `DynamoSuggestions.java:379`            | S6244 | builder com consumer                                                                                               |
| `DynamoChangedSuggestionsTest.java:52`  | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |
| `DynamoChangedSuggestionsTest.java:62`  | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |
| `DynamoClosedWorkspaceTest.java:81`     | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoSpendingTest.java:4`             | S1128 | import removido                                                                                                    |
| `DynamoSpendReservationsTest.java:11`   | S1128 | import removido                                                                                                    |
| `DynamoSpendReservationsTest.java:271`  | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoSuggestionProgressTest.java:100` | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoSuggestionProgressTest.java:19`  | S1128 | import removido                                                                                                    |
| `DynamoSuggestionProgressTest.java:206` | S5785 | `assertNotNull`                                                                                                    |
| `DynamoSuggestionProgressTest.java:336` | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoSuggestionProgressTest.java:354` | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoSuggestionProgressTest.java:84`  | S1612 | referência de método no lugar da lambda                                                                            |
| `DynamoWorkspaceClosuresTest.java:40`   | S2699 | `assertDoesNotThrow` na segunda marca recusada pela condição                                                       |
| `MockedDynamo.java:125`                 | S8491 | o Javadoc solto voltou para cima de `written()`                                                                    |
| `MockedDynamo.java:149`                 | S1612 | referência de método no lugar da lambda                                                                            |
| `TableExpressions.java:31`              | S8786 | a expressão só acha `SET                                                                                           | ADD | REMOVE`; o corpo de cada cláusula é o trecho até a próxima |
| `OutputShape.java:16`                   | S1135 | frase sem a palavra "todo"                                                                                         |
| `OutputShape.java:38`                   | S1192 | o helper `requireDescription`                                                                                      |
| `LoopRun.java:133`                      | S6878 | padrão de record                                                                                                   |
| `LoopRun.java:35`                       | S1135 | frase sem a palavra "todo"                                                                                         |
| `LoopRun.java:38`                       | S6539 | o atendimento das ferramentas saiu para `ToolAnswering`; `LoopRun` fica com 19 dependências (contagem por leitura) |
| `ToolLoopRefusalTest.java:275`          | S5778 | as chamadas que preparam a entrada saíram da lambda; ficou só a que lança                                          |

## `S3077` em `StageTrail`: qual corrida existe

Por leitura, **não há corrida de escrita demonstrada**: `Mark` é imutável; `claimed()` roda antes do laço, sem outro escritor; `LoopRun` trata os eventos da volta em sequência (`transformToUniAndConcatenate`), então `enter` e `append` das ferramentas não se cruzam. O que existe é escrita e leitura em threads diferentes (callback do cliente da AWS e relatório), que o `volatile` já cobria, e uma possível gravação tardia de `append`/`enter` quando a interrupção vence a corrida do `LoopRun`. A troca torna atômico o ler-e-gravar de `claimed()` e mantém a visibilidade; ela **não** ordena gravações entre si. O achado fecha pela forma, não por um defeito observado.

## Decisões

| Questão                         | Opções                                                         | Escolhida        | Porquê / fonte                                                                                                                                                   |
| ------------------------------- | -------------------------------------------------------------- | ---------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `S5411`                         | `Boolean.TRUE.equals(x)`; `x.booleanValue()`                   | `booleanValue()` | a primeira trocaria a falha no item nulo por `false` em silêncio                                                                                                 |
| `S107` em `AnswerSuggestion`    | dois records (estado e execução); um record do estado guardado | um `Stores`      | segue o `RequestSuggestion.Ports` do mesmo pacote; portas de estado têm um sentido comum, e inferência, ferramentas, permissões, limites e relógio ficam à vista |
| `S107` em `SuggestionsResource` | agrupar leituras (3); agrupar encerramentos (2)                | leituras         | deixa folga (6 de 7)                                                                                                                                             |
| `S6539`                         | extrair o atendimento de ferramentas; extrair o relatório      | ferramentas      | leva quatro contas e quatro tipos junto                                                                                                                          |
| `S2925`                         | Awaitility; relógio injetado no `Multi`; semáforo do JDK       | semáforo         | sem dependência nova (locks) e sem mudar produção                                                                                                                |
| `S1172`                         | manter o método sem parâmetros; remover                        | remover          | `Spending` só declara `of`                                                                                                                                       |
| `S8786`                         | quantificador possessivo; dividir pelo nome das cláusulas      | dividir          | some o retrocesso                                                                                                                                                |

## Comportamento

Nenhuma mudança pretendida. Diferenças que existem:

- `TableExpressions` (auxiliar de teste) já não exige espaço depois de `SET|ADD|REMOVE`. Quem prova o resto são os testes de `DynamoSuggestionProgressTest` que usam `TableExpressions.applied` (**não rodados**). Não há teste próprio de aceita e recusa.
- `keepsRenewingUntilCancelled` passa a exigir uma janela de 100 ms sem renovação, em até 5 s, em vez de comparar a contagem depois de dormir.

## Não provado / a rodar (quem orquestra)

1. `spotlessApply` em `inference`, `assistance-core`, `assistance`, `assistance-consumer`, `assistance-persistence` (a indentação e a ordem de import dos trechos gerados não passaram pelo formatador).
2. `testClasses` dos cinco.
3. `test` dos cinco; os `@QuarkusTest` de `assistance` e `assistance-consumer` provam os beans novos (`Stores`, `Reads`, `Ports`).
4. Cobertura e o Sonar: a regra `S6539` e a `S6244` só se confirmam na análise.

Riscos de compilação conferidos só por leitura: os `record` produzidos como bean `@Dependent`, `case ToolRequested(var call)` e `transactItems` com `TransactWriteItem.builder().update(consumer)`.

## Arquivos alterados

- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/queue/InboxHandler.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/queue/MessageVisibility.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/queue/SuggestionsHandler.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/tool/ObservedSuggestionTools.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/out/inference/ObservedTurnInference.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/config/Answering.java`
- `apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/config/UseCases.java`
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/MessageVisibilityTest.java`
- `apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/out/inference/ObservedTurnInferenceTest.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/AnswerSuggestion.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/CancelSuggestion.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/CloseWorkspaceSuggestions.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/DeliverPart.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/MemberCheck.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/ReleaseRequestSlot.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/RequestSuggestion.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/ReserveRequestSlot.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/StageTrail.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/StopSuggestion.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/SuggestionTurnGate.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/OpenQuestion.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/PartTool.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/ProposalContract.java`
- `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/ProposedOperation.java`
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerBench.java`
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java`
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ReadToolsTest.java`
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSlotWiringTest.java`
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/RequestSuggestionTest.java`
- `apps/backend/assistance/core/src/testFixtures/java/dev/processplatform/assistance/core/application/service/InMemoryAssistance.java`
- `apps/backend/assistance/core/src/testFixtures/java/dev/processplatform/assistance/core/domain/model/Purchase.java`
- `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/ErrorMapper.java`
- `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResource.java`
- `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ProcessDraftsAdapter.java`
- `apps/backend/assistance/src/main/java/dev/processplatform/assistance/config/UseCases.java`
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java`
- `apps/frontend/backoffice/src/shared/hooks/use-suggestion.spec.tsx`
- `packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/AssistanceTable.java`
- `packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/DynamoSpending.java`
- `packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/DynamoSuggestions.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoChangedSuggestionsTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoClosedWorkspaceTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoSpendReservationsTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoSpendingTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoSuggestionProgressTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoWorkspaceClosuresTest.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/MockedDynamo.java`
- `packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/TableExpressions.java`
- `packages/inference/src/main/java/dev/processplatform/inference/LoopRun.java`
- `packages/inference/src/main/java/dev/processplatform/inference/domain/model/OutputShape.java`
- `packages/inference/src/test/java/dev/processplatform/inference/ToolLoopRefusalTest.java`
- `packages/inference/src/main/java/dev/processplatform/inference/ToolAnswering.java (novo)`
