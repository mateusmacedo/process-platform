# Retorno do backend: passo 3.1 (opção citada na expressão), #352

**Nada foi compilado nem testado** (Gradle, `nx`, `javac` e JUnit ficaram fora, como no pedido). Sem commit.

Caminhos curtos: `CEL` = `packages/process-cel/src/main/java/dev/processplatform/process/cel`, `PG` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain`, `PRC` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `APP` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest`.

## Arquivos alterados

- `packages/process-graph`: `PG/port/out/ExpressionEngine.java` (assinatura combinada), `PG/model/OfferedStep.java` (`drawnResults` novo; `subfieldKeys` público).
- `packages/process-cel`: `CEL/DataReferences.java` (referências e comparações na mesma caminhada; `of` devolve `Checked`), `CEL/CelExpressionEngine.java`.
- `process-core`: `ChoiceOptions.java` (novo), `ExpressionFinding`, `DataContext`, `DataRules`, `BoundaryTimeRules`, `CandidateExpressionRules`, `CorrelationRules`, `CorrelationSubscriptionRules`, `FieldVisibilityRules`, `PresentationRules`, `RepetitionDataRules`, `ScriptRules`.
- `process`: `APP/PublicationRefusals.java` (novo), `APP/VersionsResource.java`.

`ExpressionEngine.Checked` manteve o construtor curto `Checked(references)`: os dublês de `testFixtures` e `test` continuam compilando.

## Onde vale (conferido por leitura, não executado)

| Lugar                                                                                                                        | Onde a conferência entra                                              |
| ---------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------- |
| Condição de ramo, valor inicial, entradas e saídas de subprocesso, entradas de atividade, mensagem enviada e carga de evento | `PRC/DataRules.java:547` (`checked`), via `ExpressionFinding.java:55` |
| Candidato e pessoa da unidade                                                                                                | `PRC/CandidateExpressionRules.java:73`                                |
| Assunto e prioridade (os textos calculados da tarefa)                                                                        | `PRC/PresentationRules.java:91`                                       |
| Tempo de borda, espera e início                                                                                              | `PRC/BoundaryTimeRules.java:132` e `:150`                             |
| Origem e condição de conclusão da repetição                                                                                  | `PRC/RepetitionDataRules.java:116`                                    |
| Script                                                                                                                       | `PRC/ScriptRules.java:87` e `:90`                                     |
| Regra de exibição (topo; lê também o grupo por macro)                                                                        | `PRC/FieldVisibilityRules.java:55` e `:71`                            |
| Assinatura de correlação                                                                                                     | `PRC/CorrelationSubscriptionRules.java:146`                           |
| Extração de chave da mensagem (`CorrelationRules`)                                                                           | **não se aplica**: só lê `mensagem`, que não tem campo de escolha     |
| Automação do quadro                                                                                                          | fora, como no desenho                                                 |

Condição do subcampo ainda não existe (passo 3.2). Quando nascer, usa `ChoiceOptions` e precisa do caminho `linha.<campo>`, que este passo não cria.

`run` não revalida: a conferência fica só no `process-core` e roda na validação e na publicação.

## Decisões

| Questão                                   | Opções                                                                 | Escolhida                                                                                                                                                               | Porquê / fonte                                                                                       |
| ----------------------------------------- | ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| Forma de `Comparison.path`                | lista de nomes; texto unido por ponto                                  | texto com ponto                                                                                                                                                         | a assinatura combinada diz `String path`; mesmo separador de `CorrelationRules`                      |
| `Checked` antigo                          | atualizar os dublês; construtor curto                                  | construtor curto                                                                                                                                                        | `testFixtures` é do qa                                                                               |
| Comparação sem caminho certo              | emitir; não emitir                                                     | não emitir: índice, concatenação, função sobre o dado, caminho contra caminho, `"a" in campo`, lista com elemento que não é constante, item solto de lista (`t == "a"`) | emitir a mais bloquearia publicação válida                                                           |
| `filter(...)` encadeado e `cel.bind`      | ignorar; seguir o caminho                                              | seguir: o `filter` devolve itens da própria lista, e o nome do `cel.bind` vale o dado                                                                                   | evita escapar em silêncio; `cel.bind` é laço sobre lista vazia (`CelBindingsExtensions`, cel 0.13.1) |
| Semântica do `matches`                    | método novo na porta; `java.util.regex`; avaliar pela porta que existe | `engine.evaluate("entrada.opcao.matches(entrada.padrao)")`, com opção e padrão como dados                                                                               | mesmo motor, sem escape de literal, sem mudar a porta                                                |
| `matches` que o motor não calcula         | aceitar; recusar                                                       | recusar (`choice-option`)                                                                                                                                               | a expressão falharia na execução                                                                     |
| Onde entra                                | regra separada que repete a lista de lugares; ponto comum              | `ExpressionFinding`, com as opções no `DataContext`                                                                                                                     | cada lugar já passa por ele; uma lista paralela divergiria                                           |
| Precedência                               | antes dos erros de dado; depois                                        | erro de escrita e de dado primeiro, depois a opção, depois o aviso                                                                                                      | a opção só faz sentido num dado que existe; é erro, então passa na frente do aviso                   |
| Item nos lugares que só apontavam o bloco | `ofNode`; `ofNodeItem`                                                 | `ofNodeItem` com `subject`, `priority`, `script`, `source`, `completion`                                                                                                | o pedido pede nó e item, e evita chave repetida no mesmo bloco                                       |
| Um problema por item                      | um por opção; o primeiro                                               | o primeiro                                                                                                                                                              | mesma regra "um problema por expressão"                                                              |
| Opções comparadas                         | como escritas; aparadas e sem as vazias                                | aparadas e sem as vazias                                                                                                                                                | é o que o `run` compila (`RunFieldCompiler.optionsOf`)                                               |
| Nome da medida                            | constante em `MetricLines` (`packages/outbox`); no adaptador           | `PublicationRefusals` no adaptador, propriedade `code`                                                                                                                  | `outbox` está fora dos meus arquivos; mover é uma linha                                              |

