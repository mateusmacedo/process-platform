# Retorno: execução do temporizador cíclico e recomeço do histórico (issue #191, fatia B3)

**Situação: FINAL.** Código, testes, READMEs e ADRs dos 12 itens escritos. **Nada foi compilado nem testado** (regra do pedido). Os dois históricos novos de replay ainda não existem: as listas já os citam, e o replay falha até eles serem gravados (comando em "Testes a rodar").

Atalhos: `W/` é `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`; `TW/`, o mesmo pacote em `src/test/java`; `C/` é `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/`; `P/` é `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/`; `IW` é `W/InterpreterWorkflow.java`.

## Para decidir ou conferir primeiro

1. **Ciclo inválido vira incidente, e isso contraria dois textos anteriores.** O pedido manda dizer "como vira incidente"; o retorno da borda (linha 68, D13) e o desenho (E11 e E13) diziam linha `WARN` sem incidente para o tempo que não se calcula. Segui o pedido só no **ciclo**: data e duração continuam como estavam.
2. **O incidente do ciclo inválido não tem `retry`.** O núcleo só arma o relógio na ativação e não tem evento para armar de novo. Para ter `retry`, falta no `process-graph` um evento que rearme a borda. Hoje a origem só aceita `skip`, que registra que alguém viu.
3. **O teto do histórico durante a pausa.** A resolução de incidente é recusada na pausa (`run_paused`), e cada ocorrência que dispara na pausa fica no portão, o que impede o recomeço até a retomada. Uma execução pausada por muito tempo com um ciclo de 1 minuto chega ao incidente `history-limit`, e a repetição só volta depois da retomada.
4. **Tamanho do `IW`**: 3.140 linhas. O estado novo ficou em classes próprias, mas os métodos do recomeço que tocam os campos dele ficaram nele. Nenhum tipo novo do pacote entrou em declaração (regra S6539).
5. **Três linhas passam de 80 colunas** (`MessageExchange.java:86`, `BoundaryClocksTest.java:82`, `ContinuationDraftTest.java:29`): são atribuições, que o formatador não quebra. O Spotless deve reformatar outros trechos.

## Item 1: cada ocorrência do ciclo

| O quê                                                                                          | Onde                                                                                                                              |
| ---------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| O ciclo da borda armada: texto, ocorrência e começo da contagem; total e vencimento calculados | `C/BoundaryCycle.java` (novo), `C/ArmedBoundary.java`                                                                             |
| `occurrence` no fato                                                                           | `C/BoundaryFiring.java`, `P/BoundaryBodies.java:38`, `packages/contracts/schemas/run.boundary-triggered.v1.json`                  |
| `occurrence` e `occurrences` na leitura                                                        | `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java:142-157` e `:293`, `openapi.yaml`       |
| Ciclo gravado na projeção e na entrada da migração                                             | `P/BoundaryEntries.java`, `P/MigrationVerdicts.java`                                                                              |
| Disparo em ordem, rajada, atraso por ocorrência, incidente                                     | `W/BoundaryClocks.java`, `W/BoundaryTranslation.java`, `W/Incidents.java`, `W/EffectView.java`, `W/BoundaryCycleView.java` (novo) |

- **`TimerFireDelay`**: sai da gravação de cada fato (`P/BoundaryMeasures`), então conta uma vez por ocorrência sem código novo. Provas: `DynamoRunsMetricTest` e `BoundaryClocksTest`.
- **Worker parado por várias ocorrências**: todas disparam, em ordem, cada uma com o número dela (`BoundaryClocksTest`, com o tempo passado por `Workflow.sleep`).
- **Ciclo inválido**: o núcleo devolve `RunEffect.NodeProblem` com o código `timer-not-evaluated`; `BoundaryClocks#stopped` abre o incidente. Vale para o texto fora do ISO 8601, para zero ocorrências e para o intervalo menor que 1 minuto vindo de expressão.

Decisões:

| Questão                               | Opções                                                               | Escolhida e porquê                                                                                                                                                                              |
| ------------------------------------- | -------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Forma na projeção e na persistência   | três campos soltos; um registro `cycle`                              | **Registro**, omitido quando falta: os três só fazem sentido juntos, e o JSON das projeções gravadas não muda (`RecordedHistoriesReplayTest#theProjectionsOfTheRecordedHistoriesKeepTheirJson`) |
| Total de ocorrências (`occurrences`)  | contar uma a uma; busca binária sobre o `RunTimer`; método no núcleo | **Busca** no `run-core`: o núcleo não expõe o total, e contar é linear. Melhor ainda seria um `total()` em `TimerCycle` (texto em "Núcleo")                                                     |
| `occurrences` na borda que interrompe | o número escrito; 1                                                  | **1**: ela só dispara na primeira (ADR 0060, "Repetição"), e "1 de 5" diria o que não vai acontecer                                                                                             |
| Início do atraso                      | instante em que armou; instante previsto da ocorrência               | **Previsto**: é o que mede o atraso do worker em cada ocorrência                                                                                                                                |
| Log da rajada                         | uma linha por ocorrência; uma por rajada                             | **Uma por rajada**, com a contagem: cada disparo já tem o fato e a medida                                                                                                                       |
| Marcador de versão para a repetição   | novo; nenhum                                                         | **Nenhum**: nenhuma versão publicada antes aceitava `timeCycle`, e nenhum dos 26 históricos o traz (busca nos JSON)                                                                             |

