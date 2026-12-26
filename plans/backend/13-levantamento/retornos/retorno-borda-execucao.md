# Retorno: execução dos eventos de borda (#189, #190, #192 e #193)

**Situação: FINAL.** O código, os testes, os READMEs e os quatro ADRs estão escritos. **Nada foi compilado, testado nem formatado** (o pedido proíbe `gradle`, `nx`, `pnpm`, build e teste), e os quatro históricos ainda não existem. O que falta está na seção 9.

Base: `0bb4bdaa`. Última mudança de código: 25/12/2026, 20:37. Depois disso só este arquivo mudou.

**Para quem juntou o código antes das 20:37**: as últimas mudanças, das 20:33 às 20:37, foram o campo `anyCode` (D20) e o dublê `InMemoryRuns` (D28). O campo entra em construtores de três camadas, então a cópia parcial não compila. Os arquivos dessas mudanças estão marcados com `(*)` na seção 11.

Desvio do pedido: a primeira edição de `EffectView.java` (as visões das bordas) foi feita por script Python, e não por Edit ou Write, como o pedido manda. O diff ficou só nesse arquivo; as demais edições usam Edit e Write.

Atalhos usados nas citações:

- `W/` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`
- `G/` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/`
- `C/` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/`
- `P/` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/`

- `TW/`, `TC/`, `TP/` = os mesmos pacotes em `src/test/java`

Na seção 1 e em D1 a D19, as linhas são as da base, antes das minhas edições. De D20 em diante e da seção 4 em diante, as linhas são as do código como está agora na worktree.

## 1. O que já existia, requisito a requisito

| Fatia   | Requisito da minha camada                                                        | O que já existia                                                                                                                                                                                    | O que falta                                                                                          |
| ------- | -------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| B1      | A etapa que a borda retira sai como interrompida                                 | `W/InterpreterWorkflow.java:2527` (`closedSteps`), `:2563` (`closedView`) e `:2640` (`interrupts`), para erro, escalação, sinal, mensagem e exceção da pessoa                                       | o caso do tempo; e a etapa interrompida no passo que encerra a execução saía como decidida (`:2586`) |
| B1      | Atividade automática em curso recebe o cancelamento (E17)                        | só pela mensagem: `W/InterpreterWorkflow.java:1553` e `W/MessageExchange.java:168`                                                                                                                  | tempo, sinal, erro, escalação e pessoa                                                               |
| B1      | Execução filha segue `cancelPropagation` (E16)                                   | `W/InterpreterWorkflow.java:2446` (`withdrawnChildren`), para qualquer motivo de saída                                                                                                              | nada                                                                                                 |
| B1      | Incidente aberto na etapa é encerrado quando ela sai                             | `W/InterpreterWorkflow.java:2542`, com `Incidents.withdrawn`                                                                                                                                        | nada; faltava teste com borda de tempo                                                               |
| B1      | Tarefa retirada por `task.withdrawn.v1`                                          | `StepWithdrawn` já vira a retirada no `ProcessRun`                                                                                                                                                  | nada                                                                                                 |
| B2      | Relógio por ficha e borda, vencimento único                                      | só o prazo da própria etapa: `W/InterpreterWorkflow.java:940` (`nearestDue`) e `:974` (`expire`, com a borda sempre nula)                                                                           | tudo: armar, levar, desarmar, vencer                                                                 |
| B2      | Disparo por tempo na linha do tempo, no registro de mudanças e na caixa de saída | não existia; o núcleo já dá o efeito em `G/RunBoundaries.java` (`triggered`)                                                                                                                        | a visão, o fato, o esquema `run.boundary-triggered.v1`                                               |
| B2      | Migração leva os vencimentos (E28)                                               | `G/ResumeEntry.java` já tem `boundaryDues`; `C/RunMigrationAnalyzer.java:257` cria a entrada sem eles                                                                                               | gravar o vencimento na execução e preencher a entrada                                                |
| B4      | Captura de erro e de escalação na linha do tempo                                 | `W/InterpreterWorkflow.java:1973` e `:1991`; fatos em `P/EventBodies.java`                                                                                                                          | dizer que a borda pega qualquer um; a medida `BoundaryTriggered`                                     |
| B5      | Inscrição de sinal e de mensagem da borda, em toda atividade                     | `W/InterpreterWorkflow.java:2741` (`withSubscriptions`) e `W/MessageExchange.java:249` (`withListeners`), sobre `RunSubscriptions` e `RunMessageWaits`, que já varrem as bordas de cada ficha ativa | nada no código; faltava teste nas atividades novas                                                   |
| B5      | Sinal difundido e mensagem recebida pela borda                                   | `W/InterpreterWorkflow.java:1496` e `:1521`                                                                                                                                                         | cancelar a atividade em curso que o sinal retira; a medida `BoundaryTriggered`                       |
| B1 a B5 | Ativação com as bordas armadas na leitura                                        | não existia                                                                                                                                                                                         | a lista na execução, a persistência, a API                                                           |
| B1 a B5 | `task.dispatched.v1` só com o que a pessoa registra (E15)                        | o filtro é do núcleo (`G/RunOpenSteps.java`, `raisable`), e o worker só copia `RunOpenStep.exceptions`                                                                                              | nada no `run`                                                                                        |

## 2. Decisões

Formato: opções, escolhida, porquê, fonte.

**D1. De onde sai a medida `BoundaryTriggered` nos gatilhos que não são tempo.** Opções: (a) contar, na gravação do fato, a partir de `ErrorCaught`, `EscalationCaught`, `SignalCaught` e `MessageCaught`; (b) efeito novo do núcleo para cada gatilho. Escolhida: (a). Porquê: os quatro efeitos só nascem de borda (a espera da própria etapa vira `StepResolved`), então nada é contado duas vezes nem falta borda. Fonte: `G/RunErrors.java:151`, `G/RunEscalations.java:120`, `G/RunSignalEvents.java:170` e `:191`, `G/RunMessageEvents.java:110` e `:144`.

**D2. Onde guardar as bordas armadas.** Opções: (a) lista no nível da execução, com a ativação de cada uma; (b) campo de `Activation`. Escolhida: (a). Porquê: a borda sobrevive ao incidente, à espera da filha e à troca da ficha, e cobre o bloco desenhado por dentro, que não tem ativação. É o molde das chaves de correlação e das escutas. Fonte: `C/ProcessRun.java` (`correlationKeys`, `listening`).

**D3. Quando as mudanças valem.** Opções: (a) só com o marcador de versão; (b) o marcador e a semântica 5. Escolhida: (b). Porquê: a versão publicada numa semântica anterior continua como estava, que é a regra das outras fatias. Fonte: `W/InterpreterWorkflow.java:868` a `:913`.

**D4. Onde armar, levar e desarmar o relógio.** Opções: (a) em `adopt`; (b) em `viewsOf`, como o temporizador da etapa. Escolhida: (a). Porquê: `adopt` vê cada efeito uma vez e na hora; `viewsOf` só roda depois, quando o portão está fechado ou o resto do passo está estacionado no marco. Os instantes do disparo ficam guardados desde `adopt` até a projeção. Fonte: `W/InterpreterWorkflow.java:1691`, `:1796` e `:1812`.

**D5. Ordem de dois vencimentos no mesmo instante.** Opções: (a) a borda antes do prazo da própria etapa; (b) o prazo antes. Entre bordas, a ordem do estado do interpretador (etapa e desenho). Escolhida: (a). Porquê: o prazo tira a etapa e desarma as bordas dela, e a borda que não interrompe deixaria de disparar no instante em que venceu; ao contrário, a borda que não interrompe dispara e o prazo ainda vence em seguida. Fonte: `G/RunClocks.java` (`settle`) e `W/InterpreterWorkflow.java:940`.

