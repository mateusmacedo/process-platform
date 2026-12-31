# R0a (#279, backend): assinaturas

## Antes de rodar o Gradle: a árvore não compila

Três `switch` exaustivos, sem `default`, ficam fora da minha lista. Não os editei (regras-comuns: mudança fora do escopo é relatada).

| Arquivo                                                                                                                              | Linha a aplicar                                                                                                       | Quem           |
| ------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------- | -------------- |
| `apps/backend/assistance/consumer/src/main/java/.../consumer/adapters/in/tool/ObservedSuggestionTools.java` (`readingsOf`, linha 75) | `case EDIT_DEADLINE -> List.of();`                                                                                    | quem orquestra |
| `apps/backend/assistance/src/main/java/.../adapters/in/rest/ErrorMapper.java` (`statusOf`, linha 78)                                 | trocar `case CONTEXT_TOO_LARGE -> UNPROCESSABLE;` por `case CONTEXT_TOO_LARGE, ADVANCED_EXPRESSION -> UNPROCESSABLE;` | quem orquestra |
| `apps/backend/assistance/core/src/test/java/.../core/domain/model/SharedDesignTest.java:116`                                         | `case EDIT_DEADLINE -> new SuggestionSelection(<nodeId de um bloco com prazo>, "", "");`                              | qa             |

Não rodei Gradle, `nx` nem `spotlessApply`: a compilação foi conferida só por leitura.

## O que rodar, nesta ordem

1. Aplicar as linhas da tabela acima.
2. `spotlessApply` em `assistance-core` e `process-graph`: há Javadoc e quebras de linha que não passaram pelo formatador.
3. Compilar `assistance-core` (com `testClasses`), `assistance`, `assistance-consumer`, `assistance-persistence` e `process-graph`.

Conformidade conferida contra as assinaturas: `reading` só tem `branch` e `field` (o `readFieldRule` sem raiz basta), e os operadores de `writing` são os oito de `ComparisonOperators.CODES`. A recusa de `requireFor` roda no construtor de `SuggestionRequest` (`SuggestionRequest.java`, no construtor compacto), então os `switch` com UOE não são alcançados por pedido.

## Assinaturas

Caminhos relativos a `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/`; `model/` é `domain/model/`.

| Onde                                                          | Assinatura                                                                                         | Semântica para o teste                                                                                                                                                                                                                                |
| ------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `model/SuggestionIntent.java:29`                              | `EDIT_DEADLINE("editDeadline", UPDATE_PROCESSES, {SET_DEADLINE})`                                  | R2: exige `nodeId`; só aceita `setDeadline`                                                                                                                                                                                                           |
| `model/SuggestionSelection.java:38`                           | `requireFor` recusa `EDIT_DEADLINE`                                                                | Hoje: `invalid_input`, campo `intent`, "Intenção desconhecida.", como antes. R2 troca por exigir `nodeId` (`selection.nodeId`)                                                                                                                        |
| `model/OperationType.java:25`                                 | `SET_DEADLINE("setDeadline")`, no fim                                                              | R2: `nodeId` e `value` = `"2 days"`; 1 a 999 e unidade; `dueIn` em tarefa e aprovação, `deadline` na espera sem timer; o resto é `out_of_contract`                                                                                                    |
| `model/OperationType.java:47`                                 | `codes()` sem `setDeadline`                                                                        | R2 tira o filtro; hoje a operação é `out_of_contract` na forma                                                                                                                                                                                        |
| `model/ProposalReview.java:134`                               | `requireMeaning` recusa `SET_DEADLINE`                                                             | `out_of_contract` até o R2                                                                                                                                                                                                                            |
| `model/ProposalReview.java:36`                                | `ProposalReview(SuggestionIntent, SuggestionSelection, Graph, ExpressionEngine)`                   | Lança `UnsupportedOperationException("GH-279")`. R2: a regra que `check` (ramo) ou `checkFormRule` (campo) recusa vira `out_of_dialect`. É a entrada do teste com o substituto da porta                                                               |
| `model/SuggestionFailure.java:28`                             | `OUT_OF_DIALECT("out_of_dialect")`                                                                 | motivo de sugestão sem proposta                                                                                                                                                                                                                       |
| `AssistanceError.java:32` e `:143`                            | `Code.ADVANCED_EXPRESSION("advanced_expression")`, `advancedExpression()`                          | Erro do pedido, 422 (depois da linha do `ErrorMapper`): "Esta regra foi escrita à mão e a assistência não a altera." R2: lançado no `RequestSuggestion`                                                                                               |
| `model/UnguaranteedData.java:16`                              | `record UnguaranteedData(String nodeId, String branchId, String dataNodeId, String dataKey)`       | decisão, ramo, bloco do dado e chave                                                                                                                                                                                                                  |
| `model/Proposal.java:34`                                      | último componente `List<UnguaranteedData> unguaranteedData`; o construtor de 7 argumentos continua | Vazio hoje. **R2**: preencher na conferência e gravar e ler em `ProposalWriter` e `ProposalContract.readStored` (hoje `toValues()` não o grava)                                                                                                       |
| `model/BrazilianAmount.java:18`                               | `static Optional<String> canonical(String written)` (pacote)                                       | "1.000,00", "mil", "R$ 1.000" e "1.000" dão `1000`; "999,99" dá `999.99`; vazio em "1000.5", "1.00", "mil e quinhentos". Lança UOE                                                                                                                    |
| `model/BrazilianAmount.java:23`                               | `static String inPortuguese(String canonical)`                                                     | "999.99" dá "999,99". Lança UOE                                                                                                                                                                                                                       |
| `model/ConditionWriting.java:50`                              | `public static String write(String reference, String fieldType, String operator, String value)`    | `reference` é `etapas.<bloco>.<dado>`, `formulario.<chave>` ou `linha.<chave>`; `fieldType` é o código do tipo (`number`, `checkbox`, `computed`...); `filled` e `empty` usam `value` vazio. Cobre os `writing` do arquivo de conformidade. Lança UOE |
| `model/ConditionWriting.java:55`                              | `public static Optional<Condition> readCondition(String)`                                          | `Condition(stepKey, dataKey, operator, value)`; vazio se não é comparação simples. UOE                                                                                                                                                                |
| `model/ConditionWriting.java:63`                              | `public static Optional<Presence> readPresence(String expression, String root)`                    | `Presence(path, filled)`; no ramo, `path` é `<stepKey>.<dataKey>`. UOE                                                                                                                                                                                |
| `model/ConditionWriting.java:68`                              | `public static Optional<FieldRule> readFieldRule(String)`                                          | só a raiz `formulario`; `Comparison(name, operator, value)` ou `Presence`. UOE                                                                                                                                                                        |
| `packages/process-graph/.../domain/model/GraphPaths.java:124` | `public static Set<String> alwaysBefore(Graph graph, String nodeId)`                               | União só na `PARALLEL_JOIN`, interseção nas demais; o evento de borda não conta o hospedeiro. UOE                                                                                                                                                     |