## Item 2: inventário do estado

Campos do `InterpreterWorkflow` (`IW:383-421`):

| Campo                                                      | Destino                | Porquê                                                                                       |
| ---------------------------------------------------------- | ---------------------- | -------------------------------------------------------------------------------------------- |
| `log`, `interpreter`, `operation`, `calls`                 | refeito                | saem da entrada ou não têm estado                                                            |
| `plan`                                                     | refeito                | carregado de novo, da mesma versão, imutável                                                 |
| `subscribed`                                               | refeito                | calculado do plano e do estado                                                               |
| `input`                                                    | refeito                | a mesma, com `continuation` e sem `resume`                                                   |
| `state`                                                    | vai                    | estado do interpretador, inclusive as chaves e os relógios das bordas                        |
| `dispatched`                                               | vai                    | ficha, tipo de espera e vencimento; o passo sai do plano                                     |
| `compensable`                                              | vai                    | só o endereço de cada etapa                                                                  |
| `paused`, `pausedAtSafePoint`, `parking`                   | vai                    | a pausa pedida, a informada e o modo do marco                                                |
| `milestones`, `releases`, `receptions`, `boundaryExpiries` | vai                    | são parte da causa das projeções                                                             |
| `answered`, `expiries`, `broadcasts`, `requests`           | vai, até 1.000 de cada | repetição já aplicada                                                                        |
| `queue`                                                    | impede                 | há algo a aplicar                                                                            |
| `answers`, `parked`                                        | impede                 | marco à espera do quadro                                                                     |
| `held`, `gate`                                             | impede                 | a pausa retém efeito ainda não projetado                                                     |
| `children`                                                 | impede                 | o fim da filha chega por promessa deste histórico                                            |
| `signalled`, `pausedChildren`, `undone`                    | vazio no ponto seguro  | só valem com sinal na fila, com filha aberta ou no cancelamento                              |
| `cancelling`, `undoing`, `compensations`, `failure`        | não ocorre             | fora do cancelamento, da compensação e do encerramento                                       |
| `propagated`                                               | não ocorre             | só existe depois de o erro encerrar a execução (`RunErrors.java:181-184` do `process-graph`) |
| `events`                                                   | ver abaixo             | reúne os colaboradores                                                                       |

Colaboradores:

| Classe e campo                                                   | Destino                                                                |
| ---------------------------------------------------------------- | ---------------------------------------------------------------------- |
| `Incidents`: `open`, `attempts`, `count`                         | vai                                                                    |
| `Incidents.resolving`, `Incidents.reassigned`                    | vazio: só com resolução na fila                                        |
| `RunActivityCalls.interventions`                                 | vai (parte da causa)                                                   |
| `RunActivityCalls.scheduled`                                     | impede (`Wait.ACTIVITY`)                                               |
| `RunActivityCalls`: o stub `activities`, `InterruptedActivities` | refeito                                                                |
| `UncheckedMarks`: `marks`, `collected`                           | vai, pelo endereço da etapa: a identidade do dado não atravessa o JSON |
| `BoundaryClocks.armed`                                           | vai (vencimento, instante em que armou, ciclo, se repete)              |
| `BoundaryClocks.projected`                                       | refeito com as bordas armadas, para não projetar de novo               |
| `BoundaryClocks.fired`                                           | vazio no ponto seguro                                                  |
| `BoundaryClocks.cyclesHeld`, `HistoryRenewal.told`               | recomeçam zerados, de propósito                                        |
| `MessageExchange.received`                                       | vai, até 1.000, com a resposta dada                                    |
| `MessageExchange`: `awaited`, `projectedKeys`                    | refeito do plano e do estado                                           |
| `MessageExchange`: `queued`, `unsearched`                        | vazio no ponto seguro                                                  |
| `ChildEscalations.thrown`                                        | vai                                                                    |
| `ChildEscalations.sent`                                          | refeito: tudo o que foi lançado já saiu                                |
| `ChildEscalations.received`                                      | vazio: só com filha aberta                                             |
| Atividade em curso, tratador em andamento, cancelamento pedido   | impede                                                                 |

