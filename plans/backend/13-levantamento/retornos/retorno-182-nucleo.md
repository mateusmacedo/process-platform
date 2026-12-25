# F4 (issue #182), núcleo das mensagens: retorno

Situação: FINAL

Worktree `.claude/worktrees/GH-182`, sobre `aa2a0f067`. Eu não compilei, formatei nem testei nada; quem orquestra formatou, compilou e gravou a primeira entrega em 25/12, 00:36. A rodada de correções, na seção seguinte, ainda não foi compilada nem testada. Nenhum bloqueio: não foi preciso tocar em `ProcessTable.java`, em `UseCases.java` nem mudar assinatura.

Abaixo, `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`, `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`, `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`. As linhas são as de antes do `spotlessApply`.

## Antes de tudo: dois defeitos da `main`, das fatias F2 e F3

1. **Corrigido aqui, porque a mensagem usa o mesmo caminho.** O dado capturado por uma borda de escalação, por uma borda de sinal ou por uma espera de sinal ficava gravado, mas nenhuma expressão o lia em `etapas.<chave>.<campo>`: a leitura só percorria as capturas de erro (`G/RunExpressions.java:79` no commit base). A validação aceita a expressão, porque `OfferedStep` oferece os campos, e na execução ela falhava. Agora a leitura percorre todas as capturas da borda e da própria espera (`G/RunExpressions.java:59-62`, `RunStep.captures()` e `Boundary.captures()`). **Muda o comportamento da escalação e do sinal.** Há teste de regressão para os três casos. Dos históricos gravados do worker, só o `errors.json` tem `eventOutputs`, e é de erro, que já era lido; os de escalação e de sinal não guardam dado capturado. O replay não deve mudar; não rodei.
2. **Corrigido na rodada de correções.** A espera resolvida por um sinal não guardava a saída seguida: `etapas.<espera>.saida`, que a validação oferece, não existia na execução.

## Rodada de correções (25/12)

Nada desta rodada foi compilado, formatado nem testado.

1. **Saída da espera resolvida por sinal.** `G/RunSignalEvents.java:195` passou a guardar a saída com `RunPayloads.store(..., received.name())`, também quando a espera não tem chave de dados. O aviso do valor que não serve saiu do `keep` para `RunPayloads.report` (`G/RunPayloads.java:68`), que os dois usam; código e texto do problema são os mesmos.
   - Regressão em `InterpreterSignalEventsTest`: `theNextStepsReadTheExitOfAWaitResolvedByASignal` (linha 302, com e sem chave de dados) e `aValueThatDoesNotFitTheAwaitedSignalIsAProblemOfTheWait` (linha 317).
   - **Dependência no `run`: nenhuma encontrada.** Dos 19 históricos gravados, nenhum tem espera que refira sinal declarado nem expressão que leia `.saida`. Os testes do worker com espera de sinal (`InterpreterWorkflowSignalEventsTest`, `InterpreterWorkflowErrorsTest`, `SignalOriginsTest`) não conferem os dados da espera.
   - **Efeito visível**: a projeção da execução passa a ter um registro de dados para a espera resolvida por sinal, com a saída. Antes, sem chave de dados, não havia registro.
2. **Texto de `activity-missing` no envio.** Sem mensagem e sem atividade, o bloco de envio diz "escolha a mensagem que o bloco envia ou a atividade que ele executa" (`G/ActivityRules.java:93`). O código, o campo e o texto da tarefa automatizada não mudam. Teste novo em `ActivityRulesTest` (linha 49).
   - Em `validation-parity`, mudei oito mensagens em seis arquivos (`demo-1-v2`, `demo-2-v1`, `demo-3-v1` com três, `demo-4-v1`, `demo-5-v1` e `rule-node-ports-and-operation`), todas de `send-message` sem `activityType` e sem `messageRef`. As cinco de tarefa automatizada ficaram.
3. **`apps/backend/process/README.md:39`**: a semântica corrente é a 4, com o que ela liga e o link do ADR 0057.

