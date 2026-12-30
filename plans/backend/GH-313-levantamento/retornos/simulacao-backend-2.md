# Retorno: simulação, backend (pacote 2, passos B1 e B2)

Revisões e conjuntos de exemplo no `process`. **Nada foi compilado nem testado** (quem roda o Gradle é quem orquestra).

## O que foi feito

### Revisões (B1)

- `GET .../draft/revisions?limit=&cursor=` paginada (`nextCursor`, `restoredFrom`), `GET .../draft/revisions/{number}`, `POST .../draft/revisions/{number}/restore` (chave e `If-Match`) e comparação com `r<número>`.
- Núcleo: `DraftRevision.restoredFrom`; porta `Definitions` com `revisions(ws, id, limit, cursor)` e `revision(ws, id, number)`; casos de uso `PageRevisions`, `ReadRevision`, `RestoreRevision`, `RevisionLookup`; `CompareRevisions`.
- Adaptador e REST: `DynamoDefinitions`, `ProcessItems`, `DraftResource`, `RevisionResponse`, `RevisionsResponse`.

### Conjuntos de exemplo (B2)

- Cinco rotas em `SampleSetsResource`, todas com `processes:update`.
- Núcleo: `SampleSet`, `SampleSetId`, `StoredSampleSet`, `SampleData`, porta `SampleSets`, casos de uso `List`/`Read`/`Create`/`Replace`/`RemoveSampleSet`, `SampleSetLookup`, três códigos novos em `ProcessError`.
- Adaptador: `DynamoSampleSets`, `SampleSetItems`, `ProcessTable`, `ReceiptItems`, `DynamoReceipts`.
- REST e composição: `SampleSetReader`, `SampleSetRequest`, `SampleSetResponse`, `SampleSetsResponse`, `SampleSetContentResponse`, `IfMatch`, `ErrorMapper`, `KeyedRequests` (`tracked`), `UseCases`.
- Logs: `Sample set saved`, `Sample set removed` e `Draft restored`, só quando gravam de fato, sem nome nem valores.

### Testes e fixtures (itens 3 e 4)

- `InMemorySampleSets` (`core/src/testFixtures` e o bean em `adapters/out/persistence`), `FlociProfile.FAKES`, `ResourceTestBase`.
- `PermissionMatrixTest`: 7 linhas e a constante `SAMPLE_SET`.
- `OpenApiResponsesTest`: 7 testes `@Covers`, dois auxiliares e a contagem do comentário (34 com corpo, 4 de 204).
- `OpenApiContract.OMITTED_WHEN_NULL`: `restoredFrom`, `nextCursor`, `start`.

### Item 5

`IdempotencyKey` e `Receipt` do serviço foram para a lixeira. O `ProcessModelTest` ainda os cita até o qa tirar os casos.

## Decisões

1. **Página em caso de uso novo.** Opções: mudar `ListRevisions`; criar `PageRevisions`. Escolhida: criar. Porquê: `DraftTest` e `PermissionsTest` (fora dos meus arquivos) usam `ListRevisions`. Sobra: `ListRevisions`, o bean dele em `UseCases` e `Definitions.revisions(ws, id)`.
2. **`restoredFrom` só no item da revisão.** Opções: gravar também no ponteiro da definição; só na revisão, com a repetição relendo a revisão. Escolhida: só na revisão. Porquê: o corpo repetido sai igual sem mexer no ponteiro. Consequência: no DynamoDB, o `GET .../draft` não traz `restoredFrom` (a lista e a leitura da revisão trazem); o fake do núcleo traz.
3. **Volta sem método novo de escrita.** Reusa `ProcessDefinition.saveDraft` e `Definitions.saveDraft` (desenho 2.2).
4. **`limit` de 1 a 50, padrão 50.** Opções: máximo 50 ou 100. Escolhida: 50, o `PAGE_SIZE` das listas do adaptador. Cursor: número da última revisão; texto não numérico responde 400.
5. **Limite de 20 contado sobre os conjuntos vivos (divergência do desenho, seção 3).** Opções: (a) contador com condição `< 20`, como o desenho diz; (b) contador só como trava de concorrência e limite sobre os vivos. Escolhida: (b). Porquê: o TTL apaga o vencido sem decrementar o contador, e com (a) o processo travaria depois de 20 criações. O cabeçalho `SAMPLESETS` guarda `created`, que só cresce, lido antes da contagem. **Precisa do seu aval**; o teste do qa que esperar `< 20` na condição não passa. Duas criações ao mesmo tempo: a perdedora recebe `409 conflict` ("Tente de novo").
6. **Reserva do nome** em `SAMPLENAME#<Names.key>`, que pode ser regravada se venceu ou se é do próprio conjunto.
7. **Recibo sem valores.** POST e PUT respondem o resumo (e `ETag`), e a imagem do recibo é o item sem `content`, para os valores não ficarem 24 h em outro item.
8. **PUT sempre grava** e renova o vencimento; o autor passa a ser quem gravou.
9. **Entrada validada antes da permissão**: corpo ilegível ou grande demais responde 400/413 mesmo sem permissão, como o `If-Match` e a chave já fazem.
10. **Log na borda, não no adaptador**: o teste REST usa o fake, e a linha precisa sair ali.
11. **`OMITTED_WHEN_NULL` alterado por mim.** A rodada 1 do qa o listava como dele, mas o item 4 do pedido me dá as matrizes que a rota nova exigir, e o arquivo estava sem alteração. Uma das entradas acrescenta `restoredFrom` a um conjunto já existente.

## O que depende de outros

- **devops, `serverless.yml`** (7 rotas; o `GatewayRoutesParityTest` cobra): `GET` e `POST .../sample-sets`; `GET`, `PUT` e `DELETE .../sample-sets/{sampleSetId}`; `GET .../draft/revisions/{number}`; `POST .../draft/revisions/{number}/restore`. IAM: o adaptador usa só `GetItem`, `Query` e `TransactWriteItems` (put, update, delete) na tabela do serviço; não conferi a role.
- **BFF**: `apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go` lista rota por rota, então precisa das mesmas 7 em `/panel-api`. O desenho (2.1) põe isso no backend, mas está fora dos arquivos deste pedido. Não conferi se `If-Match`, `Idempotency-Key` e `ETag` passam para essas rotas.
- **Contrato**: o `openapi/openapi.yaml` precisa ser regerado pelo build antes dos testes de contrato.
- **qa**: `ProcessModelTest`; testes de `DynamoSampleSets` e das consultas novas; decisão 5.
- **Documentação**: o `README.md` do `process` (rotas) não foi atualizado.

## Não testado

- Compilação (`:process-core:testClasses`, `:process:testClasses`), Spotless (rodar `spotlessApply`) e todos os testes.
- `DynamoSampleSets` e as consultas novas do `DynamoDefinitions`: os testes REST usam fakes; nada foi conferido contra o Floci.
- Vencimento de conjunto e da reserva (o fake não vence nada).
- Conferido sem compilar: imports dos arquivos alterados (script próprio) e `node tools/ai/check-idempotency.mjs` (ok).
