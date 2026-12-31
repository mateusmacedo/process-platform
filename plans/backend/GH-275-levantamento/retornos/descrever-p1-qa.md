# Retorno P1 (#278, qa): testes de "Descrever processo"

## Estado

- **Go rodado** (`go test -p 2 ./cmd/backoffice-bff/`, `gofmt -l cmd/` limpo): 3 falhas, todas esperadas. `...RelayTheResolutionWithItsKeyAndBody` (404 no lugar de 204), `...ReturnTheResolutionConflictAsItCame` (404) e `TestAssistanceRoutesSeguemOContratoDoAssistance`, já vermelho pelo P0a.
- **Java escrito, não compilado nem rodado.** Nenhum Gradle, `nx`, `javac`, Biome ou `spotlessApply`.
- Nenhum `src/main` tocado por mim; o que aparece em `src/main` no `git status` é do P0a. Sem commit.

## O que rodar (quem orquestra)

1. `testClasses` e testes de `assistance-core`, `assistance-persistence`, `assistance` e `assistance-consumer`.
2. `spotlessApply` nos quatro.
3. `pnpm format` no `D-01.json` (gerado por script, pode não estar no formato do Biome).

## Arquivos (base `asst` = `apps/backend/assistance`)

- Novos: `core/src/test/.../ResolveSuggestionTest.java`, `.../ProposalDescribeProcessTest.java`; `packages/assistance-persistence/src/test/.../DynamoSuggestionResolutionsTest.java`; `asst/src/test/.../SuggestionResolutionResourceTest.java`, `SuggestionDocumentResourceTest.java`; `consumer/src/test/.../evaluation/{DescribeProcessCase,DescribeProcessCaseTest}.java`; `consumer/src/test/resources/evaluation/cases/D-01.json`.
- Alterados: `InMemoryAssistance.java` (testFixtures) e `StubStore.java` (implementam `SuggestionResolutions`); `ProposalReviewTest`, `AccessUnavailableRoutesTest`, `OpenApiContractTest`, `TestConversationsTest`, `ObservedSuggestionToolsTest`, `SuggestionsFunctionTest`, `backoffice-bff/cmd/backoffice-bff/assistance_routes_test.go`.

## Testes antigos alterados, e por quê

| Teste                                                     | Mudança                                                                                                | Motivo                                                                                                                    |
| --------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------- |
| `ProposalReviewTest.acceptsAWholeProcessDrawnFromNothing` | ganhou `setDefaultBranch` em `b2`                                                                      | a decisão nova tem condição em `b1` e nada em `b2`, o que o E3 passa a recusar. **Agora fica vermelho até o P2** (`#278`) |
| `TestConversationsTest.hasOneScriptForEachIntent`         | virou `keepsTheGeneralScriptOfEachIntentAfterTheSpecificOnes`; o outro teste filtra só o roteiro geral | os roteiros do D-01 quebram a igualdade exata                                                                             |
| `OpenApiContractTest`, `AccessUnavailableRoutesTest`      | incluem a rota `resolution`                                                                            | contrato do P0a. O primeiro teste da lista já estaria vermelho sem isso                                                   |

## Falha esperada antes do P2

No Java, tudo desta seção é **esperado, não rodado**. No Go foi conferido: exatamente as 3 falhas acima (`assistance_routes_test.go:41`, `:106` e `:122`).

| Grupo                                                                                                                       | Como falha                                                                                                                                                     |
| --------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ResolveSuggestionTest`, `SuggestionResolutionResourceTest` (menos o sem chave/corpo, o 404 de espaço oculto)               | `UnsupportedOperationException #278` (500 no REST)                                                                                                             |
| `DynamoSuggestionResolutionsTest` (todos)                                                                                   | `#278`                                                                                                                                                         |
| `ProposalDescribeProcessTest`: casos com `setDefaultBranch`                                                                 | `#278`                                                                                                                                                         |
| `ProposalDescribeProcessTest`: casos com `merge`                                                                            | asserção: `OUT_OF_CONTRACT`                                                                                                                                    |
| `ProposalDescribeProcessTest.refusesANewDecisionWithABranch...`                                                             | asserção (o esperado é `OUT_OF_CONTRACT`; hoje o `merge` já recusa com o mesmo código: **passa hoje pelo motivo errado** e só vale depois de o `merge` entrar) |
| `SuggestionDocumentResourceTest` (menos o 403)                                                                              | `#278`                                                                                                                                                         |
| `DescribeProcessCaseTest.acceptsTheScriptOfTheCase`                                                                         | asserção em `merge` (rodadas 3 e 3-above) e `#278`; rodadas 1, 2 e 2-above **nascem verdes**                                                                   |
| `DescribeProcessCaseTest.answersTheRoundInTheLocalEnvironment...`                                                           | asserção: o `TestConversations` só tem o roteiro geral                                                                                                         |
| `ObservedSuggestionToolsTest.countsARefusedDefaultBranch...`, `SuggestionsFunctionTest.countsTheCallOfTheDefaultBranchTool` | `#278`                                                                                                                                                         |
| Go: as duas rotas                                                                                                           | 404                                                                                                                                                            |

