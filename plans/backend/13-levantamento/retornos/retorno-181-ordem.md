# Retorno: uma regra só para a entrega do sinal (issue #181)

Worktree ``, sem commit. **Nada foi compilado nem testado**: só rodei o `biome format --write` nos dois ADRs. Falta o `spotlessApply`.

## O que mudou no comportamento

- O sinal vindo de outra execução ou de fora passa pelo mesmo `RunSignalEvents.deliver` (`RunSignalEvents.java:87`) do sinal lançado na própria execução, com todas as fichas da execução.
- O worker faz uma chamada e grava uma projeção por sinal recebido (`InterpreterWorkflow.java:1327`). Antes era uma por ativação.
- Sem ninguém à escuta, a recusa é `NOT_ACTIONABLE`; com a execução encerrada, `NOT_RUNNING`.
- Efeito colateral: se a entrega cair no limite de passos automáticos (`ENDLESS_LOOP`, `RunSettle.conclude`), o sinal inteiro é recusado para a execução. Antes, só a ativação que caísse no laço era recusada. A recusa continua sem log, como antes.

## Assinatura da entrada nova

É um método do `Interpreter`, e **não** um registro de `RunEvent` (decisão 1):

```java
// Interpreter.java:117
public InterpreterResult receive(RunLevel plan, RunState state, RunSignal signal)
```

No worker, a fachada é `RunInterpreter.receive` (`RunInterpreter.java:49`). O `RunEvent.SignalReceived` continua como estava.

## Arquivos

`packages/process-graph`

- `src/main/.../domain/model/Interpreter.java`: `receive`.
- `src/main/.../domain/model/RunSignalEvents.java`: `receivedByRun`; Javadoc do `deliver`.
- `src/main/.../domain/model/RunEvent.java`: só Javadoc.
- `src/testFixtures/.../domain/model/RunDriver.java`: `receive(RunSignal)` e `refuse(RunSignal)`.
- `src/testFixtures/.../domain/model/SignalDeliveries.java`: **novo**, compara as duas origens no mesmo desenho.
- `src/test/.../domain/model/InterpreterSignalEventsTest.java` e `src/test/.../conformance/SignalCases.java`.
- `README.md`.

`apps/backend/run/worker`

- `src/main/.../adapters/in/engine/InterpreterWorkflow.java` e `RunInterpreter.java`.
- `src/main/.../adapters/in/engine/SignalTargets.java`: **removido**, na lixeira. Não havia teste próprio.
- `src/test/.../adapters/in/engine/InterpreterWorkflowSignalEventsTest.java`.
- `README.md`: seção "Sinal difundido".

`docs/adr`

- `0057`: a regra única como decisão; a entrega por ativação, da mais interna para a mais externa, nas alternativas recusadas.
- `0040`: linhas 25 e 26 da tabela, com `run.signal-thrown.v1` e `run.signal-publication-requested.v1`.

## Decisões

1. **Forma da entrada nova.**
   - Opções: (a) registro em `RunEvent` com `step` nulo; (b) registro em `RunEvent` com uma subinterface selada para os que têm etapa; (c) método no `Interpreter`, ao lado de `start` e `resume`.
   - Escolhida: (c). O pedido falava em "evento"; li "escolha o nome e o lugar" como abertura para isso.
   - Por quê: o Javadoc de `RunEvent` o define como o que avança "a partir de uma etapa parada", e todo registro exige `step`. Com (a), `apply` teria um caso inalcançável no `switch`, e `Simulation.java:121` (`samples.get(answer.step())`), que não posso editar, passaria a poder receber nulo. (b) mexe em todos os registros sem ganho de comportamento.
   - Custo: se a simulação vier a aceitar o sinal para a execução inteira, a lista de respostas dela (`List<RunEvent>`) não o comporta como está.
2. **Fichas passadas ao `deliver`.**
   - Opções: filtrar antes as que escutam; passar todas.
   - Escolhida: todas, a mesma chamada de `RunFlow.nextArrival`. O `deliver` já filtra, e um filtro antes seria uma segunda regra.
3. **Causa da projeção.**
   - Opções: manter `<runId>/signal-received-<n>`; usar o `deliveryId`.
   - Escolhida: manter, porque o pedido mandava deixar a projeção como está. O `n` agora conta sinais aceitos, e não ativações.
