# Retorno do qa: os casos do laço que ficaram sem teste (#276, passo 1.4.5)

**Não compilado, não formatado e não executado.** Gradle cabe a quem orquestra:

```bash
cd .claude/worktrees/GH-276
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:test'
```

Backup dos testes anteriores (não rastreados): `/tmp/claude-backups/20261230_050816/`.

## Um teste nasce vermelho: possível defeito no código

`ToolLoopWaitingTest.runsNoPartWhenTheInterruptionIsAlreadyDueAsTheTurnStarts`

- **Falha esperada**: `bench.part.calls` vem com `[{id=a}]` em vez de vazia. O fim continua `GATE` e nada é liquidado.
- **Causa, lida no fonte e não executada**: `UniOrCombination.subscribe` (mutiny 3.3.0) assina **todos** os participantes antes de resolver qualquer um. Com `interrupted()` já respondido, `answerEvents` (`LoopRun.send`) ainda é assinado; com adaptador síncrono (o determinístico sem pausa), a ferramenta de parte roda antes de o laço terminar em `GATE`. Com adaptador assíncrono, o pedido vai ao fornecedor e é cancelado em seguida, e a reserva fica contada.
- **Fonte do esperado**: `TurnGate.interrupted` e "interrompida: cancela a assinatura, `GATE`" (`backend-276-ferramentas.md`, passo 2). O contrato **não diz literalmente** que uma interrupção já vencida impede a volta: quem orquestra decide se é defeito ou se o teste sai.
- **Correção sugerida ao backend**: só assinar `answerEvents` depois de `interrupted()` não ter respondido na assinatura.
- **Alcance**: um `interrupted()` real que consulta o banco responde depois da assinatura, e não no mesmo instante.

## Testes novos e a sabotagem de cada um

Caminhos a partir de `packages/inference/src/main/java/dev/processplatform/inference/`. Uma sabotagem por vez.

| #   | Teste                                                                                 | Arquivo                           | Antes → depois                                                                                                           |
| --- | ------------------------------------------------------------------------------------- | --------------------------------- | ------------------------------------------------------------------------------------------------------------------------ |
| 1   | `TurnInferenceByProviderTest.cutsAtTheTimeoutOfTheWholeTurnAStreamThatNeverGoesQuiet` | `TurnInferenceByProvider.java`    | `.select().first(request.timeout())` → `.ifNoItem().after(request.timeout()).recoverWithCompletion()`                    |
| 2   | `ToolLoopWaitingTest.keepsTheEventsThatWaitForAToolSlowerThanTheTimeoutOfTheProvider` | `TurnInferenceByProvider.java`    | `.select().first(request.timeout())`<br>`.onOverflow().bufferUnconditionally();` → `.select().first(request.timeout());` |
| 3   | `ToolLoopWaitingTest.letsTheSettlementFinishWhenInterruptedDuringIt`                  | `LoopRun.java`, `send`            | trecho A abaixo                                                                                                          |
| 4   | `ToolLoopWaitingTest.letsTheReservationFinishBeforeObeyingTheInterruption`            | `LoopRun.java`, `nextTurn`        | trecho B abaixo                                                                                                          |
| 5   | `ToolLoopWaitingTest.waitsForAPartSlowerThanTheReadTimeout`                           | `LoopRun.java`, `run`             | `if (definition.kind() == ToolKind.READ) {` → `if (definition.kind() != null) {`                                         |
| 6   | `ToolLoopRefusalTest.refusesAsOutOfShapeThePartThatIsAlsoBeyondTheLimit`              | `LoopRun.java`, `answer`          | mover o bloco `if (beyondLimit) { ... }` para antes do `if (definition.input().mismatch(...`                             |
| 7   | `ToolLoopRefusalTest.countsTheRefusalsInARowAcrossTurns`                              | `LoopRun.java`, `send`            | `turns++;` → `turns++;`<br>`refusalsInARow = 0;`                                                                         |
| 8   | `ToolLoopRefusalTest.reportsThePartThatWentBeyondTheLimit`                            | `LoopRun.java`, `beyondLimit`     | apagar `calls.add(new CallRecord(definition.name(), CALL_LIMIT_REACHED));`                                               |
| 9   | `ToolLoopRefusalTest.reportsTheCallThatWasDeniedWithTheReasonOfTheService`            | `LoopRun.java`, `denied`          | apagar `calls.add(new CallRecord(call.name(), admission.reason()));`                                                     |
| 10  | `DeterministicTurnInferenceTest.matchesTheInputWithoutTellingUpperFromLowerCase`      | `InputPath.java`                  | `!lower(text).contains(lower(condition.getValue()))` → `!text.contains(condition.getValue())`                            |
| 11  | `DeterministicTurnInferenceTest.findsWhatWasReadWithoutTellingUpperFromLowerCase`     | `DeterministicTurnInference.java` | `lower(read).contains(lower(expected))` → `read.contains(expected)`                                                      |