**Devem nascer verdes** (esperado, não rodado; a sabotagem é a prova): `...keepsTheNameOfTheAssignee...`, `...keepsTheDescriptionAndTheAssignee...`, instrução embutida (`refusesTheOperation...`, `offersNoTool...`), `doesNotTakeADefaultBranchWhenEditingOneCondition`, `refusesTheDescriptionWithoutThePermissionToCreate`, `refusesWithoutTheIdempotencyKeyOrTheBody`, `acceptsAPartWithTheCondition...`, `...hidesAWorkspace...`, os dois `asksWhereARefusalGoes...` (conferem o arquivo do caso).

## Cobertura já existente, não repetida

- Trecho inventado recusado: `DeliverPartTest.refusesAnExcerptThePersonNeverWrote` (vale para toda intenção).
- Chave desligada: `SuggestionsResourceTest.refusesANewRequestWhenTheAssistanceIsOff` responde `409 assistance_disabled`, e não `403`, como a linha "Chave e permissão" da tabela 7.2 pode sugerir. Segui o contrato.

## Sabotagem por teste

Onde o código ainda não existe, a linha "antes" é a intenção sobre a assinatura do P0a: **confirmar após o P2**. Nenhuma sabotagem foi executada.

| Teste                                                                | Arquivo                                  | Antes                                                             | Depois                                                             |
| -------------------------------------------------------------------- | ---------------------------------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------ |
| `storesTheOutcomeWithTheCountOfTheValidationAndTheTime`              | `ResolveSuggestion`                      | grava com `clock.instant()`                                       | grava com `Instant.EPOCH`                                          |
| `storesAnOutcomeThatValidatedNothing`                                | `ResolveSuggestion`                      | repassa `command.validation()`                                    | `new ValidationTally(0, 0)` quando nula                            |
| `reportsTheNewOutcomeWithTheIntentOfTheRequest`                      | `ResolveSuggestion`                      | `recorded = written`                                              | `recorded = false`                                                 |
| `reportsNothingNewWhenTheSameOutcomeRepeats`                         | `ResolveSuggestion`                      | `recorded = written`                                              | `recorded = true`                                                  |
| `keepsTheFirstRecordWhenTheRepetitionCountsSomethingElse`            | `ResolveSuggestion`                      | escrita condicional na `InMemoryAssistance` (`putIfAbsent`)       | `put`                                                              |
| `refusesAnotherOutcomeForTheSameSuggestion`                          | `ResolveSuggestion`                      | compara os desfechos e lança `resolutionConflict()`               | devolve o relatório sem comparar                                   |
| `treatsTheSameOutcomeWrittenAtTheSameTimeAsARepetition`              | `ResolveSuggestion`                      | `false` da escrita vira releitura                                 | `false` lança `resolutionConflict()`                               |
| `refusesAnotherOutcomeWrittenAtTheSameTime`                          | `ResolveSuggestion`                      | releitura depois do `false`                                       | ignora o `false` e devolve `recorded = true`                       |
| `recordsEvenWithTheSwitchOff`                                        | `ResolveSuggestion`                      | não lê a chave do espaço                                          | exige `enabled`                                                    |
| `refusesSomeoneWhoReadsButDidNotAsk`                                 | `ResolveSuggestion`                      | `belongsTo(person)` ou `forbidden()`                              | sem a conferência de autor                                         |
| `hidesTheSuggestionFromSomeoneWhoCannotRead`                         | `ResolveSuggestion`                      | `requireReadableBy` antes do autor                                | `forbidden()` para todo não autor                                  |
| `refusesASuggestionThatDoesNotExist`                                 | `ResolveSuggestion`                      | nulo vira `notFound()`                                            | nulo vira `forbidden()`                                            |
| `acceptsAMergeThatGathersTheTwoPaths`                                | `ProposalReview` / `ProposedDesign`      | `NodeKind.MERGE` em `StepBlocks.KINDS`                            | sem `MERGE`                                                        |
| `acceptsANewDecisionWithAConditionAndADefaultBranch`                 | `ProposalReview` / `ProposedDesign`      | ramo padrão conta como resolvido no E3                            | só a comparação conta                                              |
| `refusesANewDecisionWithABranchThatHasNoConditionAndIsNotTheDefault` | `ProposalReview` / `ProposedDesign`      | E3 lança `outOfContract()`                                        | sem a conferência E3                                               |
| `refusesANewDecisionWithADefaultAndAnotherBranchWithoutCondition`    | `ProposalReview` / `ProposedDesign`      | E3 exige todos os ramos (`allMatch`)                              | `anyMatch`                                                         |
| `acceptsAnUnfinishedConditionWhenAQuestionNamesTheDecision`          | `ProposalReview` / `ProposedDesign`      | pergunta com o `nodeId` dispensa o E3                             | ignora perguntas                                                   |
| `refusesADefaultBranchThatAlsoHasACondition`                         | `ProposalReview` / `ProposedDesign`      | recusa padrão com comparação                                      | sem essa recusa                                                    |
| `refusesADefaultBranchThatDoesNotExist`                              | `ProposalReview` / `ProposedDesign`      | `OpenLevel.branchOf == null` lança `unknownReference()`           | sem a conferência                                                  |
| `refusesADefaultBranchOfAStepThatIsNotADecision`                     | `ProposalReview` / `ProposedDesign`      | mesma conferência de ramo                                         | aceita qualquer bloco                                              |
| `refusesTheDefaultOfAnotherStepThanTheSelectedOne`                   | `ProposalReview` / `ProposedDesign`      | `proposed.changeableNode`                                         | `proposed.existingNode`                                            |
| `refusesAnotherDefaultThanTheSelectedBranch`                         | `ProposalReview` / `ProposedDesign`      | `requireSelected(branchId, selection.branchId())`                 | linha removida                                                     |
| `showsTheDecisionWhoseDefaultChanges`                                | `ProposalReview` / `ProposedDesign`      | `SET_DEFAULT_BRANCH` em `ChangedSteps.INSIDE_A_STEP`              | fora do conjunto                                                   |
| `doesNotTakeADefaultBranchWhenEditingOneCondition`                   | `ProposalReview` / `ProposedDesign`      | `EDIT_BRANCH` só com `SET_BRANCH_COMPARISON` (`SuggestionIntent`) | inclui `SET_DEFAULT_BRANCH`                                        |
| `acceptsTheDefaultBranchAsAPartBeforeTheConditionArrives`            | `ProposalReview` / `ProposedDesign`      | E3 só no conjunto                                                 | E3 também em `refusalSoFar`                                        |
| `acceptsAPartWithTheConditionBeforeTheDefaultArrives`                | `ProposalReview` / `ProposedDesign`      | E3 só no conjunto                                                 | E3 também em `refusalSoFar`                                        |
| `refusesAPartWithADefaultBranchThatDoesNotExist`                     | `ProposalReview` / `ProposedDesign`      | referência conferida em `requireContents`                         | conferida só no conjunto                                           |
| `refusesTheOperationThatAnEmbeddedInstructionWouldAskFor`            | `ProposalReview` / `ProposedDesign`      | `ProposalContract` recusa `type` fora de `OperationType`          | ignora a operação desconhecida                                     |
| `offersNoToolThatSavesPublishesGrantsOrRemoves`                      | `ProposalReview` / `ProposedDesign`      | ferramentas saem de `OperationType`                               | somar uma `PartTool` `remove_step`                                 |
| `ProposalReviewTest.acceptsAWholeProcessDrawnFromNothing`            | `ProposalReview` / `ProposedDesign`      | aceita `setDefaultBranch`                                         | recusa como `OUT_OF_CONTRACT`                                      |
| `writesTheOutcomeOnTheItemOfTheSuggestion`                           | `DynamoSuggestions`                      | grava `validationWarnings`                                        | linha removida                                                     |
| `writesNoCountWhenNothingWasValidated`                               | `DynamoSuggestions`                      | contagens só com `validation != null`                             | grava `0` sempre                                                   |
| `writesOnlyWhereThereIsNoOutcomeYet`                                 | `DynamoSuggestions`                      | `attribute_not_exists(resolution)`                                | sem essa condição                                                  |
| `neverCreatesTheItemOfASuggestionThatIsGone`                         | `DynamoSuggestions`                      | `attribute_exists(pk) AND ...`                                    | sem o `attribute_exists`                                           |
| `saysThatTheOutcomeWasNotWritten`                                    | `DynamoSuggestions`                      | condição recusada vira `false`                                    | propaga a exceção                                                  |
| `readsTheRecordedOutcomeAfterTheLastWrite`                           | `DynamoSuggestions`                      | `.consistentRead(true)`                                           | `.consistentRead(false)`                                           |
| `readsAnOutcomeThatValidatedNothing`                                 | `DynamoSuggestions`                      | sem contagens, `validation` nula                                  | `new ValidationTally(0, 0)`                                        |
| `readsNothingFromASuggestionWithoutOutcome`                          | `DynamoSuggestions`                      | sem `resolution`, item nulo                                       | monta com `DISCARDED`                                              |
| `readsNothingFromASuggestionThatIsGone`                              | `DynamoSuggestions`                      | sem item, nulo                                                    | acessa o mapa vazio sem conferir                                   |
| `storesTheOutcomeAndAnswersWithoutBody`                              | `SuggestionsResource` / `ResolutionBody` | `toCommand` leva a validação                                      | passa `null`                                                       |
| `storesAnOutcomeThatValidatedNothing (REST)`                         | `SuggestionsResource` / `ResolutionBody` | `validation == null ? null : ...`                                 | `new ValidationTally(0, 0)`                                        |
| `writesOneLineAndOneMeasureWithoutTheTextOfThePerson`                | `SuggestionsResource` / `ResolutionBody` | `metrics.count("SuggestionResolutions", ...)`                     | linha removida                                                     |
| `logsTheRepetitionWithoutAnotherOutcomeLineOrMeasure`                | `SuggestionsResource` / `ResolutionBody` | `if (!report.recorded()) { log; return; }`                        | sem o `if`                                                         |
| `refusesAnotherOutcomeAndKeepsTheFirst`                              | `SuggestionsResource` / `ResolutionBody` | `409` registrado em log (`ErrorMapper` ou recurso)                | sem o log (**asserção fraca**: a linha do pedido pode trazer o id) |
| `refusesAnOutcomeItCannotRead`                                       | `SuggestionsResource` / `ResolutionBody` | recusa contagem negativa                                          | aceita negativa                                                    |
| `refusesWithoutTheIdempotencyKeyOrTheBody`                           | `SuggestionsResource` / `ResolutionBody` | `requireKey(idempotencyKey)`                                      | linha removida                                                     |
| `refusesSomeoneWhoReadsButDidNotAsk (REST)`                          | `ResolveSuggestion`                      | `forbidden()` para não autor                                      | sem a conferência                                                  |
| `doesNotFindTheSuggestionOfAnotherWorkspace (resolution)`            | `ResolveSuggestion`                      | busca por espaço e id                                             | busca só por id                                                    |
| `hidesAWorkspaceThePersonDoesNotSee`                                 | `ResolveSuggestion`                      | `grants.in(workspace)` primeiro                                   | lê a sugestão sem permissões                                       |
| `answers503WithoutLeakingWhatTheAccessSaid [resolution]`             | `ResolveSuggestion`                      | falha do `grants` propaga                                         | `onFailure` vira `notFound`                                        |
| `OpenApiContractTest (3 casos com resolution)`                       | `SuggestionsResource` / `ResolutionBody` | `@APIResponse(responseCode = "409", ...)`                         | anotação removida                                                  |
| `readsTheEditingDocumentInsteadOfTheStoredDraft`                     | `SuggestionBody.editingDesign`           | devolve o grafo lido                                              | devolve `null`                                                     |
| `refusesADocumentThatIsNotADrawing`                                  | `SuggestionBody.editingDesign`           | `invalidInput` quando ilegível                                    | devolve `Graph.empty()`                                            |
| `countsTheDocumentInTheLimitOfTheContext`                            | `Suggestion.requested`                   | mede o desenho do pedido                                          | mede o rascunho gravado                                            |
| `refusesTheSameKeyWithAnotherDocument`                               | `SuggestionBody`                         | `document` serializado no `requestHash`                           | `@JsonIgnore` em `document`                                        |
| `stillReadsTheProcessWithThePermissionOfThePerson`                   | `RequestSuggestion.designOf`             | lê o rascunho mesmo com `editing`                                 | devolve `editing` sem ler                                          |
| `refusesTheDescriptionWithoutThePermissionToCreate`                  | `SuggestionIntent`                       | `CREATE_PROCESSES`                                                | `UPDATE_PROCESSES`                                                 |
| `acceptsTheScriptOfTheCase`                                          | `StepBlocks`                             | `MERGE` em `KINDS`                                                | sem `MERGE`                                                        |
| `answersTheRoundInTheLocalEnvironmentAsTheCaseExpects`               | `TestConversations`                      | roteiro "acima de mil" antes do "mil"                             | ordem trocada                                                      |
| `asksWhereARefusalGoes... (os dois)`                                 | `D-01.json`                              | pergunta da recusa nas rodadas 2 e 2-above                        | pergunta removida                                                  |
| `keepsTheGeneralScriptOfEachIntentAfterTheSpecificOnes`              | `TestConversations.all`                  | roteiro geral por último                                          | geral primeiro                                                     |
| `countsARefusedDefaultBranchWithItsReason`                           | `ProposalReview.requireDefaultBranch`    | `unknownReference()`                                              | `outOfContract()`                                                  |
| `keepsTheNameOfTheAssigneeOutOfTheMeasuresAndTraces`                 | `ObservedSuggestionTools`                | span só com o nome da ferramenta                                  | `span.setAttribute("args", arguments.toString())`                  |
| `countsTheCallOfTheDefaultBranchTool`                                | `SuggestionReporting`                    | medida `ToolCalls` por ferramenta                                 | filtra `set_default_branch`                                        |
| `keepsTheDescriptionAndTheAssigneeOutOfLogsAndMeasures`              | `SuggestionReporting.line`               | só identificadores e contagens                                    | somar `report.toString()` com a proposta (ou o texto)              |
| `TestAssistanceRoutesRelayTheResolutionWithItsKeyAndBody`            | `assistance_routes.go`                   | rota `POST .../resolution` na lista                               | rota ausente                                                       |
| `TestAssistanceRoutesReturnTheResolutionConflictAsItCame`            | `assistance_routes.go`                   | rota na lista                                                     | rota ausente                                                       |