**D6. A causa da projeção do disparo.** Opções: (a) `<execução>/expired-<ficha>`, a do prazo; (b) `<execução>/boundary-expired-<n>`, com um contador. Escolhida: (b). Porquê: a causa é a chave de idempotência da gravação, e duas bordas da mesma ficha repetiriam a (a). O contador também serve à borda que repete (B3). Fonte: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/ProjectRunEffects.java` (`context.key()`).

**D7. Quando a lista de bordas armadas vai à projeção.** Opções: (a) em cada passo; (b) só quando mudou desde a última projeção, no fim dos efeitos. Escolhida: (b). Porquê: a lista é o estado inteiro (como as escutas de mensagem), e repeti-la em cada passo aumentaria o histórico sem dizer nada novo. Fonte: `W/BoundaryClocks.java` (`withArmed`), no molde de `W/MessageExchange.java` (`withListeners`).

**D8. Como saber em que ficha a borda do "para cada" escuta.** Opções: (a) pedir ao núcleo a lista de escutas (`RunListening` é privado do pacote dele); (b) repetir a regra no worker a partir de dados públicos (`RunState.tokens()`, `collections()`, `boundaryTimers()` e `RunLevel.stepAt(ref).boundaries()`). Escolhida: (b). Porquê: o núcleo está fora da minha lista de arquivos. Sugestão para depois: o núcleo expor a lista, para a regra "a ficha do item aberto mais antigo" ficar num lugar só. Fonte: `W/BoundaryClocks.java` (`armedIn`).

**D9. A etapa que a borda interrompe no passo que encerra a execução.** Opções: (a) manter como estava (saía como decidida); (b) sair como retirada por interrupção. Escolhida: (b). Porquê: o critério de #189 pede "interrompida" em toda atividade, e o passo final não é exceção. Muda só a entrada da projeção; os comandos do workflow são os mesmos, então os históricos gravados continuam reproduzindo. Fonte: `W/InterpreterWorkflow.java` (`closedByTheEnd`).

**D10. O fato da atividade cancelada.** Opções: (a) fato novo por gatilho; (b) o `run.activity-cancelled.v1` que já existia, com a borda e o gatilho, e a mensagem passando a opcional. Escolhida: (b). Porquê: o que se conta é o mesmo ("o efeito pode ter ocorrido"), e o painel já trata o tipo. O caminho da mensagem ficou fora do marcador novo, porque já existia e o histórico `messages.json` o reproduz. Fonte: `W/MessageExchange.java` (`cancelled`) e `W/InterruptedActivities.java`.

**D11. A falha da própria atividade não é "cancelada".** Opções: (a) avisar também quando o erro da atividade aciona a borda dela; (b) não avisar. Escolhida: (b). Porquê: a atividade terminou (com falha) e não há o que cancelar; a linha diria que o efeito pode ter ocorrido por causa da borda, o que é falso. Fonte: `W/RunActivityCalls.java` (`isInCourse`).

**D12. A exceção que uma pessoa registra.** Opções: (a) contar em `BoundaryTriggered`; (b) não contar, e usar o gatilho `person` só no cancelamento da atividade em curso. Escolhida: (b). Porquê: o critério da medida fala dos gatilhos do evento, e a exceção registrada por pessoa já tem fato próprio. Fonte: `W/Interruption.java` e `P/BoundaryMeasures.java`.

**D13. A borda sem tempo calculado.** Opções: (a) incidente; (b) linha `WARN` com a etapa e a borda, sem o motivo. Escolhida: (b). Porquê: o núcleo decidiu que a atividade segue; o motivo pode citar a expressão e valores do processo, que não vão para log. Fonte: `W/BoundaryClocks.java` (`warnNotEvaluated`).

**D14. A migração e a borda cujo tempo falhou.** Fato, e não escolha: na entrada da migração, a borda sem vencimento é a que já disparou ou a que nunca foi calculada, e as duas chegam iguais; nenhuma arma depois. Separar as duas pediria um estado novo no núcleo (`G/ResumeEntry.java`, `BoundaryDue`). Fonte: `C/MigrationBoundaryDues.java` e `G/RunClocks.java` (`armResumed`).

**D15. Onde a leitura mostra as bordas armadas.** Opções: (a) uma lista só na execução; (b) em `activations[].boundaries`, e as do bloco desenhado por dentro, que não tem ativação, em `blockBoundaries`. Escolhida: (b). Porquê: o pedido diz "a ativação traz as bordas armadas", e a tela mostra a borda junto da etapa; a do bloco ficaria sem lugar. No "para cada", as bordas aparecem só na ativação do item aberto mais antigo. Fonte: `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java`.

**D16. O corpo do fato do disparo.** Opções: (a) `boundary`/`boundaryName`; (b) `exception`/`exceptionName`, como os outros fatos de borda. Escolhida: (b), com `dueAt` e `firedAt` e sem `armedAt`. Porquê: o consumidor lê a mesma chave em qualquer captura; `armedAt` só serve à medida do atraso. Fonte: `P/BoundaryBodies.java` e `packages/contracts/schemas/run.boundary-triggered.v1.json`.

**D17. Esquema sem consumidor.** Opções: (a) fato só na linha do tempo; (b) esquema publicado sem fila que o receba. Escolhida: (b). Porquê: o pedido manda, e o `card.created.v1` é precedente. O `trigger` do esquema só aceita `timer`, que é o único que sai nesse fato. Fonte: `packages/contracts/README.md`.

**D18. Classes próprias.** `BoundaryBodies`, `BoundaryMeasures`, `BoundaryEntries`, `BoundaryTranslation` e `MigrationBoundaryDues` existem porque as classes vizinhas estão no teto de casos do `switch` (30) ou de dependências (20).

**D19. Testes que já existiam e mudaram.** `DynamoRunsMetricTest` separa as linhas por medida, porque uma captura agora sai com duas (a do fato e `BoundaryTriggered`). `InterpreterWorkflowErrorsTest` e `InterpreterWorkflowMessagesTest` comparam a lista inteira de efeitos, e a projeção ganhou `BoundariesArmed` no fim e a borda no cancelamento. `EngineActivitiesTest`, `EventBodiesTest` e `ProcessRunMessagesTest` só acompanham os componentes novos de `ActivityCancelled`.

**D20. A captura por qualquer código.** Opções: (a) deixar o fato só com o código de quem foi lançado; (b) o painel descobrir pelo desenho; (c) um campo `anyCode` em `run.error-caught.v1` e em `run.escalation-caught.v1`. Escolhida: (c). Porquê: o critério da #192 pede que a linha do tempo diga se a borda pegou pelo código ou por aceitar qualquer um; (a) não diz, e (b) obrigaria a tela a ler a versão publicada para escrever uma frase. O valor sai do desenho, no worker (`W/CaughtCode.java`), porque o efeito do núcleo (`G/RunEffect.java:102` e `:143`) traz só o código lançado, e `packages/process-graph` está fora da minha lista. Na mesma borda, o código específico vale antes do genérico (`G/RunHandlers.java`, `at`).

**D21. A pausa.** Opções: (a) o relógio para na pausa; (b) ele corre, e o que abre fica no portão. Escolhida: (b), a E09 e o ADR 0043. Consequências: o fato do disparo só é gravado na retomada, com `firedAt` igual ao instante real; e a atividade que a pausa segurou no portão já começou para o motor, então o relógio da borda dela corre antes de a tarefa aparecer para a pessoa. Prova: `InterpreterWorkflowBoundaryTimersTest#theClockRunsInThePauseAndWhatItOpensWaitsAtTheGate`.

**D22. Um temporizador por borda ou uma espera só.** Opções: (a) um `Workflow.newTimer` por borda; (b) a espera que já existia, até o vencimento mais próximo entre bordas e etapas. Escolhida: (b). Porquê: (a) poria um comando novo no histórico por borda armada e um cancelamento por borda desarmada; (b) mantém os históricos gravados sem alteração e um só lugar para a ordem do empate. Fonte: `W/InterpreterWorkflow.java:969` (`awaitWork`). O texto que o retorno do núcleo sugeriu para o ADR ("um temporizador por borda armada no histórico") não vale para esta escolha.

