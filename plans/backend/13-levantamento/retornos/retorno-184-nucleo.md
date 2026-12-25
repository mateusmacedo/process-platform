# F6 (issue #184), núcleo da correlação por contexto e por predicado: retorno

Situação: FINAL

Os cinco itens do pedido estão escritos, com teste. **Nada foi compilado, formatado nem testado**, e nada tem commit. Nenhum bloqueio: não toquei em `ProcessTable.java`, em `config/UseCases.java` nem fora da lista, e nenhuma assinatura que existia mudou.

Abaixo, `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`, `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`, `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`. As linhas são as de antes do `spotlessApply`.

## Para conferir antes da execução e do painel

1. **O que torna uma espera "por predicado".** A especificação usa o termo uma vez (L20029) e não diz como declará-lo, e o desenho também não. Adotei: é por predicado a espera em que casa ao menos uma chave **com assinatura**, porque a assinatura "é usada para correlacionar as mensagens com os dados do processo" (L7403-7406). Não há campo novo para a pessoa marcar. Se a ideia era uma escolha explícita na tela, muda só `Candidate.readsContext` (`G/MessageCorrelation.java:57`) e a declaração.
2. **O dado que ainda não existe conta como expressão que falha.** Pela decisão das 00:56, a chave fica sem valor, e não livre. Consequência: a espera que abre antes de a etapa lida rodar só recebe a mensagem endereçada, com o problema do nó, até o dado aparecer. Quem liga a chave a um dado que a própria mensagem traz nunca a recebe pelo nome.
3. **O painel de hoje recusa a simulação inteira** quando ela traz a chave calculada: `toCorrelationUpdated` exige `step` e `messageName` (`apps/frontend/backoffice/src/shared/api/process-simulation-event-readers.ts:214`) e devolve `null`, e com um efeito `null` o `toTrail` descarta a trilha (`process-simulation-trail-readers.ts:289`). Só acontece com assinatura declarada, que a tela ainda não cria. O leitor precisa mudar na camada de painel desta fatia.

## Decisões