**Conjuntos do que já foi aplicado.** Protegem da reentrega da `run-inbox`. A fila guarda a mensagem por 4 dias, e a DLQ, por 14 (`infra/terraform/modules/sqs-queue/variables.tf:33-55`; nenhum env muda o padrão). Opções: levar tudo (cresce sem fim); duas gerações (o tamanho depende do ritmo dos recomeços); por idade (14 dias a 1 por minuto dão cerca de 1,4 MB, sem lugar para os dados); por contagem. **Escolhida: os 1.000 mais recentes de cada** (`W/ContinuationDraft.java`, `KEPT`). O que passa disso é um limite assumido, escrito no ADR 0029: a decisão, a resolução e o sinal repetidos ainda encontram a ativação fechada; a mensagem e o sinal difundido, numa borda que não interrompe, seriam aplicados de novo.

**`requests` é novo.** O Temporal só reconhece o id repetido de um update no mesmo histórico. Sem o conjunto, a decisão repetida depois do recomeço seria recusada, e não aceita como antes. Opções: confiar no id do update; levar os ids. **Escolhida: levar.** A repetição devolve sucesso, não aplica nada e deixa uma linha `INFO`.

## Item 3: `RunContinuation`

- **Arquivos**: `W/RunContinuation.java`, `W/ContinuationDraft.java` e `W/HistoryRenewal.java` (novos); `W/RunInput.java`, com o componente no fim, omitido quando falta, e o construtor anterior mantido.
- **Ida e volta**: `TW/RunContinuationTest`, pelo conversor padrão do SDK, com um exemplo que preenche cada parte (conferido por reflexão, para um componente novo sem exemplo falhar). A entrada do primeiro histórico não ganha o campo no JSON.
- **Tamanho** (calculado com um JSON equivalente em Python, e não pelo conversor do SDK): os cinco conjuntos cheios somam cerca de 229 KB; 2.000 valores de 200 caracteres, cerca de 429 KB; juntos, cerca de 660 KB.
- **Limite dos valores que o `run` aceita**: não há teto de tamanho por valor. Por campo: 100 itens, 50 linhas, 200 caracteres por texto de linha e 10 subcampos (`StepField.java:48-57` do `process-graph`). O teto prático é o item de 400 KB do DynamoDB, em que a projeção grava os dados a cada passo (ADR 0041, linhas 25 e 56), e o pedido de 1 MiB no BFF (`apps/backend/backoffice-bff/README.md:52`).
- **Teto do Temporal**: 2 MB por carga (`limit.blobSize.error`, `constants.go` da v1.32.4, linhas 388-395). Acima dele o servidor **encerra** a execução (`workflow_task_completed_handler.go`, causa `BAD_CONTINUE_AS_NEW_ATTRIBUTES`). O SDK 1.42.0 também confere, quando o servidor anuncia o limite, e aí a tarefa falha e se repete (`WorkflowWorker.java:829-860`). Se o servidor 1.32.4 o anuncia: não conferido.
- **Quando não cabe**: a entrada é medida antes do comando. Acima de 1.572.864 bytes, "os dados da execução são grandes demais para o recomeço" vira o impedimento: a execução segue no mesmo histórico e, perto do teto, abre o incidente. Opções: comprimir (mais um formato para manter), guardar fora (dependência e atividade novas), não recomeçar. **Escolhida: não recomeçar**, porque o item do DynamoDB já não deixa o estado chegar lá.
- **Custo aceito**: com a sugestão ligada e algum impedimento de tamanho, a entrada é montada e medida a cada passo.

## Item 4: ponto seguro

`IW#renewalObstacle` (`IW:1069`), chamado no laço entre dois passos (`IW:551`). A ordem dos impedimentos é a dos textos que a pessoa lê, em `HistoryRenewal`: filha aberta, atividade em curso, marco à espera, passo retido pela pausa, pedido sendo atendido, dados grandes demais. A pausa sozinha não impede.

**Sinal ou update na tarefa do recomeço.** O servidor recusa a tarefa que fecha o histórico com evento novo não visto (`UnhandledCommand`), e ela roda de novo com o evento na fila (`TestWorkflowMutableStateImpl`, linhas 490-502 e 661-672). O update admitido e ainda não visto recebe `ErrWorkflowClosing`, e o servidor o tenta no histórico novo (`docs/architecture/workflow-update.md` do repositório do Temporal). Prova: `InterpreterWorkflowRenewalTest#theSignalThatArrivesInTheTaskOfTheRenewalIsNotLost`. Nesse teste, a linha "Histórico recomeçado" pode sair duas vezes, porque a tarefa é refeita; ele não a conta.

**O que chega antes de o estado voltar.** Os tratadores rodam antes do método principal na primeira tarefa (`DeterministicRunnerImpl.java:408-426`). Eles esperam o estado (`IW#awaitCarriedState`, `IW:600`), e a execução só segue depois de atendê-los.

## Item 5: quando