**Correção de uma afirmação minha.** A primeira versão deste retorno dizia que nenhum histórico tinha `eventOutputs`. A busca foi em texto puro, e os dados dos históricos estão em base64. Decodificados, o `errors.json` tem. A conclusão não muda, pelo motivo dado no item 1 da seção anterior.

## Decisões

| #   | Questão                                                   | Opções                                                        | Escolhida                                                                         | Por quê e fonte                                                                                                                   |
| --- | --------------------------------------------------------- | ------------------------------------------------------------- | --------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Atributo de dados da Message                              | `itemRef`; `structureRef`                                     | `itemRef`                                                                         | D07 do desenho; XSD `tMessage` (especificação, L5574-5579)                                                                        |
| 2   | Prazo de retenção na declaração                           | entrar já; entrar com a F5                                    | F5                                                                                | campo sem efeito seria conceitual; quem guarda a mensagem é a F5 (D18). A leitura é estrita: hoje `retention` é recusado          |
| 3   | Semântica e catálogo                                      | subir; manter                                                 | semântica 4 (`runsMessageEvents()`) e catálogo 6, agora com 22 tipos              | D29 e seção 4.2 do desenho, que já põe `receive-task` na versão 6. Uma versão já publicada não consegue conter mensagem declarada |
| 4   | Data Output da tarefa de recebimento                      | a chave comum do bloco (`key`); `eventOutputs`; campo próprio | campo próprio `outputKey`                                                         | 07:07-115 exige poder não ter Data Output, e a `key` é sempre sugerida; `eventOutputs` pede uma definição, que a tarefa não tem   |
| 5   | Envio com mensagem e atividade juntas                     | publicar as duas; recusar                                     | recusar (`message-with-activity`); se o rascunho trouxer as duas, vale a mensagem | D21: um envio só; a operação que chama com a mensagem chega na F7                                                                 |
| 6   | `messageRef` na tarefa automatizada                       | pôr; não pôr                                                  | não pôr                                                                           | a ServiceTask só tem `operationRef` (F7); a seção 4.2 lista os dois blocos juntos, e o pedido só cita a tarefa de envio           |
| 7   | Atividade e conexão no envio                              | manter `required`; passar a `conditional`                     | `conditional`                                                                     | o envio passa a ter dois modos. O painel não lê a exigência do catálogo (busca em `processos/`)                                   |
| 8   | A execução recebe o que ela mesma envia                   | sim, como o sinal; não                                        | não                                                                               | a mensagem vem de fora do Pool (L10896-10898)                                                                                     |
| 9   | Quem escolhe a espera pelo nome                           | entrada nova no interpretador; quem executa                   | quem executa, com `RunMessageWaits.of` e `awaits(nome)`                           | a contagem de esperas atravessa execuções; `awaits` é o ponto que a F5 estende com as chaves                                      |
| 10  | Mais de uma borda à espera da mesma mensagem na atividade | todas capturam; só uma                                        | só a primeira do desenho                                                          | a ocorrência é consumida uma vez (L20504-20511)                                                                                   |
| 11  | Resolução direta, sem nome, numa espera com mensagem      | aceitar; recusar                                              | recusar (`message-not-awaited`)                                                   | D19: a rota antiga vale para esperas sem `messageRef`                                                                             |
| 12  | Forma dos efeitos                                         | cinco efeitos soltos; um grupo selado                         | grupo `RunEffect.MessageEffect`                                                   | o `switch` da simulação tem 25 casos e o limite é 30                                                                              |
| 13  | Como avisar a atividade cancelada pela borda              | quem executa deduz; o efeito diz                              | `MessageCaught.cancelledActivities`, com as fichas                                | dá nome estável ao caso D23, também dentro de um subprocesso                                                                      |
| 14  | Como avisar a carga divergente                            | só o `NodeProblem` da F3; efeito com os campos                | mesma regra da F3, com o efeito `MessageMismatched`                               | a linha de log pede o nome da propriedade, e no `NodeProblem` ele só existe dentro do texto                                       |
| 15  | Ordem no mesmo Fim                                        | mensagem antes ou depois do sinal                             | mensagem, sinal, escalação e erro                                                 | o erro pode encerrar o escopo; a ordem que já existia fica igual                                                                  |
| 16  | Execução migrada parada numa tarefa de recebimento        | recusar; aceitar                                              | aceitar (`G/RunResume.java:68`)                                                   | é uma espera como a de evento. O lado do `run` não foi conferido por execução                                                     |
| 17  | Resposta da simulação                                     | estender `message`; tipo novo                                 | tipo novo `message-received`                                                      | mesmo padrão do `signal-received`; `message` continua a resolução direta                                                          |
| 18  | Borda na tarefa de recebimento                            | aceitar já; esperar a parte 2                                 | esperar                                                                           | o desenho da parte 2 lista `receive-task` entre os que passam a aceitar borda (`02-eventos-de-borda.md:433`)                      |