**D23. Quatro históricos, e o que cada um conta.** `boundaries`: sinal que interrompe e cancela a atividade em curso; `boundary-timers`: relógios do "para cada", com troca de ficha, disparo sem interromper e disparo que interrompe; `boundary-errors`: escalação que não interrompe seguida do erro que cancela a atividade, no mesmo subprocesso; `boundary-messages`: borda de mensagem aberta que dispara mais de uma vez. Opções: um cenário por gatilho em cada arquivo, ou cenários que juntem dois caminhos. Escolhida: juntar onde a issue junta (erro e escalação são da #192). Porquê: cada arquivo prova mais comandos do histórico sem criar um quinto.

**D24. Espera real de 2 s num teste.** `InterpreterWorkflowBoundaryTimersTest#theClockCancelsTheActivityInCourseAndSaysTheEffectMayHaveHappened` usa uma borda de `PT2S` de verdade. Opções: (a) pular o tempo do servidor de teste; (b) dois segundos reais. Escolhida: (b). Porquê: a atividade em curso trava o avanço do relógio do servidor de teste do Temporal, e (a) deixaria o teste parado.

**D25. O que a equivalência compara.** Além da ordem dos efeitos, `SimulationEquivalenceTest#assertEquivalentBoundaries` compara os relógios armados depois de cada resposta. Opções: só os efeitos, ou os efeitos e os relógios. Escolhida: a segunda, porque um relógio a mais ou a menos só apareceria no disparo seguinte. Ficou de fora o subprocesso que chama outra versão: na simulação ele é desenhado por dentro, e no workflow é execução filha; esse caso está em `InterpreterWorkflowChildrenTest#theClockOfTheBoundaryTakesTheChildStepOutAndCancelsTheChild`.

**D26. Auxiliar de teste `Projected`.** Opções: repetir em cada classe os métodos que procuram um efeito na projeção, ou um auxiliar do pacote. Escolhida: o auxiliar, só para as classes novas. As antigas têm cópia própria desses métodos, e não as mexi.

**D27. Onde escrever nos ADRs 0029, 0041 e 0043.** Opções: mudar as frases da decisão ou acrescentar um adendo no fim. Escolhida: adendo datado (25/12/2026), como o que o ADR 0043 já tinha. No ADR 0049 entrou a frase pronta do retorno do núcleo, em "Escopo da primeira versão". O número do ADR novo dos eventos de borda não existe ainda: nenhum adendo o cita, e quem o criar acrescenta o link.

**D28. O dublê `InMemoryRuns`.** Ele copia a execução a cada gravação e perdia as bordas armadas; passou a levá-las. Não havia escolha: sem isso, o teste que grava e relê veria a lista vazia.

## 3. Folha de assinaturas (para manter as camadas coerentes)

| Tipo novo                                                            | Arquivo                                      | Componentes                                                                                                                                                                                                  |
| -------------------------------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `BoundaryRef`                                                        | `C/BoundaryRef.java`                         | `id, name, trigger`                                                                                                                                                                                          |
| `BoundaryFiring`                                                     | `C/BoundaryFiring.java`                      | `dueAt, armedAt, firedAt`; `delay()` conta do vencimento ou, com a data já passada ao armar, de `armedAt`                                                                                                    |
| `ArmedBoundary`                                                      | `C/ArmedBoundary.java`                       | `step, activation?, boundary (BoundaryRef), interrupting, dueAt?`                                                                                                                                            |
| `InterpreterEffect.BoundaryEffect` (sealed)                          | `C/InterpreterEffect.java:568-602`           | `BoundariesArmed(boundaries)`, `BoundaryTriggered(step, stepName, boundary, interrupting, firing, cancelledItems)` e `ActivityCancelled(activation, step, stepName, activityTitle, messageName?, boundary?)` |
| `InterpreterEffect.ErrorCaught` e `EscalationCaught`, `RunFact` idem | `C/InterpreterEffect.java`, `C/RunFact.java` | ganharam `anyCode` no fim                                                                                                                                                                                    |
| `RunFact.BoundaryTriggered`                                          | `C/RunFact.java`                             | o cabeçalho dos fatos e os mesmos campos do efeito                                                                                                                                                           |
| `EffectView.BoundaryView` (sealed)                                   | `W/EffectView.java`                          | `BoundariesArmed(boundaries)` e `BoundaryTriggered(...)`, com os instantes em texto                                                                                                                          |
| `BoundaryTranslation`                                                | `W/BoundaryTranslation.java`                 | visão para efeito do `run-core`                                                                                                                                                                              |
| `BoundaryClocks`                                                     | `W/BoundaryClocks.java`                      | relógios, vencimento mais próximo, bordas armadas a projetar, linhas                                                                                                                                         |
| `Interruption`                                                       | `W/Interruption.java`                        | a borda que tirou uma etapa no passo: `exception, exceptionName, trigger`                                                                                                                                    |
| `InterruptedActivities`                                              | `W/InterruptedActivities.java`               | cancela as atividades em curso que a borda tirou, com a linha e o efeito                                                                                                                                     |
| `CaughtCode`                                                         | `W/CaughtCode.java`                          | `isAny(plan, caught)`, para erro e para escalação                                                                                                                                                            |
| `MigrationBoundaryDues`                                              | `C/MigrationBoundaryDues.java`               | o vencimento de cada relógio na entrada de retomada                                                                                                                                                          |

## 4. Cada requisito das quatro issues

Os grupos são os da tabela final do `retorno-borda-nucleo.md`, para as duas camadas se lerem lado a lado. "Prova" é o teste escrito, e nenhum rodou ainda. A coluna do painel fica com o próximo agente.

### B1, #189 (27)

| Requisitos                                                                             | Feito na execução                                                                                                                                                    | Arquivo                                                                                                           | Prova                                                                                                                                                                                                                                                                                                                                                                                                            |
| -------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-603, 10:10-267, 11:11-106 (sem interromper)                                      | O disparo grava o fato e abre a etapa a mais; a atividade segue, e o relógio que ainda corre continua                                                                | `W/InterpreterWorkflow.java:999`, `W/BoundaryClocks.java:236`                                                     | `InterpreterWorkflowBoundaryTimersTest#eachBoundaryFiresAtItsInstantAndOnlyTheInterruptingOneEndsTheStep`                                                                                                                                                                                                                                                                                                        |
| 01:01-641, 01:01-642, 11:11-100 (caminho de exceção, durante a atividade)              | A borda escuta do começo ao fim da atividade; a lista armada vai à projeção quando muda e some quando a atividade termina                                            | `W/BoundaryClocks.java:139` e `:260`, `C/ProcessRun.java:1516`                                                    | `BoundaryClocksTest`, `ProcessRunBoundariesTest`                                                                                                                                                                                                                                                                                                                                                                 |
| 07:07-016, 10:10-265, 10:10-279, 11:11-112 (vínculo e várias bordas por atividade)     | A leitura traz cada borda na atividade em que está; o empate segue a ordem do desenho                                                                                | `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RunResponse.java:271`                    | `RunsResourceTest#showsTheArmedBoundariesInTheActivationAndTheOnesOfTheBlock`, `InterpreterWorkflowBoundaryTimersTest#onATieTheBoundariesFireInTheDrawingOrderAndBeforeTheDeadline`                                                                                                                                                                                                                              |
| 10:10-145, 10:10-322, 11:11-103 (interromper)                                          | Tira a etapa, o que está dentro, os itens do "para cada" e a filha (`cancelPropagation`), encerra o incidente aberto, retira a tarefa e cancela a atividade em curso | `W/InterpreterWorkflow.java:2527`, `:2608` e `:2646`, `W/InterruptedActivities.java:43`, `W/Interruption.java:25` | `InterpreterWorkflowBoundariesTest#theSignalOfTheBoundaryInterruptsEveryActivity` e `#theMessageOfTheBoundaryInterruptsEveryActivity`, `InterpreterWorkflowBoundaryTimersTest#theClockGoesOnWithTheIncidentOpenAndEndsIt` e `#theBlockShowsItsBoundaryWithoutAnActivationAndEndsWhatIsInside`, `InterpreterWorkflowChildrenTest#theClockOfTheBoundaryTakesTheChildStepOutAndCancelsTheChild`, `InterruptionTest` |
| 10:10-323, 11:11-101 (modo por gatilho)                                                | Nada próprio: o núcleo decide, e o fato leva `interrupting`. O erro não tem o campo, porque só interrompe                                                            | `P/BoundaryBodies.java`, `P/EventBodies.java`                                                                     | `EventBodiesTest`                                                                                                                                                                                                                                                                                                                                                                                                |
| 10:10-193, 10:10-266, 10:10-269, 10:10-324, 11:11-063, 11:11-102, 11:11-104, 11:11-105 | Nada na execução: prontos ou só de publicação                                                                                                                        |                                                                                                                   |                                                                                                                                                                                                                                                                                                                                                                                                                  |
| 10:10-190, 11:11-107, 11:11-109, 11:11-124                                             | Nada na execução: posição (painel), aviso de publicação e dado de dentro do bloco (núcleo)                                                                           |                                                                                                                   |                                                                                                                                                                                                                                                                                                                                                                                                                  |

### B2, #190 (13)

| Requisitos                                           | Feito na execução                                                                                                                                | Arquivo                                                                                                              | Prova                                                                                                                                                                                                                                                                                                                                         |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-208 a 212, 10:10-271 (tempo que interrompe)    | O vencimento é calculado uma vez, quando a atividade começa, e guardado por ficha e borda; o relógio vence no workflow, e a atividade sai        | `W/BoundaryClocks.java:88`, `:107`, `:193`, `W/InterpreterWorkflow.java:969` e `:999`                                | `InterpreterWorkflowBoundaryTimersTest`, `BoundaryClocksTest`                                                                                                                                                                                                                                                                                 |
| 01:01-213 a 218, 07:07-220 (tempo sem interromper)   | O mesmo relógio, que sai da lista quando dispara; a atividade e as outras bordas seguem                                                          | idem                                                                                                                 | `InterpreterWorkflowBoundaryTimersTest#eachBoundaryFiresAtItsInstantAndOnlyTheInterruptingOneEndsTheStep`                                                                                                                                                                                                                                     |
| Do objetivo: data, duração e expressão               | Data já passada vence na hora; a expressão que falha não arma, e a atividade segue (D13)                                                         | `W/BoundaryClocks.java:107` e `:166`                                                                                 | `#theDateAlreadyPastFiresAtOnceWithTheInstantOfTheDrawing`, `#theExpressionGivesTheTimeOfTheBoundary`, `#theTimeThatIsNotCalculatedLeavesTheActivityAndALineWithoutTheValue`                                                                                                                                                                  |
| Do objetivo: "para cada"                             | `BoundaryTimerCarried` passa o relógio ao item seguinte sem mudar o vencimento; o fato diz quantos itens abertos saíram                          | `W/BoundaryClocks.java:119`                                                                                          | `#theClocksOfTheForEachFollowTheOldestItemAndCancelTheOnesThatAreLeft`                                                                                                                                                                                                                                                                        |
| Do objetivo: reatribuir, pausar e migrar             | O mesmo instante continua nos três (D21 na pausa)                                                                                                | `W/BoundaryClocks.java`, `C/MigrationBoundaryDues.java`, `C/RunMigrationAnalyzer.java:264`, `P/BoundaryEntries.java` | `#theReassignedTaskKeepsTheInstantOfItsBoundary`, `#theClockRunsInThePauseAndWhatItOpensWaitsAtTheGate`, `#theMigratedRunFiresAtTheInstantItAlreadyHadAndNotTwice`, `RunMigrationAnalyzerTest#theClockThatRunsKeepsItsInstantAndTheOneThatFiredHasNone`, `BoundariesPersistenceTest#theEntryOfTheMigratedRunKeepsTheDueInstantOfEachBoundary` |
| Do objetivo: a tarefa não oferece o que é do relógio | Nada no `run`: o filtro é do núcleo (`G/RunOpenSteps.java`, `raisable`), e o `task.dispatched.v1` copia a lista filtrada, sem mudança de esquema |                                                                                                                      | `InterpreterWorkflowBoundariesTest#theTaskOnlyOffersTheBoundaryThatAPersonRaises`                                                                                                                                                                                                                                                             |

### B4, #192 (31)

| Requisitos                                                                                        | Feito na execução                                                                                                                                           | Arquivo                                                                                                              | Prova                                                                                                                                             |
| ------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-219 a 223, 405 a 409, 586, 02:02-144 a 146, 10:10-242, 10:10-244, 10:10-273 (borda de erro) | A captura já existia. Novo: cancela a atividade em curso dentro do bloco, diz em `anyCode` se a borda aceita qualquer código e conta em `BoundaryTriggered` | `W/InterpreterWorkflow.java:2051`, `W/CaughtCode.java`, `W/InterruptedActivities.java:43`, `P/BoundaryMeasures.java` | `InterpreterWorkflowBoundariesTest#theEscalationLeavesTheActivityInCourseAndTheErrorCancelsIt`, `InterpreterWorkflowErrorsTest`, `CaughtCodeTest` |
| 01:01-410, 411 (dados do erro na saída da borda)                                                  | Nada novo; faltava a prova de que não saem em linha de log                                                                                                  |                                                                                                                      | `InterpreterWorkflowBoundariesTest#theDataOfTheErrorReachesTheBoundaryAndNoLine`                                                                  |
| 01:01-228 a 233, 02:02-155 a 157, 10:10-238, 10:10-239, 10:10-272 (borda de escalação)            | O mesmo do erro, nos dois modos; a que não interrompe deixa a atividade em curso                                                                            | `W/InterpreterWorkflow.java:2072`, `W/CaughtCode.java`                                                               | `#theEscalationLeavesTheActivityInCourseAndTheErrorCancelsIt`, `InterpreterWorkflowEscalationsTest`                                               |

### B5, #193 (27)

| Requisitos                                               | Feito na execução                                                                                                                                   | Arquivo                                                       | Prova                                                                                                                                                   |
| -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-193 a 203, 10:10-231, 10:10-270 (mensagem)         | A espera já era projetada para a borda de qualquer ficha ativa. Novo: a borda entra em `boundaries`, e o cancelamento diz qual borda e qual gatilho | `W/MessageExchange.java:169-179`, `W/BoundaryClocks.java:260` | `InterpreterWorkflowBoundariesTest#theMessageOfTheBoundaryInterruptsEveryActivity` e `#eachMessageOfTheOpenBoundaryStartsAPathAndTheLastOneEndsTheTask` |
| 01:01-250 a 260, 10:10-254, 10:10-255, 10:10-277 (sinal) | A inscrição já existia. Novo: o sinal que interrompe cancela a atividade em curso (antes só a mensagem cancelava)                                   | `W/InterruptedActivities.java:43`                             | `#theSignalOfTheBoundaryCancelsTheActivityInCourse` e `#theSignalOfTheBoundaryInterruptsEveryActivity`                                                  |

Os casos da suíte de conformidade de cada requisito são do núcleo (`BoundaryCases`), e não daqui. Do lado do workflow, a equivalência com a simulação tem dez testes novos em `SimulationEquivalenceTest`.

## 5. O que o painel e o BFF precisam saber

O BFF não muda: a rota já existe, e os campos novos passam por ela (não conferi o código da ponte `/panel-api`, só o que o `AGENTS.md` da raiz diz dela).

### Leitura da execução

`GET /v1/workspaces/{workspaceId}/runs/{runId}` e as outras respostas que trazem `RunResponse` ganham dois campos, no `apps/backend/run/openapi/openapi.yaml` (esquema novo `RunBoundary`). Nenhum dos dois é `required`, então as respostas simuladas do e2e continuam válidas sem eles.

```json
{
  "activations": [
    {
      "activationId": "token-1",
      "step": "n-buy",
      "boundaries": [
        {
          "step": "n-buy",
          "id": "n-late",
          "name": "Prazo esgotado",
          "trigger": "timer",
          "interrupting": true,
          "dueAt": "2026-12-26T12:00:00Z"
        },
        {
          "step": "n-buy",
          "id": "n-stop",
          "name": "Parada",
          "trigger": "signal",
          "interrupting": false,
          "dueAt": null
        }
      ]
    }
  ],
  "blockBoundaries": [
    {
      "step": "n-sub",
      "id": "n-fail",
      "name": "Falhou",
      "trigger": "error",
      "interrupting": true,
      "dueAt": null
    }
  ]
}
```

- `trigger`: `timer`, `message`, `signal`, `error` ou `escalation`. `dueAt` só tem valor na de tempo.
- `blockBoundaries`: as bordas do subprocesso desenhado por dentro, que não é etapa em curso e por isso não tem ativação. O `step` é o endereço do bloco.
- No "para cada", as bordas vêm só na ativação do item aberto mais antigo. A tela não deve ler a ausência nos outros itens como "sem borda".
- A borda de tempo sai da lista quando dispara. A de mensagem, a de sinal e a de escalação que não interrompem continuam nela.
- A borda de tempo só entra na lista com o relógio correndo (`W/BoundaryClocks.java:304-306`). A que não teve o tempo calculado (a expressão falhou) **não aparece**: a única pista é a linha WARN.
- As listas são vazias na execução encerrada, na de semântica anterior à 5 e na gravada antes desta entrega.

### Linha do tempo

A resposta não muda de forma (`TimelineEntryResponse`, com `type` e `body`). Muda o conteúdo:

| Fato                                            | O que muda                                                       | Corpo                                                                                                                              |
| ----------------------------------------------- | ---------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `run.boundary-triggered.v1`                     | **novo**, só no disparo por tempo                                | `runId, step, stepName, exception, exceptionName, trigger ("timer"), interrupting, dueAt, firedAt, cancelledItems`                 |
| `run.activity-cancelled.v1`                     | sai por qualquer borda que interrompe, e não só pela de mensagem | `runId, activationId, step, stepName, activityTitle, exception, exceptionName, trigger` e `messageName` **só** quando foi mensagem |
| `run.error-caught.v1`                           | campo novo                                                       | `anyCode`: a borda aceita qualquer código                                                                                          |
| `run.escalation-caught.v1`                      | campo novo                                                       | `anyCode`, junto de `interrupting`                                                                                                 |
| `run.signal-caught.v1`, `run.message-caught.v1` | nada                                                             | já levam o nome, a borda e `interrupting`, sem a carga                                                                             |

O registro antigo não tem `anyCode` nem, no cancelamento, `exception`, `exceptionName` e `trigger`: a tela precisa aceitar a ausência.

### O que quebra ou fica errado na tela até o painel mudar

1. **`apps/frontend/backoffice/src/shared/process/message-timeline-text.ts`, `activityCancelledText`**: sem `messageName`, o texto diz "cancelada por uma mensagem". Com a borda de tempo, de sinal, de erro ou de escalação isso é **falso**. Precisa ler `trigger` e `exceptionName`.
2. **`apps/frontend/backoffice/src/shared/process/timeline-text.ts:279-282`**: o tipo que ele não conhece aparece com o próprio nome. O disparo por tempo vai aparecer como `run.boundary-triggered.v1`. Precisa de texto.
3. **`apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-event-records.ts`**: não tem entrada para `run.boundary-triggered.v1`, e a etapa não ganha a marca do disparo.
4. **`apps/frontend/backoffice/src/shared/process/error-timeline-text.ts:38` e `event-timeline-text.ts:52`**: não leem `anyCode`. Falta dizer "por uma borda que aceita qualquer erro" (critério da #192, "com texto").
5. **Os outros pontos do tipo novo**: `src/shared/process/step-marks.ts` (a lista de marcas que termina em `activity-cancelled`, l. 93) e `src/app/(painel)/processos/viewer/run-step-records.tsx:77`.
6. **e2e**: `apps/frontend/backoffice-e2e/src/support/execution/message-delivery.ts:91-98` simula o `run.activity-cancelled.v1` sem `exception`, `exceptionName` e `trigger`.

### Contrato de mensagem

`packages/contracts/schemas/run.boundary-triggered.v1.json`, com três exemplos válidos, cinco inválidos e a linha no README. Nenhum serviço fora do `run` o consome. `task.dispatched.v1` e `task.opened.v1` não mudaram.

A rota do tipo fica em `infra/terraform/envs/local/data/main.tf`, em `message_destinations`, fora da minha lista. Sem consumidor, não precisa de linha agora. Quando o `integration` ou outro serviço quiser o fato, a linha é:

```hcl
"run.boundary-triggered.v1" = ["integration"]
```

## 6. Observabilidade

### Linhas de log (`run-worker`)

Aparecem no stdout do worker, no Loki por `{service_name="run-worker"}`. As seis levam `run` e `operação` (o `operationId`). Nenhuma leva valor de carga nem dado do processo.

| Nível | Linha                                                                                                                                            | Quando                                                                  | Prova                                                                                                                                                                                           |
| ----- | ------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| INFO  | `Tempo da borda já passado ao armar; ela dispara agora run etapa ativação borda previsto operação`                                               | a data já tinha passado quando a atividade começou                      | `BoundaryClocksTest#theDateAlreadyPastSaysSoWhenItArms`                                                                                                                                         |
| INFO  | `Tempo da borda venceu depois de a atividade sair; nada muda run etapa ativação borda operação`                                                  | corrida entre o vencimento e a conclusão                                | `BoundaryClocksTest#theClockThatWasDueWhenTheActivityLeftOnlyLeavesALine` e `#theRefusalOfAnActivityThatLeftIsTheExpectedEndOfARace`                                                            |
| WARN  | `Tempo da borda não calculado; ela não arma e a atividade segue run etapa borda operação`                                                        | a expressão falhou; sem o motivo, que poderia citar o dado              | `InterpreterWorkflowBoundaryTimersTest#theTimeThatIsNotCalculatedLeavesTheActivityAndALineWithoutTheValue`                                                                                      |
| WARN  | `Tempo da borda recusado pelo interpretador; ela não dispara run etapa ativação borda gatilho motivo operação`                                   | qualquer outra recusa                                                   | `BoundaryClocksTest#theOtherRefusalsSayTheReasonAndStopTheClock`                                                                                                                                |
| WARN  | `Atividade em curso cancelada pela borda; o efeito pode ter ocorrido run etapa ativação borda gatilho atividade operação`                        | tempo, sinal, erro, escalação ou pessoa cancelou a atividade automática | `InterpreterWorkflowBoundariesTest#theSignalOfTheBoundaryCancelsTheActivityInCourse`, `InterpreterWorkflowBoundaryTimersTest#theClockCancelsTheActivityInCourseAndSaysTheEffectMayHaveHappened` |
| WARN  | `Atividade em curso cancelada pela mensagem da borda; o efeito pode ter ocorrido run etapa ativação borda atividade mensagem messageId operação` | já existia; ganhou nada além do fato completo                           | `InterpreterWorkflowMessagesTest`                                                                                                                                                               |

O texto exato, com `chave={}`, está na tabela de logs do `apps/backend/run/worker/README.md`.

### Medidas (namespace `ProcessPlatform`)

| Medida              | Unidade | Propriedades                   | Onde nasce                                                                    | Prova                                                                                                                                                                             |
| ------------------- | ------- | ------------------------------ | ----------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BoundaryTriggered` | número  | `trigger` e `interrupting`     | `P/BoundaryMeasures.java`, depois de gravar o fato, uma por borda disparada   | `DynamoRunsMetricTest#countsEachBoundaryThatFiredOnceByItsTrigger` e `#countsNoBoundaryForWhatAnActivityThrows`                                                                   |
| `TimerFireDelay`    | ms      | `timerKind` igual a `boundary` | idem, só no disparo por tempo; a data já passada ao armar conta desde o armar | `DynamoRunsMetricTest#measuresHowLateTheClockOfTheBoundaryFired` e `#aDateAlreadyPastWhenItArmedIsNoDelay`, `ProcessRunBoundariesTest#theDelayCountsFromTheInstantTheClockMarked` |

A exceção que uma **pessoa** registra não conta em `BoundaryTriggered` (D12). Se o critério "cada borda disparada conta uma vez" (#190) incluir a pessoa, falta esse caso.

### Gráficos: não feitos (fora da minha lista)

O painel "Execução" (`infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json`) não mostra nada disso ainda. Texto pronto para acrescentar no fim de `panels` (os ids vão até 15, e a última linha termina em `y` 60). As consultas seguem o molde dos painéis 5 e 10, e **não foram executadas no Grafana**:

```json
[
  {
    "id": 16,
    "type": "timeseries",
    "title": "Bordas disparadas por gatilho",
    "description": "Cada borda de atividade que disparou, pelo gatilho dela. A que uma pessoa registra não entra.",
    "datasource": { "type": "loki", "uid": "loki" },
    "gridPos": { "x": 0, "y": 60, "w": 12, "h": 9 },
    "targets": [
      {
        "refId": "A",
        "expr": "sum by (gatilho) (count_over_time({service_name=\"run-worker\"} |= `CloudWatchMetrics` | regexp `\"Name\":\"(?P<medida>\\w+)\"` | medida=~`BoundaryTriggered` | json gatilho=\"trigger\" [$__auto]))",
        "datasource": { "type": "loki", "uid": "loki" },
        "queryType": "range",
        "legendFormat": "{{gatilho}}"
      }
    ],
    "fieldConfig": {
      "defaults": {
        "unit": "short",
        "decimals": 0,
        "custom": { "drawStyle": "bars", "fillOpacity": 60 }
      },
      "overrides": []
    }
  },
  {
    "id": 17,
    "type": "timeseries",
    "title": "Atraso do disparo por tempo",
    "description": "Do instante previsto até a borda disparar, o maior do intervalo. A data que já tinha passado quando a atividade começou não conta como atraso.",
    "datasource": { "type": "loki", "uid": "loki" },
    "gridPos": { "x": 12, "y": 60, "w": 12, "h": 9 },
    "targets": [
      {
        "refId": "A",
        "expr": "max by (tipo) (max_over_time({service_name=\"run-worker\"} |= `CloudWatchMetrics` | regexp `\"Name\":\"(?P<medida>\\w+)\"` | medida=~`TimerFireDelay` | json tipo=\"timerKind\", atraso=\"TimerFireDelay\" | unwrap atraso | __error__=`` [$__auto]))",
        "datasource": { "type": "loki", "uid": "loki" },
        "queryType": "range",
        "legendFormat": "{{tipo}}"
      }
    ],
    "fieldConfig": {
      "defaults": {
        "unit": "ms",
        "custom": { "drawStyle": "points", "showPoints": "always" }
      },
      "overrides": []
    }
  }
]
```

O teste do módulo (`infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`) confere cada painel por uma asserção; faltam as duas destes, no molde da de `MessageRetentionTime` (l. 268-273).

### Guia: não feito (fora da minha lista)

Duas linhas para a tabela "Medidas de negócio (EMF)" de `docs/guides/observabilidade-de-recurso-novo.md`, depois da linha das escalações (l. 112). As citações de linha de `EventMeasures.java` e de `MetricLines.java` que o guia já tem mudaram com a minha edição e precisam ser refeitas.

```md
| `BoundaryTriggered` | número | | `trigger` (`timer`, `message`, `signal`, `error` ou `escalation`) e `interrupting` | [BoundaryMeasures.java](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/BoundaryMeasures.java) (`metrics.count(MetricLines.BOUNDARY_TRIGGERED, ONE,`), depois de gravar o fato |
| `TimerFireDelay` | ms | | `timerKind` (hoje só `boundary`) | [BoundaryMeasures.java](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/BoundaryMeasures.java) (`metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY,`), só no disparo por tempo |
```

### Critérios de observabilidade das issues

"Escrito" quer dizer código e teste prontos, sem ter rodado.

| Issue | Critério                                                                                                                           | Situação                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| ----- | ---------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #189  | Captura na linha do tempo com o nome da borda e se interrompeu                                                                     | Escrito para tempo, sinal, mensagem e escalação. O erro não tem `interrupting`, porque só interrompe. **Falta o texto do painel** para o tempo                                                                                                                                                                                                                                                                                               |
| #189  | O que a borda retira aparece pelos fatos de retirada                                                                               | Escrito: `assertInterruptedOnce`, em `InterpreterWorkflowBoundariesTest`, e os testes do "para cada" e da filha                                                                                                                                                                                                                                                                                                                              |
| #189  | WARN da atividade em curso e o efeito possível na linha do tempo                                                                   | Escrito. **O texto do painel está errado** para tudo que não é mensagem (seção 5, item 1)                                                                                                                                                                                                                                                                                                                                                    |
| #189  | Gatilho recusado pelo interpretador com WARN e motivo                                                                              | Escrito para o tempo. Mensagem, sinal e decisão recusados seguem pelas linhas da parte 1, que não mudei. Erro e escalação não têm recusa                                                                                                                                                                                                                                                                                                     |
| #189  | `boundaries.json` nas duas listas de replay                                                                                        | **Pela metade**: os nomes estão nas listas, o arquivo não foi gravado                                                                                                                                                                                                                                                                                                                                                                        |
| #190  | `TimerFireDelay` uma vez por disparo, sem atraso falso                                                                             | Escrito                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| #190  | `BoundaryTriggered` uma vez por borda                                                                                              | Escrito, menos a que a pessoa registra (D12)                                                                                                                                                                                                                                                                                                                                                                                                 |
| #190  | INFO do vencimento tardio e da data já passada                                                                                     | Escrito                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| #190  | Borda na ativação com o vencimento, o mesmo depois de reatribuir, pausar e migrar                                                  | Escrito                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| #190  | Fato com borda, gatilho, se interrompeu, instante previsto e itens cancelados                                                      | Escrito. **Falta o texto do painel**                                                                                                                                                                                                                                                                                                                                                                                                         |
| #190  | `boundary-timers.json` nas duas listas; o painel do Grafana mostra atraso e contagem                                               | **Pela metade**: falta gravar o arquivo, e os dois gráficos não estão feitos                                                                                                                                                                                                                                                                                                                                                                 |
| #190  | Expressão que falha com comportamento decidido e linha sem o valor                                                                 | Escrito (D13)                                                                                                                                                                                                                                                                                                                                                                                                                                |
| #192  | A captura diz o código que casou ou que pega qualquer um                                                                           | O campo está escrito (`anyCode`). **Falta o texto do painel**                                                                                                                                                                                                                                                                                                                                                                                |
| #192  | Dados do erro fora das linhas de log                                                                                               | Escrito                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| #192  | `boundary-errors.json` nas duas listas                                                                                             | **Pela metade**: falta gravar                                                                                                                                                                                                                                                                                                                                                                                                                |
| #193  | Mensagem e sinal da borda contam em `MessageDeliveries` e `SignalBroadcastReach`; a borda de mensagem conta em `BoundaryTriggered` | A última parte está escrita (`DynamoRunsMetricTest`). As duas primeiras **só têm prova indireta**: as medidas contam por inscrição, que a etapa e a borda compartilham (`MessageListeningTest#theStepAndItsBoundaryShareOneSubscription`, `ProcessRunSignalEventsTest#theWaitAndTheBoundaryOfTheSameSignalShareOneSubscription`, com `MessageRoutesTest` e `SignalBroadcastRoutesTest`). Não há um teste que saia da borda e chegue à medida |
| #193  | Chegada com a atividade já concluída cai em `not_waiting` e "não escuta mais"                                                      | Mensagem: já provado por `InterpreterWorkflowMessagesTest#theMessageForAWaitThatAnEarlierStepClosedIsRejectedByTheWorkflow` (l. 441). Sinal: escrito em `InterpreterWorkflowBoundariesTest#theSignalOfTheBoundaryOfAFinishedActivityChangesNothing`                                                                                                                                                                                          |
| #193  | O fato mostra o nome da mensagem ou do sinal, sem a carga                                                                          | Já era assim                                                                                                                                                                                                                                                                                                                                                                                                                                 |
| #193  | `boundary-messages.json` nas duas listas                                                                                           | **Pela metade**: falta gravar                                                                                                                                                                                                                                                                                                                                                                                                                |

