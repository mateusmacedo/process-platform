# B2 (#281, backend): "Ajudar a preencher"

`fillField` implementado de ponta a ponta no servidor. **Nada foi compilado nem testado** (Gradle é de quem orquestra). A conferência foi por leitura do código e dos testes da Q2.

## Arquivos

`apps/backend/assistance/core/src/main`:

- novos: `domain/model/FillSources`, `domain/model/FillReview`;
- `domain/model`: `Suggestion`, `SuggestionMaterial` (novo `omitted`), `SuggestionRequest`, `SuggestionIntent`, `SuggestionChange`, `SuggestedParts`, `Proposal`, `ProposalReview`, `ModelInput`, `ModelInstructions`, `ContractFields`, `SharedDesign`, `PartTool`, `FillTask`, `FillTarget`;
- `application/service`: `RequestSuggestion`, `MemberCheck`.

`apps/backend/assistance/src/main`:

- novos: `adapters/out/rest/{FillTasksAdapter,FillCardsAdapter,FillValues}`;
- `adapters/out/rest/{TaskClient,BoardCardClient,ExplanationQueries}`, `adapters/in/rest/{SuggestionBody,SuggestionsResource}`, `config/UseCases`.

`consumer/src/main`: novo `adapters/out/inference/FillScripts`; `TestConversations`.

`packages/assistance-persistence/src/main`: `SuggestionItems` (fontes, alvo e omitidas; os quatro atributos entram em `MATERIAL` e saem no desfecho).

`apps/backend/assistance/README.md`: seção "Ajudar a preencher" e os sinais novos.

## Rodar (quem orquestra)

1. `testClasses` de `assistance-core`, `assistance`, `assistance-consumer` e `assistance-persistence`; `spotlessApply` nos quatro.
2. `test` dos quatro.
3. Regravar o OpenAPI (`openapi/openapi.yaml` e `.json`): o `SuggestionBody` ganhou `target { taskId, fieldId }`. Até lá, o `OpenApiContractTest` deve falhar. O painel precisa do contrato regravado.

## Depende de outro papel

- **devops**: nenhuma variável de ambiente nem IAM nova (a API já tem `taskUrl` e `boardUrl` em `serverless.yml:19-21`; o consumidor não chama `task` nem `board`). Falta pôr `FillContextSources` e `FillContextOmittedData` (dimensão `intent`) em `grafana-dashboard-assistance.json` e na lista de medidas do teste do `observability-stack` (`assistance/AGENTS.md`).
- **qa**: sem teste para a persistência (`sources`, `target`, `omitted`: gravar, reler e apagar no desfecho), para a linha `fill_context` e as duas medidas, para a limitação de dado omitido, para o cartão escondido (`403`/`404`) e para os adaptadores com grupo, lista e booleano.

## Decisões

| Questão                                        | Opções                                              | Escolhida e porquê                                                                                                                  |
| ---------------------------------------------- | --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| Onde mora a limitação de dado omitido          | componente no material; pedir ao modelo; descartar  | componente `omitted`; a frase é acrescentada pelo servidor na conferência final. Não depende do modelo (QA: "B2 diz onde ela mora") |
| Onde ficam as regras de trecho e de campo      | `ProposalReview`; `Suggestion` com `FillReview`     | `Suggestion`: a montagem das partes perde o `sourceExcerpt`                                                                         |
| Código da recusa do valor                      | novo; os existentes                                 | campo errado: `UNKNOWN_REFERENCE`; valor sem trecho: `UNKNOWN_SOURCE` (desenho 6.4)                                                 |
| Tarefa assumida por outra ou vencida no pedido | recusar; só no painel                               | recusar, como fixa o teste da Q2. **Diverge do desenho 3.2**                                                                        |
| Cartão que a pessoa não pode ver (`403`/`404`) | falhar o pedido; seguir sem ele                     | seguir: o cartão é opcional (desenho 3.1). A linha `fill_context` mostra `card_sources=0`. Outra falha do `board` propaga           |
| Campos do cartão                               | buscar o tipo do cartão para o rótulo; usar a chave | a chave: o desenho lista só `GET card`. Não há tipo de campo de pessoa nem de arquivo (`CardFieldKind`)                             |
| Dado do tipo grupo                             | achatar os subcampos; deixar de fora                | de fora, contado em `omitted`: pode conter arquivo                                                                                  |
| Autor que perdeu permissão                     | a da intenção; tudo o que o `fillField` exige       | no `fillField`, tudo (teste da Q2); nas outras, como antes, sem exigir `processes:read`                                             |
| Atributos na tabela                            | sempre; só no preenchimento                         | só quando há alvo: os itens das outras intenções não mudam                                                                          |
| `target` no resumo do pedido                   | sempre; omitido quando nulo                         | omitido (`NON_NULL`): o resumo das outras intenções não muda                                                                        |
| Roteiros locais                                | condicionar só pelas fontes; também pelo campo      | também por `field.fieldId = campo-motivo`, para não responder com o campo errado noutra tarefa                                      |

## Observações

- A leitura do adaptador determinístico em `packages/inference`, num comando composto, foi negada sem pergunta; o comando não foi refeito. O critério de casamento usado é o descrito em `FillFieldCaseTest.java:129-152`.
- No ambiente local, o roteiro do F-01 só casa numa tarefa com o campo `campo-motivo` e os textos do caso; fora disso responde o roteiro geral (entendimento e pergunta).
