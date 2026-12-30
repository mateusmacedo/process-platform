# Retorno: observabilidade e documentação da base da IA (#276, passos 1.9 e 1.10)

Terraform e checagens de texto rodados. **Nada em Java foi compilado, formatado ou testado.** Nada foi ao Floci, ao Loki nem ao Tempo.

## Comandos para quem orquestra

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-consumer:spotlessApply :assistance:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-consumer:test'
~/.claude/bin/heavy-run "./gradlew --no-daemon :assistance:test --tests '*SuggestionsResourceTest'"
pnpm format
pnpm format:check
```

## Inventário

`C` é `apps/backend/assistance/consumer`, `A` é `apps/backend/assistance`, `T` é `infra/terraform/modules/observability-stack`. "Painel" é o **Operação assistida**.

| Item                                  | Sinal                                                                                          | Onde nasce                                               | Teste                                                                                                    | Onde se vê                                                                    |
| ------------------------------------- | ---------------------------------------------------------------------------------------------- | -------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Rotas e pedido                        | `request_completed` com código, `requestId`, trace                                             | lib `rest-errors`, `tracing`                             | os das libs; `AccessUnavailableRoutesTest`                                                               | painéis de serviço                                                            |
| Pedido recusado pelo teto             | `SpendRefusals`                                                                                | `A/.../ErrorMapper.java:62`                              | `SuggestionsResourceTest` (**novo**)                                                                     | painel Gasto; alerta `assistencia-teto-de-gasto`                              |
| Fila e consumidor                     | span `process assistance.suggestion-requested.v1`; `SuggestionStageMillis` (`queue`, `answer`) | `SuggestionsHandler`, `SuggestionReporting.java:36,41`   | `SuggestionsFunctionTest.reportsTheOutcome...`                                                           | painel Duração por etapa                                                      |
| Fim da sugestão                       | linha `Suggestion answered`                                                                    | `SuggestionReporting.java`                               | `writesOneLineWithWhatTheSuggestionDid` (**novo**)                                                       | painel Sugestões por desfecho; alerta `assistencia-falhas`                    |
| Falhas por motivo                     | `outcome=` da linha (o motivo da falha); não há medida própria                                 | `SuggestionReporting.java`                               | `writesOneLine...`                                                                                       | painel Sugestões por desfecho                                                 |
| Estimativa do teto errada             | `SpendOverrun` (**novo**, prometido pelo ADR 0065)                                             | `SuggestionReporting.java`                               | `countsACallThatCostMoreThanTheReservedMaximum` (**novo**)                                               | painel Gasto                                                                  |
| Voltas                                | span `assistance turn`; `SpendHeldAtMaximum`; `Turn broken`                                    | `ObservedTurnInference`                                  | `ObservedTurnInferenceTest` (**novo**), `countsTheRetryOfTheProviderAndTheSpendHeldAtMaximum` (**novo**) | Tempo, painel Gasto                                                           |
| Fornecedor                            | `provider` na linha, `SuggestionRetries`                                                       | `SuggestionReporting.java:48`                            | o mesmo de cima                                                                                          | painel Retentativas                                                           |
| Ferramentas                           | span `assistance tool <nome>`; `ToolCalls`; `PartsRejected`; `SuggestionFirstPartMillis`       | `ObservedSuggestionTools`, `SuggestionReporting.java:44` | `ObservedSuggestionToolsTest`, `countsEachToolCallByNameAndOutcome` (**novo**)                           | painéis Ferramenta, Partes e Primeira parte                                   |
| Reserva e liquidação                  | `SpendCommittedPercent`, `SpendHeldAtMaximum`, `WriteDisputes`                                 | `Answering.java:90`, `WriteDisputeLines`                 | `measuresHowMuch...`; `DynamoSpendingTest` e `DynamoSpendReservationsTest`                               | painéis Gasto por espaço e Disputas; alerta `assistencia-gasto-perto-do-teto` |
| Cancelar e parar                      | `SuggestionCancellations`; linha com quem fez                                                  | `SuggestionsResource.java:265-283`                       | `SuggestionOwnershipTest`                                                                                | painel Cancelamentos                                                          |
| Perda do lugar (posse e visibilidade) | desfecho `in_progress` na linha; `Message visibility not renewed`                              | `MessageVisibility.java:65`                              | `returnsToTheQueue...`, `MessageVisibilityTest`                                                          | Loki; DLQ                                                                     |
| Espaço excluído                       | `Workspace closed`, span, `MessageAge` (**novo**)                                              | `InboxHandler`                                           | `measuresTheAgeOfTheDeletionWhenItArrives` (**novo**)                                                    | painel Mensagens                                                              |
| Falha de consumidor                   | `Suggestion not answered`, `Workspace not closed`                                              | handlers                                                 | `logsAndReturnsToTheQueue...` nos dois testes de fila (**novos**); `tftest`                              | painel Mensagens                                                              |
| Fila de falha                         | 2 regras por `failure_queues`                                                                  | `T/variables.tf`                                         | `tftest`                                                                                                 | alertas de DLQ                                                                |
| Entrega ao canal                      | `RealtimeOwnerQueries` por dono                                                                | BFF (`realtime_metrics.go`)                              | do BFF (não conferido)                                                                                   | painel Tempo real                                                             |
| Privacidade                           | ver abaixo                                                                                     |                                                          |                                                                                                          |                                                                               |

## O que foi corrigido

1. **Painel quebrado**: "Disputas de escrita" procurava a medida `TransactionConflict`, que nada emite (é o código de cancelamento do DynamoDB). A medida é `WriteDisputes`.
2. "Sem resposta do access" olhava só a API; o consumidor também emite (painel `assistance` e painel `access`).
3. O consumidor da exclusão do espaço não media `MessageAge`, como os vizinhos.
4. Falhas do `assistance` não entravam em "Mensagens que falharam".
5. Alerta de falha sem mínimo de amostras; os dois de gasto sem dizer o que fazer.
6. A linha da sugestão ganhou `loopEnd`.
7. O ADR 0065 diz que uma medida acusa a estimativa de custo errada, e só havia `overrunMicros` na linha: agora há `SpendOverrun`.
8. Faltavam testes da linha e de `ToolCalls`, `SuggestionRetries`, `SuggestionRefusals`, `SpendHeldAtMaximum`, `SpendRefusals`, dos spans e da privacidade além do texto da pessoa.

## Cardinalidade e custo

Nenhuma medida nova ou antiga tem pessoa, pedido ou espaço como dimensão (são propriedades: `MetricLines`, dimensões `Service` e `Service`+`Application`). Séries: 2 por medida escrita por uma aplicação (`MessageAge` do consumidor inclusive), 3 nas escritas pela API e pelo consumidor (`AccessUnavailable`, `WriteDisputes`).

## Testes: vermelho e sabotagem

Terraform: vermelho comprovado (as 5 asserções novas falham com as configurações do `HEAD`, e a de `SpendOverrun` falhou antes do gráfico) e verde com 28 de 28; `fmt` e `validate` ok.

Java: **não houve rodada**. Sabotagens a provar:

| Teste                                                      | Sabotagem que o derruba                                                                                  |
| ---------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| `measuresTheAgeOfTheDeletionWhenItArrives`                 | tirar `measureAge` do `InboxHandler` (é o vermelho real)                                                 |
| `writesOneLineWithWhatTheSuggestionDid`                    | tirar `loopEnd` ou outro campo da linha                                                                  |
| `countsEachToolCallByNameAndOutcome`                       | tirar o laço de `ToolCalls`                                                                              |
| `countsTheRetryOfTheProviderAndTheSpendHeldAtMaximum`      | tirar a contagem de `RETRIES` ou de `held()`                                                             |
| `countsTheRefusalOfAPermissionRemovedDuringTheTurn`        | `isRefusal` devolver `false`                                                                             |
| `keepsTheModelAnswerAndTheToolContentOutOfLogsAndMeasures` | pôr `call.arguments()` ou o resultado num log; usar `call.name()` como `Tool` da ferramenta desconhecida |
| `tracesEachCallByTheToolNameAndNothingOfWhatItCarried`     | `span.setAttribute` com os argumentos                                                                    |
| `tracesTheBrokenTurnWithoutWhatItCarried`                  | `span.recordException(failure)`                                                                          |
| `countsACallThatCostMoreThanTheReservedMaximum`            | tirar a contagem de `OVERRUN` (é o vermelho real)                                                        |
| `logsAndReturnsToTheQueue...` (dois)                       | tirar o log do `catch`                                                                                   |
| `refusesTheRequestWhenTheSpendLimitOfTheMonthIsReached`    | tirar a contagem de `SPEND_REFUSALS`                                                                     |

O primeiro, o de `SpendOverrun` e o da linha (`loopEnd`) também; os demais cobrem código que já existia. Risco de compilação ou de asserção a conferir: o roteiro do `StubInference` (ordem das recusas seguidas) e `TOOL_CONTENT` no histórico da segunda volta.

## Decisões

| Questão                               | Opções                                                                      | Escolhida      | Porquê                                                                                                              |
| ------------------------------------- | --------------------------------------------------------------------------- | -------------- | ------------------------------------------------------------------------------------------------------------------- |
| Mínimo do alerta de falha             | 5; 10; nenhum                                                               | 5              | volume baixo no piloto; cada mensagem esgotada já alerta pela DLQ. Número meu, a confirmar                          |
| Estimativa de custo errada (ADR 0065) | criar `SpendOverrun`; corrigir o texto do ADR                               | criar a medida | o ADR descreve a decisão em vigor, e o dado já existia (`overrunMicros`)                                            |
| Disputa de escrita                    | renomear o painel para `WriteDisputes`; criar `TransactionConflict`         | painel         | a medida já existe e é a da lib                                                                                     |
| Espera na fila de sugestões           | também `MessageAge`; manter `Stage=queue`                                   | manter         | duplicaria o mesmo número                                                                                           |
| "Pendentes" da fila                   | painel do CloudWatch; medida nova com `GetQueueAttributes` e IAM; não fazer | **não feito**  | o `tftest` exige que painel de domínio leia só o Loki, e não há precedente de CloudWatch em painel; ver pendência 1 |
| Privacidade dos spans                 | no teste do caminho inteiro; unitários por span                             | unitários      | o caminho Quarkus não tinha captura de span montada; o `MessageSpan` só grava a classe do erro                      |
| `AGENTS.md` do `assistance`           | criar com `CLAUDE.md`; só README                                            | criar          | o pedido cita os dois                                                                                               |

## Pendências para quem orquestra

0. **"Etapa em que parou" não atendido.** A linha diz por que o laço parou (`stopped`, `loopEnd`, `partial`), e não a etapa (`SuggestionStage`): a etapa é gravada na tabela e não volta ao objeto do núcleo que monta o `SuggestionReport`. Opções: (a, recomendada) o núcleo ler a etapa gravada ao concluir e levá-la ao relatório; (b) aceitar `loopEnd`.
1. **"Pendentes" não atendido.** Opções: (a, recomendada) um gráfico `ApproximateNumberOfMessagesVisible` das duas filas no painel, com a exceção no `tftest` como a do `jvm_`; (b) medida emitida pelo serviço; (c) aceitar a espera na fila e a DLQ. Não conferi se o Floci publica a idade da mensagem mais antiga.
2. Fora do meu escopo: a tabela "Instruções de IA" do `AGENTS.md` da raiz e a primeira seção de `apps/backend/AGENTS.md` não citam o `AGENTS.md` novo do `assistance`.
3. `node tools/ai/check-legacy-name.mjs` reprova `pedidos/frontend-276-2.md:15` e `pedidos/e2e-276.md:13` (arquivos de outros pedidos). `check-instructions` e `check-floci-only` passaram.
4. `regras-comuns.md` cita GH-313 e um escopo de devops sem Java; segui o pedido e a sua mensagem.
5. `Spend not measured` ficou sem teste.
6. ADRs: conferi o 0065 (nada a corrigir; a medida prometida foi criada) e as citações de `TransactionConflict` nos `.md` de `docs`, `apps` e `packages` (são do `board`, corretas). Os ADRs 0051, 0052, 0055 e 0056 não foram abertos um a um: usei o guia, que os resume.

## Não testado

Java (compilação, Spotless, testes); as expressões LogQL novas (o `and` do alerta) contra um Loki; painéis no Grafana; spans no Tempo; `pnpm format:check` e `biome` nos Markdown e JSON.

## Arquivos

- `apps/backend/assistance`: `AGENTS.md` e `CLAUDE.md` (novos), `README.md`, `consumer/README.md`, `InboxHandler.java`, `SuggestionReporting.java`; testes `InboxFunctionTest`, `StubInference`, `SuggestionsFunctionTest`, `ObservedSuggestionToolsTest`, `ObservedTurnInferenceTest` (novo), `ConsumerWorld`, `SuggestionsResourceTest`
- `T`: `config/grafana-alerts.yaml`, `grafana-dashboard-{access,assistance,messages}.json`, `tests/observability_stack.tftest.hcl`
- `docs`: `README.md`, `guides/backoffice-api.md`, `guides/observabilidade-de-recurso-novo.md`, `guides/ordem-de-implantacao.md`
