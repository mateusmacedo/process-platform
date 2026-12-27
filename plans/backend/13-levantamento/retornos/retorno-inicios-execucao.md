# Retorno: execução dos inícios por evento, do gateway de eventos e dos dados da chamada (#198, #199, #200, #201, #162 e #167)

**Situação: PARCIAL.** Código de produção escrito para as seis issues, da fila até a API e o BFF. Testes escritos no núcleo, na persistência e no worker (fila, motor, traces e replay) das seis. Faltam o teste da rota de leitura na API, a documentação e as seções finais deste retorno. Os históricos `start-points`, `event-gateway`, `call-inputs` e `start-timer` estão nas listas de replay e precisam ser gravados por quem roda os testes.

Base: `1496929e2`.

Atalhos usados nas citações:

- `C/` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/`
- `W/` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/`
- `P/` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/`
- `G/` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/`

## 1. O que já existia, issue a issue

| Issue | Peça                                                                                                                                                       | Estado na base                                                                                                                | Onde                                                                                                 |
| ----- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| todas | Contratos `binding.activated.v1`, `binding.removed.v1`, `card.start-requested.v1` e `run.start-requested.v1` com `trigger=event`, `occurrenceId` e `start` | prontos                                                                                                                       | `packages/contracts/schemas/`                                                                        |
| #198  | Ponto de início no interpretador (`StartPoint`, `ProcessStarted` com nó, nome, gatilho e evento)                                                           | pronto no núcleo                                                                                                              | `G/StartPoint.java`, `G/Interpreter.java:34`                                                         |
| #198  | Ponto de início na execução                                                                                                                                | falta: o workflow chama `interpreter.start(plan)` sem ele, `StartRequest` e `RunInput` não têm o campo, a rota não lê `start` | `W/adapters/in/engine/InterpreterWorkflow.java:1078`, `W/adapters/in/queue/StartRequestedRoute.java` |
| #198  | Gatilho `event`                                                                                                                                            | falta: `Trigger` tem só `COLUMN`, `MANUAL` e `AUTOMATION`, e a rota trata outro valor como mensagem malformada                | `C/domain/model/Trigger.java`                                                                        |
| #199  | Cálculo das ocorrências (`StartSchedule`, com fuso e contagem)                                                                                             | pronto no núcleo                                                                                                              | `G/StartSchedule.java`                                                                               |
| #199  | Inscrição, agendamento, disparo e consumo de `binding.*`                                                                                                   | falta tudo; a `run-inbox` não tem rota para os dois tipos                                                                     | `W/adapters/in/queue/`                                                                               |
| #200  | Difusão do sinal às execuções abertas                                                                                                                      | pronta; não olha Inícios                                                                                                      | `C/application/service/BroadcastSignal.java`, `W/adapters/in/queue/SignalReach.java:29`              |
| #201  | Correlação, destino gravado, guarda e vencimento da mensagem                                                                                               | prontos; não olham Inícios                                                                                                    | `C/application/service/PublishMessage.java`                                                          |
| #201  | Regra "entrega, inicia ou guarda" (`MessageArrival`)                                                                                                       | pronta no núcleo, sem quem a chame na execução                                                                                | `G/MessageArrival.java`                                                                              |
| #162  | Corrida do gateway (`EventRaceDecided`, com as esperas perdidas)                                                                                           | pronta no núcleo; na execução o efeito cai no `default -> List.of()` e a etapa perdedora sai como `path_ended`                | `W/adapters/in/engine/InterpreterWorkflow.java:2637`, `:3439`                                        |
| #167  | Entradas e saídas da chamada (`RunStepData.inputs`, `RunLevel.withInputs`)                                                                                 | prontas no núcleo; `startChild` não as manda e `loadedPlan()` não as aplica                                                   | `W/adapters/in/engine/InterpreterWorkflow.java:2855`, `:1098`                                        |
| todas | Medida `StartOccurrences`                                                                                                                                  | falta; `TimerFireDelay` existe só com `timerKind=intermediate` e o das bordas                                                 | `packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java:39` a `:106`              |

## 2. Decisões do desenho que o código de hoje contradiz

1. O desenho 03 supõe que o `run` espera a resposta do quadro para saber se o cartão nasceu. O quadro não responde: coluna cheia, recusa e repetição são dele, e a tela lê as recusas no `board` (`retorno-inicios-quadro.md`).
2. O desenho faz o `runId` nascer no pedido do quadro. O contrato pronto pede o `runId` já no `card.start-requested.v1`: ele nasce no `run`, derivado da ocorrência.
3. A D13 supõe o elemento Conversation, que saiu do escopo. A reserva da chave continua, porque a #201 a pede, mas só pelas chaves de correlação que o processo declara.
4. A D12 põe a unicidade do nome de mensagem no `run`. Ela já é garantida na gravação do vínculo, no `board`.
5. O desenho é anterior às bordas e trata a etapa perdida na corrida como interrupção. O núcleo diz que corrida não é interrupção de borda, e o motivo é próprio.

## 3. Decisões

**E1. Por onde entram os efeitos novos (Início usado e corrida decidida).**

- Opções: (a) um caso a mais em cada `switch` da projeção; (b) um grupo selado próprio, no molde das bordas (`BoundaryView`, `BoundaryTranslation`, `BoundaryBodies`).
- Escolhida: (b).
- Por quê: os `switch` da projeção estão perto do teto de 30 casos (S1479), e o molde já existe nas três camadas.

