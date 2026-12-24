# F3 (issue #181), núcleo dos sinais: retorno

Worktree `.claude/worktrees/GH-179`. Nada foi compilado, formatado nem testado. Sem commit, push ou PR.

Abaixo, `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`, `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `R` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`.

## Antes de tudo: erro da F1 corrigido

Em `G/NodeTypes.java`, a lista local de portas `EVENT_OUTPUTS` escondia o campo `NodeField.EVENT_OUTPUTS`, o que daria `ClassCastException` ao montar o catálogo. Foi renomeada para `AWAITED_PORTS` (não testado). Já avisado à `main`.

## Decisões

| #   | Questão                                  | Opções                                                                            | Escolhida                                                                                      | Por quê e fonte                                                                                                                                                |
| --- | ---------------------------------------- | --------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Atributo de dados do Signal              | `structureRef`; `itemRef` (exemplo JSON do desenho, linha 497)                    | `structureRef`                                                                                 | XSD `tSignal` (especificação, L13250-13258) e padrão de Error e Escalation. **Diverge do desenho.**                                                            |
| 2   | Números de versão                        | subir; manter                                                                     | semântica 4 (`runsSignalEvents()`) e catálogo 6                                                | ainda não publicados, mesma decisão da F2                                                                                                                      |
| 3   | Quem entrega à própria execução          | interpretador; executor entrega a todas, inclusive a lançadora (desenho 4.5, D17) | interpretador; o executor entrega só às **outras**                                             | o briefing pede a entrega "às outras instâncias" e captura por todas as esperas da instância                                                                   |
| 4   | Momento da entrega local                 | na hora do lançamento; depois das chegadas já enfileiradas                        | depois das chegadas                                                                            | quem segue após o lançamento não recebe o próprio sinal; um ramo irmão com vários passos automáticos pode não estar escutando ainda (corrida própria do sinal) |
| 5   | Como o executor sabe o que inscrever     | efeitos de diferença; só consulta pura                                            | os dois: `SubscriptionOpened`/`Closed` no `RunFlow.close` e `RunSubscriptions.of(plan, state)` | desenho 4.4; cancelamento por fora do interpretador fica com o executor                                                                                        |
| 6   | Borda em "para cada"                     | uma inscrição por item; uma por atividade                                         | uma, pela ficha do item aberto mais antigo                                                     | o "para cada" é uma atividade; é a mesma ficha que o `Interpreter.tokenOf` escolhe sem `token`                                                                 |
| 7   | Alcance do `SignalReceived`              | a execução inteira; uma ativação                                                  | uma ativação (bordas e espera dela)                                                            | desenho; casa com um item de inscrição por ativação                                                                                                            |
| 8   | Valor de `waiting`                       | novo `Waiting.SIGNAL`; manter `MESSAGE`                                           | manter `MESSAGE`; só `ResolvedBy.SIGNAL` é novo                                                | o `switch` de `Waiting` no `ProcessRun` é exaustivo                                                                                                            |
| 9   | `MessageReceived` numa espera de sinal   | recusar; manter                                                                   | manter                                                                                         | D19                                                                                                                                                            |
| 10  | Dado capturado pela espera               | campos da etapa; `eventOutputs` com chave própria                                 | `eventOutputs`                                                                                 | mesmo formato da F1                                                                                                                                            |
| 11  | Ordem no mesmo Fim                       | sinal antes ou depois de escalação e erro                                         | sinal primeiro                                                                                 | a difusão não pode se perder se o erro encerrar o escopo                                                                                                       |
| 12  | Bordas interrompentes da mesma atividade | ordem de declaração; nome antes da genérica                                       | nome antes da de qualquer sinal                                                                | mesma precedência dos erros (código igual antes da captura sem código)                                                                                         |
| 13  | Aviso "não indica o evento aguardado"    | manter; suprimir com definição de evento                                          | suprimir (`C/NodeRules.java`)                                                                  | a definição já diz o que se espera                                                                                                                             |
| 14  | Teste `DeclarationsTest`                 | manter; ajustar                                                                   | ajustado                                                                                       | afirmava que `"signal"` não era tipo; agora é (usa `"timer"` como inexistente)                                                                                 |