`Workflow.getInfo().isContinueAsNewSuggested()` (`IW:1047`), atrás do marcador `history-renewal`, consultado só com a sugestão. Vale para **qualquer execução longa**: o "para cada", o laço e as mensagens enchem o histórico do mesmo jeito. Alternativas descartadas: só com ciclo; a cada N ocorrências; limite próprio de eventos. Nenhum dos 26 históricos gravados tem a sugestão ligada (busca por `suggestContinueAsNew` nos JSON), então nenhum ganha o marcador.

## Item 6: a execução recomeçada

- `IW#restoreApplied` (`IW:970`) repõe o que não depende do plano, antes de tudo; `IW#restoreState` (`IW:992`) carrega o plano e repõe o resto.
- Nada é projetado no recomeço: `theNextHistoryProjectsNothingBeforeSomethingHappens`.
- As projeções são as mesmas de uma execução que nunca recomeçou: `theRunThatRenewsProjectsTheSameAsTheOneThatNeverDoes`.
- Repetições: `theRepeatedDecisionHasTheAnswerOfBeforeAndTheLateOneIsRefused`, `theRepeatedMessageHasTheVerdictOfBefore`, `theRepeatedSignalHasTheAnswerOfBefore` e `whatWasAlreadyAppliedIsDiscardedInTheNextHistory`.
- A compensação atravessa: `theCancelledRunUndoesWhatAnEarlierHistoryConcluded` e `theCancellationBeforeTheStateComesBackAlsoUndoes`.

## Item 7: mãe e filha

- `TW/InterpreterWorkflowRenewedChildrenTest`: o fim da filha recomeçada chega à mãe uma vez, com a saída; a mãe a pausa, retoma e cancela; a mãe com filha aberta espera e recomeça depois.
- **Mudança necessária**: o stub da filha guarda o id do primeiro histórico dela (`ChildWorkflowStubImpl.java:107-120`), e o sinal da mãe falharia depois do recomeço. `IW#signalChildren` (`IW:1747`) passa a mandar pelo `workflowId`. O comando gravado é do mesmo tipo, e o SDK só confere o tipo dele no replay (`WorkflowStateMachines#validateCommand`). Nenhum histórico gravado tem esse comando, então o replay não prova isso.

## Item 8: sem ponto seguro

- Uma linha `INFO` por impedimento em cada histórico (`HistoryRenewal#waitFor`).
- Perto do teto (40.960 eventos ou 40 MB, 80% do limite), `BoundaryClocks#holdCycles` para as bordas que se repetem e abre **um** incidente `history-limit`, com `WARN`. Os prazos e as bordas que interrompem seguem.
- `retry`: sem impedimento, fecha o incidente e recomeça; com impedimento, a resolução é recusada (`invalid_resolution`) com "O histórico ainda não pode recomeçar: <impedimento>.", e o incidente segue aberto.
- Quando o ponto seguro chega sozinho, o incidente fecha (causa `<runId>/<incidentId>/renewed`) e a repetição volta, com as ocorrências vencidas em ordem.
- Provas: `TW/InterpreterWorkflowRenewalWaitsTest` (7 testes).

## Item 9: migração

- A análise lê a projeção, que o recomeço não muda. `C/MigrationBoundaryDues.java` leva a ocorrência e o começo da contagem; `P/MigrationVerdicts.java` os grava.
- O núcleo segue a série da versão de **origem**, mesmo que a repetição mude no destino (`RunClocks.java:155-162` do `process-graph`). Está escrito no ADR 0049.
- Provas: `RunMigrationAnalyzerTest`, `BoundariesPersistenceTest` e `InterpreterWorkflowBoundaryCyclesTest#theMigratedRunGoesOnFromTheOccurrenceItWaitedFor`. **Não há** teste que migre uma execução que de fato recomeçou: a conclusão vem de a análise não ler o motor.

## Item 10: observabilidade

| Critério                                                                         | Prova ou o que falta                                                                                                                                                                                      |
| -------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Cada recomeço em `INFO`, com `run`, `operationId`, eventos do histórico e número | linha em `HistoryRenewal#renew`; `InterpreterWorkflowRenewalTest`. A operação sai no texto (`operação=`) e na chave `operationId`, pelo `CorrelatedLines`                                                 |
| Atividades no mesmo trace                                                        | `WorkflowTracingReplayTest#theNextHistoryStaysInTheTraceOfTheStart`: a decisão e o sinal saem de fora do trace, para só o cabeçalho do recomeço o levar                                                   |
| Incidente perto do teto em `WARN`, com origem e código estáveis                  | `nearTheLimitTheRepetitionStopsInAnIncidentAndComesBackWithTheRenewal`                                                                                                                                    |
| Espera em uma linha só                                                           | `InterpreterWorkflowRenewalWaitsTest`, em cada impedimento, e `theMotherRenewsOnlyAfterTheChildCloses`. **Sem teste**: "um pedido ainda está sendo atendido", que é defensivo e praticamente inalcançável |
| Cada ocorrência grava o número e conta uma vez em `TimerFireDelay`               | `EventBodiesTest`, `DynamoRunsMetricTest`                                                                                                                                                                 |
| `boundary-cycles.json` e o histórico de um recomeço nas duas listas              | nomes nas duas listas; **falta gravar os arquivos**                                                                                                                                                       |
| Conferência na pilha local                                                       | **falta**: é da conferência final da entrega                                                                                                                                                              |

