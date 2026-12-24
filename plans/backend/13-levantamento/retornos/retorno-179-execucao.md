# Retorno: execução da F1 (#179)

Worktree `.claude/worktrees/GH-179`. Nada foi compilado nem testado.

## Atenção antes de validar

1. O histórico `histories/errors.json`, citado pelo desenho (seção 5, F1, "Execução"), não foi gravado, porque pede o Gradle. Gravar com o comando que entrou em `apps/backend/run/worker/README.md`:

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowErrorsTest.theBoundaryCatchesTheFailureOfTheActivityAndKeepsItsData'
```

Depois, em `RecordedHistoriesReplayTest`, pôr `"errors"` em `HISTORIES` e em `CURRENT_SHAPE` e descrevê-lo no javadoc da classe e no parágrafo dos históricos do README do worker. As listas não foram alteradas, porque o teste falharia sem o arquivo.

2. O `process-graph` mudou enquanto os testes eram escritos (escalações: `RunEscalation`, `RunEscalations`, `RunHandlers`, `RunEffect.Escalation*`, `RunEvent.ChildEscalated`, `Semantics.runsEscalationEvents` na semântica 4). A execução da escalação NÃO foi feita aqui (F2 no desenho, marcador `bpmn-escalations`): os efeitos `Escalation*` caem no `default` de `viewsOf`, e a escalação que sobe de uma execução filha não é entregue à mãe, porque o workflow não aplica `ChildEscalated`. Se o PR levar o núcleo da F2, a execução dela precisa ir junto.

3. `.agents/rules/local-ci-first.md` está modificado na worktree e não foi alterado por esta camada.

## Requisitos da F1 na camada de execução

| Requisito                                    | O que foi feito                                                                                                                                                           | Arquivo                                                                              |
| -------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| 02:02-137 (geração do Error)                 | A falha definitiva da atividade (permanente, transitória esgotada, recusa antes da chamada, saída inválida) vira `ActivityFailed` no interpretador, com `{code, message}` | `InterpreterWorkflow.java`, `ActivityFailures.java`                                  |
| 07:07-216 (Activity em Failed)               | Sem captura, incidente `activity-failed` como antes; o efeito incerto ganha a resolução `fail`                                                                            | `InterpreterWorkflow.java`, `Incidents.java`, `Incident.java`, `ResolutionKind.java` |
| 07:07-233 (fault do ServiceTask)             | O código do conector é o código do erro; os tipos de atividade declaram `failureCodes`                                                                                    | `ActivityFailures.java`, `packages/contracts/activities/*`                           |
| 10:10-005 (lançamento implícito e explícito) | O workflow trata o erro do Fim e o da falha da atividade                                                                                                                  | `InterpreterWorkflow.java`                                                           |
| 10:10-158 (efeito no escopo)                 | Projeção do lançamento, das etapas retiradas (`interrupted`) e do erro que a filha entrega à mãe                                                                          | `InterpreterWorkflow.java`, `EffectViews.java`, `RunView.java`                       |
| 10:10-159 (captura)                          | Captura pela borda projetada e gravada na linha do tempo, inclusive com a carga guardada no endereço da borda, que a migração leva junto                                  | `ProcessRun.java`, `EventBodies.java`, `RunMigrationAnalyzer.java`                   |
| 10:10-160 (erro sem captura)                 | Causa `unhandled-error`, só com `confirm`                                                                                                                                 | `Incident.java`, `InterpreterWorkflow.java`, `IncidentResponse.java`, `openapi.yaml` |

Os demais requisitos da F1 (definições, `structureRef`, casamento na borda, `eventDefinitions`) são do núcleo, do documento e do painel.

## Decisões

Cada item: opções, escolhida, porquê e fonte.

1. **Resoluções do `unhandled-error`.** Opções: só `confirm`; `confirm` e uma resolução de cancelar. Escolhida: só `confirm`, sem valores. Porquê: cancelar já é a intervenção que existe. Fonte: desenho, D15.
2. **Quando oferecer `fail`.** Opções: oferecer em todo efeito incerto e recusar nas versões antigas; marcar o incidente (`acceptsFailure`). Escolhida: a marca. Porquê: `allowedResolutions` não mente na versão sem eventos de erro. Fonte: ADR 0043 e D14.
3. **Invariante do `detail`.** Opções: exceção só para a causa nova; `Cause.carriesDetail()`. Escolhida: a propriedade da causa. Porquê: a regra fica num lugar. Fonte: `Incident.java`.
4. **Fatos da linha do tempo.** Opções: publicar com esquema no `contracts`; só na outbox, sem os valores do erro. Escolhida: só na outbox. Porquê: nenhum serviço consome, e os valores podem ter dado do processo. Fonte: `OutboxItem.java` ("os outros fatos sem esquema ficam só na outbox").
5. **Migração com carga capturada.** Opções: descartar com aviso; levar quando o destino tem a mesma borda. Escolhida: levar. Porquê: as expressões continuam lendo a carga. Fonte: `RunMigrationAnalyzer.java`.
6. **Contrato REST.** Opções: expor também o estado da ficha falha; só a causa e a resolução novas. Escolhida: só as duas. Porquê: o incidente já representa a ficha parada. Fonte: `run/openapi/openapi.yaml`.
7. **Marcador `bpmn-errors`.** Opções: consultar em toda execução; só quando a semântica tem eventos de erro. Escolhida: a segunda. Porquê: os históricos antigos não ganham marcador. Fonte: ADR 0043, `childRunsOn` como padrão.
8. **Falha da atividade sem captura.** Opções: adotar o estado com a ficha falha e abrir `unhandled-error`; perguntar ao interpretador e, sem captura, manter o `activity-failed`. Escolhida: a segunda. Porquê: D14 ("sem captura, incidente como hoje"). Vale para a falha permanente e para a transitória esgotada.
9. **Carga do erro da atividade.** Opções: incluir a resposta do conector; `{code, message}`. Escolhida: `{code, message}`. Porquê: é o que o worker entrega. Fonte: desenho, linha 604, `ActivityFailures`.
10. **Recusa antes da chamada ao worker.** Opções: aplicar no meio da projeção; abrir e retirar o incidente; emitir um `activityStarted` falso; enfileirar o `ActivityStopped`. Escolhida: enfileirar. Porquê: um só caminho de falha. A retirada de uma ativação que o `run` não conhece é ignorada (`ProcessRun.withdrawStep`).
11. **Etapa capturada.** Opções: efeito próprio; `StepWithdrawn` com `interrupted`. Escolhida: `StepWithdrawn`. Porquê: já é o motivo da etapa interrompida. O mesmo vale para `ErrorPropagated`.
12. **`fail` sem captura.** Opções: recusar a resolução; fechar o incidente incerto e abrir `activity-failed` com `effect_uncertain` na mesma ativação. Escolhida: a segunda. Porquê: a pessoa pode depois repetir, pular ou confirmar. Fonte: desenho, D14.
13. **Incidente do erro não capturado.** Opções: com o formulário da etapa; sem formulário, e sem contar a etapa para compensação. Escolhida: a segunda. Porquê: a etapa não concluiu; a ficha que uma borda interruptiva já tirou não abre incidente.
14. **Execução filha.** Opções: a filha parar em incidente; a filha rodar como processo chamado (`asCalled`) e devolver o erro em `RunView.error`. Escolhida: a segunda. Porquê: D24. A filha fecha como `completed`, com o desfecho igual ao nome do erro.
15. **`failureCodes`.** Opções: campo opcional ou só os códigos do conector; obrigatório, com os códigos do conector e os do runtime. Escolhida: obrigatório e completo. Porquê: a lista é o que pode ser capturado. Os códigos de efeito incerto (`no_response`, `http_server_error`, `email_no_response`, `call_unanswered`) ficam de fora, porque só chegam como `effect_uncertain`. O `activity-worker` não mudou: o catálogo dele ignora campo desconhecido.
16. **Onde ficam os testes do workflow.** Opções: somar ao `InterpreterWorkflowActivitiesTest`; classe nova. Escolhida: `InterpreterWorkflowErrorsTest`. Porquê: o padrão é uma classe por comportamento (`Incidents`, `Children`, `Compensation`).
17. **Cenário do histórico `errors`.** Opções: o erro do Fim; a falha da atividade capturada pela borda. Escolhida: a falha capturada. Porquê: passa pela fila do worker, pelo marcador e pela captura.
18. **`errors` nas listas do replay.** Opções: incluir já; incluir depois de gravado. Escolhida: depois. Porquê: sem o arquivo o teste falha.
19. **README.** Opções: descrever o `errors.json` como existente; pôr só o comando de gravação. Escolhida: só o comando.

## Testes escritos (nenhum rodado)

- `ProcessRunErrorsTest` (novo) e `RunMigrationAnalyzerTest` / `MigrationTestGraphs`.
- `EventBodiesTest` e `IncidentItemsTest`.
- `RunIncidentsResourceTest` (`fail` e `unhandled-error`).
- `InterpreterWorkflowErrorsTest` (novo, nove cenários) e `EngineActivitiesTest` (tradução).
- `packages/contracts/src/activity-check.spec.ts` (`failureCodes`).

## Não testado

- Compilação Java, Spotless, testes Java, replay dos históricos, cobertura.
- Vitest do `contracts` (a regra da tarefa só libera o do painel); os três JSON de atividade foram conferidos como JSON válido.
- `typecheck` e `sync:check`.

## Arquivos

- `apps/backend/run/README.md`
- `apps/backend/run/openapi/openapi.yaml`
- `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/`: `Incident.java`, `InterpreterEffect.java`, `ProcessRun.java`, `ResolutionKind.java`, `RunFact.java`, `RunMigrationAnalyzer.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/domain/model/`: `ProcessRunErrorsTest.java` (novo), `MigrationTestGraphs.java`, `RunMigrationAnalyzerTest.java`
- `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/`: `IncidentResponse.java`, `ResolutionBody.java`, `ResolutionReceiptResponse.java`
- `apps/backend/run/src/test/java/dev/processplatform/run/adapters/in/rest/RunIncidentsResourceTest.java`
- `apps/backend/run/worker/README.md`
- `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`: `ActivityFailures.java`, `EffectTranslation.java`, `EffectView.java`, `EffectViews.java`, `Incidents.java`, `InterpreterWorkflow.java`, `ResolutionInput.java`, `RunView.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/`: `InterpreterWorkflowErrorsTest.java` (novo), `EngineActivitiesTest.java`
- `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/`: `EventBodies.java`, `RunParts.java`
- `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/`: `EventBodiesTest.java`, `IncidentItemsTest.java`
- `packages/contracts/activities/`: `activity-type.schema.json`, `http.request.v1.json`, `email.send.v1.json`
- `packages/contracts/src/activity-check.spec.ts`

## Comentários antigos apontados pelo hook, preservados

Blocos de javadoc longos em `RunFact.java`, `ProcessRun.java` e `IncidentResponse.java`.