`value` lido: `String`, `Boolean` ou `Double` (`1000.00` e `1000` são iguais).

Porta: nenhuma nova. Reusa `ExpressionEngine` da `process-graph` (desenho 2.5).

## Testes existentes afetados (até o R2)

- `SharedDesignTest.java:116`: não compila (tabela acima). Depois, falha em `EDIT_DEADLINE` com UOE (`SharedDesign.java:74`).
- `ModelInputTest` (`instructsEveryIntentToTreatTheInputAsData` e `allowsAWayAroundAnApprovalOnlyWhenThePersonAsks`): falham em `EDIT_DEADLINE` com UOE (`ModelInstructions.java:71`).
- `PartToolTest.offersEveryOperationToWhoeverDescribesAProcess` (linha 32): falha, porque conta `OperationType.values().length + 7` e `describeProcess` não oferece `setDeadline`. No R2 volta a passar.
- Não conferido: outros testes fora dos que usam `@EnumSource` e `values()`.

## Decisões

| Questão                                               | Opções                                                                          | Escolhida                                            | Por quê                                                                                                      |
| ----------------------------------------------------- | ------------------------------------------------------------------------------- | ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------ |
| `editDeadline` já conhecida por `SuggestionIntent.of` | aceitar; recusar em `requireFor`; não criar a constante                         | recusar em `requireFor`, com o texto da desconhecida | nada muda para quem chama hoje e nada é gravado; o qa precisa da constante                                   |
| `describeProcess` e `setDeadline`                     | manter `allOf`; excluir até o R2                                                | excluir (`complementOf`)                             | com `allOf` o modelo receberia hoje a ferramenta `set_deadline`                                              |
| `setDeadline` na forma do contrato                    | deixar em `codes()`; filtrar até o R2                                           | filtrar                                              | a forma enviada ao modelo não muda                                                                           |
| `switch` de `SharedDesign` e `ModelInstructions`      | recusa de domínio; UOE                                                          | UOE                                                  | inalcançável, porque `requireFor` recusa antes; o teste falha pelo motivo "sem comportamento"                |
| Onde entra a porta de expressão                       | sobrecarga em `ProposalReview`; novos componentes nos casos de uso; classe nova | sobrecarga em `ProposalReview`                       | não mexe nas raízes de composição; o R2 liga `Suggestion`, o parar e o consumidor                            |
| Escritor                                              | um método por forma (ramo, campo, presença); um `write` com a referência        | um `write`                                           | cobre `branch`, `field` e `subfield` do arquivo de conformidade, com o valor em texto como a operação o traz |
| Número lido                                           | `BigDecimal`; `Double`                                                          | `Double`                                             | igualdade sem escala, como o `FieldType.NUMBER`                                                              |
| Conflito "compila" x "nada de `consumer/`"            | editar fora da lista; não criar as constantes; relatar as linhas                | relatar                                              | regra comum do time; avisei o team-lead por mensagem, sem resposta até o fim do passo                        |

## Para os outros papéis

- **R0c (frontend)**: `editDeadline`, `setDeadline`, `out_of_dialect`, `advanced_expression` (422) e `unguaranteedData[] = {nodeId, branchId, dataNodeId, dataKey}`. O campo ainda não sai na API: o `ProposalView` (`src/main`) é do R2.
- **OpenAPI**: não editei. Nenhuma assinatura deste passo aparece nele; muda no R2, pelo build.
- **R1 (qa)**: o `core` precisa ler o JSON de conformidade no classpath de teste (`core/build.gradle`, fora da minha lista).
- **R2**: tratar também `ChangedSteps.INSIDE_A_STEP`, `ProposedDesign`, a instrução de `EDIT_DEADLINE` e os ramos da seção 2.2.
- **Desenho**: a seção 2.4 diz que o `DecimalFormat` não serve de filtro e a M3 fala em "leitor próprio sobre o `DecimalFormat`". Não muda a assinatura.
- **Achado do qa (R0d, nº 1)**: o `readFieldRule` do painel aceita expressão avançada; a decisão de quem orquestra define o comportamento do leitor Java.
