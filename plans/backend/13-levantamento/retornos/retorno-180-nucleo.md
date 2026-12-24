# Retorno: núcleo da fatia F2 (escalações), issue #180

Estado: código e testes escritos. Nada foi compilado, formatado nem executado. Sem commit, push ou PR.

## Decisões

1. Versão da semântica. Opções: semântica 5 | manter a 4. Escolhida: 4, com `Semantics.runsEscalationEvents()`. Porquê: a 4 ainda não foi publicada. Fonte: desenho, D29.
2. Versão do catálogo. Opções: 7 | manter `NodeTypes.VERSION` 6. Escolhida: 6, agora com 21 tipos. Porquê: a versão 6 sai na mesma parte. Fonte: desenho, 4.2.
3. Forma da mudança. Opções: mudar records da F1 | só acrescentar. Escolhida: acrescentar componentes no fim, mantendo os construtores anteriores (`Declarations` 3 args, `RunStep` 12, `Boundary` 6 e 7). Porquê: execução e painel compilam contra a F1. Fonte: briefing.
4. Escalação da filha. Opções: campo novo em `ChildFinished` | acontecimento novo. Escolhida: `RunEvent.ChildEscalated(step, token, escalation)`. Porquê: não muda o construtor usado pela execução e permite entrega com a filha em andamento (borda sem interromper). Fonte: desenho D24 ("no fim da filha", redigido para o erro); BPMN 10:10-013.
5. PARA O ORQUESTRADOR: momento da entrega. Opções: (a) o worker entrega na hora do lançamento na filha, fiel ao BPMN; (b) no fim da filha, antes do `ChildFinished`, texto literal do D24. Recomendação: (a). O núcleo aceita as duas.
6. Gatilho da borda. Opções: valor novo `escalation` | reusar o gatilho ausente/`error` com definições. Escolhida: reusar; capturas em `Boundary.escalationCatches`. Borda sem definição continua capturando só erro. Fonte: desenho 4.2 e F1.
7. Várias capturas do mesmo evento. Opções: só a primeira | cada definição captura. Escolhida: cada uma captura; as que não interrompem primeiro; atividade já interrompida não captura de novo. Porquê: os lançamentos do mesmo evento são simultâneos. Fonte: opção do núcleo, sem texto específico na especificação lida.
8. Fim com erro e escalação. Opções: escalação prevalece | erro prevalece. Escolhida: escalações primeiro; havendo erro, a captura que interromperia é descartada e a não interruptiva vale. Porquê: o erro é crítico (10:10-012) e a escalação não (10:10-013).
9. Sem captura. Escolhida: `EscalationUnresolved` e o caminho segue; na execução chamada, só `EscalationPropagated`. Fonte: D15, 10:10-014 e 10:10-163.
10. "Lançar evento" sem definição. Opções: impedimento | aviso. Escolhida: aviso `missing-event-definition`. Porquê: o evento intermediário None é BPMN válido.
11. Borda não interruptiva. `non-interrupting-error-boundary` passa a valer só quando há definição de erro.
12. Mensagem `conflicting-exception-trigger`: "com um erro capturado" virou "com um evento capturado". O código não mudou.
13. Documento e hash. `declarations.escalations` só é escrito quando há escalações ou o membro já existia; na forma canônica, só quando não vazio. `GraphHashTest` não foi alterado.
14. Simulação. Opções: não listar | listar a escalação sem captura em `issues`. Escolhida: listar como `escalation-unresolved`, como o erro. Resposta nova `child-escalated` `{step, token?, code, values?}`, com nome igual ao código.
15. Reuso no interpretador. `RunPayloads` e `RunHandlers` saíram de `RunErrors`, com as mesmas mensagens e códigos, para servir erro e escalação. `RunFlow.interrupt` reúne o cancelamento da atividade.

## Requisitos da F2 na camada do núcleo

| Requisito                  | Feito                                                                                             | Onde                                                                    |
| -------------------------- | ------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- |
| 02:02-147 a 152, 03:03-123 | declaração com nome, `escalationCode`, `structureRef` [0..1], base element; documento e validação | `EscalationDeclaration`, `DeclarationReader/Writer`, `DeclarationRules` |
| 11:11-035, 036             | definição de evento com `escalationRef` [0..1] e carga                                            | `EventDefinition.EscalationDefinition`, `RunCompiler`, `RunPayloads`    |
| 10:10-011, 162             | propagação para fora, código ou sem código                                                        | `RunHandlers`, `RunEscalations`                                         |
| 10:10-013, 161             | caminho segue; fim não afeta os outros                                                            | `RunEscalations`, `RunSettle`                                           |
| 10:10-014, 163             | sem captura registrada                                                                            | `RunEffect.EscalationUnresolved`                                        |

Casos da suíte: 10:10-011, 013, 014, 161, 162, 163 em `conformance/EscalationCases.java`.

## Não verificado