**Linhas de log novas** (todas do logger do workflow, sem valor de dado):

| Nível  | Linha                                                                                                                                          |
| ------ | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| `INFO` | `Histórico recomeçado; a execução segue de onde estava run= continuação= eventos= bytes= levados= operação=`                                   |
| `INFO` | `Recomeço do histórico à espera de um ponto seguro run= impedimento= eventos= operação=`                                                       |
| `INFO` | `Pedido repetido depois do recomeço do histórico; nada muda run= pedido= operação=`                                                            |
| `INFO` | `Ocorrências da borda vencidas ao armar; elas disparam agora, em ordem run= etapa= ativação= borda= ocorrência= vencidas= previsto= operação=` |
| `INFO` | `Repetição da borda não calculada numa atividade que já saiu; nada muda run= etapa= borda= operação=`                                          |
| `WARN` | `Repetição da borda não calculada; ela para num incidente e a atividade segue run= etapa= ativação= borda= origem= operação=`                  |
| `WARN` | `Histórico perto do limite; as bordas que se repetem param num incidente run= etapa= ativação= borda= origem= impedimento= eventos= operação=` |

**Fatos**: nenhum tipo novo; `run.boundary-triggered.v1` ganha `occurrence`. **Medidas**: nenhuma nova.

**Correção achada no caminho**: o reconciliador de execuções encerradas listava também o histórico fechado por recomeço (`ContinuedAsNew`). Ele não corrigiria nada errado, porque o `ReconcileRun` só age com o motor em estado encerrado (`ReconcileRun.java:69`), mas contaria a execução aberta como encerrada. `ClosedRuns.java` agora o deixa de fora, com teste.

**`ExceptionRaised`** (exceção registrada por pessoa) continua sem projeção própria. Opções: projetar, com marcador novo; deixar. **Deixei**: a decisão `raise` já sai como `DecisionTaken`, e projetá-la está fora do recomeço.

## Histórico gravado

- Os 26 históricos não foram tocados e não devem mudar: o marcador só é consultado com a sugestão, e os campos novos somem do JSON quando faltam.
- Marcador novo: `history-renewal`, versão 1.
- Causas novas de projeção: `<runId>/<incidentId>` (abre o incidente do teto) e `<runId>/<incidentId>/renewed` (fecha).
- Causa nova de ativação: `boundary-incident-<n>`, dos dois incidentes de relógio.

## Item 11: documentação

Feito nos arquivos: ADR 0029 (adendo com quando, o que leva e o que impede), ADR 0049 (ocorrência na entrada de retomada e adendo da execução recomeçada), `apps/backend/run/worker/README.md` (seção "O recomeço do histórico", linhas de log, comandos de gravação), `apps/backend/run/README.md` e `packages/contracts/README.md`. Os ADRs 0041 e 0043 não precisaram mudar.

## O que uma classe com estado próprio precisa fazer para atravessar o recomeço

Vale para a tarefa `ad-hoc` e para a gravação do passo em lotes:

1. Para cada campo, escolher: vai, é refeito ou impede.
2. Se **impede** (efeito ainda não projetado, promessa em aberto): uma linha em `IW#renewalObstacle`, com o texto que a pessoa lê, numa constante de `HistoryRenewal`. O lote com efeito por gravar é este caso, a menos que ele sempre se esvazie antes do fim do passo.
3. Se **vai**: um componente novo no fim do `RunContinuation`, que aceite falta (`null` vira o vazio), preenchido em `IW#nextInput` pelo `ContinuationDraft` e reposto em `IW#restoreState`. Se for parte de uma causa ou chave de idempotência, entra em `Counters`: um contador que volta a zero repete a causa, e a projeção descarta o passo.
4. Conjunto de ids aplicados: cortar em `ContinuationDraft.KEPT`.
5. Nada de identidade de objeto como chave: ela não atravessa o JSON.
6. Preencher o exemplo do `RunContinuationTest` e acrescentar um caso ao `InterpreterWorkflowRenewalTest`.
7. No marcador `bpmn-projection-batches`: o histórico novo o consulta de novo e recebe a versão corrente. Uma execução pode começar sem lotes e continuar com eles; as causas precisam ser as mesmas nos dois modos.

## O que o painel e o BFF precisam saber

**BFF**: nada a mudar; ele repassa os campos novos.

**Borda armada** (`activations[].boundaries[]` e `blockBoundaries[]`), com a ocorrência que vai vencer e o total (nulo na repetição sem fim). Sem ciclo, os dois são nulos. Na que interrompe com ciclo, 1 e 1:

