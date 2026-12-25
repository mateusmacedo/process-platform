# F5 (issue #183), núcleo da correlação por chave: retorno

Situação: FINAL

Worktree `.claude/worktrees/GH-182`, sobre `f6d7091b7`, sem commit. **Nada foi compilado, formatado nem testado.** Nenhum bloqueio: não toquei em `ProcessTable.java`, em `config/UseCases.java` nem fora da lista, e nenhum construtor que existia saiu.

Abaixo, `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`, `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`, `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`. As linhas são as de antes do `spotlessApply`.

## Para decidir antes da execução

1. **Prazo da mensagem que vem de fora.** Quem envia de dentro da plataforma declara a `Message`, e o prazo vai em `MessageSent.retention`. A publicada pela entrada externa (`run.message-publication-requested.v1`) não tem declaração de quem envia, e sem espera não há processo que diga o prazo. É o caso principal da D18: a resposta de um sistema externo que chega antes da espera. O núcleo dá o prazo da declaração de quem recebe (`RunLevel.retentionOf`, `G/RunLevel.java:82`). Opções: A, guardar a de fora pelo teto (30 dias), e a espera que abre só aceita a que ainda está no prazo da declaração dela; B, um prazo opcional no pedido da integração; C, não guardar a de fora. Recomendo a A: atende à D18 sem campo novo. O custo é a linha de vencimento sair só no teto.
2. **`MISMATCHED` já existe com outro sentido.** Em `MessageResult.java:11` do `run-core`, `mismatched` é a carga fora da estrutura (F4). O desenho usa a mesma palavra para a chave divergente. Recomendo um valor próprio, `correlation_mismatch`.

## Decisões