## Requisitos da F4

"Núcleo" é o que esta camada fez; a última coluna é o que falta.

| Requisito                       | Núcleo                                                              | Onde                                                                 | Fica para execução e painel         |
| ------------------------------- | ------------------------------------------------------------------- | -------------------------------------------------------------------- | ----------------------------------- |
| 01:01-030, 01:01-571, 01:01-649 | elemento Message                                                    | `G/MessageDeclaration.java`                                          | aba Mensagens; o símbolo no desenho |
| 01:01-279, 280, 455, 456, 457   | `id` e `name`                                                       | idem, `D/MessageDeclarationReader.java`                              | aba Mensagens                       |
| 01:01-458                       | estrutura, por `itemRef` (D07)                                      | `G/Declarations.java:133`                                            | idem                                |
| 01:01-284                       | `messageRef` opcional no rascunho                                   | `G/EventDefinition.java:124`                                         | seletor aceita vazio                |
| 01:01-466, 467, 468             | definição com `id` e `messageRef`; `operationRef` na F7             | `G/EventDefinition.java:124`                                         | seletor de definição                |
| 01:01-584                       | fim, lançamento, captura e borda; o início é da parte 3             | `G/NodeTypes.java:83-90`                                             | blocos e marcadores                 |
| 03:03-061                       | envio e recebimento ligados à Message; participantes na parte 16    | `G/RunMessageEvents.java`                                            | entrega entre execuções             |
| 03:03-062, 03:03-072            | carga conferida pelo ItemDefinition                                 | `G/RunPayloads.java:84`, `MessageCases`                              | log e medida da divergência         |
| 03:03-070                       | documentação e extensões                                            | `G/MessageDeclaration.java`                                          | edição na aba                       |
| 03:03-071                       | nome exigido e único                                                | `C/MessageDeclarationRules.java`                                     | texto do problema                   |
| 03:03-131                       | leitura e escrita em JSON; XML é da parte 14                        | `D/MessageDeclarationReader.java`, `D/MessageDeclarationWriter.java` | nada                                |
| 07:07-099                       | tarefa de envio com `messageRef`                                    | `G/MessageTasks.java`, `C/MessageRules.java`                         | propriedades do bloco               |
| 07:07-113                       | o Data Output usa a estrutura da mensagem, por construção           | `G/RunMessageCompiler.java`                                          | campo da chave                      |
| 07:07-115                       | sem chave, a carga não sai da tarefa                                | `G/RunPayloads.java:84`, `MessageCases`                              | nada                                |
| 07:07-116                       | `receive-task` com `messageRef`                                     | `G/NodeTypes.java:210`                                               | bloco na biblioteca                 |
| 10:10-008                       | não recebe o que envia; endereçada a uma ativação; correlação na F5 | `G/RunMessageEvents.java:36`, `MessageCases`                         | outbox e entrega                    |
| 10:10-200                       | envia e recebe no evento intermediário                              | `G/RunMessageCompiler.java`                                          | blocos                              |
| 10:10-202                       | continua o processo ou muda para a exceção                          | `G/RunMessageEvents.java`, `MessageCases`                            | entrega                             |
| 11:11-051                       | definição com os atributos de BaseElement                           | `G/EventDefinition.java:124`                                         | seletor                             |
| 11:11-052                       | `messageRef` exigido na publicação, ao enviar e ao esperar          | `C/MessageRules.java`                                                | texto do problema                   |

## Contratos para a execução e o painel

### Documento