4. **Comparação das origens nos testes.**
   - Opções: repetir as asserções em cada teste; um montador comum em `testFixtures`.
   - Escolhida: o montador, usado pelo teste do núcleo e pelos casos de conformidade.
5. **"De → para" do `run.signal-thrown.v1` no ADR 0040.**
   - Opções: `run` → `run`, como no README de contratos; `run` → worker.
   - Escolhida: `run` → worker, no padrão das outras linhas internas da tabela e da descrição do esquema.

## Testes

Novos no núcleo (`InterpreterSignalEventsTest`, linhas 198 a 265):

- `theOuterBoundaryWinsOverTheInnerWaitWhateverTheOrigin`
- `theInnerNonInterruptingBoundaryCatchesBeforeTheOuterOneInterrupts`
- `theWaitsOfParallelPathsAllReceiveWhateverTheOrigin`
- `theWaitThatTheDeliveryOpensDoesNotTakeTheSameSignal`
- `theSignalFromOutsideCarriesItsValuesToEveryCapture`
- `theSignalFromOutsideNobodyListensToChangesNothing`
- `aFinishedRunRefusesTheSignalFromOutside`

Conformidade (`SignalCases`): quatro casos novos, um em cada requisito `10:10-007`, `10:10-009`, `10:10-220` e `10:10-222`.

Worker (`InterpreterWorkflowSignalEventsTest`):

- `theOuterBoundaryWinsOverTheInnerWaitOnABroadcastSignal` (linha 102)
- `oneBroadcastSignalResolvesEveryWaitInTheSameStep` (linha 124)

Ajustado: só `anEarlierSemanticsNeitherThrowsNorListens`, que ganhou a recusa da entrada nova. Nenhum teste existente dependia da ordem antiga: os do worker que difundem sinal têm uma ativação só à escuta.

## Históricos gravados

- Só o `signal-broadcast.json` contém `signalBroadcast` (busca em `histories/*.json`).
- Pela leitura do código, ele não deve mudar: o `d-0` não tem ouvinte e não gera comando; o `d-1` tem uma ativação só, com a mesma causa e os mesmos efeitos. O replay deve passar com o arquivo atual. Isso não foi rodado.
- A gravação em `theInterruptingBoundaryCatchesTheBroadcastSignal` está como estava.
- O marcador `bpmn-signals` não existe em `origin/main` (referência local, sem `git fetch`), então não criei marcador novo.

## Quem publica e quem consome (ADR 0040)

- `run.signal-thrown.v1`: fato em `RunFact.java:232`, corpo em `EventBodies.java:219`, item de outbox em `OutboxItem.java`; destino `run` em `infra/terraform/envs/local/data/main.tf:253`; consumido por `SignalThrownRoute.java`, que exclui a execução que lançou e usa o `eventId` como entrega.
- `run.signal-publication-requested.v1`: tipo em `InboundPayload.java:100`, corpo em `InboundMessage.java`; destino `run` em `main.tf:254`; consumido por `SignalPublicationRequestedRoute.java`, sem execução a excluir, com `integrationId:senderKey` como entrega.

## Pontos para quem orquestra

1. **A simulação ainda pode divergir da execução.** O `signal-received` da simulação (`SimulationReader.java:81`) entrega a uma etapa escolhida. Num subprocesso com borda de fora que interrompe, responder pela espera de dentro a faz seguir, o que a execução não faz mais. A entrada do relatório de decisões diz que a simulação provaria a mesma coisa, e isso ainda não vale para o sinal vindo de fora. Corrigir pede mudança em `apps/backend/process`, fora da minha lista.
2. A frase do ADR 0040 sobre o nome do comando do sinal externo ("fica para a implementação") segue desatualizada; já estava registrada como achado.

## O que não foi conferido

- Compilação, testes, cobertura, Spotless e replay.
- A formatação dos dois READMEs pelo Biome (o pedido liberava só os ADRs).
- Entrega de ponta a ponta no Floci.
- O texto da especificação só foi consultado por busca de termos. Não achei nele regra de ordem entre capturas do mesmo sinal, mas não li as seções 10.4 e 13.4 inteiras. A ordem documentada é a da decisão já registrada.