```json
{
  "step": "aprovar",
  "id": "lembrete",
  "name": "Lembrete",
  "trigger": "timer",
  "interrupting": false,
  "dueAt": "2026-12-24T13:00:00Z",
  "occurrence": 2,
  "occurrences": 5
}
```

**Linha do tempo** (`run.boundary-triggered.v1`): `"occurrence": 2`, **ausente** sem ciclo.

**Incidentes novos**: a atividade segue aberta, e o incidente tem ativação própria. O texto para a tela é `detail.message`:

```json
{
  "incidentId": "incident-1",
  "activationId": "boundary-incident-1",
  "step": "aprovar",
  "cause": "history-limit",
  "allowedResolutions": ["retry"],
  "detail": {
    "code": "history-limit",
    "message": "O histórico da execução no motor está perto do limite e não pode recomeçar agora: um marco espera a resposta do quadro. Até lá, as bordas que se repetem ficam paradas; os prazos e as bordas que interrompem seguem valendo. A repetição volta sozinha quando o histórico recomeçar, e tentar de novo confere isso na hora."
  }
}
```

O outro é `timer-not-evaluated`, com `allowedResolutions` `["skip"]` e a mensagem: "A repetição do tempo da borda "Lembrete" não pôde ser calculada: confira no processo se ela está em ISO 8601, acontece ao menos uma vez e tem intervalo de pelo menos 1 minuto. A atividade segue sem essa borda."

**Sem isto no painel, a origem nova quebra a tela ou aparece sem texto.** Em `apps/frontend/backoffice/src`:

- `shared/api/run-incident-contract.ts`: as duas origens no tipo e na lista (linhas 30 e 38).
- `shared/process/incident-text.ts` (e o spec): frase da causa a partir do `detail.message`, com estas reservas: `timer-not-evaluated`, "A repetição de uma borda de tempo não pôde ser calculada."; `history-limit`, "O histórico da execução no motor está perto do limite.". Nomes curtos: "repetição não calculada" e "histórico no limite". Ajuda: `skip`, "Fecha o incidente. A atividade segue sem essa borda."; `retry`, "Confere na hora se o histórico já pode recomeçar.".
- `app/(painel)/processos/intervencoes/incident-resolution-dialog.tsx` (e o spec): no `skip` do `timer-not-evaluated` não há saída a escolher, porque a atividade continua.

Em `apps/frontend/backoffice-e2e`: `src/support/execution/{error-events,incident-resolution-effects,incident-resolution-rules,records}.ts` e a rule `simulated-run.md`. Não conferi linha a linha esses arquivos.

## Textos prontos do que ficou fora da lista

**ADR 0056**, em "Decisão", depois de "Workflow sem span":

> - **Recomeço do histórico** (`continueAsNew`, [ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)): o contexto do início vai no cabeçalho do histórico novo, e as atividades dele ficam no mesmo trace. Cada recomeço emite um span `StartContinueAsNewWorkflow:RunWorkflow`, sem atributo, uma vez e fora do replay.

E em "Custos e riscos", trocar "todas as atividades ficam no trace do início, mesmo as que vêm depois de um sinal" por "todas as atividades ficam no trace do início, mesmo as que vêm depois de um sinal ou de um recomeço do histórico".

**ADR 0060**, depois de "Repetição":

> - **Repetição que não se calcula**: a que vem de expressão e resulta fora do ISO 8601, sem nenhuma ocorrência ou com intervalo menor que 1 minuto abre o incidente `timer-not-evaluated`, e a atividade segue sem a borda. A data e a duração que não se calculam continuam só no log.
> - **Histórico longo**: a execução recomeça o próprio histórico e segue da ocorrência em que estava ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)). Se algo impede o recomeço até perto do limite, as bordas que se repetem param no incidente `history-limit`; os prazos e as bordas que interrompem seguem.

**`docs/guides/observabilidade-de-recurso-novo.md`**, um item junto da linha 322:

> - O estado novo do workflow tem resposta para o recomeço do histórico: vai no `RunContinuation`, é refeito ao começar ou impede o recomeço, com o texto do impedimento (README do `run-worker`, "O recomeço do histórico").

Nesse guia, 33 links apontam para linhas que mudaram de lugar. Linha do guia, arquivo, número antigo e novo (o número novo vale para esta árvore, antes do Spotless):