```json
{
  "declarations": {
    "messages": [
      {
        "id": "pedido",
        "name": "pedido.recebido",
        "itemRef": "item-pedido",
        "documentation": [{ "text": "Chega do cliente." }],
        "extensionElements": {}
      }
    ],
    "eventDefinitions": [
      { "id": "d1", "type": "message", "messageRef": "pedido" }
    ]
  }
}
```

- `itemRef`, `documentation` e `extensionElements` podem faltar. Membro desconhecido é recusado. `messages` só é escrito, e só entra na forma canônica, quando há mensagem.
- `send-message`: `data.messageRef` e os dados em `data.inputMappings` (`{ id, key, expression }`, com `key` igual ao nome do campo da estrutura).
- `receive-task`: `data.messageRef` e `data.outputKey` (opcional).
- Eventos: `eventDefinitions`, `eventDefinitionRefs`, `eventInputs` e `eventOutputs`, como nos sinais.
- O dado recebido é lido em `etapas.<chave>.<campo>`.

### Catálogo (versão 6, 22 tipos)

- `receive-task` ("Receber mensagem"), depois de `send-message`: grupo de atividades, uma entrada, saída `out`, campos `description`, `messageRef` (`required`), `outputKey` e `milestone`. Não aceita borda nem tem `key`.
- `send-message` ganha `messageRef` (`conditional`), e `activityType` e `connectionId` passam a `conditional`.
- `eventDefinitionTypes` ganha `message` em `wait-event`, `throw-event`, `exception` e `end`.
- Tipo de campo novo: `message-reference`. `outputKey` é `data-key`.

### Tipos Java novos ou estendidos (construtores antigos mantidos)

- `MessageDeclaration(id, name, itemRef, documentation, extensionElements)`; `Declarations.messages`, `message(id)`, `messageOf(definition)` e `structureOf(message)`.
- `EventDefinition.Type.MESSAGE` e `MessageDefinition.of(id, messageRef)`.
- `NodeKind.RECEIVE_TASK`, `NodeField.MESSAGE_REF`, `NodeField.OUTPUT_KEY`, `FieldType.MESSAGE_REFERENCE`, `Semantics.runsMessageEvents()`.
- `MessageTasks`: `messageRefOf`, `messageOf`, `sendsMessage`, `publishes(node, semantics)` e `outputKeyOf`.
- `RunStep.messages` (`List<SentMessage(name, payload, mappings)>`), `RunStep.messageCatches` e `Boundary.messageCatches`; no `Catch`, `code` é o nome da mensagem.
- `RunMessageWaits.of(plan, state)` devolve `List<RunMessageWait(step, token, exception, message)>`, com `awaits(nome)`. `exception` é o id da borda, ou `null` quando a própria etapa espera.
- `RunStep.Waiting.MESSAGE` vale também para `receive-task`.

### Acontecimento

`RunEvent.MessageReceived(step, token, message, values)`. O construtor `(step, token)` continua sendo a resolução direta, sem nome.

### Efeitos (`RunEffect.MessageEffect`) e o `type` na simulação

```text
MessageSent(step, name, messageName, values)                                   message-sent
MessageCaught(step, token, name, exception, exceptionName, messageName,
              interrupting, cancelledActivities)                               message-caught
MessageMismatched(step, name, messageName, fields)                             message-mismatched
MessageWaitOpened(step, token, exception, messageName)                         message-wait-opened
MessageWaitClosed(step, token, exception, messageName)                         message-wait-closed
```

A etapa que recebe a própria mensagem sai como `StepResolved` com `ResolvedBy.MESSAGE`: na espera por evento, com a saída `received`; na tarefa de recebimento, com `exits` vazio. `MessageWaitClosed` sai também quando a mensagem foi recebida: é retirada sem mensagem só se o passo não tiver o `StepResolved` por `MESSAGE` ou o `MessageCaught` daquela ativação.

### Recusas e nomes para a observabilidade

