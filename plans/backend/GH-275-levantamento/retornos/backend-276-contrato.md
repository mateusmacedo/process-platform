# Retorno do backend: lacunas do contrato da operação assistida

## Decisões (registradas no momento de cada escolha)

1. **Falha ao ler o gasto.** Opções: a) erro (503), que impede desligar a operação num incidente; b) campos ausentes, com log `WARN`. Escolhida: b. Fonte: pedido, item 1.
2. **Nomes dos campos.** Opções: `limit`/`committed` sem unidade; `spendLimitMicrosUsd`, `spendCommittedMicrosUsd`, `spendMonth`. Escolhida: a segunda (a unidade no nome; `MonthlySpend.java` usa milionésimos de dólar).
3. **Quem vê o gasto.** Opções: a) todo membro que lê a configuração; b) só `workspace:manage`. Escolhida: **b, por quem orquestra** (antes eu tinha adotado a). Teto, gasto e mês faltam para os demais, sem leitura do gasto; `ReadSettings` devolve `Seen(settings, showsSpend)`, para não perguntar duas vezes ao `access`.
4. **`PUT` com os campos novos.** Opções: a) responder 400; b) ignorar (padrão do Quarkus para campo desconhecido, sem `quarkus.jackson.fail-on-unknown-properties` no serviço). Escolhida: b. Aceita por quem orquestra.
5. **Onde ler o gasto.** Opções: a) dentro de `ReadSettings`, e a falha sumiria sem log (o núcleo não loga); b) caso de uso `ReadMonthlySpend`, que recebe a configuração já lida, e o recurso recupera e loga. Escolhida: b.
6. **Mês.** A regra UTC passa a `MonthlySpend.monthOf`, usada pela resposta e pela chave da tabela.
7. **Etapa `queued`.** Opções: a) gravar o atributo; b) ausência do atributo. Escolhida: b (o `create` não muda, e item antigo lê igual).
8. **Onde gravar cada etapa.** `reading` na escrita da posse (só na primeira tentativa); `assembling` na transação da parte; `consulting` e `checking` num `UpdateItem` condicional, sem transação, só quando muda. Opções descartadas: gravar a etapa junto da reserva do turno (diria etapa que não é a real) ou não mostrar `consulting`/`checking` (contraria 3.3).
9. **"A etapa nunca volta" (3.3).** Opções: a) a regra vale entre tentativas (a 2 começa onde a 1 parou, e dali segue o que acontece: leitura depois de parte volta a `consulting`, ajuste depois de `checking` volta a `assembling`); b) ordem estrita, que esconderia leituras reais e pediria um segundo caminho na transação da parte. Escolhida: a, pela explicação do próprio 3.3 e pelo pedido ("muda quando muda de verdade"). **A confirmar.**
10. **Falha ao gravar `consulting`/`checking`.** Opções: a) derrubar a tentativa; b) `WARN` e seguir. Escolhida: b (a etapa é informativa).
11. **Forma da parte (item 3).** A resposta não é a forma plana do desenho 3.2: sai `{seq, kind, understanding, sourceExcerpt, replaces, reason, explained, content:{operations, openQuestions, examples, explanation}}` (`PartRecord.java`, `toValues`), e o yaml a declara como `additionalProperties: {}` (`openapi.yaml`, `SuggestionResponse.parts`). Opções: a) mudar para a forma plana; b) manter. Escolhida: b. O `content` é o contrato da proposta que o painel já lê (o mesmo de `Proposal`), `understanding` e `explained` cobrem o que o desenho chama de campos planos, há o tipo `example`, e `toValues` é também o formato gravado na tabela. **O desenho 3.2 é que deve mudar**; melhoria possível: tipar o esquema da parte no OpenAPI.
12. **`openapi.yaml`.** É gerado no build (`application.properties`, `store-schema-directory=openapi`): não editei à mão. Opções: editar; regenerar pelo Gradle. Escolhida: regenerar.
13. **BFF.** Só repassa o corpo (`assistance_routes.go`, `internal/relay`): sem código, sem teste; uma frase no README. As mudanças do `assistance` o BFF já lê aninhadas (`internal/changes/client.go`, `items[].resource`), como o Java responde e o yaml declara.
14. **Observabilidade.** Opções: medidas novas; só as linhas das decisões. Escolhida: `WARN Spend not read workspaceId=...` (API) e `WARN suggestion_stage_not_written` (tabela, usado pelo consumidor). O pedido, o erro de rota e a chamada ao DynamoDB a base já registra. A etapa aparece na própria leitura e no canal. A linha da tabela tem teste, copiado de `DynamoOpenRequestsDisputeTest.warnsOfTheSlotThatStaysUntilItsDeadline`, e a da API, em `SettingsResourceTest`. Pelo guia (`observabilidade-de-recurso-novo.md`, "Resumo"), o que pede código é "a linha que diz o que o recurso decidiu: a recusa, o que foi ignorado, a alternativa e a repetição"; as duas são alternativas tomadas. Medida e painel novos não: nenhuma das duas pede ação de quem opera por si só.

