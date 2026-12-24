# Retorno: execução da F2 (#180), escalações

Worktree `.claude/worktrees/GH-179`. Nada foi compilado, formatado nem testado. Sem commit, push ou PR.

Abreviações: `W` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`; `C` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/`.

## Atenção antes de validar

1. Spotless: há linhas novas acima de 80 colunas (testes e `record`/`import` longos); rodar `spotlessApply` em `run-core`, `run-worker` e `run-persistence`.
2. `histories/escalations.json` não foi gravado (pede Gradle). O comando está em `apps/backend/run/worker/README.md`. Depois de gravar, pôr `"escalations"` em `HISTORIES` e `CURRENT_SHAPE` do `RecordedHistoriesReplayTest` e descrevê-lo no javadoc da classe e no parágrafo dos históricos do README. O mesmo segue pendente para o `errors` da F1.
3. O agente dos sinais altera o `process-graph` na mesma worktree (já há `runsSignalEvents` em `RunCompiler.java`). A execução dos efeitos de sinal não foi tocada: eles caem no `default` de `viewsOf`.
4. **Decisão para o orquestrador ou mantenedor** (mensagem enviada, sem resposta até este relatório): item 3 abaixo, `let-finish`.

## Decisões

1. **Como a filha avisa a mãe.** Opções: sinal no lançamento; devolver só no resultado da filha; update. Escolhida: sinal `childEscalated` e, como reserva, a lista `RunView.escalations` no resultado. Porquê: a decisão da parte pede a entrega na hora; a reserva faz a mãe aplicar a escalação antes do `ChildFinished` mesmo que o fim da filha seja tratado antes do sinal (a ordem entre o handler do sinal e o callback da promessa no SDK do Temporal não foi conferida). A posição (1, 2, ...) impede aplicar duas vezes. Fonte: briefing; javadoc de `RunEvent.ChildEscalated`; padrão do `childPaused` (`W/RunWorkflow.java`).
2. **Quando mandar o sinal.** Opções: antes da projeção do passo; depois. Escolhida: depois (`projectEffects` chama `projectSegments` e então `tellMotherEscalations`). Porquê: a filha que a borda cancela já registrou o lançamento na linha do tempo. Vale também com a filha pausada (o lançamento já aconteceu).
3. **`cancel: let-finish` e borda que interrompe.** Opções: (a) respeitar a política do bloco, como `withdrawnChildren` faz hoje em toda retirada da etapa; (b) cancelar sempre na escalação. Escolhida: (a), recomendação enviada ao orquestrador. Porquê: não criar um caminho diferente das demais bordas. Diverge do texto "a filha é cancelada quando a borda interrompe" apenas no bloco com `let-finish` (o padrão é `cancel`). Fonte: `CancelPropagation.java`, `NodeField.java:80`, `W/InterpreterWorkflow.withdrawnChildren`.
4. **Marcador.** Opções: consultar em toda execução da semântica 4; só quando há escalação. Escolhida: só quando há (`escalationsOn()`, marcador `bpmn-escalations`). Porquê: os históricos sem escalação não ganham marcador. Fonte: padrão do `bpmn-errors` (F1) e do `pause-gates`.
5. **Onde guardar as escalações a entregar.** Opções: em `projectEffects` (como `keepPropagated`); no ponto em que o passo é aceito. Escolhida: novo método `adopt(accepted)`, que substitui os `state = accepted.state()`. Porquê: `projectEffects` roda de novo para o resto estacionado no marco e para o portão, e mandaria duas vezes.
6. **Motivo da etapa retirada.** `EscalationCaught` interruptiva conta como `interrupted` em `withdrawalOf`; a não interruptiva, não.
7. **Fatos da linha do tempo.** Opções: com a carga; sem a carga; publicar com esquema no `contracts`. Escolhida: sem a carga e só na outbox, como os fatos de erro da F1.
8. **Escalação sem captura.** Só o fato `run.escalation-unresolved.v1`, sem incidente. Fonte: desenho D15 e 10:10-014 ("não resolvida").
9. **OpenAPI do `run`.** Não mudou: nenhuma rota, corpo ou enum REST mudou (o `openapi.yaml` não enumera os tipos de fato; `grep` por `run.error` não acha nada nele). `packages/contracts` também não.
10. **Testes do workflow.** Classe própria `InterpreterWorkflowEscalationsTest`; a lógica de entrega ficou em `ChildEscalations`, com teste unitário.
11. **Equivalência com a simulação.** O `SimulationEquivalenceTest` exige todos os `NodeKind`, e o núcleo criou `throw-event`: entrou um cenário novo (`throw-event`, sem definição), sem mexer nos cenários que já têm histórico gravado.
12. **Histórico `escalations`.** Gravado pelo cenário que passa pelo sinal à mãe e pela borda que cancela a filha (`theChildTellsTheMotherWhenItThrowsAndIsCancelledByTheBoundary`).

