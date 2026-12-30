# Retorno do qa: pacote 2, passos B3 e C3 (BFF, cinco rotas, painel e e2e)

## Arquivos alterados

- `apps/backend/backoffice-bff/cmd/backoffice-bff/process_draft_routes_test.go` (novo)
- `apps/backend/backoffice-bff/cmd/backoffice-bff/client_event_measure_test.go` (novo)
- `apps/backend/run/src/test/.../MigrationPlansResourceTest.java` e `MigrationBatchesResourceTest.java`
- `apps/backend/task/src/test/.../TaskFieldChecksResourceTest.java` e `FieldCheckOverHttpTest.java`
- `apps/frontend/backoffice/src/shared/api/client-events-measures.spec.ts` (novo)
- `apps/frontend/backoffice-e2e/src/process-simulation-history.spec.ts` (novo)
- `apps/frontend/backoffice-e2e/src/support/process-service/`: `sample-sets.ts` e `sample-set-handlers.ts` (novos); `draft-handlers.ts`, `fake-process-service.ts`, `records.ts`, `world.ts`

## O que rodou e o que não rodou

| Parte                                 | Situação                                                     |
| ------------------------------------- | ------------------------------------------------------------ |
| BFF (`go test ./cmd/backoffice-bff/`) | rodado pelo `heavy-run`: vermelho esperado                   |
| Vitest da cota                        | rodado pelo `heavy-run`, um arquivo, load 7,3: 3 de 3 falham |
| Java (run, task)                      | não compilado nem rodado; imports conferidos por leitura     |
| e2e e o `process` simulado            | não rodado, sem `typecheck`, sem Biome                       |

- **Biome recusado pelo gancho** (`heavy_guard`): pedi `biome check --write` nos arquivos do e2e fora do `heavy-run`, o gancho recusou e não tentei de novo. Os arquivos TS novos e alterados do e2e e o spec do Vitest **não foram formatados**; o `format:check` pode reprovar.
- **`go test` com `-overlay`**: o pacote `go-tracing` pede `span-attributes.json`, arquivo gerado, ausente na worktree e copiado por target do Nx que não posso rodar. Usei um overlay no scratchpad que aponta para `packages/contracts/telemetry/span-attributes.json`. Nada foi gravado no repositório. Se isso fere a restrição, o resultado do Go deve ser descartado e rodado por você.

## As cinco gravações de `PENDING` (`tools/ai/check-idempotency.mjs:40-52`)

| Rota                                                     | Classe     | Prova no código                                                                        |
| -------------------------------------------------------- | ---------- | -------------------------------------------------------------------------------------- |
| board `POST .../automations/{automationId}/test-runs`    | só calcula | `TestAutomation.java:69-87` lê permissão, quadro e regra e chama `simulate`; não grava |
| run `POST .../migration-plans`                           | grava      | `CreateMigrationPlan.java:63` (`plans.save`, id novo)                                  |
| run `PATCH .../migration-plans/{planId}`                 | grava      | `UpdateMigrationPlan.java:55` (`plans.save`)                                           |
| run `POST .../migration-batches/{batchId}/cancellations` | grava      | `CancelMigrationBatch.java:52` e `:76`                                                 |
| task `POST .../tasks/{taskId}/field-checks`              | chama fora | `FieldChecks.java:34` (conferência por API)                                            |

No board, o teste que já existe (`AutomationsResourceTest.theTestRunSaysWhatWouldHappenAndWritesNothing`) prova que nada é gravado; não acrescentei outro. Falta `x-idempotency-exempt` no `AutomationsResource` (molde: `SimulationResource.java:60`).

## Testes, falha esperada e sabotagem

### BFF