## Decisões

| Questão                                | Opções                                        | Escolhida, porquê e fonte                                                                                                                                                   |
| -------------------------------------- | --------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Formato do D-01 (quatro rodadas)       | um arquivo por rodada; `rounds` dentro de um  | `rounds` no `D-01.json`: o formato 4.2 do `desenho-adaptadores.md` não tem respostas. São 5 entradas (1, 2, 2-above, 3, 3-above), porque a rodada 3 chega por dois caminhos |
| Argumentos do roteiro                  | os 19 campos; só os preenchidos               | Só os preenchidos; o teste completa pela forma da ferramenta. O `TestConversations` precisa mandar todos                                                                    |
| Operador                               | `gt`, como no exemplo do 4.2; `>`             | `>`, que é o código do contrato (`ProposalContract`, `ComparisonOperators.CODES`)                                                                                           |
| Pergunta da recusa                     | rodada 1; rodada 2 e 2'                       | 2 e 2' no arquivo; os testes só exigem que venha antes do desenho inteiro. O desenho não fixa a rodada                                                                      |
| Rodada 2' "segue"                      | exigir o desenho; só entendimento e perguntas | Só entendimento, pergunta da recusa e o formulário: a recusa ainda falta                                                                                                    |
| Dimensões da medida                    | fixar `intent`/`resolution`; só os valores    | Só os valores: o desenho diz minúsculas e o repositório usa `Reason`, `Stage`                                                                                               |
| Campos da linha `suggestion_resolved`  | só o nome; nome e `validationErrors=1`        | Nome, id, intenção, desfecho e as duas contagens como `chave=valor` (serve a MDC e a mensagem)                                                                              |
| Repetição igual com contagem diferente | `409`; `204`                                  | `204`, mantendo a primeira (P0a e desenho E8)                                                                                                                               |
| Onde testar a ferramenta nova          | `ObservedSuggestionTools`; função inteira     | Recusa na unidade; a medida `ToolCalls` sai do `SuggestionReporting`                                                                                                        |
| Instruções do modelo (E4)              | testar o texto; não testar                    | Não testado: a tabela 7.2 não pede, e assertar prosa é frágil                                                                                                               |
| Nomes Go                               | português, como os vizinhos; inglês           | Inglês, como o pedido manda                                                                                                                                                 |