15. **Onde decidir quem vê.** Opções: a) `ReadMonthlySpend` consulta o `access` de novo; b) `ReadSettings` devolve a permissão junto. Escolhida: b (uma consulta só).
16. **"No contrato".** O yaml é gerado: a frase vai em `@Schema(description)` nos três campos de `SettingsResponse`.

## Riscos

- Cada ferramenta de leitura agora faz um `UpdateItem` dentro do `readTimeout` do `LoopRun`: escrita lenta vira recusa `timed_out` da ferramenta.
- A `revision` gravada é a do item: depois de `append`, `enter` e `conclude` ela fica à frente da do objeto em memória, que não a relê.

## Não testado

Nada em Java foi compilado nem executado; não houve rodada vermelha. Sem Go alterado, não rodei `go test`. Sem Floci. O `openapi.yaml` está desatualizado até o build.

Conferido só por leitura: imports, implementadores de `SuggestionProgress` e as comparações por igualdade de `Suggestion` nos testes da persistência. Que o build reescreve o yaml vem de `application.properties`; a tarefa exata (`quarkusBuild`) **não foi conferida**.

## Para quem orquestra

```bash
./gradlew --no-daemon :assistance-core:spotlessApply :assistance-persistence:spotlessApply :assistance:spotlessApply :assistance-consumer:spotlessApply
./gradlew --no-daemon :assistance-core:test :assistance-persistence:test :assistance:test :assistance-consumer:test
./gradlew --no-daemon :assistance:quarkusBuild   # regenera apps/backend/assistance/openapi/openapi.yaml
```

Fora do meu escopo: o desenho (3.2) e o painel (ler `stage`, `stageTool`, `revision`, `deadline` e os três campos de gasto; a simulação do e2e confere contra o yaml regenerado). `SuggestionCancellations` continua com `Stage=queued|answering` (o painel do Grafana usa): com a etapa gravada, dá para usar os cinco nomes, se quiserem.

`regras-comuns.md` cita a GH-322 e tira os testes do backend; segui o pedido e a mensagem (testes meus, na GH-276).

## Testes e a sabotagem de cada um

