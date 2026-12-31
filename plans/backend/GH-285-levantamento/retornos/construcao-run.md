# Retorno: construção do caso (e) da #327 no `run`

Nada em Java foi compilado nem executado (nem Gradle, nem `javac`, nem `spotlessApply`). Nenhum git que grave.

## Arquivos alterados

- **run-core**: novos `domain/model/AppliedDelivery`, `domain/port/out/AppliedDeliveries`, `application/service/{ArchiveAppliedDeliveries,FindAppliedDelivery}`; testes: `AppliedDeliveriesArchiveTest` e o fake `testFixtures/.../InMemoryAppliedDeliveries`.
- **run-worker**: novos `adapters/in/engine/{DeliveryArchive,DeliveryArchiving,DeliveryLookup}`; alterados `InterpreterWorkflow`, `ContinuationDraft`, `RunContinuation`, `RunActivities`, `RunActivityCalls`, `EngineActivities`, `MessageExchange`, `WorkflowMeasures`, `config/UseCases`, `README.md`; testes novos `InterpreterWorkflowForgottenDeliveryTest` e `InterpreterWorkflowDeliveryArchiveTest`; testes alterados listados abaixo.
- **run-persistence**: novo `DynamoAppliedDeliveries` e `DynamoAppliedDeliveriesTest`; `RunTable` (partição `#APPLIED`).
- **run**: `README.md` (item novo da tabela).
- **ADR**: `docs/adr/0029-*.md` (sai o "Limite assumido", entra o adendo de 31/12/2026).
- **Patch da reprodução**: `tmp/repro/run.patch` (só o teste `InterpreterWorkflowForgottenDeliveryTest`, sobre `origin/main`).
- **Terraform**: nenhum. A role do `run-worker` já tem `GetItem` e `PutItem` (`infra/terraform/envs/local/services/services.auto.tfvars`).

## Critérios e provas (testes não executados)

| Ponto do desenho                                                       | Teste                                                                                                                                                                  |
| ---------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Defeito reproduzido                                                    | `InterpreterWorkflowForgottenDeliveryTest` (só o sinal difundido; o caso da mensagem exigiria 1.000 mensagens aceitas)                                                 |
| 1. Arquivar antes de esquecer, só as mais antigas                      | `archivesOnlyTheOldestAndRecognizesThemWithTheSameLineAndMeasure`                                                                                                      |
| 1. Entrega durante a gravação                                          | `whatArrivesDuringTheArchivingIsArchivedBeforeTheRenewal`                                                                                                              |
| 2. Quem nunca arquivou não chama atividade                             | `theRunThatNeverArchivedAsksTheArchiveNothing`                                                                                                                         |
| 3. Pedido, marco, vaga                                                 | `theArchivedRequestAndAnswerChangeNothing`                                                                                                                             |
| 3. Sinal difundido                                                     | os dois primeiros acima                                                                                                                                                |
| 3. Mensagem com o mesmo veredito; 5. duas ao mesmo tempo, uma consulta | `theSameArchivedMessageTwiceAtOnceHasTheKeptVerdictAndOneLookup`                                                                                                       |
| 4. Validador não chama atividade; recusa não vira repetição            | `theRefusedRequestIsCheckedAgainAndNotTakenAsRepeated`                                                                                                                 |
| 6. Persistência                                                        | `DynamoAppliedDeliveriesTest`, `AppliedDeliveriesArchiveTest`, `EngineActivitiesTest.findsTheDeliveryItArchivedAndNothingElse`                                         |
| 7. Registro fora do ar: a entrega espera                               | `theDeliveryWaitsForTheArchiveThatFailsAndIsThenApplied`                                                                                                               |
| 8. Marcador e replay                                                   | replay dos dois históricos em `archivesOnlyTheOldest...`; os gravados seguem em `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest` (sem cenário gravado novo) |
| 9. Linha e medida                                                      | `archivesOnlyTheOldest...`                                                                                                                                             |
| 10. ADR                                                                | adendo                                                                                                                                                                 |

