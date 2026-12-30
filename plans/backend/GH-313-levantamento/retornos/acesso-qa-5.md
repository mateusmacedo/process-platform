# Retorno do qa: a lib da tradução e a espera do `run/worker` (passo 3, segunda parte)

Nada foi compilado nem rodado: o Gradle é de quem orquestra. As falhas esperadas abaixo vêm da leitura do código.

## Arquivos

- Novos:
  - `packages/rest-errors/src/test/java/dev/processplatform/rest/errors/AccessFailuresTest.java`
  - `packages/rest-errors/src/test/java/dev/processplatform/rest/errors/AccessRefusedMapperTest.java`
  - `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowAccessOutageTest.java`
  - `.../adapters/in/engine/RecordedAccessOutageReplayTest.java`
- Alterados (uma inserção em cada, completa):
  - `FakeActivities.java`: método `directoryAnsweredBy`.
  - `InterpreterWorkflowDirectoryTest.java`: `rig.recordHistory(RUN, "candidate-directory-unreachable")`.

## Falha esperada por teste

| Teste                                                                                                | Hoje                                               |
| ---------------------------------------------------------------------------------------------------- | -------------------------------------------------- |
| `AccessFailuresTest`, `AccessRefusedMapperTest`                                                      | verde                                              |
| `theTaskOpensWithItsCandidatesWhenTheAccessComesBack` (7 falhas: 500, 502, 503, 504, rede, 2 prazos) | vermelho: abre após 5 tentativas, só com `g-legal` |
| `theStepStaysClosedAndTheAttemptsSpaceOutUpToTheCeiling`                                             | vermelho: a etapa abre                             |
| `theWaitLeavesOneLineAndOneMeasureAndNotOnePerAttempt`                                               | vermelho: nenhuma linha `Access unavailable`       |
| `theCancellationEndsTheRunThatWaitsForTheAccess`                                                     | vermelho: a etapa abre antes do cancelamento       |
| `aRefusalStillOpensTheTask...` (400, 403, 404)                                                       | verde                                              |
| `theRunThatGaveUpOnTheDirectoryStillReplays`                                                         | vermelho até gravar o histórico (arquivo ausente)  |

## Antes de o backend mexer: gravar o histórico

A rodada que já está na fila vai mostrar o replay vermelho por falta do arquivo. Gravar só este cenário (a classe inteira regravaria o `candidate-directory.json`):

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ~/.claude/bin/heavy-run './gradlew --no-daemon :run-worker:test --tests "*InterpreterWorkflowDirectoryTest.theDirectoryOutOfReachOpensTheTaskAfterFiveAttempts" --rerun'
git status --short apps/backend/run/worker/src/test/resources
```

Depois, `:rest-errors:test`, `:run-worker:test` e `spotlessApply` dos dois.

## A proposta da seção 4.2: onde não serve

O item 1 põe a linha `Access unavailable` e a medida dentro de `EngineActivities.resolveCandidates`. A atividade roda uma vez por tentativa, e a espera tem tentativas sem limite: sairia uma linha por tentativa, contra o pedido e a entrada 29. Os testes exigem uma linha e uma medida por espera. Caminho recomendado: a atividade só lança o `ApplicationFailure` tipado; o workflow registra uma vez ao começar a espera (`Workflow.getLogger` e `WorkflowMeasures`, que não repetem no replay).

A linha leva `reason=`, a medida é `MetricLines.ACCESS_UNAVAILABLE`, e ela sai com as chaves de correlação (workspace e operação).

O resto da proposta serve. Os testes não prendem o nome do tipo da falha: a consulta passa pela `EngineActivities` real, com o `AccessClient` simulado.

Atenção na implementação: `await()` embrulha o `java.util.concurrent.TimeoutException` (verificado só por conhecimento do Mutiny, não nesta rodada); o teste "prazo" cobra que ele também conte como indisponível.

## Decisões

| Questão                 | Opções                                                                          | Escolhida | Por quê                                                             |
| ----------------------- | ------------------------------------------------------------------------------- | --------- | ------------------------------------------------------------------- |
| Onde testar a espera    | (a) falha tipada no `FakeActivities`; (b) `EngineActivities` real dentro do rig | b         | não prende o nome do tipo nem o lugar do log                        |
| Teto                    | (a) qualquer; (b) 1 min                                                         | b         | é o da proposta e o de `ACTIVITY_OPTIONS` (`RunActivityCalls.java`) |
| Outras falhas           | (a) só o `IllegalStateException` que já existe; (b) também 400, 403 e 404       | b         | o pedido cita a recusa                                              |
| `401` e `429` no worker | (a) fixar; (b) deixar sem teste                                                 | b         | nenhum documento diz de que lado ficam                              |
| Histórico antigo        | (a) acrescentar à lista do `RecordedHistoriesReplayTest`; (b) teste próprio     | b         | não deixa um teste existente citando arquivo que ainda não existe   |

## Replay: o que falta

- O repositório tem o `RecordedHistoriesReplayTest` com históricos em `src/test/resources/histories`; o `candidate-directory` cobre só o caminho em que o `access` responde.
- O histórico novo é gravado com `IllegalStateException`. O antigo de produção traz o nome de outra classe, e nenhum dos dois é o tipo novo (inferência, não provada).
- Não coberto: execução no meio das 5 tentativas na hora da troca do worker.

## Depende de outros papéis

- Backend: a espera no `run/worker`. O `run-worker` não declara `rest-errors` e não precisa para os testes.
- Devops: alerta sobre a linha `Access unavailable` (entrada 29).