### Conferência do `activity-worker` (só leitura)

Ele honra o cancelamento, sem mudança:

- o batimento sai a cada metade do `heartbeatSeconds` do catálogo (`apps/backend/activity-worker/internal/core/lease.go:31` e `:55-70`), 5 s com os 10 s de hoje. O SDK Go 1.53.0 segura o envio até 80% do prazo do batimento (`getHeartbeatThrottleInterval`), então o pedido pode levar **até uns 8 s** para chegar;
- o cancelamento chega pelo `ctx` da atividade (`cmd/activity-worker/activities.go:68-69`), que vai até a chamada HTTP (`internal/httpcall/connector.go:95`). A chamada em voo é interrompida, e o outro lado pode já tê-la processado;
- **efeito para quem opera**: a chamada cortada volta como falha, e o `activity-worker` escreve a linha `activity_failed` depois da nossa (`cmd/activity-worker/activities.go:110` e `:113`: WARN quando o erro chega classificado, ERROR no resto; não conferi qual das duas sai com o `ctx` cancelado). Não é outra falha: é a mesma atividade cancelada. O workflow ignora essa resposta.

Não há teste de ponta a ponta dos dois workers juntos: os testes daqui usam um worker de atividades de mentira.

## 7. Como gravar os quatro históricos

Cada arquivo fica em `apps/backend/run/worker/src/test/resources/histories/<nome>.json`. Hoje a pasta tem 22 arquivos, e nenhum dos quatro. Quem grava é o próprio teste, por `WorkflowRig#recordHistory`, quando a variável `RECORD_HISTORIES` aponta para a pasta; sem ela, o teste roda e não grava.

