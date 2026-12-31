# Retorno: backend, R2 da GH-279

## O que precisa de atenção

1. **Um teste existente deve falhar.** `ProposalReviewTest.java:84` manda `"1000.50"` num dado numérico, e a R1 e o desenho (seção 2.4) mandam recusar número com ponto decimal (`ProposalReviewRulesTest.java:57` recusa `"1000.5"` e `"1.00"`). Segui o desenho. Correção proposta, no teste: `"1000,50"`. Não editei teste.
2. **Nada foi compilado nem testado.** O pedido proíbe Gradle, e teste Java só roda por ele.
3. **Roteiros de ajuste só valem com os identificadores do caso de referência** (`n2`, `n3`/`b1`, `f3`, `n4`). O painel gera identificadores aleatórios ao aplicar a proposta (`materialize-state.ts:58`), então a conferência pela tela precisa do desenho importado com esses identificadores.

## O que foi feito

- **Valor em português:** `BrazilianAmount`, com normalização em `ProposalReview` (ramo, regra e exemplos), na resposta inteira e na entrada por partes.
- **Condição:** `ConditionWriting` escreve e lê; `RequestSuggestion` recusa a expressão escrita à mão com `advanced_expression` (a checagem está em `OpenLevel.requireReadableRule`, chamada por `Suggestion.requested`, antes da vaga).
- **Conferência:** `out_of_dialect`, duas regras para o mesmo alvo, `setDeadline` e `unguaranteedData`.
- **`editDeadline`:** seleção, recorte, instruções, ferramenta e diferença por bloco.
- **Grafo:** `GraphPaths.alwaysBefore`.
- **API:** `ProposalView.unguaranteedData`.
- **Consumidor:** `CelExpressionEngine` em `Answering`, `unguaranteedData=N` na linha `Suggestion answered`, `AdjustmentScripts`.

## Decisões

| Questão                                          | Opções                                                                                | Escolhida                                    | Por quê                                                                                               |
| ------------------------------------------------ | ------------------------------------------------------------------------------------- | -------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| Onde normalizar o número                         | em `ProposalContract.read` e `SuggestedParts` (letra do desenho); em `ProposalReview` | `ProposalReview`                             | o tipo do dado só se conhece com o desenho; a proposta gravada nunca é relida como texto em português |
| `"1000.50"`                                      | regra especial que o aceite; seguir o desenho                                         | seguir o desenho                             | nenhuma regra simples aceita `1000.50` e recusa `1000.5` e `1.00`                                     |
| Formas aceitas além dos testes                   | só as dos testes; aceitar `1,5 mil` e `R$1.000`                                       | aceitar                                      | são leituras sem dúvida                                                                               |
| Dois prazos para o mesmo bloco num ajuste        | aceitar; recusar                                                                      | recusar (`out_of_contract`)                  | mesma ambiguidade das duas comparações                                                                |
| Espera com timer referido                        | ignorar referências; resolver nas declarações do nível                                | resolver                                     | o recorte leva só uma marca de "tem relógio" (`SharedDesign.TIMED`), sem a data                       |
| Motor de expressão                               | mudar construtores; sobrecargas                                                       | sobrecargas                                  | não quebra os testes que montam os casos de uso; sem motor, o dialeto não é conferido                 |
| Raiz de composição da API                        | ligar o motor; não ligar                                                              | não ligar                                    | a API não confere proposta                                                                            |
| Prazo em `changedSteps`                          | objeto `{amount, unit}`; texto                                                        | texto (`"3 weeks"`) em `dueIn` ou `deadline` | mesmo formato da operação, sem número novo na persistência                                            |
| Nome do dado em `readPresence` e `readFieldRule` | frouxo como o painel; estrito                                                         | estrito                                      | entrada 126 do relatório                                                                              |
| Medida nova da recusa `advanced_expression`      | criar; usar a base                                                                    | base                                         | `RefusedRequests` e `RefusalCounter` já contam o código                                               |
| Roteiros de ajuste                               | não escrever; escrever com os identificadores do caso                                 | escrever                                     | a seção 2 do desenho pede; fora do caso, segue o roteiro geral                                        |

## Limites conhecidos

- Timer referido por declaração que só exista no processo raiz, num subprocesso, não é visto; a validação do processo pega na publicação.
- `ConditionWriting.quoted` não escapa surrogate solto como o `JSON.stringify`; o arquivo de conformidade não tem o caso.

## Para quem orquestra

- Rodar `spotlessApply` (há imports fora de ordem) e os testes de `process-graph`, `assistance-core`, `assistance`, `assistance-consumer` e `process`.
- Regenerar o OpenAPI do `assistance` (campo `unguaranteedData`).
- `ConditionWritingValidationTest` (do `process`): não conferido, sem mudança de produção ali.

## Fora da minha lista

- **Painel:** `readFieldRule` e `readPresence` ainda aceitam nome frouxo (`field-visibility-rule.ts`, `condition-builder.ts`), e o caso `formulario.a + formulario.b > 10` da entrada 126 não está em `condition-writing-cases.json`.
- **Painel:** `changedSteps` passa a trazer `dueIn` ou `deadline` como texto.
- **Docs:** README do `assistance` e do consumidor (campo da linha, motivo `out_of_dialect`) e ADR 0065.