## Testes existentes que mudaram

- `AccessWaitsTest`, `InterpreterWorkflowAccessOutageTest`, `InterpreterWorkflowBatchesTest`, `EngineActivitiesTest`: o construtor de `EngineActivities` ganhou dois casos de uso.
- `RunContinuationTest`: `Applied` ganhou o componente `archived` (`true` na amostra, para o `assertFilled`).
- `FakeActivities`: implementa as duas atividades novas.
- `RenewableWorkflow`: passou a `public`, para o `WorkflowReplayer` instanciá-lo no replay do histórico que recomeça.
- `ContinuationDraftTest` e `RunContinuationTest`: um teste novo em cada, sobre o campo `archived`.

## Decisões (para o relatório)

1. **Gravação**: (a) `PutItem` por item, concorrência 16; (b) `BatchWriteItem`, menos chamadas, mas pede permissão nova. **Escolhida (a)**: a role atual basta e a gravação repetida não tem efeito.
2. **Vida do item**: (a) sem TTL; (b) TTL gravado no encerramento, mais uma gravação por item; (c) TTL fixo desde a escrita. **Escolhida (a)**: a execução pode durar mais que qualquer prazo fixo; (b) fica para quando houver política de retenção.
3. **Chave de ordenação**: (a) `TIPO#sha256(id)`; (b) id cru. **Escolhida (a)**: o id vem de fora, e acima do limite de 1.024 bytes o arquivamento falharia para sempre.
4. **Medidas**: (a) a linha e a medida de repetição de hoje, mais `ArchivedDeliveryRepeated{kind}` e `AppliedDeliveriesArchived{kind}`; (b) só as de hoje, sem distinguir o arquivo. **Escolhida (a)**. Os nomes ficam em `WorkflowMeasures` porque `packages/outbox` (`MetricLines`) está fora da minha lista.
5. **Consulta**: em escopo destacado, e o laço principal espera as consultas antes de `answerPending`, também no cancelamento. Alternativa: deixar o cancelamento interromper a consulta, o que derrubaria o pedido sem resposta.
6. **Validadores**: separados em `validateX` (não confere quando há arquivo) e `requireX` (chamado pelo tratador). Alternativa: o `admits` chamar o próprio validador, que sairia cedo e aplicaria sem conferir.
7. **Rearquivar o que chegou durante a gravação**: (a) repetir o ciclo até o ponto seguro com listas dentro do limite; (b) recomeçar direto, o que perderia ids pelo corte do `ContinuationDraft`. **Escolhida (a)**, por recursão, como o incidente `history-limit` já faz. A profundidade só cresce se chegar entrega nova durante cada gravação, seguidamente.

## Limites

- O id que uma execução descartou antes desta correção não volta.
- A entrega que espera o registro pode ser aplicada depois de outra que chegou mais tarde, e os prazos continuam vencendo.
- `restoreState` espera os tratadores: num histórico continuado, um tratador em consulta que chegou antes do estado pode segurar a restauração com o registro fora.

- O id do pedido é marcado antes da consulta: a segunda entrega do mesmo pedido, com outro id de update, recebe "repetido" enquanto a primeira ainda pode ser recusada.
- O motivo esperado em `theRefusedRequestIsCheckedAgainAndNotTakenAsRepeated` (`STEP_ALREADY_RESOLVED` para ativação inexistente) não foi conferido por execução.

## Não executado e pendências de quem orquestra

- Compilação e todos os testes (`run-core`, `run-worker`, `run-persistence`).
- `spotlessApply`: há linhas acima de 80 colunas e imports fora de ordem (`EngineActivitiesTest`, `FakeActivities`, talvez outros).
- Ambiente Floci.
- `node tools/ai/check-legacy-name.mjs` acusa 1 problema em `plans/backend/GH-285-levantamento/pedidos/construcao-comum.md:5`, arquivo que não é meu.
- A tabela do `docs/guides/observabilidade-de-recurso-novo.md`, fora da minha lista, não foi atualizada.
