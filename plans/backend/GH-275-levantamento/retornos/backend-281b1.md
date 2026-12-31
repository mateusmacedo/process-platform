# Retorno backend #281 B1 e B1b: "Explicar caminho"

Worktree GH-279. Sem commit. Nenhum teste nem `serverless.yml` editado.

## Arquivos

`apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/`:

- alterados: `application/service/ExplainPath.java`, `domain/model/PathExplanation.java` (`of` e `without`);
- novos: `application/service/PathExplanationReading.java`, `application/service/ReadingBudget.java`, `domain/model/PathExplanationWriter.java`, `domain/model/PathExplanationDefinition.java`, `domain/model/PathExplanationUnavailable.java`.

`apps/backend/assistance/src/main/`:

- alterados: `resources/application.properties`, `config/UseCases.java`, `adapters/in/rest/ErrorMapper.java`, `adapters/in/rest/PathExplanationResponse.java`, `adapters/out/rest/ProcessClient.java`;
- novos: `adapters/in/rest/PathExplanationsResource.java`, `adapters/in/rest/PathExplanationLog.java`, `adapters/out/rest/{BoardCardClient,RunClient,TaskClient,ExplanationQueries,ExplainedCardsAdapter,ExplainedRunsAdapter,ExplainedVersionsAdapter,ExplainedTasksAdapter}.java`.

`apps/backend/backoffice-bff/`: `cmd/backoffice-bff/assistance_routes.go` e `README.md`.

## Validação

- BFF, por `heavy-run`: `go vet ./...` passou (o `go test` do mesmo comando só rodou depois dele); `gofmt -l cmd/` vazio.
- `go test -p 2 ./cmd/backoffice-bff/`: o teste do repasse da explicação não está entre as falhas. Falham:
  - `TestAssistanceRoutesSeguemOContratoDoAssistance`: a rota nova ainda não está no OpenAPI do `assistance`, que quem orquestra regrava (e o `contracts:sync-go`, se for o caso, depois);
  - quatro testes `TestClientEvents*` de `verification_client_event_test.go` (aviso respondido com 400): arquivo novo de outro agente, sobre o evento de verificação da regra; não toquei no código dele.
- Java: **nada compilado nem testado** (restrição do pedido). Conferidos por leitura: construtores e acessores dos records do núcleo, `Node`, `Branch`, `Checked`, as constantes de `NodeField`, os pacotes das libs importadas, `ErrorReplies.reply` e, com `javap`, o prazo do Mutiny 3.3.0. Não conferidos: `Graph.nodes()` e os acessores de `StepField` só pela declaração do record; anotações e injeção do Quarkus só por analogia com o que já existe.
- Contrato próprio do BFF para o `assistance`: não há; só a lista de rotas e o README.

## Não testado

- Os adaptadores HTTP (`board`, `run`, `task` e a versão do `process`): os testes da aplicação trocam as quatro portas por stubs, e não há teste deles. Sem cobertura: tradução de 403/404, paginação de `latestOf`, conversão dos corpos.
- Se o token da pessoa e o `X-Request-Id` seguem numa chamada feita depois de outra resposta ou de um prazo estourado (thread do temporizador). Não conferido.
- A rota de ponta a ponta no Floci.

## Depende de outro papel

- `apps/backend/assistance/serverless.yml`: faltam `ASSISTANCE_BOARD_URL`, `ASSISTANCE_RUN_URL` e `ASSISTANCE_TASK_URL`. **Sem elas a aplicação não sobe.**
- OpenAPI do `assistance` regravado.
- `spotlessApply` e `testClasses`/testes de `assistance-core` e `assistance`.
- Sinal novo (`assistance/AGENTS.md`): quadro do README do `assistance`, `grafana-dashboard-assistance.json` e a lista de medidas do teste do `observability-stack`. Medidas novas: `PathExplanations` (`outcome`) e `PathExplanationLimitations` (`code`). Linhas de log: `path_explained` e `Path explanation unavailable source=board`.
- A divergência D2 do retorno B1a continua como está lá.
- Testes dos adaptadores (papel de `qa`).

## Decisões

Para o relatório: cada uma com opções, escolhida, porquê e fonte.

1. **Decisão ou conclusão de etapa.** Opções: tipo do evento; tipo do nó na versão. Escolhida: o nó (`DECISION`); sem definição, decisão só quando o fato não tem `activationId` e tem saída. Porquê: decisão e conclusão por pessoa gravam o mesmo `run.step-decided.v1`. Fonte: `PathSamples.decided` e `completed`; `RunRules.java:190`.
2. **Dados da decisão.** Opções: todos os dados da execução; só os que as condições leem. Escolhida: só os lidos, por `ExpressionEngine.check`, sem avaliar. Valor só na passagem mais recente. Porquê: o que não se demonstra é dito. Fonte: desenho, parte 6.
3. **Sem definição ou saída repetida.** O dado não sai na passagem antiga; a lacuna vira limitação (`repeated_step`, `value_may_have_changed`).
4. **`proposeAdjustment`.** Opções: filtrar no domínio pela permissão; emitir sempre e filtrar no caso de uso. Escolhida: a segunda (`PathExplanation.without`). Porquê: entradas 129 e 130.
5. **Cartão fora do ar.** Opções: 500; 503 com código próprio. Escolhida: 503 `board_unavailable`, por `PathExplanationUnavailable`. Porquê: `AssistanceError` não tem código para isso, e o teste pede 503.
6. **Prazos.** 8 s no total, 4 s na linha do tempo (assinatura da B1a) e 3 s por chamada no adaptador, com `UnansweredQueries.askedAgain`. O `read-timeout` do `process` não mudou.
7. **Execução mais recente do cartão.** Opções: primeira página; percorrer até a última. Escolhida: percorrer, com teto de 10 páginas; acima disso a fonte conta como sem resposta. Porquê: o `run` lista da mais antiga para a mais nova, 20 por página (`CardRunsResource`, `RunItem.java:90-91`); apresentar uma antiga como a última seria afirmar o falso. Consequência: cartão com mais de 200 execuções e sem `runId` não mostra a execução.
8. **Falta de permissão e outro espaço.** Recurso de outro espaço e `runId` de outro cartão: `not_found`. Falta de `executions:read`, `processes:read` ou `tasks:read`: a explicação sai parcial, com `unreadable`.
9. **Tarefas sem execução legível.** Até 5 páginas de `GET /tasks?state=open&boardId=`, filtradas pelo cartão; o resto vira `tasks_truncated`. Recusa ou falha da lista não vira `tasks_truncated`: sai como `unreadable` ou `source_unavailable`.
10. **Linha do tempo que falha.** Opções: só `source_unavailable`; também `timeline_truncated`. Escolhida: as duas. Porquê: a leitura ficou incompleta, e por isso os valores podem ter mudado (`value_may_have_changed`).
11. **`cardId` ausente.** `@NotBlank`, traduzido pelo `CommonErrorMapper` da `rest-errors`, como no `access`. Sem teste.
12. **Log e medida.** Uma linha por pedido no recurso, com `outcome` (`complete`, `partial`, `refused`, `unavailable`), contagens e códigos. `unsupported` é a contagem das limitações por código (entrada 129); `limitations` lista os códigos (desenho 6.4). `partial` quando há fonte sem permissão ou lacuna de leitura (`data_missing`, `definition_unavailable`, `references_unknown`, `tasks_truncated`, `timeline_truncated`, `source_unavailable`). Sem valor, condição nem identificador.
13. **Expressões.** `CelExpressionEngine` montado em `UseCases` (o consumidor já cria o dele).
14. **`ContractFields`.** Não usado: a rota não exige.