## Requisitos da F2 na camada de execução

| Requisito                               | O que a execução faz                                                                                                                                             | Arquivo                                                       |
| --------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| 02:02-147 a 152, 03:03-123 (declaração) | Nada próprio: os fatos levam o nome e o `escalationCode`                                                                                                         | `C/RunFact.java`                                              |
| 11:11-035, 036 (definição de evento)    | Nada próprio: o interpretador calcula a carga; a carga guardada no endereço da borda segue pelo caminho genérico da F1 (`RunMigrationAnalyzer.boundaryCarriage`) | -                                                             |
| 10:10-011, 162 (propagação para fora)   | A filha entrega à mãe no lançamento; a mãe aplica `ChildEscalated`, e sobe de novo se ela também for filha sem captura                                           | `W/InterpreterWorkflow.java`, `W/ChildEscalations.java`       |
| 10:10-013, 161 (caminho segue)          | Borda não interruptiva abre o caminho dela com a filha em andamento; o fim com escalação não afeta os outros caminhos (núcleo)                                   | `W/InterpreterWorkflow.java`                                  |
| 10:10-014, 163 (sem captura registrada) | Fato `run.escalation-unresolved.v1`                                                                                                                              | `W/EffectViews.java`, `C/ProcessRun.java`, `EventBodies.java` |

## Testes escritos (nenhum rodado)

- `InterpreterWorkflowEscalationsTest` (novo, seis cenários) e `ChildEscalationsTest` (novo).
- `ProcessRunEscalationsTest` (novo), `EventBodiesTest`, `EngineActivitiesTest`, `SimulationEquivalenceTest`.

## Não testado

- Compilação, Spotless, testes, replay, cobertura, `lint` e `sync:check`.
- Sem teste: a mãe já encerrada recusando o sinal (`SignalExternalWorkflowException`), a recusa do interpretador na mãe, o caminho sem o marcador `bpmn-escalations` e o `escalateMissed` com escalação de fato perdida (coberto só na unidade, em `ChildEscalations.missing`). A cobertura de ramos do que é novo no `InterpreterWorkflow` pode ficar abaixo de 100% nesses pontos; a meta é medida por projeto.
- Não conferi se o `throw-event` sem definição passa direto na semântica 1 (o cenário novo de equivalência depende disso).

## Fora dos meus caminhos

- Os ADRs (0057 novo e a revisão do 0043) ficam em `docs/adr/`, fora da minha lista.

## O que o painel e o e2e precisam saber

Fatos novos na linha do tempo (corpo sempre com `runId`; campos de código ausentes quando não há código):

| `type`                         | Campos                                                                                                                     |
| ------------------------------ | -------------------------------------------------------------------------------------------------------------------------- |
| `run.escalation-thrown.v1`     | `step`, `stepName`, `escalationCode?`, `escalationName`, `origin` (`event` ou `child`)                                     |
| `run.escalation-caught.v1`     | `step`, `stepName`, `exception`, `exceptionName`, `interrupting` (booleano), `escalationCode?` (não traz `escalationName`) |
| `run.escalation-unresolved.v1` | `step`, `stepName`, `escalationCode?`, `escalationName`, `origin`                                                          |
| `run.escalation-propagated.v1` | `escalationCode?`, `escalationName` (sem etapa)                                                                            |

- O `execucao/run-error-events.ts` é o molde para o registro na etapa e na borda.
- Mãe e filha: a mãe recebe `thrown` (origem `child`) e `caught` ou `unresolved` na etapa de subprocesso com a filha ainda em andamento; na borda que interrompe, a etapa sai como `interrupted` e a filha fecha como cancelada (política `cancel`), sem `run.child-closed` de conclusão.
- O simulador de execução do e2e precisa imitar essa ordem.

## Arquivos

Alterados:

- `apps/backend/run/README.md`, `apps/backend/run/worker/README.md`
- `C/`: `InterpreterEffect.java`, `ProcessRun.java`, `RunFact.java`
- `W/`: `EffectTranslation.java`, `EffectView.java`, `EffectViews.java`, `InterpreterWorkflow.java`, `RunView.java`, `RunWorkflow.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/`: `EngineActivitiesTest.java`, `SimulationEquivalenceTest.java`
- `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventBodies.java`
- `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/EventBodiesTest.java`

Novos:

- `W/ChildEscalation.java`, `W/ChildEscalations.java`
- testes `ChildEscalationsTest.java`, `InterpreterWorkflowEscalationsTest.java` (worker) e `ProcessRunEscalationsTest.java` (core)