| Teste                                                             | Falha hoje                                                                 | Sabotagem que deve reprovar                                                           |
| ----------------------------------------------------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- |
| `TestProcessRoutesLevamOsConjuntosDeExemploEAsRevisoesDoRascunho` | rotas ausentes em `process_routes.go`                                      | tirar uma rota; não repassar `If-Match`, `Idempotency-Key` ou `ETag`                  |
| `TestProcessRoutesSeguemOContratoDoProcess` (já existia)          | contrato regravado tem 7 rotas a mais                                      | a mesma                                                                               |
| `TestClientEventsMedeOsAvisosDeTelaSemLinhaDeLog`                 | kinds recusados                                                            | escrever linha `client_event` para medida; dimensão com pessoa ou espaço; CLS inteiro |
| `TestClientEventsRecusaOAvisoForaDaListaOuDosLimites`             | a amostra base é recusada (o caso "erro de script com ação" já passa hoje) | aceitar rota, ação, motivo ou valor fora da lista                                     |
| `TestClientEventsAceitaTodasAsAcoesEMotivosDaLista`               | recusadas                                                                  | tirar uma ação ou um motivo da lista                                                  |
| `TestClientEventsDaUmaCotaPropriaAsMedidas`                       | recusadas                                                                  | cota de 40 para medida, ou contador único                                             |
| `TestClientEventsNaoMedeOQueOsErrosGastaram`                      | recusadas                                                                  | medida gastar a cota dos erros                                                        |

### Java

| Teste                                                     | Falha esperada hoje         | Sabotagem                              |
| --------------------------------------------------------- | --------------------------- | -------------------------------------- |
| task `refusesACheckWithoutTheIdempotencyKeyWithoutAsking` | responde 200                | cabeçalho opcional                     |
| task `aRepeatedCheckAsksOnceAndAnswersTheFirstVerdict`    | chama o verificador 2 vezes | não guardar o recibo                   |
| task `theSameKeyWithAnotherValueIsRefusedWithoutAsking`   | 200                         | ignorar o corpo na impressão do pedido |
| run `refusesToCreateOrReplaceWithoutTheIdempotencyKey`    | aceita sem chave            | cabeçalho opcional                     |
| run `aRepeatedCreationAnswersTheFirstPlan`                | cria outro plano            | sem recibo                             |
| run `theSameKeyToCreateAnotherPlanIsRefused`              | 201                         | sem comparar o corpo                   |
| run `aRepeatedMapReplacementAnswersTheFirstResult`        | 412                         | conferir `If-Match` antes do recibo    |
| run `theSameKeyWithAnotherMapIsRefused`                   | 412                         | sem comparar o corpo                   |
| run `refusesToCancelWithoutTheIdempotencyKey`             | cancela                     | cabeçalho opcional                     |
| run `aRepeatedCancellationAnswersTheFirstResult`          | **passa hoje** (guarda)     | devolver erro na repetição             |
| run `theSameKeyToCancelAnotherBatchIsRefused`             | cancela o segundo lote      | chave sem o alvo                       |

`FieldCheckOverHttpTest` só passou a mandar a chave.

### Vitest (`client-events-measures.spec.ts`)

| Teste                                     | Falha hoje             | Sabotagem                        |
| ----------------------------------------- | ---------------------- | -------------------------------- |
| envia até 60 medidas por aba              | envia 20               | limite único de 20 ou sem limite |
| as medidas não gastam a cota dos erros    | os erros não saem      | contador único                   |
| não mistura medida e erro no mesmo relato | um lote só com os dois | fila única                       |

Os eventos entram por `as unknown as ClientEvent`, porque o tipo ainda não tem `screen_ready`. Depois do tipo criado, a conversão pode sair.

### e2e (`process-simulation-history.spec.ts`; nada rodado)

| Teste                                                                   | Falha esperada hoje       | Sabotagem                                                 |
| ----------------------------------------------------------------------- | ------------------------- | --------------------------------------------------------- |
| guarda, carrega, atualiza e exclui                                      | não há o bloco            | não enviar as respostas ao carregar; `PUT` sem `If-Match` |
| falha ao listar (só `GET .../sample-sets` falha) oferece tentar de novo | não há o botão (inferido) | engolir o erro da lista                                   |
| sem `processes:update` o bloco não aparece                              | **passa hoje** (guarda)   | mostrar o bloco a todos                                   |
| volta a uma revisão anterior                                            | não há o botão            | recarregar sem o rascunho novo                            |
| recusa a volta quando outra pessoa gravou antes                         | não há o botão            | volta sem `If-Match`                                      |
| a nova tentativa repete a chave (rascunho)                              | sem cabeçalho             | chave nova a cada envio; chave fixa                       |
| relata o abandono de "Novo processo"                                    | nenhum aviso              | não relatar; mandar o nome digitado                       |

**Chave de idempotência no e2e:** o contrato do `process` marca `Idempotency-Key` como obrigatória em todas as gravações (conferido no `openapi.yaml`; dispensadas: `contract-readings`, `simulations`, `validations`, `schema-conversions`). O motor do fake (`openapi-service.ts:180`) registra o cabeçalho ausente como desvio e reprova o teste. **Consequência:** specs existentes que gravam rascunho, processo, conexão ou parceiro devem ficar vermelhos até o painel mandar a chave. Não conferido rodando.