| Arquivo                  | Issue | Teste que grava                                                                                             |
| ------------------------ | ----- | ----------------------------------------------------------------------------------------------------------- |
| `boundaries.json`        | #189  | `InterpreterWorkflowBoundariesTest#theSignalOfTheBoundaryCancelsTheActivityInCourse`                        |
| `boundary-timers.json`   | #190  | `InterpreterWorkflowBoundaryTimersTest#theClocksOfTheForEachFollowTheOldestItemAndCancelTheOnesThatAreLeft` |
| `boundary-errors.json`   | #192  | `InterpreterWorkflowBoundariesTest#theEscalationLeavesTheActivityInCourseAndTheErrorCancelsIt`              |
| `boundary-messages.json` | #193  | `InterpreterWorkflowBoundariesTest#eachMessageOfTheOpenBoundaryStartsAPathAndTheLastOneEndsTheTask`         |

Numa chamada só, a partir da raiz da worktree. Pela trava e pelo `heavy-run`, o comando inteiro vai dentro da aspa, com a variável, para ela chegar ao Gradle:

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" \
  ./gradlew --no-daemon :run-worker:test \
  --tests '*InterpreterWorkflowBoundariesTest.theSignalOfTheBoundaryCancelsTheActivityInCourse' \
  --tests '*InterpreterWorkflowBoundaryTimersTest.theClocksOfTheForEachFollowTheOldestItemAndCancelTheOnesThatAreLeft' \
  --tests '*InterpreterWorkflowBoundariesTest.theEscalationLeavesTheActivityInCourseAndTheErrorCancelsIt' \
  --tests '*InterpreterWorkflowBoundariesTest.eachMessageOfTheOpenBoundaryStartsAPathAndTheLastOneEndsTheTask'