- Compilação, Spotless, testes, cobertura e checagens de texto.
- O golden `node-types.json` foi editado por script, não gerado pela aplicação.
- O `openapi.yaml` foi editado à mão, não regenerado pelo build do Quarkus.
- Ramos de tipo de carga inválido na captura de escalação não têm teste próprio.

## Ressalva de processo

Editei arquivos não rastreados da F1 (ainda `??` no git) sem a cópia prévia em `/tmp/claude-backups/`. Não há como recuperar o estado anterior por git; conferir o diff da F1 contra o `retorno-179-nucleo.md` se algo parecer fora do lugar.

## Pendências para os outros agentes

- Execução (`run`): tratar `RunEffect.EscalationPropagated` (hoje cai no `default` de `InterpreterWorkflow`) e aplicar `RunEvent.ChildEscalated` na execução pai; quando a borda interrompe a etapa que chamou, cancelar a filha; persistir e mostrar os quatro efeitos novos na linha do tempo.
- Painel e e2e: tipo `throw-event`, `eventDefinitionTypes` com `escalation`, declarações `escalations`, resposta `child-escalated`, quatro efeitos e os códigos abaixo.
- Nenhum bloqueio por mudança de assinatura.

## Contratos para a execução e o painel

Classes e records novos (pacote `dev.processplatform.process.graph.domain.model`):

```java
record EscalationDeclaration(String id, String name, String escalationCode,
    String structureRef, List<Documentation> documentation,
    Map<String, Object> extensionElements)
record EventDefinition.EscalationDefinition(String id, String escalationRef,
    List<Documentation> documentation, Map<String, Object> extensionElements)
record RunEscalation(String code, String name, Map<String, Object> values)
record RunStep.ThrownEscalation(String definitionId, String code, String name,
    List<ActivityField> payload, List<Mapping> mappings)
record RunEvent.ChildEscalated(String step, String token,
    RunEscalation escalation)
```

Campos novos: `Declarations.escalations`, `RunStep.escalations`, `RunStep.Boundary.escalationCatches`. Valores novos: `EventDefinition.Type.ESCALATION("escalation")`, `NodeKind.THROW_EVENT("throw-event", "Lançar evento")`, `RunEffect.EscalationOrigin{EVENT, CHILD}`. Métodos: `Declarations.escalation(id)`, `escalationOf(definition)`, `Semantics.runsEscalationEvents()`.

Efeitos (`RunEffect`) e `type` no REST:

```text
EscalationThrown(step, name, escalationCode, escalationName, origin)                    escalation-thrown
EscalationCaught(step, name, exception, exceptionName, escalationCode, interrupting)    escalation-caught
EscalationUnresolved(step, name, escalationCode, escalationName, origin)                escalation-unresolved
EscalationPropagated(escalationCode, escalationName, values)                            escalation-propagated
```

Documento:

```json
{
  "declarations": {
    "escalations": [
      {
        "id": "atraso",
        "name": "Atraso",
        "escalationCode": "LATE",
        "structureRef": "aviso",
        "documentation": [],
        "extensionElements": {}
      }
    ],
    "eventDefinitions": [
      { "id": "geral", "type": "escalation", "escalationRef": "atraso" }
    ]
  }
}
```

Resposta de simulação: `{"type": "child-escalated", "step": "sp", "code": "LATE", "values": {}}`.

Códigos de validação novos: `missing-escalation-name`, `repeated-escalation-name`, `collection-escalation-structure`, `unknown-escalation`, `missing-escalation-reference`, `missing-escalation-code`, `missing-event-definition` (aviso). Reusados: `unknown-item-definition`, `event-definition-not-allowed`, `event-input-without-structure`, `event-output-without-structure`, `unknown-payload-property`, `repeated-payload-property`, `missing-payload-property`. Simulação: `escalation-unresolved`.

## Arquivos alterados pela F2

```text
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalDeclarations.java
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DataRules.java
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DeclarationRules.java
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/EventRules.java
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java
apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/Simulation.java
apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/AnalysisTest.java
apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/EscalationRulesTest.java
apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/SimulationTest.java
apps/backend/process/openapi/openapi.yaml
apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationEffectResponse.java
apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationEffectTypes.java
apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationReader.java
apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/NodeTypesResourceTest.java
apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/SimulationReaderTest.java
apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/SimulationResponseTest.java
apps/backend/process/src/test/resources/node-types.json
packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationReader.java
packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationWriter.java
packages/process-document/src/test/java/dev/processplatform/process/document/GraphDocumentEscalationTest.java
packages/process-graph/README.md
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Declarations.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EscalationDeclaration.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/EventDefinition.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Interpreter.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeKind.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunCompiler.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEffect.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunErrors.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEscalation.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEscalations.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunEvent.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunFlow.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunHandlers.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunPayloads.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunSettle.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/RunStep.java
packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Semantics.java
packages/process-graph/src/testFixtures/java/dev/processplatform/process/graph/domain/model/EscalationGraphs.java
packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/ConformanceCases.java
packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/EscalationCases.java
packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/FieldValuesTest.java
packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/InterpreterEscalationsTest.java
```