| #   | Questão                                                      | Opções                                                                            | Escolhida                                                               | Por quê e fonte                                                                                                                                                               |
| --- | ------------------------------------------------------------ | --------------------------------------------------------------------------------- | ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Que espera é por predicado                                   | a que tem chave com assinatura; um campo novo na espera ou na assinatura          | a primeira                                                              | item 1 acima; a D26 fixa os campos da assinatura, e nenhum é esse                                                                                                             |
| 2   | Os dois mecanismos na mesma mensagem                         | só os predicados; os predicados e a única espera por chave com o mesmo valor      | os dois                                                                 | L4530: "two, non-exclusive correlation mechanisms". A espera livre fica de fora quando alguém tem o mesmo valor, como na D03                                                  |
| 3   | Predicado que casa e, ao mesmo tempo, chave comum ambígua    | não entregar a ninguém; entregar aos predicados e apontar a ambiguidade           | entregar e apontar (`Recipients.byKey` fica `AMBIGUOUS`)                | a ambiguidade é das esperas por chave; para as outras não há instância errada (D20)                                                                                           |
| 4   | Como a natureza da chave chega a quem entrega                | campo novo em `RunKeyCriterion`; valor novo em `Binding`                          | valor novo, `CONTEXT`                                                   | a persistência grava o `binding` pelo nome (`CorrelationEntries.java:122`) e passa a levá-lo sem mudança. Nenhum `switch` do `run` é exaustivo sobre `Binding`                |
| 5   | Resultado novo em `CorrelationResult`                        | criar um; reusar `MATCHED`                                                        | reusar                                                                  | o `switch` de `MessageResult.java:49` do `run-core` é exaustivo: um valor novo quebraria a compilação                                                                         |
| 6   | Quando recalcular                                            | a cada gravação de dado; no fim do passo e antes de conferir uma mensagem enviada | a segunda                                                               | o estado só sai do interpretador no fim do passo, e o ponto de extensão da F5 é o `RunFlow.close`. O envio no meio do passo precisa do dado que o mesmo passo gravou          |
| 7   | Mensagem enviada ou recebida preenche a chave com assinatura | preencher enquanto os dados não a calculam; nunca                                 | nunca                                                                   | D04 (o valor é o que o vínculo produz) e a decisão das 00:56. Preencher exigiria gravar a origem em `RunKeyValue`, cuja forma não muda                                        |
| 8   | Mensagem enviada com valor diferente do que os dados dizem   | não apontar; apontar como na F5                                                   | apontar (`correlation-mismatch`)                                        | 02:02-087. Na recebida, não se aponta: a própria mensagem pode ter mudado o dado                                                                                              |
| 9   | O efeito da mudança                                          | efeito novo; `CorrelationUpdated` com origem nova                                 | `CorrelationUpdated`, origem `CONTEXT`, com `messageName` nulo          | é o ponto de extensão que a F5 deixou. `step` e `name` são nulos na própria execução, porque a mudança é dos dados; na simulação de uma versão chamada, são os do subprocesso |
| 10  | Chave que fica sem valor                                     | avisar sempre; avisar só quando há espera aberta                                  | só com espera: a que abre assim e a que perde o valor depois de aberta  | no início quase toda chave ligada a dados está sem valor, e avisar seria ruído. A perda com a espera aberta não teria aviso nenhum pela regra da F5                           |
| 11  | Duas assinaturas da mesma chave; vínculo faltando            | aceitar; recusar na publicação                                                    | recusar as duas                                                         | L4556-4557: um vínculo por propriedade. Com vínculo faltando, a chave ficaria livre                                                                                           |
| 12  | Chave sem propriedade usada só por uma assinatura            | aceitar; recusar                                                                  | recusar, com o código que já existe                                     | D01, opção A: "quando um evento, uma tarefa ou uma assinatura a usa"                                                                                                          |
| 13  | Tipo do dado lido contra o tipo da propriedade, na validação | conferir; deixar para a execução                                                  | deixar                                                                  | `OfferedStep` só tem os nomes dos dados, e as expressões vizinhas também não conferem o tipo (`C/DataRules.java`). Na execução, o valor de outro tipo é falta de valor        |
| 14  | Propriedade com estrutura                                    | só campos; aceitar também `etapas.<bloco>` inteiro                                | aceitar                                                                 | é a regra da F5 para `mensagem` inteira                                                                                                                                       |
| 15  | Semântica e catálogo                                         | subir; manter                                                                     | manter 4 e 6                                                            | D29: só sobe o que muda o já publicável. A leitura estrita recusava o membro, nenhum campo de nó mudou, e a semântica 4 ainda não foi para a `main` com a F5                  |
| 16  | Onde mora a validação                                        | tudo em `CorrelationRules`; classe própria chamada por ela                        | `CorrelationSubscriptionRules`, chamada em `C/CorrelationRules.java:81` | `CorrelationRules` já tem 350 linhas                                                                                                                                          |

## Contratos para a execução e o painel

### Documento

```json
{
  "declarations": {
    "correlationSubscriptions": [
      {
        "id": "sub-1",
        "correlationKeyRef": "key-pedido",
        "bindings": [
          {
            "correlationPropertyRef": "prop-numero",
            "dataPath": "etapas.pedido.numero",
            "language": "urn:process-platform:expression:cel"
          }
        ]
      }
    ]
  }
}
```

- Podem faltar: `bindings`, `language`, o `id` do vínculo, `documentation` e `extensionElements` (nos dois elementos). Membro desconhecido é recusado; ausente é CEL, e `cel` vira o URI.
- `dataPath` lê `etapas.<bloco>.<dado>` do **processo principal**. Dado de dentro de um subprocesso chega pelas saídas dele. `entrada` e `mensagem` não existem ali.
- O membro só é escrito e só entra na forma canônica com conteúdo: o hash das versões publicadas não muda.
- O prazo da mensagem (`retention`) e `MessageRetention.expiresAt` são os da F5, sem mudança.

### Tipos Java (construtores antigos mantidos)