| Linha do guia | Arquivo                          | De e para            |
| ------------- | -------------------------------- | -------------------- |
| 77            | InterpreterWorkflow.java         | 374 -> [383]         |
| 255           | RunFact.java                     | 425 -> [428]         |
| 304           | WorkflowTracingReplayTest.java   | 216 -> [221]         |
| 305           | WorkflowTracingReplayTest.java   | 220 -> [225]         |
| 306           | WorkflowTracingReplayTest.java   | 222 -> [227]         |
| 306           | WorkflowTracingReplayTest.java   | 224 -> [229]         |
| 307           | WorkflowTracingReplayTest.java   | 294 -> [347]         |
| 312           | RunFact.java                     | 632 -> [635]         |
| 316           | RunActivityCalls.java            | 98 -> [113]          |
| 318           | InterpreterWorkflow.java         | 1057 -> [1307]       |
| 318           | InterpreterWorkflow.java         | 1936 -> [2224]       |
| 319           | InterpreterWorkflow.java         | 2429 -> [2719]       |
| 319           | ExchangedEvents.java             | 182 -> [191]         |
| 322           | RecordedHistoriesReplayTest.java | 89 -> [97]           |
| 338           | InterpreterWorkflow.java         | 2193 -> [2483]       |
| 343           | InterpreterWorkflow.java         | 2385 -> [2675]       |
| 414           | RunFact.java                     | 760 -> [763]         |
| 418           | Incidents.java                   | 125 -> [194]         |
| 418           | InterpreterWorkflow.java         | 2093 -> [2383]       |
| 418           | InterpreterWorkflow.java         | 2385 -> [2675]       |
| 418           | Incidents.java                   | 85 -> [116]          |
| 418           | Incidents.java                   | 117 -> [148]         |
| 418           | Incidents.java                   | 102 -> [133]         |
| 420           | RunActivityCalls.java            | 151 -> [166]         |
| 454           | InterpreterWorkflow.java         | 1462 -> [1737]       |
| 454           | InterpreterWorkflow.java         | 1474 -> []           |
| 458           | WorkflowTracingReplayTest.java   | 256 -> [309]         |
| 464           | InterpreterWorkflow.java         | 1463 -> [1738]       |
| 464           | InterpreterWorkflow.java         | 1476 -> [1752]       |
| 465           | InterpreterWorkflow.java         | 2429 -> [2719]       |
| 465           | InterpreterWorkflow.java         | 1440 -> [1715]       |
| 466           | InterpreterWorkflow.java         | 1396 -> [1671, 1683] |
| 488           | RunActivityCalls.java            | 134 -> [149]         |

A linha 454 com `1474 -> []` aponta para o corpo de `signalChildren`, que mudou: o novo é `IW:1750`.

**Núcleo (`process-graph`)**, sem bloqueio: um `total()` em `TimerCycle`, que dispensaria a busca em `C/BoundaryCycle.java`; um evento que arme de novo a borda, para o `timer-not-evaluated` aceitar `retry`; e a regra de que componente novo em `RunState` aceite falta, porque agora ele atravessa o recomeço em JSON.

**Suíte de conformidade**: nada a acrescentar. `BoundaryCycleCases.java` já tem os cinco casos do ciclo: quatro de `11:11-106` ("Cada ocorrência do ciclo abre outra ficha e a atividade continua", "O ciclo com número de repetições acaba e a atividade continua", "O ciclo acaba quando a atividade termina", "O atraso de uma ocorrência do ciclo não desloca a seguinte") e um de `11:11-103` ("O ciclo na borda que interrompe só tem a primeira ocorrência"). O recomeço não é requisito do BPMN. O requisito `10:10-235` (borda por tempo) pede: "A specific time-date or a specific cycle (e.g., every Monday at 9am) can be set that will trigger the Event" (BPMN 2.0, `formal-2011-01-03`, linhas 11807-11808 do texto extraído). O `timeCycle` "MUST conform to the ISO-8601 format" (linhas 12670-12673). O ciclo na borda é executado e provado em `InterpreterWorkflowBoundaryCyclesTest`.

## Testes a rodar, em ordem