## Contratos que os testes fixam para o P2 e que o desenho não dizia

- `TestConversations` escolhe por `when` com as respostas do `D-01.json`: "mil", "acima de mil", "Compras" e "O pedido é encerrado como recusado"; a rodada 3 antes da 2, e "acima de mil" antes de "mil". O roteiro geral de cada intenção fica por último.
- Os textos das perguntas contêm "Diretoria" (alçada), "1.000" (valor exato) e "recus" (recusa); a rodada 2' tem entendimento com "acima de R$ 1.000".
- Operações por parte na ordem criar, depois ligar: ramo antes da ligação que o usa.
- Decisão sem condição nem padrão continua aceita (decisão manual, `warnsAboutAPathAroundAnApproval`).
- `resolution` grava os atributos `resolution`, `resolvedAt`, `validationErrors`, `validationWarnings`, com condição que também exige o item existir.

## Não testado

- `automatic = true` na decisão criada (E2): o `Proposal` não leva o grafo, e nada no núcleo o expõe. Fica no `materialize` do painel (P4) ou pede um ponto observável no serviço.
- Validação do desenho do D-01 com zero erros: é do painel (tabela 7.2).
- "Sem `document`, o `requestHash` de antes" (P0a, não conferido).
- Trace da rota REST `resolution` (a base registra).
- O texto da pessoa no trace da função consumidora: o teste novo cobre o nome do responsável no span da ferramenta; o do texto fica em log e medida.