- Declarações: `CorrelationSubscription(id, correlationKeyRef, bindings, documentation, extensionElements)`, com `bindingFor(propriedade)`; `CorrelationPropertyBinding(id, correlationPropertyRef, dataPath, language, documentation, extensionElements)`; `Declarations.correlationSubscriptions` e `correlationKey(id)`.
- Compilado: `RunLevel.keySubscriptions`, lista de `RunKeySubscription(key, name, sources)`, com `Source(property, name, type, dataPath)`. Vazia sem assinatura.

### Estado e espera

- `RunState.keys` não mudou de forma. A chave com assinatura tem registro **desde o início**: `values` preenchido, ou vazio com os nomes em `failed`. Por isso `correlationKeys[].missing` da leitura da execução pode vir preenchido antes de qualquer espera.
- `RunMessageWait.keys`: `RunKeyCriterion.Binding` ganhou `CONTEXT` (valor calculado pelos dados). Sem valor, é `WITHOUT_VALUE`, e nunca `OPEN`.

### Casamento

```java
MessageCorrelation.recipients(Map<String, Object> payload,
    List<Candidate<T>> candidates, ExpressionEngine engine) // Recipients<T>

record Recipients<T>(List<T> byPredicate, List<String> predicateKeys,
    Choice<T> byKey) { List<T> all(); CorrelationResult result(); }
```

- `all()`: quem recebe, sem repetição. O tamanho é a contagem de esperas alcançadas.
- `result()`: `MATCHED` com alguém por predicado; senão, o de `byKey`, que então olhou todas as esperas e explica por que ninguém recebe.
- Com alguém por predicado, `byKey` é `MATCHED` (mais uma recebe), `AMBIGUOUS` (as por chave não recebem, e é preciso avisar) ou `UNMATCHED`.
- `match` e `choose` seguem iguais. `choose` trata duas esperas por predicado como ambíguas: até a execução trocar para `recipients`, ninguém recebe errado, mas também não há entrega a várias.

### Efeitos e problemas do nó

| O quê                                  | Nome estável                                                   | Quando                                                                                  |
| -------------------------------------- | -------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `CorrelationUpdated`, origem `CONTEXT` | `correlation-updated`, `origin: "context"`                     | a chave ganhou ou trocou de valor pelos dados; nada quando o valor é o mesmo            |
| `CorrelationNotEvaluated`              | `correlation-not-evaluated`, com os **nomes** das propriedades | a espera abriu sem o valor, ou o perdeu depois de aberta; uma vez, com o problema do nó |
| `CorrelationMismatched`                | `correlation-mismatched` e o problema `correlation-mismatch`   | a mensagem enviada leva outro valor                                                     |

Nenhum traz o valor. A quantidade de esperas alcançadas é `Recipients.all().size()`.

### Validação

`itemId` é o id da assinatura, ou `assinatura.propriedade`. "Sujeito" é `A assinatura da chave de correlação "K"`, e "Onde", `O vínculo da propriedade "P" na assinatura da chave "K"`.

| Código                              | Texto                                                                                                    | `itemId`               |
| ----------------------------------- | -------------------------------------------------------------------------------------------------------- | ---------------------- |
| `unknown-correlation-key`           | Uma assinatura de correlação refere uma chave que não existe.                                            | assinatura             |
| `repeated-correlation-subscription` | A chave de correlação "K" tem mais de uma assinatura.                                                    | assinatura             |
| `unknown-correlation-property`      | (Sujeito) refere uma propriedade que não existe.                                                         | assinatura.propriedade |
| `repeated-correlation-binding`      | (Sujeito) tem mais de um vínculo para a propriedade "P".                                                 | assinatura.propriedade |
| `correlation-binding-outside-key`   | (Sujeito) tem um vínculo para "P", que não é uma propriedade dela.                                       | assinatura.propriedade |
| `missing-correlation-binding`       | (Sujeito) precisa de um vínculo para a propriedade "P".                                                  | assinatura.propriedade |
| `correlation-binding-language`      | (Onde) está numa linguagem que a plataforma não calcula; use CEL.                                        | assinatura.propriedade |
| `correlation-binding-blank`         | (Onde) está sem expressão.                                                                               | assinatura.propriedade |
| `correlation-binding-expression`    | (Onde): (motivo).                                                                                        | assinatura.propriedade |
| `correlation-key-without-property`  | (texto novo) A chave de correlação "K" é usada por uma assinatura e precisa de ao menos uma propriedade. | chave                  |