| Caso                                                             | Nome estável                                                                                                                                                                                                   |
| ---------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A ativação deixou de esperar: a ficha já saiu                    | `unknown-token` (com `token`) ou `not-actionable` (sem ele)                                                                                                                                                    |
| A ativação existe e não espera aquela mensagem, ou veio sem nome | `message-not-awaited`                                                                                                                                                                                          |
| A execução terminou                                              | `not-running`                                                                                                                                                                                                  |
| Entrega repetida                                                 | o interpretador não conhece o `messageId`: quem executa deduplica **antes**. Numa espera ou borda que interrompe, a repetição daria `unknown-token`; numa borda que não interrompe, ela **capturaria de novo** |
| Carga divergente do ItemDefinition                               | efeito `MessageMismatched`, com os nomes dos campos; a etapa segue com os que servem                                                                                                                           |
| Borda que cancela atividade em curso                             | `MessageCaught` com `cancelledActivities` não vazio                                                                                                                                                            |

Como no sinal, propriedade obrigatória ausente e propriedade desconhecida na carga recebida não são apontadas; e, sem chave de saída, a carga não é conferida.

### Validação

| Código                         | Texto (depois do nome do bloco, quando é do nó)                                                                          | Campo                                          |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------- |
| `missing-message-name`         | Uma mensagem está sem nome.                                                                                              | declaração                                     |
| `repeated-message-name`        | Mais de uma mensagem se chama "X".                                                                                       | declaração                                     |
| `collection-message-structure` | A mensagem "X" precisa de uma estrutura que não seja uma coleção.                                                        | declaração                                     |
| `unknown-message`              | a mensagem escolhida não existe; na definição declarada, "A definição de evento "X" refere uma mensagem que não existe." | `messageRef`, `eventDefinitions` ou declaração |
| `missing-message-reference`    | escolha a mensagem que o bloco envia, que o bloco espera ou que a tarefa espera                                          | `eventDefinitions` ou `messageRef`             |
| `message-with-activity`        | escolha a mensagem ou a atividade; o envio de uma mensagem declarada não executa uma atividade                           | `messageRef`                                   |

Reaproveitados: `unknown-item-definition`, `duplicate-declaration-id`, `event-definition-not-allowed`, `event-input-without-structure`, `event-output-without-structure` (aviso), `unknown-payload-property`, `repeated-payload-property`, `missing-payload-property`, `payload-blank`, `payload-expression`, `data-key-format` e `data-key-repeated`. Na tarefa de envio o campo é `inputMappings`: o item é o id da entrada e, no campo que falta, o nome dele. Na tarefa de recebimento, os de chave apontam `outputKey`. Comparação de revisões: `kindLabel` "Mensagem".

### Simulação

Resposta `{ "type": "message-received", "step", "token?", "message", "values?" }`. A carga divergente aparece em `issues` com o código `payload-not-captured`.

### O que a execução precisa fazer

1. **Envio**: a cada `MessageSent`, gravar `run.message-sent.v1` na outbox, na mesma transação da projeção. Na entrega às esperas do workspace, **excluir a execução que enviou**.
2. **Esperas**: gravar e apagar as inscrições por `RunMessageWaits.of` (ou pelos dois efeitos de espera), também no cancelamento, que não passa pelo interpretador. `RunSubscriptions` continua só com sinais.
3. **Fatos de espera**: `StepOpened` com `waiting` `MESSAGE` vale para as duas esperas. É de mensagem a ativação que tem um `RunMessageWait` com `exception` nulo; sem isso, `waitsForSignal` (`InterpreterWorkflow.java:2261`) a abriria como espera de sinal.
4. **Entrega endereçada**: deduplicar por `messageId#activationId` e aplicar `MessageReceived(step, token, nome, valores)`. Pelo nome, procurar as esperas: exatamente uma entrega; nenhuma é `not_waiting`; várias é `ambiguous`.
5. **Retirada**: `withdrawalOf` (`InterpreterWorkflow.java:2422`) precisa tratar o `MessageCaught` que interrompe como interrupção, ao lado do `SignalCaught`.
6. **D23**: para cada ficha de `cancelledActivities`, cancelar a atividade, escrever o `WARN` e gravar o fato do efeito possível.
7. **Rota antiga de sinais**: numa espera com mensagem o interpretador recusa, e o workflow já devolve `activation_not_waiting` (`InterpreterWorkflow.java:1345`).
8. `EffectTranslation`, `EventBodies` e contratos para os efeitos novos; hoje eles caem no `default` de `viewsOf`.