## Depende de outro papel

- **P2:** `ResolveSuggestion`, `ResolutionBody.toCommand`, `recordResolution`, `editingDesign`, `DynamoSuggestions`, `merge`, E2/E3, `ChangedSteps`, `TestConversations`.
- **P3:** a rota no `assistance_routes.go`.

## Símbolos conferidos por leitura (sem compilar)

Base `M` = `asst/core/src/main/java/dev/processplatform/assistance/core/domain/model`.

| Símbolo                                                                                                                                              | Fonte                                                                                   |
| ---------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `RequestLimits(int, int, Duration, Duration)`, `SuggestionBase`, `GivenAnswer`, `SuggestionSelection.nothing()`, `SuggestionRequest` (5 componentes) | `M/` nos arquivos de mesmo nome                                                         |
| `Suggestion.requested`, `turnRequest`, `refusalOf`                                                                                                   | `M/Suggestion.java:57`, `:153`, `:193`                                                  |
| `ProposalVerdict(proposal, refusal)`, `Proposal.toValues()` e as chaves de cada operação                                                             | `M/ProposalVerdict.java`, `M/Proposal.java`, `M/ProposalWriter.java`                    |
| `SuggestionPart.understanding` nunca nulo                                                                                                            | construtor compacto de `M/SuggestionPart.java`                                          |
| `TurnRequest.input()`, `ToolResult.refused()`/`refusalCode()`                                                                                        | `packages/inference/.../domain/model/TurnRequest.java:18`, `ToolResult.java:11` e `:28` |
| `Purchase.REQUEST`, `DECISION`, `NORMAL`; `Scenario.base()`                                                                                          | `core/src/testFixtures`: `Purchase.java:27-36`, `Scenario.java:67`                      |
| Medida `PartsRejected` com `Reason`                                                                                                                  | `consumer/.../adapters/in/tool/ObservedSuggestionTools.java:43` e `:150`                |
| Medida `ToolCalls`                                                                                                                                   | `consumer/.../adapters/in/queue/SuggestionReporting.java:27`                            |

Nenhum outro leitor de `evaluation/cases/` existe hoje no `consumer`. Se o #277 trouxer um que leia a pasta no formato 4.2, o `rounds` do `D-01.json` precisa ser combinado com ele (não conferido em outra branch).