```

- Grave **só estes quatro**. Com a variável ligada, a classe `InterpreterWorkflowErrorsTest` ou a `InterpreterWorkflowEscalationsTest` inteira regravaria `errors.json` e `escalations.json`, e os históricos antigos não podem mudar.
- Grave **por último**, com o núcleo dos ciclos (#191) já junto: um marcador ou comando novo depois da gravação obriga a gravar de novo.
- Rode uma segunda vez, sem a variável, com `RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`. Até o arquivo existir, os dois falham nestes quatro nomes, e isso é esperado.
- Se a tarefa de teste do Gradle vier do cache, nada é gravado: acrescente `--rerun-tasks` só nesse caso. Não conferi se a variável entra na chave do cache.
- Se `git status` mostrar qualquer um dos 22 históricos antigos alterado, é erro: desfaça.

**O que mudou em histórico gravado**: nenhum dos 22 foi tocado. Os marcadores novos (`bpmn-boundaries` e `bpmn-boundary-timers`) só são consultados com borda na semântica 5.

## 8. ADRs

### O que mudou em cada um (já escrito no arquivo)

| ADR    | Mudança                                                                                                                                                               |
| ------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `0029` | Adendo no fim, "Adendo (25/12/2026): bordas por tempo no histórico": uma espera só, os dois marcadores e os quatro históricos                                         |
| `0041` | Adendo no fim, "Adendo (25/12/2026): borda no \"para cada\"": relógio do bloco, interrupção, sem interromper e conclusão                                              |
| `0043` | Adendo no fim, "Adendo (25/12/2026): relógio da borda e atividade interrompida": relógio próprio e empate, contagem única, pausa, interrupção, fato e compatibilidade |
| `0049` | Duas frases em "Escopo da primeira versão", sobre o vencimento que a migração leva                                                                                    |

Os adendos dos ADRs 0029 e 0041 e o do 0043 **não citam o ADR novo dos eventos de borda**, que ainda não tem número: quem o criar acrescenta o link.

### Texto que não está no arquivo (fora da minha lista)

**ADR 0044**, adendo no fim. É o texto do retorno do núcleo, com o que conferi no `activity-worker`:

```md
## Adendo (25/12/2026): atividade interrompida por uma borda