**E2. Onde ficam os valores do gatilho.**

- Opções: (a) gravados na execução; (b) só na entrada do workflow, vindos do comando.
- Escolhida: (b). Na execução ficam o nó, o tipo do gatilho e a ocorrência.
- Por quê: os valores são dados do processo, a reentrega do comando os traz de novo e a migração começa pelo `ResumeEntry`, sem ponto de início (`C/application/service/MigrationConductor.java:466`). O motor só é iniciado em dois lugares: esse e `C/application/service/RecordRunStart.java:87`.

**E3. Mensagem repetida depois de abrir a execução.**

- Opções: (a) escolher o destino de novo; (b) olhar a ocorrência gravada antes de escolher.
- Escolhida: (b).
- Por quê: na reentrega, a execução aberta por ela já pode estar esperando a mesma mensagem, e a escolha nova a entregaria uma segunda vez.

**E4. Duas mensagens iguais em corrida (#201, D13 e D14).**

- Opções: (a) uma leitura antes de abrir; (b) um item de reserva por processo, chave e valor em hash, gravado com condição junto da ocorrência.
- Escolhida: (b). Quem perde fica guardada até a execução que ganhou esperar por ela, com `INFO` da execução e do nome da chave.
- Por quê: só a gravação condicional decide a corrida. O hash evita gravar o valor da chave.
- **Em aberto, para quem orquestra**: quando soltar a reserva cuja execução nunca nasceu, porque o quadro recusou o cartão ou a ocorrência ainda está em espera nele. O `run` não recebe a recusa, e soltar cedo abre duas execuções para a mesma chave. Nenhuma fonte dá um prazo.

**E5. Pedido por evento sem `definitionId`.**

- Opções: (a) `MalformedMessage`, que volta à fila e acaba na DLQ; (b) `WARN` e mensagem reconhecida.
- Escolhida: (b).
- Por quê: o retorno do núcleo pede recusa com log e sem retentativa.

**E6. O que a execução filha mostra das entradas da chamada (#167).**

- Opções: (a) os valores na linha do tempo da filha; (b) só os nomes, com os valores na etapa que chama, na mãe.
- Escolhida: (b), no fato `run.inputs-received.v1`.
- Por quê: o desenho 07-12 pede a quantidade e o nome, sem os valores; os valores já estão em `data[<etapa>].inputs` da mãe.

**E7. Como o ponto de início chega ao motor.**

- Opções: (a) um parâmetro a mais no `start` que a migração também usa; (b) uma operação própria da porta, `startAt`.
- Escolhida: (b) (`C/domain/port/out/ExecutionEngine.java`).
- Por quê: a migração começa por `ResumeEntry`, e as duas formas nunca vêm juntas. O ponto é reenviado em cada entrega do comando, porque a execução gravada não guarda os valores dele.

**E8. Marcadores de versão no workflow.**

- Opções: (a) nenhum, confiando em que só entrada nova traz os campos; (b) um marcador para o ponto de início e outro para a corrida, consultados só quando o caso existe.
- Escolhida: (b): `bpmn-start-points` (`W/adapters/in/engine/RunBeginning.java`) e `bpmn-event-gateways` (`InterpreterWorkflow`). As entradas da filha ficam sem marcador, porque só mudam o plano carregado, como o `CaughtByCaller`.
- Por quê: o fato novo muda os comandos do workflow, e o histórico gravado por um worker anterior tem de repetir o que ele fez.

**E9. Motivo da espera que perdeu a corrida.**

- Opções: (a) reusar `interrupted`; (b) um motivo próprio, `event_race_lost`.
- Escolhida: (b).
- Por quê: o núcleo diz que corrida não é interrupção de borda, e a tela precisa de outro texto. As perdedoras são sempre esperas (tempo, sinal ou mensagem), e por isso o contrato `task.withdrawn.v1` não muda.

**E10. Tipo do Início na resposta da API.**

- Opções: (a) `kind` nulo no Início sem gatilho; (b) o valor `none`.
- Escolhida: (b), em `RunStart.kind` (`apps/backend/run/openapi/openapi.yaml`).
- Por quê: é a palavra que o contrato `run.start-requested.v1` já usa, e um enum nulo obrigaria a tela a tratar dois casos.

**E11. Execução sem o fato do Início.**

- Opções: (a) gravar também o Início implícito; (b) deixar a ausência do fato dizer que o Início é implícito.
- Escolhida: (b).
- Por quê: gravar mudaria a projeção e o histórico das execuções abertas antes.

## 4. Estado de cada issue

| Issue | Estado                                                                                                                                        |
| ----- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| #198  | código e testes escritos em todas as camadas da execução; o histórico `start-points` está nas duas listas de replay e falta gravá-lo          |
| #199  | produção e testes do núcleo, da persistência e do worker escritos; falta o teste da rota de leitura na API e gravar o histórico `start-timer` |
| #200  | produção e testes escritos                                                                                                                    |
| #201  | produção e testes escritos                                                                                                                    |
| #162  | código e testes escritos, com o cenário de equivalência; falta gravar o histórico `event-gateway`                                             |
| #167  | código e testes escritos, com o cenário de equivalência; falta gravar o histórico `call-inputs`                                               |

## 5. O que não foi testado nem compilado

Nada foi compilado, testado nem formatado: o pedido proíbe `gradle`, `nx`, `pnpm`, build e teste. A cobertura não foi medida.