Todos são erros. `unknown-correlation-property` já existia para a chave. `duplicate-declaration-id` passa a olhar as assinaturas. Na comparação de revisões, o `kindLabel` é "Assinatura de correlação", e o nome é o id, porque o elemento não tem nome (Tabela 8.34).

### O que a execução precisa fazer

1. **Entrega a várias**: em `PublishMessage.choose`, trocar por `recipients` e entregar a cada uma de `all()`. O destino gravado (`MessageDestinations`) guarda uma espera só e precisa aceitar várias. A que recusa não pode desfazer as que receberam, nem levar a mensagem a ser guardada quando alguma recebeu.
2. **Linha e medida**: uma linha só, com `all().size()`, que também vai em `MessageDeliveries`; com `byKey` ambígua ao lado de predicados, o `WARN` da ambígua.
3. **Inscrição**: nada a mudar na forma; `CONTEXT` vai e volta pelo nome. `withKeys` e `withListeners` comparam o estado e já projetam a mudança (`MessageExchange.java:285` e `:262`).
4. **`LearnedKeys.fill`** parte de "o valor que a execução já tem não muda mais". Com assinatura, muda: a mensagem na fila que altera o dado deixa a seguinte conferida contra o valor antigo. O interpretador confere de novo ao aplicar, quando ela já não pode ser guardada.
5. **Guardadas**: `match` devolve `MATCHED` para o predicado, e a primeira espera que abrir leva a mensagem. Se uma guardada deve ir a várias que abram depois, é decisão da execução; o núcleo não a toma.
6. `correlation-context.json` nas duas listas de replay. Sem assinatura, estado e efeitos são os da F5.

### O que a tela precisa fazer

As assinaturas e os vínculos na aba Correlação; os códigos acima; o leitor da simulação com `step`, `name` e `messageName` nulos e `origin` `context` (item 3 do começo); o texto da chave que mudou pelos dados; e a chave sem valor na execução desde o início.

### Para as fatias seguintes

- **F7 e F8**: nada muda para elas.
- **F9**: as `correlationKeys` da colaboração referem ids de chave; a assinatura continua sendo do processo. O componente dela em `Declarations` fica depois de `correlationSubscriptions`.
- **Parte 11**: a captura no início do subprocesso de evento só precisa entrar nas esperas (`RunMessageWaits`); critério, recusa e casamento já vêm do escopo (`RunCorrelations.criteriaOf`).
- **Parte 17**: o dono do valor calculado sai de `RunContextKeys.refresh` (`G/RunContextKeys.java:25`), hoje a execução ou a versão chamada na simulação.

## Requisitos da F6

"Caso" é o caso na suíte `ContextCorrelationCases`; "Resta", o que falta nas outras camadas.