## Observabilidade

Não havia nada igual: `RequestRefusals` conta recusa de permissão (`APP/../config/UseCases.java:102`). Agora `Publication refused code=<código> count=<n>` em INFO e a medida `PublicationRefusals` por código, para todo `invalid_graph` da publicação (não só `choice-option`), sem mensagem, expressão nem valor. A validação do rascunho não registra (não é recusa de pedido).

## Testes e sabotagem de uma linha

| Comportamento (teste)                                                                 | Arquivo                                 | Antes → depois                                                                                                                                                                     |
| ------------------------------------------------------------------------------------- | --------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Operadores e lados (`CelComparisonsTest.readsTheTextComparedByEachOperator`)          | `CEL/DataReferences.java`               | `compareWithText(operator, sides.get(1), sides.get(0), locals);` → apagar                                                                                                          |
| `in` (`readsEveryTextOfAListInTheWrittenOrder`)                                       | idem                                    | `add(Operator.IN, data, literals, locals);` → apagar                                                                                                                               |
| Subcampo por macro (`namesTheSubfieldByThePathOfTheGroup`)                            | idem                                    | `inside.put(loop.iterVar(), elementOf(loop.iterRange(), locals));` → `inside.put(loop.iterVar(), Local.UNKNOWN);`                                                                  |
| O que fica de fora (`leavesOutWhatDoesNotCompareADataWithAWrittenText`)               | idem                                    | `if (path.isEmpty() \|\| (itemOfList && written.size() == 1)) {` → `if (path.isEmpty()) {` (só morde com item solto de lista, que o teste atual não cobre: a lista dele é literal) |
| Opção que falta (`refusesTheMissingOptionInEveryPlace`)                               | `PRC/ExpressionFinding.java`            | `return missing.isPresent() ? missing : warning;` → `return warning;`                                                                                                              |
| Maiúscula e exatidão (`refusesTheRenamedTheRemovedAndTheOtherCase`)                   | `PRC/ChoiceOptions.java`                | `!options.contains(literal)` → `options.stream().noneMatch(literal::equalsIgnoreCase)`                                                                                             |
| Funções de texto (`refusesTheComparisonThatNoOptionSatisfies`)                        | idem                                    | `.noneMatch(` → `.anyMatch(`                                                                                                                                                       |
| Subcampo (`refusesTheMissingOptionOfASubfield`)                                       | idem                                    | `} else if (field.isGroup()) {` → `} else if (false) {`                                                                                                                            |
| `matches` (`ChoiceOptionResourceTest.publishesTheConditionThatCitesAnExistingOption`) | idem                                    | `&& Boolean.TRUE.equals(value);` → `&& Boolean.FALSE.equals(value);`                                                                                                               |
| Regra de exibição (lugar `form rule`)                                                 | `PRC/FieldVisibilityRules.java`         | `..., places, place), choices);` → `..., places, place), ChoiceOptions.none());`                                                                                                   |
| Assinatura de correlação (lugar `correlation subscription`)                           | `PRC/CorrelationSubscriptionRules.java` | `context.choices())` → `ChoiceOptions.none())`                                                                                                                                     |
| Saída de subprocesso (lugar `subprocess output`)                                      | `PRC/DataRules.java`                    | `.withChoices(choicesOf(inner));` → `;`                                                                                                                                            |
| Log da recusa (`logsTheRefusalByItsCodeWithoutTheExpressionNorTheValue`)              | `APP/VersionsResource.java`             | `.invoke(refused -> PublicationRefusals.record(...))` → apagar o par `onFailure`/`invoke`                                                                                          |

Sem teste hoje (para o qa): a medida `PublicationRefusals`; `filter` encadeado; `cel.bind` com nome de dado; `matches` no núcleo (o `ComparingExpressions` devolve `NotEvaluated` em `evaluate`, então ali todo `matches` recusa); item solto de lista.

Os `assertEquals(new Checked(...))` antigos (`CelExpressionEngineTest:206` e `:250`, `CelScriptTest:58`) seguem valendo pela leitura: nenhuma dessas expressões compara dado com texto.

## Rodar (quem orquestra)

1. `./gradlew --no-daemon :process-graph:spotlessApply :process-cel:spotlessApply :process-core:spotlessApply :process:spotlessApply`
2. `./gradlew --no-daemon :process-graph:test :process-cel:test :process-core:test :process:test`
3. `./gradlew --no-daemon :task:testClasses :run:testClasses :run-worker:testClasses :board:testClasses` (implementam ou usam a porta).

## Depende de outro papel

- Frontend: o código `choice-option` chega em nó e item; `subject`, `priority`, `script`, `source` e `completion` são itens novos.
- Arquiteto: ADR 0019 (opções). Conferir se a medida nova entra em painel.