## Requisitos da F3 na camada do núcleo

| Requisito                                                 | Feito                                                                                                                            | Onde                                     |
| --------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------- |
| 10:10-007 publicação, qualquer captura em qualquer escopo | captura em qualquer nível da instância; entre instâncias depende do executor; a parte de Conversation fica para a parte 17 (D33) | `G/RunSignalEvents.java`, `SignalCases`  |
| 10:10-009 difusão por nome                                | entrega a todas as capturas da instância e efeito para as demais                                                                 | `G/RunSignalEvents.java`, `SignalCases`  |
| 10:10-219 envio e recepção intermediários                 | `throw-event` lança, `wait-event` recebe                                                                                         | `G/NodeTypes.java`, `G/RunCompiler.java` |
| 10:10-220 sem alvo                                        | nenhum destino no modelo; sem ouvinte, descartado                                                                                | `SignalCases`                            |
| 10:10-221 fluxo normal envia ou recebe, borda só recebe   | idem 219, e borda só captura                                                                                                     | `G/NodeTypes.java`                       |
| 10:10-222 interrupção geral, de escopo maior              | borda interrompe o subprocesso, sem `ErrorThrown`                                                                                | `SignalCases`                            |
| 11:11-071 `SignalEventDefinition` é `BaseElement`         | `EventDefinition.SignalDefinition`                                                                                               | `G/EventDefinition.java`                 |
| 11:11-072 `signalRef` 0..1                                | opcional; sem ele a captura pega qualquer sinal, e o lançamento é recusado                                                       | `C/EventRules.java`                      |

## Contratos para a execução e o painel

### Documento (`declarations`)

```json
{
  "signals": [
    {
      "id": "parada",
      "name": "parada.geral",
      "structureRef": "aviso",
      "documentation": [],
      "extensionElements": {}
    }
  ],
  "eventDefinitions": [{ "id": "d1", "type": "signal", "signalRef": "parada" }]
}
```

`signals` é omitido quando vazio (documento e forma canônica), e os hashes publicados não mudam. Os dados lançados vão em `eventInputs` e a captura em `eventOutputs`, como nos erros.

### Tipos novos ou estendidos (tudo aditivo; construtores antigos mantidos)

- `SignalDeclaration(id, name, structureRef, documentation, extensionElements)`; `Declarations` ganha `signals`, `signal(id)` e `signalOf(definition)`.
- `EventDefinition.Type.SIGNAL` (`"signal"`) e `SignalDefinition.of(id, signalRef)`.
- `RunSignal(name, values)`; `RunSubscription(step, token, signal)` com `signal` nulo = qualquer, e `hears(name)`; `RunSubscriptions.of(plan, state)` (público).
- `RunStep`: `signals` (`List<ThrownSignal>`) e `signalCatches`; `Boundary.signalCatches` (entra em `thrownOnly()`).
- `RunEffect.ResolvedBy.SIGNAL`.
- Efeitos: `SignalThrown(step, name, signalName, values)`, `SignalCaught(step, name, exception, exceptionName, signalName, interrupting)`, `SubscriptionOpened(step, token, signalName)`, `SubscriptionClosed(step, token, signalName)`.
- Acontecimento: `RunEvent.SignalReceived(step, token, signal, values)`; recusa `NOT_ACTIONABLE` se a ativação não escuta o nome.

### Catálogo (versão 6)

`wait-event` ganha `eventDefinitions`, `eventDefinitionRefs`, `eventOutputs` e `eventDefinitionTypes: ["signal"]`. `end`, `exception` e `throw-event` ganham `"signal"` em `eventDefinitionTypes`.

### Validação

`missing-signal-name`, `repeated-signal-name`, `collection-signal-structure`, `unknown-signal`, `missing-signal-reference`; reaproveitados `event-input-without-structure` e `event-output-without-structure`. Comparação de revisões: tipo `"Sinal"`.

### Simulação (REST do `process`)