| Requisito                       | Núcleo                                                                                              | Caso | Resta                                 |
| ------------------------------- | --------------------------------------------------------------------------------------------------- | ---- | ------------------------------------- |
| 02:02-079                       | todas as chaves da mensagem precisam casar (`MessageCorrelation.match`)                             | sim  | entrega                               |
| 02:02-090, 02:02-115, 02:02-117 | o critério vem dos dados (`G/RunContextKeys.java`), ao lado da chave aprendida                      | 090  | entrega e tela                        |
| 02:02-091, 02:02-116, 04:04-144 | `CorrelationSubscription` no processo, zero ou várias, uma por chave; `missing-correlation-binding` | não  | tela                                  |
| 02:02-092                       | `CorrelationPropertyBinding`, com a expressão conferida                                             | não  | tela                                  |
| 02:02-093, 02:02-118            | chave composta calculada e recalculada (`G/RunFlow.java:302`)                                       | sim  | regravar a inscrição (já projetada)   |
| 02:02-119                       | uma expressão por propriedade (`G/RunKeyExtraction.java:41`)                                        | sim  | tela                                  |
| 02:02-120, 02:02-123            | os dois são `BaseElement`: id, documentação e extensões                                             | não  | tela                                  |
| 02:02-121, 02:02-122            | `correlationKeyRef` obrigatório e `bindings` de zero a várias no rascunho                           | não  | tela                                  |
| 02:02-124, 02:02-125            | `dataPath` e `correlationPropertyRef` obrigatórios na leitura                                       | não  | tela                                  |
| 02:02-126                       | no início, a chave sem vínculo é livre e a com vínculo é calculada (D03)                            | sim  | projeção no início                    |
| 02:02-127, 02:02-128            | a mudança do dado muda o critério, também da espera aberta, sem reabri-la                           | sim  | regravar a inscrição (já projetada)   |
| 07:07-237, 08:08-197            | `MessageCorrelation.recipients` devolve todas as que servem                                         | sim  | entrega a várias                      |
| 10:10-325                       | a borda usa o mesmo critério e a mesma recusa da tarefa                                             | sim  | entrega                               |
| 11:11-153                       | provado que a captura **dentro de um subprocesso** correlaciona como a tarefa de recebimento        | sim  | o subprocesso de evento é da parte 11 |

O 11:11-153 não está atendido: o caso prova o mecanismo, e não o gatilho do subprocesso de evento. Conferi que os 12 ids existem em `requirements.tsv`.

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless e Sonar. Fiz só uma checagem de texto por script (chaves, parênteses, imports e linhas longas), e o `check-legacy-name` passa.
- Os valores esperados nos testes vêm da leitura do código.
- A leitura de `etapas.<bloco>` inteiro pelo CEL real: o teste da validação usa o falso, e não há teste na `process-cel`, que não mudou.
- O `openapi.yaml` foi editado à mão (`CorrelationUpdated`, `:200`); o gerado prevalece.
- A ida e volta de `CONTEXT` pela persistência e pelo Jackson do Temporal: é leitura de código.

## Pontos para quem orquestra

- `docs/` não é desta camada: o ADR 0057 (linha 112) ainda põe a correlação por contexto em "Decidido e ainda não implementado", e o ADR 0019 pode citar o `dataPath`.
- Nos arquivos da base, as linhas novas vêm logo depois das chaves. `DeclarationWriter` e `CanonicalDeclarations` não mudaram: quem escreve as assinaturas são `CorrelationDeclarationWriter` e `CanonicalCorrelations`.
- `CorrelationGraphs` (fixture) ganhou um método e manteve os que o `run` usa.

## Arquivos

- **process-graph**, criados: `CorrelationSubscription`, `CorrelationPropertyBinding`, `ExpressionLanguage`, `RunKeySubscription`, `RunContextKeys`; fixture `SubscriptionGraphs`; testes `ContextCorrelationCases`, `InterpreterContextCorrelationTest`. Alterados: `Declarations`, `RetrievalExpression`, `MessageCorrelation`, `RunCompiler`, `RunCorrelationCompiler`, `RunCorrelations`, `RunEffect`, `RunFlow`, `RunKeyCriterion`, `RunKeyExtraction`, `RunKeyValue` (comentário), `RunLevel`, `Semantics` (comentário), `ExpressionEngine` (comentário); fixture `CorrelationGraphs`; testes `ConformanceCases`, `DeclarationsTest`, `MessageCorrelationTest`; `README.md`.
- **process-document**, criado: `GraphDocumentSubscriptionTest`. Alterados: `DeclarationReader`, `CorrelationDeclarationReader`, `CorrelationDeclarationWriter`.
- **process** (core), criados: `CorrelationSubscriptionRules`, `CorrelationSubscriptionRulesTest`. Alterados: `CanonicalCorrelations`, `CorrelationRules`, `DeclarationRules`, `ExpressionFinding`, `GraphValidator`, `RevisionDiff`; testes `GraphHashTest`, `RevisionDiffTest`, `SimulationTest`.
- **process** (aplicação), alterados: `SimulationEffectResponse`, `SimulationResponseTest`, `openapi/openapi.yaml`, `README.md`.
- **process-cel**: nada.