| Teste                                                                             | Sabotagem que derruba                                              |
| --------------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| `SuggestionActivityTest.startsReadingOnTheFirstAttempt`                           | `started()` devolver `this`                                        |
| `SuggestionActivityTest.keepsTheStageWhereThePreviousAttemptStopped`              | `started()` sempre devolver `READING`                              |
| `ReadMonthlySpendTest.readsTheSpendOfTheCurrentMonthOfTheWorkspaceInUtc`          | tirar o mês do fuso do relógio (`+03`) em vez de UTC               |
| `AnswerSuggestionTest.announcesTheCheckOfTheSetBeforeConcluding`                  | tirar `checking()` de `review`                                     |
| `AnswerSuggestionTest.announcesTheCheckOfWhatIsKeptWhenThePersonStops`            | tirar `checking()` de `stopped`                                    |
| `ObservedSuggestionToolsTest.announcesWhichReadingIsBeingConsulted`               | tirar o `enter` de `reading()`                                     |
| `DynamoSuggestionsTest.announcesTheReadingWithTheFirstClaim`                      | o `claim` voltar ao `updatePending`                                |
| `DynamoSuggestionsTest.keepsTheStageOfTheSuggestionWhenItIsClaimedAgain`          | tirar o `if (attempts > 1)`                                        |
| `DynamoSuggestionProgressTest.showsTheAssemblingWithoutAReadingToolWithEachPart`  | tirar `#stage` ou o `REMOVE` de `advanced`                         |
| `...announcesTheConsultedToolOnlyForTheAttemptThatHoldsTheSuggestion`             | tirar `#attempts = :attempt` da condição                           |
| `...announcesTheCheckingRemovingTheToolOnlyWhenTheStageChanges`                   | não remover `stageTool`                                            |
| `...saysNothingChangedWhenTheStageWasAlreadyThatOne`                              | `enter` devolver sempre `true`                                     |
| `...keepsAnsweringAndWarnsWhenTheStageCannotBeWritten`                            | tirar o `recoverWithItem` ou o `LOG.warnf` de `enter`              |
| `SettingsUseCasesTest.letsAnyMemberReadWithoutTheSpend`                           | `showsSpend` sempre `true`                                         |
| `SettingsUseCasesTest.showsTheSpendToWhoManagesTheWorkspace`                      | `showsSpend` sempre `false`                                        |
| `SettingsResourceTest.neitherShowsNorReadsTheSpendForWhoCannotManageTheWorkspace` | o `GET` chamar `reply(seen.settings())` para todos                 |
| `SettingsResourceTest.showsTheLimitAndTheCommittedSpendOfTheMonth`                | `reply` passar `null` como resumo                                  |
| `SettingsResourceTest.ignoresTheSpendSentInTheChange`                             | o `PUT` responder com o valor do corpo                             |
| `SettingsResourceTest.stillReadsAndChangesWhenTheSpendCannotBeRead`               | tirar o `recoverWithNull` ou o `LOG.warnf`                         |
| `SuggestionsResourceTest.showsTheStageTheRevisionAndTheDeadlineWhileItIsAwaited`  | tirar `stage`, `revision` ou `deadline` de `SuggestionResponse.of` |

Os testes existentes ajustados: o auxiliar `after` de `DynamoSuggestionsTest` passou a usar `TableExpressions.applied` (a escrita da posse ganhou `ADD`), e `DynamoItemSizeTest` e os substitutos (`InMemoryProgress`, `ConsumerWorld`, `StubStore`) acompanham as assinaturas.

## Arquivos alterados

```text
 M apps/backend/assistance/README.md
 M apps/backend/assistance/consumer/src/main/java/dev/processplatform/assistance/consumer/adapters/in/tool/ObservedSuggestionTools.java
 M apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/queue/ConsumerWorld.java
 M apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/adapters/in/tool/ObservedSuggestionToolsTest.java
 M apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/ReadSettings.java
 M apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/SuggestionGeneration.java
 M apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/MonthlySpend.java
 M apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/Suggestion.java
 M apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/port/out/SuggestionProgress.java
 M apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java
 M apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/SettingsUseCasesTest.java
 M apps/backend/assistance/core/src/testFixtures/java/dev/processplatform/assistance/core/application/service/InMemoryProgress.java
 M apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/SettingsResource.java
 M apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/SettingsResponse.java
 M apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/SuggestionResponse.java
 M apps/backend/assistance/src/main/java/dev/processplatform/assistance/config/UseCases.java
 M apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SettingsResourceTest.java
 M apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/StubStore.java
 M apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/SuggestionsResourceTest.java
 M apps/backend/backoffice-bff/README.md
 M packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/AssistanceTable.java
 M packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/DynamoSuggestions.java
 M packages/assistance-persistence/src/main/java/dev/processplatform/assistance/persistence/SuggestionItems.java
 M packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoItemSizeTest.java
 M packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoSuggestionProgressTest.java
 M packages/assistance-persistence/src/test/java/dev/processplatform/assistance/persistence/DynamoSuggestionsTest.java
?? apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service/ReadMonthlySpend.java
?? apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/SuggestionActivity.java
?? apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/SuggestionStage.java
?? apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ReadMonthlySpendTest.java
?? apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/SuggestionActivityTest.java
```