A borda que interrompe pede o cancelamento da atividade em curso e segue sem esperar a resposta. O pedido chega pelo batimento, em até uns 8 segundos com o catálogo de hoje, e corta a chamada em voo. Ela pode já ter saído: a execução registra a atividade cancelada com o efeito possível (`run.activity-cancelled.v1`), e a chave de efeito continua sendo o que evita repetir a chamada. O `activity-worker` escreve `activity_failed` para a chamada cortada, e o workflow ignora essa resposta.
```

**ADR 0039**, em "Interpretador puro do grafo" (pedido do `retorno-borda-nucleo.md:374`, sem mudança minha):

```md
O vencimento de uma borda também é um acontecimento. O interpretador entrega o relógio armado, com a data ou a duração calculada, e não lê a hora: quem conta o tempo é o workflow.
```

**ADR 0057**, em "Linha do tempo" do erro e da escalação: acrescentar que a captura diz, em `anyCode`, se a borda aceita qualquer código.

```md
A captura (`run.error-caught.v1` e `run.escalation-caught.v1`) diz em `anyCode` se a borda aceita qualquer código, e não só o que chegou.
```

**ADR 0057, linha 43**: diz que a borda com definição não se aciona à mão. Se a E15 entrar no núcleo, é essa linha que muda.

**ADR novo dos eventos de borda**: o texto está no `retorno-borda-nucleo.md`. Um ponto precisa mudar nele: em "Custos e riscos", trocar "um temporizador por borda armada no histórico do workflow" por "a espera do workflow recomeça no vencimento mais próximo, e cada recomeço entra no histórico" (D22).

## 9. O que falta testar ou completar

Nada desta lista é opcional para dar a parte por concluída.

**Não feito:**

1. **Compilar.** Nenhum arquivo passou pelo compilador. Conferi assinaturas, número de argumentos dos construtores e imports por leitura e por script só de leitura. O maior risco está em `W/BoundaryClocks.java`, `W/InterpreterWorkflow.java` e nos testes novos do worker.
2. **Rodar os testes.** Nenhum dos 75 métodos novos rodou, nem os antigos que mudei.
3. **Formatar.** Falta o `spotlessApply` dos cinco projetos Java e o `pnpm format` dos Markdown (alinhei as tabelas à mão).
4. **Gravar os quatro históricos** (seção 7).
5. **Conferir o `openapi.yaml`**: escrevi à mão o que o Quarkus gera. Se o build o reescrever com outra ordem, vale a do build.
6. **Gráficos, asserções do Terraform e linhas do guia** (seção 6).
7. **Textos do painel** (seção 5, itens 1 a 4) e o e2e.
8. **ADR 0044 e 0057** (seção 8).
9. **Conferência no ambiente local** com os dois workers: disparo por tempo, cancelamento de uma chamada HTTP real e a migração com o relógio correndo.

**Feito pela metade ou com prova fraca:**

10. **#193, contagem pela borda**: a prova é indireta (tabela da seção 6). O teste que falta: em `MessageRoutesTest`, uma execução com a inscrição vinda só da borda, conferindo `received` igual a 1; e o equivalente em `SignalBroadcastRoutesTest`.
11. **`BoundaryTriggered` da pessoa**: não conta (D12). Decidir se o critério da #190 a inclui.
12. **Filha e pausa juntas**: há teste da borda de tempo sobre a filha e da borda na pausa, mas não dos dois ao mesmo tempo.
13. **`InMemoryRuns`** perdia as bordas a cada gravação até 20:37 (D28). `EngineActivitiesTest` usa esse dublê; nenhum teste meu o faz gravar e reler as bordas.

14. **Subprocesso que chama outra versão**: a borda dele fica fora da equivalência com a simulação; quem a prova é o `InterpreterWorkflowChildrenTest`.
15. **Cobertura e Sonar**: a cobertura não foi medida. `InterpreterWorkflow` já está perto do limite de dependências da regra S6539, e não conferi se `CaughtCode`, `BoundaryClocks` e `InterruptedActivities` a fazem passar dele.

**Divergência a decidir, no núcleo: a E15.** O pedido diz que a pessoa também registra a borda de erro e a de escalação com definição, na semântica 5. No commit base isso **não está no código**: `G/RunStep.java:613-617` (`thrownOnly`) inclui a escalação e o erro com `definitionId`; `G/RunBoundaries.java:27-29` recusa com `THROWN_ONLY`; e `G/RunOpenSteps.java:92-102` (`raisable`) esconde as duas da tarefa. O worker só copia a lista, então a execução não precisa mudar quando o núcleo mudar. Meu teste `theTaskOnlyOffersTheBoundaryThatAPersonRaises` usa só a exceção sem definição, que vale nos dois casos: com a E15 no núcleo, falta acrescentar a ele a borda de erro com definição.

**Bloqueios**: nenhum. Nenhuma biblioteca nova.

**Para a B3 (ciclos, #191)**: nada aqui a impede. O relógio é um por ficha e borda, e o contador da causa (`<execução>/boundary-expired-<n>`) já aceita a mesma borda disparar mais de uma vez. O que ela muda: `BoundaryClocks#nearestIn` só vê os relógios de `state.boundaryTimers()`; a borda que rearma precisa continuar nessa lista e trazer um `BoundaryTimerArmed` novo.