Trecho A (liquidação dentro da corrida):

```java
    return Uni.combine().any()
        .of(List.of(interruption().flatMap(this::report),
            answerEvents(request, open).flatMap(
                stop -> stop == null ? close(number, open) : report(stop))));
```

Trecho B (reserva dentro da corrida; substitui o `return gate...` de `nextTurn`):

```java
    return Uni.combine().any()
        .of(List.of(interruption().flatMap(this::report),
            gate.admitTurn(request, number, inference.maxCostMicros(request))
                .flatMap(admission -> admission.isAdmitted()
                    ? send(request, number)
                    : report(denial(admission)))));
```

As sabotagens também não foram compiladas. Na 10, testes antigos com `when` também ficam vermelhos.

## Apoio (`LoopFakes`, comportamento padrão inalterado)

`FakeInference`: `stream` (transmissão própria), `cancelled` (latch) e `emitWithoutClosing`. `FakeGate`: `stopped`, para `interrupted()` que já responde na assinatura.

## Arquivos (em `packages/inference/src/test/java/dev/processplatform/inference/`)

`ToolLoopWaitingTest.java` (novo), `LoopFakes.java`, `TurnInferenceByProviderTest.java`, `ToolLoopRefusalTest.java`, `DeterministicTurnInferenceTest.java`.

## Decisões

| Questão                                                                          | Opções                                                                                 | Escolhida e porquê                                                                                             | Fonte                                        |
| -------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | -------------------------------------------- |
| Interrupção já vencida com adaptador síncrono                                    | fixar o que o código faz; exigir que nada rode                                         | **exigir que nada rode**, vermelho: parte entregue depois de o serviço mandar parar                            | pedido ("deixe-o vermelho"); `TurnGate.java` |
| Pedido enviado ao fornecedor com a interrupção já vencida (adaptador assíncrono) | afirmar que não é enviado; não afirmar                                                 | **não afirmar**: o contrato não diz                                                                            | `backend-276-ferramentas.md`, "Laço"         |
| `lastStatus` quando nenhuma volta terminou                                       | fixar `COMPLETED` (valor inicial); não testar                                          | **não testar**: nem o contrato nem o javadoc de `LoopReport` dizem o valor                                     | `LoopRun.java`, `LoopReport.java`            |
| Parte sem prazo                                                                  | sem teste; espera fixa de 500 ms contra prazo de leitura de 50 ms                      | **espera fixa**: é propriedade de ausência; a carga não reprova o código certo                                 | `LoopRun.run`                                |
| Prazo do roteador                                                                | relógio falso; prazo real de 1 s com transmissão a cada 20 ms ou latch no cancelamento | **prazo real**: o `select().first` não recebe relógio; o código certo só depende de o prazo vencer em até 10 s | `TurnInferenceByProvider.java`               |

No teste 2 há uma dependência de tempo: os três eventos são emitidos logo depois da assinatura e precisam caber no prazo de 1 s.

## Lacunas sem teste novo

- **`lastStatus` sem nenhum fim**: falta decidir o valor (hoje `COMPLETED` numa reserva negada ou em `PART_LIMIT`, o que o serviço pode ler como volta concluída).
- **Causa da quebra**: entrada 84, decorador no serviço, passo 1.6.
- **Adaptador que nunca termina, sem o roteador**: a parada por `interrupted()` já está em `DeterministicTurnInferenceTest.reproducesTheCancellationOfATurnThatDoesNotEnd`.
- **0 voltas em `LoopLimits`**: já está em `LoopValuesTest.refusesLimitsOutOfRange`; conferir o que sobrou antes da segunda execução é do serviço.
- **Observabilidade**: a lib não tem logger; prova-se no serviço.