## Contrato de tela que o e2e fixa (para o frontend)

Só o que o desenho não define é escolha minha, marcado com (qa).

- Simulação: rótulo `Conjunto de exemplo`; botões `Carregar`, `Guardar como exemplo`, `Atualizar exemplo`, `Excluir`, `Tentar de novo`; texto `Nenhum conjunto guardado` e o aviso que começa com `Use dados fictícios`.
- (qa) Campo `Nome do conjunto`, botão `Guardar` e confirmação `Excluir conjunto`.
- (qa) Botão `Histórico do rascunho` na barra `Ações do editor`. O desenho fala em "menu do editor", e a barra hoje só tem botões.
- (qa) Botão `Voltar à revisão 1` na linha, confirmação `Voltar à revisão`, `status` com `Rascunho voltou à revisão 1.`; o texto `voltada da revisão 1` é do desenho.

## Decisões

| #   | Questão                                      | Opções                                           | Escolhida e porquê                                            | Fonte                     |
| --- | -------------------------------------------- | ------------------------------------------------ | ------------------------------------------------------------- | ------------------------- |
| 1   | Como provar as telas sem nomes de componente | props novas no Vitest; e2e pela tela e pela rota | e2e: um nome inexistente derrubaria o arquivo                 | pedido                    |
| 2   | Onde fica o estado dos conjuntos no fake     | `WeakMap` no handler; store no `ProcessWorld`    | store: o teste semeia e lê, como `connections`                | `world.ts`                |
| 3   | Como o fake exige a chave                    | `400` próprio; conferência do contrato           | contrato: já é obrigatória e reprova o teste, sem código novo | `openapi-contract.ts:169` |
| 4   | Medida repetida nos testes                   | rotas iguais; rotas distintas                    | distintas: não presume se há deduplicação                     | lacuna abaixo             |
| 5   | Board `test-runs`                            | teste novo; o existente                          | o existente já prova                                          | `AutomationsResourceTest` |
| 6   | `go-tracing` sem o JSON gerado               | não testar; criar o arquivo; overlay             | overlay: não grava no repositório                             | saída do `go test`        |

## Não coberto (redução que você decide)

- Lacuna do desenho: ele não diz se a medida é deduplicada.
- Comparar revisão com a atual, `Carregar mais`, histórico só com a revisão 1, erro do histórico.
- Alteração local não gravada na volta; foco e anúncio da janela.
- Conjunto: estado carregando, resposta sem campo correspondente, resposta recusada ao carregar, vencimento na lista, nome repetido, limite de 20.
- Chave por intenção: provada só na gravação manual do rascunho; faltam a gravação automática e as demais gravações (presença cobrada pelo contrato).
- A ordem de `GET .../draft/revisions` no fake passou a ser da mais nova para a mais antiga. O único consumidor no painel é `process-api.ts:195`; se algum spec do e2e depender da ordem antiga por uma tela, não foi conferido.
- `screen_ready` e `web_vital` no painel; abandono das outras 10 ações.
- **`screen_ready` (proposta, sem teste):** um hook `useScreenReady(pending: boolean)` em `shared/hooks`, chamado onde a tela já decide entre carregando e conteúdo, que envia uma vez quando `pending` vira `false`. Se existe um ponto único não foi conferido: o frontend levanta.

## Dependências

- **backend:** as 7 rotas em `process_routes.go`; kinds novos em `client_event_report.go` (lista fechada, `value` fracionário, hoje `int64`, cota 120); chave nas 3 rotas do run e na do task; `x-idempotency-exempt` no board; regerar os contratos de run, task e board.
- **frontend:** a tela pelos rótulos acima; chave com `useIntentKey`; cota de 60 por aba e relatório separado.
- **devops:** tirar as 5 entradas de `PENDING` depois do backend.

## Não conferido

- O caso "erro de script com ação" passar hoje no BFF é inferência: ele não apareceu na lista de falhas.
- O motivo da falha dos dois primeiros testes do Vitest é inferido do código (limite e fila únicos); a saída veio cortada. Só o terceiro mostrou a mensagem.
- Nenhuma falha esperada do e2e foi vista.