## 10. Testes a rodar, em ordem

Um projeto por vez. Do que não depende de nada para o que depende de tudo:

| Ordem | Projeto                                   | Classes                                                                                                                                                                                                                                                                      |
| ----- | ----------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1     | `:outbox`                                 | `ContractSchemasTest` (lê o esquema e os exemplos novos)                                                                                                                                                                                                                     |
| 2     | `contracts` (Vitest)                      | a suíte, que confere os exemplos válidos e inválidos                                                                                                                                                                                                                         |
| 3     | `:run-core`                               | `ProcessRunBoundariesTest`, `ProcessRunErrorsTest`, `ProcessRunEscalationsTest`, `ProcessRunMessagesTest`, `RunMigrationAnalyzerTest`; depois a suíte, porque `ProcessRun` ganhou um componente                                                                              |
| 4     | `:run-persistence`                        | `BoundariesPersistenceTest`, `EventBodiesTest`, `DynamoRunsMetricTest`, `RunItemTest`, `ChildItemsTest`, `IncidentItemsTest`                                                                                                                                                 |
| 5     | `:run`                                    | `RunsResourceTest` e o que confere o OpenAPI                                                                                                                                                                                                                                 |
| 6     | `:run-consumer`                           | a suíte: não mudei nada nele, mas ele compila contra o `run-core`                                                                                                                                                                                                            |
| 7     | `:run-worker`, sem o servidor do Temporal | `CaughtCodeTest`, `InterruptionTest`, `BoundaryTranslationTest`, `EngineActivitiesTest`                                                                                                                                                                                      |
| 8     | `:run-worker`, com o servidor de teste    | `BoundaryClocksTest`, `InterpreterWorkflowBoundaryTimersTest`, `InterpreterWorkflowBoundariesTest`, `InterpreterWorkflowMessagesTest`, `InterpreterWorkflowErrorsTest`, `InterpreterWorkflowEscalationsTest`, `InterpreterWorkflowChildrenTest`, `SimulationEquivalenceTest` |
| 9     | `:run-worker`                             | gravar os quatro históricos (seção 7)                                                                                                                                                                                                                                        |
| 10    | `:run-worker`                             | `RecordedHistoriesReplayTest`, `WorkflowTracingReplayTest` e a suíte                                                                                                                                                                                                         |

`InterpreterWorkflowBoundaryTimersTest#theClockCancelsTheActivityInCourseAndSaysTheEffectMayHaveHappened` espera 2 s de verdade (D24).

## 11. Arquivos por projeto

67 entradas no `git status --short` fora este retorno, nada com commit. `(*)` marca o que mudou entre 20:33 e 20:37.

**`run-core`** (`apps/backend/run/core`)

- Novos, código: `ArmedBoundary`, `BoundaryFiring`, `BoundaryRef`, `MigrationBoundaryDues`.
- Alterados, código: `InterpreterEffect` (_), `ProcessRun` (_), `RunFact` (*), `RunMigrationAnalyzer`.
- Novo, teste: `ProcessRunBoundariesTest`.
- Alterados, teste: `MigrationTestGraphs`, `ProcessRunErrorsTest` (_), `ProcessRunEscalationsTest` (_), `ProcessRunMessagesTest`, `RunMigrationAnalyzerTest`; e o dublê `src/testFixtures/.../InMemoryRuns` (*).

**`run`** (`apps/backend/run`)

- Alterados: `README.md` (*), `openapi/openapi.yaml`, `RunResponse`, `RunsResourceTest`.

**`run-worker`** (`apps/backend/run/worker`)

- Novos, código: `BoundaryClocks`, `BoundaryTranslation`, `CaughtCode` (*), `InterruptedActivities`, `Interruption`.
- Alterados, código: `EffectTranslation` (_), `EffectView` (_), `EffectViews` (_), `ExchangedEvents`, `InterpreterWorkflow` (_), `MessageExchange`, `MessageTranslation`, `RunActivityCalls`.
- Novos, teste: `BoundaryClocksTest`, `BoundaryTranslationTest`, `CaughtCodeTest` (_), `InterpreterWorkflowBoundariesTest` (_), `InterpreterWorkflowBoundaryTimersTest`, `InterruptionTest`, `Projected`.
- Alterados, teste: `EngineActivitiesTest` (_), `InterpreterWorkflowChildrenTest`, `InterpreterWorkflowErrorsTest` (_), `InterpreterWorkflowEscalationsTest` (*), `InterpreterWorkflowMessagesTest`, `RecordedHistoriesReplayTest`, `SimulationEquivalenceTest`, `WorkflowTracingReplayTest`.
- Alterado: `README.md`.

**`run-persistence`** (`packages/run-persistence`)

- Novos: `BoundaryBodies`, `BoundaryEntries`, `BoundaryMeasures`, `BoundariesPersistenceTest`.
- Alterados: `EventBodies` (_), `EventMeasures`, `MessageBodies`, `MigrationVerdicts`, `RunItem`, `DynamoRunsMetricTest` (_), `EventBodiesTest` (*).

**`outbox`** (`packages/outbox`): `MetricLines` (as duas medidas).

**`contracts`** (`packages/contracts`)

- Novos: `schemas/run.boundary-triggered.v1.json` e, em `examples/run.boundary-triggered.v1/`, `valid/` (`timer-interrupting`, `timer-non-interrupting`, `with-traceparent`) e `invalid/` (`extra-field-in-body`, `missing-due-at`, `negative-cancelled-items`, `unknown-trigger`, `wrong-origin`).
- Alterado: `README.md`.

**`docs/adr`**: `0029`, `0041`, `0043` e `0049`.

**Onde pode haver conflito ao juntar**: `EffectView` e `EffectViews`, que a outra sessão também muda (candidatos da tarefa). Em `EffectViews`, a minha parte são `errorCaught` e `escalationCaught`, com um parâmetro a mais. Se o núcleo dos ciclos mudar `RunEffect.ErrorCaught`, `RunEffect.EscalationCaught` ou `RunEffect.BoundaryTimerArmed`, quem precisa acompanhar é `CaughtCode`, `EffectViews`, `BoundaryClocks` e os testes deles.

## 12. Avisos de higiene que não são desta mudança

O gancho de comentários acusa blocos longos que já estavam na base: `InterpreterWorkflow.java` (5 e a densidade), `RunActivityCalls.java` (l. 187), `RunFact.java` (4), `ProcessRun.java` (5), `RunResponse.java` (4), `InMemoryRuns.java` (l. 24) e a densidade de `MetricLines.java`. Em `openapi.yaml`, quatro avisos de referência a plano são falsos positivos. Não mexi em nenhum.
