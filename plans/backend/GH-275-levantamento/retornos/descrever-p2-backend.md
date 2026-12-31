# Retorno P2 e P3 (#278, backend): serviço e BFF de "Descrever processo"

## Estado

- Código escrito. **Java não compilado, não testado, sem `spotlessApply`.** Nenhum Gradle, `nx`, `javac` ou JUnit.
- Go: `gofmt -l cmd/` limpo e `go test -p 2 ./cmd/backoffice-bff/` verde (`ok`, 6,8 s), pelo `heavy-run`.
- Nenhum teste alterado. Sem `git add` nem commit. `packages/inference` não mudou.
- Não sobra `#278` em `src/main` (conferido por `grep`).

## O que rodar (quem orquestra)

1. `testClasses` e testes de `assistance-core`, `assistance-persistence`, `assistance` e `assistance-consumer`.
2. `spotlessApply` nos quatro (há linhas minhas acima de 80 colunas).
3. `pnpm format:check` (mexi numa tabela do README à mão).

## Arquivos (base `asst` = `apps/backend/assistance`)

- Núcleo: `ProposalContract` (a descrição de `port` passa a citar a Convergência), `StepBlocks`, `ProposedDesign`, `ProposalReview`, `ChangedSteps`, `ModelInstructions`, `ResolveSuggestion`.
- Persistência: `DynamoSuggestions`; novo `ResolutionWrites`.
- REST: `ResolutionBody`, `SuggestionBody`, `SuggestionsResource`.
- Consumidor: `TestConversations`; novo `DescribeProcessScripts` (roteiros do `D-01.json`).
- BFF: `assistance_routes.go` (rota `resolution` e o `WHY` do teto do pedido, que dizia não levar o desenho). Docs: `asst/README.md` (rota e sinais).
- OpenAPI: nada além do que o P0a já tinha posto.

## `requestHash` sem `document`

Conferido **por leitura, não por execução**: no `HEAD` o `SuggestionBody` tinha os cinco componentes `intent, text, answers, base, selection`; `document` entrou no fim, com `@JsonInclude(NON_NULL)`; não há `ObjectMapperCustomizer` nem `quarkus.jackson` em `asst/src/main` e `packages/*/src/main`; `editingDesign()` e `toRequest()` não são getters. O `null` escrito no JSON chegaria como `NullNode` e entraria no resumo: o construtor compacto o troca por `null`. Nenhum teste fixa o valor antigo do resumo.

## Observabilidade

- Linha `suggestion_resolved` (`suggestionId`, `intent`, `resolution`, contagens quando houve validação), medida `SuggestionResolutions` (propriedades `intent` e `resolution`), repetição em INFO e conflito em WARN. Sem texto nem nome.
- Atributo de trace: **nenhum novo**. A seção 6 do desenho lista o trace como o que a base já registra (rota modelada), e atributo novo exigiria mudar `packages/contracts/telemetry/span-attributes.json` e o Collector, fora da minha lista.

## Decisões

| Questão                                       | Opções                                                                | Escolhida e porquê                                                                                                                                                                                     |
| --------------------------------------------- | --------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Nomes das propriedades da medida              | `intent`/`resolution`; `Intent`/`Resolution`, como `Stage` e `Action` | As do desenho (seção 6). **Contradição com o vizinho `SuggestionCancellations`**, já apontada pelo qa: o P8 (painel) precisa usar estes nomes                                                          |
| Onde marcar o ramo padrão                     | só conferir; gravar `defaultBranchId` no grafo montado                | Gravar, em `ProposedDesign.link`: o "depois" da decisão alterada passa a mostrá-lo                                                                                                                     |
| Dois `setDefaultBranch` na mesma decisão      | vale o último; recusar                                                | Recusar (`OUT_OF_CONTRACT`): ambíguo                                                                                                                                                                   |
| Padrão em ramo com comparação                 | só a comparação da proposta; também a condição CEL já gravada         | Só a da proposta (o que os testes e o E3 pedem). **Fica de fora:** marcar como padrão um ramo que já tem condição gravada, ou comparar o ramo que já é o padrão, sem novo `setDefaultBranch`, é aceito |
| "Decisão nova automática" (E3)                | toda decisão nova; a nova que recebe comparação ou padrão             | A segunda (E2); decisão manual segue aceita. Pergunta com o `nodeId` dispensa                                                                                                                          |
| `automatic = true` (E2) no serviço            | gravar no grafo conferido; deixar para o `materialize` do painel      | Painel: a proposta não leva o grafo e nada no serviço lê o modo. **P5 precisa fazer**                                                                                                                  |
| Desfecho simultâneo                           | ler e depois gravar; escrita condicional e, se recusada, reler        | Escrita única `attribute_exists(pk) AND attribute_not_exists(resolution)`                                                                                                                              |
| Sugestão que some entre a leitura e a escrita | `409`; `404`                                                          | `404`                                                                                                                                                                                                  |
| Desfecho de sugestão pendente                 | recusar; aceitar                                                      | Aceitar (E8 não restringe; decisão do P0a)                                                                                                                                                             |
| Log do `409`                                  | `ErrorMapper`; no recurso                                             | No recurso, que tem o identificador                                                                                                                                                                    |
| Escrita e leitura do desfecho                 | dentro do `DynamoSuggestions`; classe `ResolutionWrites`              | Classe à parte: o adaptador já passa de 500 linhas                                                                                                                                                     |
| Roteiros do D-01                              | dentro do `TestConversations`; classe à parte; ler o JSON de teste    | Classe à parte; o `main` não lê recurso de teste                                                                                                                                                       |

## Não testado

- Ramos novos sem teste, para o qa (a meta é mais de 90% de ramos): dois `setDefaultBranch` na mesma decisão; `document: null` explícito; sugestão que some entre a leitura e a escrita (404). O ramo sem contagens de `ResolutionWrites` já tem teste (`readsAnOutcomeThatValidatedNothing`).
- No Floci, resposta diferente das do `D-01.json` cai de novo nas perguntas da rodada anterior, inclusive a opção "Diretoria" que a própria pergunta do valor exato oferece (o caso não tem roteiro para ela).
- Todo o Java. O casamento dos roteiros no Floci e a tela ficam para a conferência final.
- Que as instruções novas (E4) fazem um modelo real marcar o padrão: não há fornecedor aqui.

## Depende de outro papel

- **P5 (painel):** `automatic = true` na decisão criada que recebe comparação ou padrão; a rota `resolution`.
- **P8 (devops):** gráfico de desfechos (`SuggestionResolutions`, `intent` e `resolution`) e a lista de medidas do `observability-stack`.
- **P9 (docs):** ADR 0065 (`setDefaultBranch`, rota `resolution`).