### Entrada externa

A integração confere só a forma (objeto de valores simples) e publica nome e valores; a estrutura é conferida na execução que recebe.

### Painel

Aba Mensagens nas Definições; `message` no seletor de definição dos quatro eventos; `messageRef` no envio (excluindo a atividade) com o editor de dados sobre os campos da mensagem; bloco "Receber mensagem" com `messageRef` e `outputKey`; resposta `message-received` e os cinco efeitos na simulação; os códigos acima.

## Testes escritos (nenhum executado)

- `process-graph`: `InterpreterMessageEventsTest`, `MessageCases` (oito casos: 03:03-062, 07:07-115, 10:10-008 e 10:10-202, registrados em `ConformanceCases`), `MessageGraphs` (fixture) e acréscimos em `DeclarationsTest`, `NodeTypesTest`, `FieldValuesTest`, `SemanticsTest`, `InterpreterSignalEventsTest` e `InterpreterEscalationsTest`.
- `process-document`: `GraphDocumentMessageTest`.
- `process`: `MessageRulesTest` e acréscimos em `RevisionDiffTest`, `SimulationTest`, `AnalysisTest`, `SimulationReaderTest`, `SimulationResponseTest` e `NodeTypesResourceTest`.
- Mudaram por contrato: a contagem de tipos (21 para 22), a lista do catálogo e a exigência de atividade e conexão no envio (`NodeTypesTest`).

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless e replay. Só fiz uma checagem de texto por script (chaves, imports e linhas longas).
- Os valores esperados nos testes vêm da leitura do código.
- `openapi.yaml` e `node-types.json` foram editados à mão. O YAML e o JSON abrem; não comparei com o gerado.
- `GraphHashTest` não rodou: a garantia é a omissão de `messages` vazio.
- A migração para uma tarefa de recebimento só foi lida do lado do `run`.
- Os limites do Sonar (dependências por classe) não foram medidos.

## Pontos para quem orquestra

1. O ADR 0057 descreve a mensagem como "decidida e ainda não implementada" e o catálogo com 21 tipos; `docs/` não é desta camada.
2. O `check-legacy-name.mjs`, que reprovava o pedido desta fatia por um caminho absoluto, passa agora.

## Arquivos

- **`packages/process-graph`**: `README.md`. Novos em `G`: `MessageDeclaration`, `MessageTasks`, `RunListening`, `RunMessageCompiler`, `RunMessageEvents`, `RunMessageWait`, `RunMessageWaits`. Alterados em `G`: `ActivityBlocks`, `ActivityRules`, `Declarations`, `EventDefinition`, `FieldType`, `Interpreter`, `NodeField`, `NodeKind`, `NodeTypes`, `OfferedStep`, `RunCompiler`, `RunEffect`, `RunEvent`, `RunExpressions`, `RunFlow`, `RunPayloads`, `RunRefusal`, `RunResume`, `RunSettle`, `RunSignals`, `RunStep`, `RunSubscriptions`, `Semantics`. Fixtures: `MessageGraphs` (novo), `SignalGraphs`. Testes: os listados acima e `ConformanceCases`.
- **`packages/process-document`**: novos `MessageDeclarationReader`, `MessageDeclarationWriter` e `GraphDocumentMessageTest`; alterados `DeclarationReader` e `DeclarationWriter`.
- **`apps/backend/process`**: novos em `C`: `CanonicalMessages`, `MessageDeclarationRules`, `MessageRules`, `PayloadRules` (extraída de `EventRules`, sem mudar códigos nem textos). Alterados em `C`: `ActivityIssues`, `CanonicalDeclarations`, `DataRules`, `DeclarationRules`, `EventRules`, `FieldCheckRules`, `GraphValidator`, `NodeRules`, `RevisionDiff`, `Simulation`, `StepFieldRules`. Em `A`: `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationReader`. `openapi/openapi.yaml`, `src/test/resources/node-types.json` e os testes listados acima.