Resposta `{"type":"signal-received","step","token?","signal","values?"}`. Efeitos `signal-thrown`, `signal-caught`, `subscription-opened`, `subscription-closed` (no OpenAPI).

### O que a execução precisa fazer

1. Ao ver `SignalThrown`, difundir `{signalName, values}` a todas as inscrições daquele nome no workspace, **mais as de qualquer sinal** (`signalName` nulo, que pede consulta própria), **excluindo a execução que lançou** (ela já entregou a si mesma).
2. Gravar e apagar inscrições por `SubscriptionOpened`/`Closed` (desenho, D27: `WS#<w>#SUB#signal#<nome>`); apagar também no cancelamento, na pausa definitiva e na migração, que não passam pelo interpretador.
3. Entregar com `RunEvent.SignalReceived(step, token, nome, valores)` uma vez por inscrição, de forma idempotente. Recusa `NOT_ACTIONABLE` é descarte normal (já saiu). Uma entrega pode fechar outras inscrições da mesma execução.
4. Entrada externa: publicar no mesmo caminho, sem execução a excluir.
5. Só o marcador de workflow `bpmn-signals` (desenho) e a semântica 4 ligam o comportamento.
6. Levar os efeitos e o `ResolvedBy.SIGNAL` aos fatos e ao histórico (`EffectTranslation`, `EventBodies`, contratos). Não há `switch` exaustivo sem `default` sobre `RunEffect` no `run` que os novos records quebrem (varredura por texto, não compilação). Em `InterpreterWorkflow.java:2293`, `by() != PERSON` já trata `SIGNAL` como resolução por sinal; não conferi o que vem depois para uma espera que também tem prazo ou `MessageReceived`.

### Painel

Diálogo de Definições ganha os sinais (D31); seletor de definição aceita o tipo `signal` em fim, lançar evento, espera e borda (interrompe ou não); simulação oferece a resposta `signal-received` e mostra os quatro efeitos.

## Testes escritos (nenhum executado)

`InterpreterSignalEventsTest`, `SignalCases` (10:10-007, 009, 220, 222, registrados em `ConformanceCases`), `SignalGraphs` (testFixtures), `DeclarationsTest`, `GraphDocumentSignalTest`, `SignalRulesTest`, `RevisionDiffTest`, `SimulationReaderTest`, `SimulationResponseTest`.

## Não testado nem conferido

- Compilação, Spotless (há linhas acima de 80 colunas em Javadoc, `case` e blocos de texto, a conferir pelo `spotlessApply`), testes e cobertura.
- Os valores esperados nos testes novos foram deduzidos da leitura do código, não de execução.
- O OpenAPI foi editado à mão (o YAML abre; não comparei com o gerado pelo Quarkus). O golden `node-types.json` também foi editado à mão.
- `GraphHashTest` não rodou; a garantia é a omissão de `signals` vazio.
- A borda com gatilho diferente de `error` não captura sinal (gatilhos de borda são da parte 2).

## Arquivos alterados

- `packages/process-graph`: `README.md`; em `G`: `Declarations`, `EventDefinition`, `Interpreter`, `NodeTypes`, `RunCompiler`, `RunEffect`, `RunEvent`, `RunFlow`, `RunPayloads`, `RunSettle`, `RunStep`, `Semantics`; novos `RunSignal`, `RunSignalEvents`, `RunSubscription`, `RunSubscriptions`, `SignalDeclaration`; testes `ConformanceCases`, `SignalCases`, `DeclarationsTest`, `InterpreterSignalEventsTest`, `SignalGraphs`.
- `packages/process-document`: `DeclarationReader`, `DeclarationWriter`, `GraphDocumentSignalTest`.
- `apps/backend/process`: em `C`: `CanonicalDeclarations`, `DataRules`, `DeclarationRules`, `EventRules`, `NodeRules`, `RevisionDiff`; testes `RevisionDiffTest`, `SignalRulesTest`; em `R`: `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationReader`; testes `SimulationReaderTest`, `SimulationResponseTest`; `openapi/openapi.yaml`; `src/test/resources/node-types.json`.