1. Compilar: `./gradlew --no-daemon :run-core:testClasses :run-persistence:testClasses :run-worker:testClasses :run:testClasses` (depois do `spotlessApply` dos quatro).
2. `run-core`: `BoundaryCycleTest`, `ProcessRunBoundariesTest`, `ProcessRunIncidentsTest`, `RunMigrationAnalyzerTest`.
3. `contracts`: `src/check-contracts.spec.ts` (a contagem de exemplos passou de 335 para 337).
4. `run-persistence`: `EventBodiesTest`, `BoundariesPersistenceTest`, `IncidentItemsTest`, `DynamoRunsMetricTest`.
5. `run-worker`, peças: `RunContinuationTest`, `ContinuationDraftTest`, `HistoryRenewalTest`, `UncheckedMarksTest`, `ChildEscalationsTest`, `BoundaryTranslationTest`, `BoundaryClocksTest`, `ClosedRunsTest`.
6. `run-worker`, workflow: `InterpreterWorkflowBoundaryCyclesTest`, `InterpreterWorkflowRenewalTest`, `InterpreterWorkflowRenewalWaitsTest`, `InterpreterWorkflowRenewedChildrenTest`.
7. **Gravar os dois históricos**, antes do replay:

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowBoundaryCyclesTest.eachOccurrenceFiresAtItsInstantWithItsNumberUntilTheLastOne'
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowRenewalTest.theSuggestionOfTheServerRenewsTheHistory'
```

8. `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`. Depois, os `InterpreterWorkflow*Test` que já existiam, sobretudo `Children`, `Pause`, `Incidents`, `Messages` e `BoundaryTimers`.
9. `run`: `RunsResourceTest`, `RunIncidentsResourceTest`.

## Não compilado, não testado, não conferido

- Compilação, Spotless, Sonar e **todos** os testes, novos e antigos. A cobertura acima de 90% é intenção, e não medida.
- O tamanho da continuação pelo conversor do SDK; o `RunContinuationTest` o mede.
- O comportamento no servidor real: tudo o que digo dele vem da leitura do código e da documentação. O recomeço no Temporal 1.32.4 fica para a conferência no Floci.
- A consulta `ExecutionStatus != 'ContinuedAsNew'` na visibilidade real: o valor está na documentação do Temporal, e o teste só confere o texto da consulta.
- Os tratadores ainda esperando o estado quando a execução é cancelada antes de ele voltar: o teste cobre o resultado, e não a ordem das threads do SDK.

## Bloqueios

Nenhum para integrar. Dependem de outros: o painel mostrar as duas origens, os dois históricos gravados e os textos acima.

## Arquivos por projeto

**`run-core`** (`apps/backend/run/core/src/`)

- `main/java/dev/processplatform/run/core/domain/model/ArmedBoundary.java`
- `main/java/dev/processplatform/run/core/domain/model/BoundaryFiring.java`
- `main/java/dev/processplatform/run/core/domain/model/Incident.java`
- `main/java/dev/processplatform/run/core/domain/model/MigrationBoundaryDues.java`
- `main/java/dev/processplatform/run/core/domain/model/RunFact.java`
- `test/java/dev/processplatform/run/core/domain/model/ProcessRunBoundariesTest.java`
- `test/java/dev/processplatform/run/core/domain/model/ProcessRunIncidentsTest.java`
- `test/java/dev/processplatform/run/core/domain/model/RunMigrationAnalyzerTest.java`
- `main/java/dev/processplatform/run/core/domain/model/BoundaryCycle.java`
- `test/java/dev/processplatform/run/core/domain/model/BoundaryCycleTest.java`

**`run`** (`apps/backend/run/`)

- `README.md`
- `openapi/openapi.yaml`
- `src/main/java/dev/processplatform/run/adapters/in/rest/IncidentResponse.java`
- `src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java`
- `src/test/java/dev/processplatform/run/adapters/in/rest/RunIncidentsResourceTest.java`
- `src/test/java/dev/processplatform/run/adapters/in/rest/RunsResourceTest.java`

**`run-worker`** (`apps/backend/run/worker/`)

- `README.md`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/BoundaryClocks.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/BoundaryTranslation.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/ChildEscalations.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/EffectView.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/ExchangedEvents.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/Incidents.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/MessageExchange.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunInput.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/UncheckedMarks.java`
- `src/main/java/dev/processplatform/run/worker/adapters/out/engine/ClosedRuns.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/BoundaryClocksTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/BoundaryTranslationTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/ChildEscalationsTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/FakeActivities.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/RecordedHistoriesReplayTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowRig.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/out/engine/ClosedRunsTest.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/BoundaryCycleView.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/ContinuationDraft.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/HistoryRenewal.java`
- `src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunContinuation.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/ContinuationDraftTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/HistoryRenewalTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowBoundaryCyclesTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowRenewalTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowRenewalWaitsTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflowRenewedChildrenTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/RenewableWorkflow.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/RunContinuationTest.java`
- `src/test/java/dev/processplatform/run/worker/adapters/in/engine/UncheckedMarksTest.java`

**`run-persistence`** (`packages/run-persistence/src/`)

- `main/java/dev/processplatform/run/persistence/BoundaryBodies.java`
- `main/java/dev/processplatform/run/persistence/BoundaryEntries.java`
- `main/java/dev/processplatform/run/persistence/MigrationVerdicts.java`
- `test/java/dev/processplatform/run/persistence/BoundariesPersistenceTest.java`
- `test/java/dev/processplatform/run/persistence/DynamoRunsMetricTest.java`
- `test/java/dev/processplatform/run/persistence/EventBodiesTest.java`
- `test/java/dev/processplatform/run/persistence/IncidentItemsTest.java`

**`contracts`** (`packages/contracts/`)

- `README.md`
- `schemas/run.boundary-triggered.v1.json`
- `src/check-contracts.spec.ts`
- `examples/run.boundary-triggered.v1/invalid/zero-occurrence.json`
- `examples/run.boundary-triggered.v1/valid/timer-cycle.json`

**ADRs** (`docs/adr/`)

- `0029-motor-de-execucao-temporal-auto-hospedado.md`
- `0049-migracao-de-execucoes-entre-versoes.md`