| #   | Questão                                                               | Opções                                                                          | Escolhida                                                                    | Por quê e fonte                                                                                                                                                                                       |
| --- | --------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Que chaves uma mensagem leva                                          | todas as do processo; só as que têm expressão para ela em todas as propriedades | só as completas (`G/RunCorrelationCompiler.java`)                            | 02:02-098. Pela metade é erro de validação, para a espera não casar só pelo nome sem ninguém saber                                                                                                    |
| 2   | Mensagem com uma chave boa e outra que falha na extração              | entregar pela boa; não entregar                                                 | não entregar                                                                 | é o que a decisão das 00:56 manda. O 02:02-083 (ao menos uma chave) continua atendido: a mensagem que não leva a segunda chave não declara expressão para ela. Só o campo opcional vazio fica barrado |
| 3   | Mensagem que não leva chave num processo que tem chaves               | erro; aviso; nada                                                               | aviso `message-without-correlation-key`                                      | 02:02-083 pede ao menos uma, e a D20 aceita a mensagem sem chave                                                                                                                                      |
| 4   | Quando uma chave está "usada" (D01)                                   | sempre; quando o processo envia ou espera alguma mensagem                       | quando troca mensagens, em qualquer nível                                    | a chave é da colaboração definicional do processo (D26)                                                                                                                                               |
| 5   | "Não casa" e "divergente"                                             | um resultado só; dois                                                           | dois: divergente é uma chave que casa e outra que não                        | valor diferente é o normal quando há várias execuções à espera; um `WARN` para cada uma seria ruído                                                                                                   |
| 6   | Espera que não extrai a chave, ou em que ela diverge, com outra livre | entregar à livre; barrar                                                        | barrar, se nenhuma casa exatamente                                           | a mensagem pode ser da primeira; D20 exclui a entrega à instância errada                                                                                                                              |
| 7   | Mensagem enviada com outro valor numa chave já preenchida             | não enviar; trocar o valor; enviar e apontar                                    | enviar, guardar o valor e apontar (`correlation-mismatch`)                   | 02:02-087 manda coincidir, e o interpretador não tem como segurar o envio. Uma execução com várias conversas é da parte 17                                                                            |
| 8   | Mensagem endereçada a uma espera cuja chave ficou sem valor           | recusar; aceitar                                                                | aceitar, e ela preenche a chave                                              | decisão das 00:56: a pessoa pode entregar pela tela                                                                                                                                                   |
| 9   | Chaves da versão chamada, na simulação                                | dividir com a mãe; dono próprio                                                 | dono próprio, com o endereço do subprocesso                                  | na execução ela é filha, com estado próprio; com o mesmo id de chave, a simulação acusaria divergência que não existe                                                                                 |
| 10  | Onde os efeitos novos entram                                          | em `MessageEffect`; grupo próprio                                               | grupo próprio, `CorrelationEffect`                                           | o `switch` de `MessageViews.java:32` do worker é exaustivo sobre `MessageEffect`: um caso novo quebraria a compilação do `run`. `viewsOf` tem `default`                                               |
| 11  | Linguagem da expressão                                                | texto livre; URI                                                                | URI `urn:process-platform:expression:cel`; ausente é CEL, e `cel` vira o URI | D11, e a D14 do desenho da parte 14 (`14-dados.md`)                                                                                                                                                   |
| 12  | Limites do prazo                                                      | sem teto; com teto                                                              | de 1 minuto a 30 dias, em ISO 8601                                           | o desenho escreve `PT24H`. O teto é o prazo com que a entrega guarda a espera escolhida (retorno da execução da F4, decisão 1): guardada por mais tempo, a mensagem poderia sair duas vezes           |
| 13  | Motivo da falha de extração                                           | o texto da linguagem; só o nome da propriedade                                  | só o nome                                                                    | o texto do CEL cita a chave ausente (`FailureMessages.java`), que numa leitura por índice pode ser um valor da carga                                                                                  |
| 14  | Texto em branco como valor de chave                                   | valor; sem valor                                                                | sem valor                                                                    | 02:02-086 pede todos os campos preenchidos; vazios casariam entre si                                                                                                                                  |
| 15  | Propriedade com tipo de estrutura                                     | recusar; aceitar                                                                | aceitar: o valor é o objeto com os campos                                    | D02 admite o id de um `ItemDefinition`                                                                                                                                                                |
| 16  | Semântica e catálogo                                                  | subir; manter                                                                   | semântica 4, com `Semantics.correlatesMessages()`, e catálogo 6              | seções 4.2 e 4.8 e D29. Nenhum campo de nó mudou, e a leitura estrita da F4 recusava estes membros                                                                                                    |
| 17  | Valor das chaves na resposta da simulação                             | não mostrar; mostrar                                                            | mostrar, em `correlations`                                                   | sem ele, quem simula não entende a recusa. São dados de exemplo da própria pessoa                                                                                                                     |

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
        "retention": "PT24H"
      }
    ],
    "correlationProperties": [
      {
        "id": "prop-numero",
        "name": "Número do pedido",
        "type": "number",
        "retrievalExpressions": [
          {
            "messageRef": "pedido",
            "messagePath": "mensagem.numero",
            "language": "urn:process-platform:expression:cel"
          }
        ]
      }
    ],
    "correlationKeys": [
      {
        "id": "key-pedido",
        "name": "Pedido",
        "correlationPropertyRefs": ["prop-numero"]
      }
    ]
  }
}
```

- Podem faltar: `retention`, `name`, `type`, `language`, o `id` da expressão, `documentation` e `extensionElements` (nos três elementos). Lista ausente vale vazia. Membro desconhecido é recusado.
- `type`: `text`, `number`, `date`, `boolean` ou o id de uma estrutura. Sem ele, serve qualquer valor simples.
- Os três membros só são escritos, e só entram na forma canônica, quando há conteúdo: o hash das versões publicadas não muda.
- A expressão lê só `mensagem`. Uma leitura simples é `mensagem.<campo>`.

### Tipos Java (construtores antigos mantidos)

- Declarações: `CorrelationProperty`, `RetrievalExpression`, `CorrelationKey`; `MessageDeclaration.retention`; `Declarations.correlationProperties`, `correlationKeys` e `correlationProperty(id)`.
- Prazo: `MessageRetention.expiresAt(Instant arrivedAt, String retention)` devolve `Optional<Instant>` (`G/MessageRetention.java:52`); `MessageRetention.of`, `MIN` e `MAX`.
- Porta: `ExpressionEngine.MESSAGE_ROOT`, `checkMessagePath` e `Scope.ofMessage`.
- Compilado: `RunLevel.messageTerms` (`RunMessageTerms(message, retention, keys)`) e `RunLevel.retentionOf(nome)`; `RunCorrelationKey(id, name, parts)`, com `Part(property, name, type, messagePath)`.

### Estado, com o dono

`RunState.keys` é uma lista de `RunKeyValue(owner, key, values, failed)`:

```json
[
  {
    "owner": { "kind": "RUN", "ref": null },
    "key": "key-pedido",
    "values": { "prop-numero": 7.0 },
    "failed": []
  },
  {
    "owner": { "kind": "RUN", "ref": null },
    "key": "key-loja",
    "values": {},
    "failed": ["Código da loja"]
  }
]
```

- Chave livre: sem registro. Preenchida: `values` pelo id da propriedade. Extração que falhou: `values` vazio e `failed` com os nomes.
- `owner.ref` só é preenchido na simulação de uma versão chamada. A parte 17 acrescenta um valor a `RunKeyOwner.Kind`.
- `ResumeEntry.keys` leva os valores na migração e falta (`null`) na entrada antiga. Valor cujas propriedades não são as da chave no destino vale como chave sem valor.

### Espera e casamento

- `RunMessageWait` ganhou `keys`: `List<RunKeyCriterion(key, binding, values, failed)>`, com `binding` `OPEN`, `FILLED` ou `WITHOUT_VALUE`. Vazio: casa só pelo nome. É o que a inscrição precisa gravar, porque basta sem o desenho.
- `MessageCorrelation.match(Map<String, Object> payload, List<RunKeyCriterion> criteria, ExpressionEngine engine)` devolve `Match(result, keys, properties)` (`G/MessageCorrelation.java:92`).
- `MessageCorrelation.choose(payload, List<Candidate<T>>, engine)` devolve `Choice<T>(result, targets, keys, properties)`, com `chosen()` (`:142`). `keys` e `properties` são nomes.

| `CorrelationResult` | `value()`              | Quando                                   | O que a entrega faz                                      |
| ------------------- | ---------------------- | ---------------------------------------- | -------------------------------------------------------- |
| `MATCHED`           | `matched`              | uma chave preenchida casa                | entrega                                                  |
| `WILDCARD`          | `wildcard`             | todas livres, uma espera só              | entrega                                                  |
| `BY_NAME`           | `by_name`              | a mensagem não leva chave, uma espera só | entrega                                                  |
| `UNMATCHED`         | `unmatched`            | ninguém serve                            | guarda, se há prazo                                      |
| `KEY_WITHOUT_VALUE` | `key_without_value`    | só há esperas com chave sem valor        | guarda, se há prazo                                      |
| `MISMATCHED`        | `correlation_mismatch` | uma chave casa e outra não               | não entrega nem guarda; `WARN` com `keys` e os `targets` |
| `KEY_NOT_EXTRACTED` | `key_not_extracted`    | a mensagem não traz uma chave declarada  | não entrega nem guarda; `WARN` com `properties`          |
| `AMBIGUOUS`         | `message_ambiguous`    | mais de uma candidata                    | não entrega; `WARN` com `targets.size()` e `keys`        |

### Efeitos, recusas e problemas do nó

```text
MessageSent(..., retention)                                                       message-sent
CorrelationUpdated(step, name, messageName, owner, key, keyName, origin)          correlation-updated
CorrelationMismatched(step, name, messageName, keys)                              correlation-mismatched
CorrelationNotEvaluated(step, name, messageName, properties)                      correlation-not-evaluated
```

- `origin` é `SENT` ou `RECEIVED`. O nome à direita é o `type` na simulação.
- `NodeProblem`: `correlation-not-evaluated` (no envio e na espera que abre sem o valor) e `correlation-mismatch` (no envio).
- Recusas de `MessageReceived`: `correlation-mismatch` ("Esta mensagem é de outra execução: o valor não é o mesmo em Pedido.") e `correlation-not-extracted` ("A mensagem não traz um valor que sirva em Número do pedido."). Constantes em `RunRefusal`.
- A troca de valor não fecha nem reabre a espera: não saem `MessageWaitClosed` e `MessageWaitOpened`.
- Nenhum deles traz o valor. Ele está no estado, em `RunMessageWait.keys` e, como parte da carga, em `MessageSent.values` e `MessageReceived.values`.

### Validação

Todos na declaração: `itemId` é o id dela ou os ids ligados por ponto. Os que têm `X` citam nomes.

| Código                               | Texto                                                                                                                          | `itemId`                   |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ | -------------------------- |
| `message-retention`                  | A mensagem "X" precisa de um prazo de retenção de 1 minuto a 30 dias.                                                          | mensagem                   |
| `repeated-correlation-property-name` | Mais de uma propriedade de correlação se chama "X".                                                                            | propriedade                |
| `unknown-correlation-type`           | A propriedade de correlação "X" precisa ser texto, número, data, verdadeiro/falso ou uma estrutura de dados do processo.       | propriedade                |
| `collection-correlation-type`        | A propriedade de correlação "X" precisa de uma estrutura que não seja uma coleção.                                             | propriedade                |
| `missing-retrieval-expression`       | A propriedade de correlação "X" precisa de uma expressão que tire o valor de uma mensagem.                                     | propriedade                |
| `repeated-retrieval-expression`      | A propriedade de correlação "X" tem mais de uma expressão para a mesma mensagem.                                               | propriedade.mensagem       |
| `unknown-message`                    | A propriedade de correlação "X" refere uma mensagem que não existe.                                                            | propriedade.mensagem       |
| `retrieval-expression-language`      | A expressão que tira "X" da mensagem "Y" está numa linguagem que a plataforma não calcula; use CEL.                            | propriedade.mensagem       |
| `retrieval-expression-blank`         | A expressão que tira "X" da mensagem "Y" está vazia.                                                                           | propriedade.mensagem       |
| `retrieval-expression`               | A expressão que tira "X" da mensagem "Y": (motivo).                                                                            | propriedade.mensagem       |
| `correlation-type-mismatch`          | A expressão que tira "X" da mensagem "Y" lê o campo "Z", que não é do tipo da propriedade.                                     | propriedade.mensagem       |
| `repeated-correlation-key-name`      | Mais de uma chave de correlação se chama "X".                                                                                  | chave                      |
| `repeated-correlation-property`      | A chave de correlação "X" tem a mesma propriedade mais de uma vez.                                                             | chave.propriedade          |
| `unknown-correlation-property`       | A chave de correlação "X" refere uma propriedade que não existe.                                                               | chave.propriedade          |
| `correlation-key-without-property`   | A chave de correlação "X" vale para as mensagens do processo e precisa de ao menos uma propriedade.                            | chave                      |
| `incomplete-correlation-key`         | A chave de correlação "X" está incompleta na mensagem "Y": falta a expressão da propriedade "Z".                               | chave.propriedade.mensagem |
| `message-without-correlation-key`    | (aviso) A mensagem "X" não leva nenhuma chave de correlação do processo; ela só é entregue quando uma única execução a espera. | mensagem                   |

`duplicate-declaration-id` passa a olhar propriedades e chaves, mas não o `id` das expressões. Na comparação de revisões, `kindLabel` é "Propriedade de correlação" ou "Chave de correlação".

### Simulação

A resposta `message-received` não mudou; a mensagem passa a ser conferida pelas chaves, e a recusa sai em `issues`. `SimulationResponse.correlations[]` traz `key`, `step` (nulo na própria execução), `values` e `failed`.

### O que a execução precisa fazer

1. **Inscrição**: gravar `RunMessageWait.keys` no item e regravá-lo quando os valores mudam. `MessageExchange.withListeners` (`:188`) já percebe a mudança, porque compara `RunMessageWait` inteiro, mas `MessageSubscription` e `MessageListening.added` comparam sem as chaves.
2. **Entrega**: em `PublishMessage.choose`, trocar a contagem por `MessageCorrelation.choose`, com as execuções de fora do remetente. O `run-core` já enxerga a `process-graph` (`build.gradle:14`); o `ExpressionEngine` precisa ser injetado, e o worker tem a `process-cel`.
3. **Retenção**: gravar com `MessageRetention.expiresAt`. Ao abrir a inscrição, conferir as guardadas do nome com `match` e entregar a que tiver `result.delivers()`, na ordem de chegada e com `matched` antes das livres. O critério entre duas que servem é da execução: o núcleo não o decide.
4. **Corrida**: a chave pode mudar entre a escolha e o update. O interpretador confere de novo e recusa com `correlation-mismatch`, que a execução precisa registrar.
5. **Efeitos**: hoje `CorrelationEffect` cai no `default` de `viewsOf`. Pelo desenho, `CorrelationUpdated` não tem linha de log; os outros dois têm, só com nomes.
6. **`MessageSent.retention`** precisa ir em `run.message-sent.v1`.
7. **Migração**: preencher `ResumeEntry.keys`. O `RunMigrationAnalyzer` (`:254`) usa o construtor antigo, e a execução migrada perderia as chaves.

### O que a tela precisa fazer

Aba Correlação nas Definições (propriedades com tipo e uma expressão por mensagem, e chaves); o prazo na mensagem; os códigos acima; os três efeitos e `correlations` na simulação; as chaves da execução, com o nome tirado das definições pelo id.

### Ponto de extensão da F6

- Todo valor entra por `RunFlow.keepKey` (`G/RunFlow.java:119`), e todo critério sai de `RunCorrelations.criteriaOf` (`G/RunCorrelations.java:69`).
- O cálculo pelos dados (`dataPath`) entra em `RunFlow.close`, antes de `announceMessageWaits` (`G/RunFlow.java:299`): roda no início e depois de todo passo. `RunEffect.KeyOrigin` ganha o valor da nova origem.
- A chave que falhar no `dataPath` usa `RunKeyValue.withoutValue`, e o resto já funciona.
- A correlação por predicado é uma escolha que devolve várias esperas, ao lado de `choose`.

## Requisitos da F5

"Núcleo" é o que esta camada fez; "resta", o que falta nas outras.

| Requisito                                  | Núcleo                                                                          | Resta                                |
| ------------------------------------------ | ------------------------------------------------------------------------------- | ------------------------------------ |
| 01:01-036, 02:02-074                       | declarações, casamento e estado                                                 | execução e painel                    |
| 02:02-073, 02:02-075, 02:02-076, 05:05-005 | `MessageCorrelation.choose` acha a execução pelo dado de negócio                | inscrição com as chaves e entrega    |
| 02:02-077, 10:10-321                       | tarefa e evento passam por `RunMessageEvents` (`:34` e `:146`)                  | nada no núcleo                       |
| 02:02-078                                  | decidida em execução; `RunMessageWait.keys` muda com o estado                   | regravar a inscrição                 |
| 02:02-080                                  | `RunCorrelationCompiler`: da mensagem às chaves                                 | tela                                 |
| 02:02-081                                  | o mecanismo por chave                                                           | o por contexto é da F6               |
| 02:02-082, 02:02-089, 02:02-098            | uma `RetrievalExpression` por mensagem; `incomplete-correlation-key`            | tela                                 |
| 02:02-083                                  | aviso `message-without-correlation-key`; recusa `correlation-not-extracted`     | registro na entrega                  |
| 02:02-084, 02:02-097, 02:02-102            | chave composta, comparada inteira                                               | tela                                 |
| 02:02-085, 02:02-105, 02:02-129            | `RunCorrelations.learn` (`:118`), no envio e no recebimento                     | projeção do efeito                   |
| 02:02-086                                  | só vale com todas as propriedades (`RunKeyExtraction.complete`)                 | nada no núcleo                       |
| 02:02-087, 02:02-104, 02:02-106            | `RunCorrelations.refusalOf` (`:97`) e `match`                                   | registro da divergência              |
| 02:02-088, 02:02-107                       | a chave livre é preenchida por mensagem posterior                               | projeção do efeito                   |
| 02:02-099, 02:02-108, 02:02-112            | os três são `BaseElement`: id, documentação e extensões                         | tela                                 |
| 02:02-100, 02:02-109                       | `name` opcional, e o id aparece no lugar                                        | tela                                 |
| 02:02-101                                  | `correlationPropertyRefs` de zero a muitas, conforme a D01                      | tela                                 |
| 02:02-103                                  | o valor enviado é o que reconhece a volta                                       | carga em `run.message-sent.v1`       |
| 02:02-110                                  | `RunKeyType` e as validações de tipo                                            | tela                                 |
| 02:02-111, 02:02-113, 02:02-114            | `retrievalExpressions` obrigatória, com `messageRef` e `messagePath` conferidos | tela                                 |
| 05:05-077, 05:05-079, 05:05-080            | dois processos trocam mensagens pela chave, provado no interpretador            | entrega real; fluxos são da F9       |
| 05:05-078, 05:05-081                       | cada processo tem o próprio tipo e expressão; só os campos da chave contam      | tela                                 |
| 07:07-236, 08:08-196                       | no máximo uma recebe; mais de uma é ambígua                                     | recusa na entrega                    |
| 10:10-006                                  | mensagem vai a uma captura, sinal a todas                                       | compensação e cancelamento: parte 13 |

Os 23 casos estão em `CorrelationCases` (24 casos, dois do 02:02-105), registrados em `ConformanceCases`. Conferi que os 23 ids existem em `requirements.tsv`.

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless e Sonar. Fiz só uma checagem de texto por script (chaves, imports e linhas longas), e `check-legacy-name` e `check-instructions` passam.
- Os valores esperados nos testes vêm da leitura do código.
- O `openapi.yaml` foi editado à mão e abre; não comparei com o gerado. A posição dos esquemas novos segue a ordem alfabética.
- `GraphHashTest` não rodou: a garantia é a omissão dos membros vazios.
- O replay dos históricos do worker. Sem chave declarada, o estado e os efeitos não mudam; é leitura, não execução.
- A serialização de `ResumeEntry.keys` pelo Jackson do Temporal e da persistência.
- A leitura de `mensagem` inteira como estrutura pelo CEL tem teste escrito, sem execução.

## Pontos para quem orquestra

- `docs/` não é desta camada: o ADR 0057 ainda põe a retenção e a correlação em "Decidido e ainda não implementado", e o ADR 0019 não cita a raiz `mensagem`.
- Nos seis arquivos da base, as linhas novas vêm logo depois das mensagens. `CanonicalDeclarations.base` passou a omitir o id ausente, que só a expressão de extração tem.

## Arquivos

- **process-graph**, criados: `CorrelationKey`, `CorrelationProperty`, `RetrievalExpression`, `MessageRetention`, `CorrelationResult`, `MessageCorrelation`, `RunCorrelationCompiler`, `RunCorrelationKey`, `RunCorrelations`, `RunKeyCriterion`, `RunKeyExtraction`, `RunKeyOwner`, `RunKeyType`, `RunKeyValue`, `RunMessageTerms`; fixture `CorrelationGraphs`; testes `CorrelationCases`, `InterpreterCorrelationTest`, `MessageCorrelationTest`, `MessageRetentionTest`, `RunKeyTypeTest`. Alterados: `Declarations`, `Interpreter`, `MessageDeclaration`, `PayloadValues`, `ResumeEntry`, `RunCompiler`, `RunEffect`, `RunFlow`, `RunLevel`, `RunMessageEvents`, `RunMessageWait`, `RunMessageWaits`, `RunRefusal`, `RunState`, `Semantics`, `ExpressionEngine`; fixtures `RunDriver` e `ScriptedExpressions`; testes `ConformanceCases`, `DeclarationsTest`, `SemanticsTest`, `ExpressionScopeTest`; `README.md`.
- **process-document**, criados: `CorrelationDeclarationReader`, `CorrelationDeclarationWriter`, `GraphDocumentCorrelationTest`. Alterados: `DeclarationReader`, `DeclarationWriter`, `MessageDeclarationReader`, `MessageDeclarationWriter`.
- **process-cel**, alterados: `CelExpressionEngine`, `CelExpressionEngineTest`, `README.md`.
- **process** (core), criados: `CanonicalCorrelations`, `CorrelationRules`, `CorrelationRulesTest`. Alterados: `CanonicalDeclarations`, `CanonicalMessages`, `DeclarationChange`, `DeclarationRules`, `GraphValidator`, `MessageDeclarationRules`, `RevisionDiff`, `Simulation`, `SimulationResult`; testes `MessageRulesTest`, `RevisionDiffTest`, `SimulationTest`.
- **process** (aplicação), alterados: `SimulationEffectResponse`, `SimulationEffectTypes`, `SimulationResponse`, `SimulationResponseTest`, `openapi/openapi.yaml`, `README.md`.
