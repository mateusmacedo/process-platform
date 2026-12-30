# Retorno do backend: pacote 2, passo B2

**Todo o Java abaixo está NÃO COMPILADO e NÃO TESTADO** (Gradle é de quem orquestra). O Go do BFF foi conferido.

## O que foi feito

### BFF (`apps/backend/backoffice-bff`)

- `process_routes.go`: as sete rotas novas do `process` (revisão por número, restaurar, conjuntos de exemplo).
- Avisos `web_vital`, `screen_ready` e `action_abandoned`: listas fechadas, valor fracionário, cota própria de 120 medidas por pessoa em 10 min, medida sem linha de log (`client_event_report.go`, `client_event_routes.go`, `client_event_ceiling.go`, `metrics.go`, `realtime_metrics.go`).
- `openapi/openapi.yaml`: os três eventos e o enum `ClientMeasuredRoute`.
- O relay já encaminha `Idempotency-Key` (`internal/relay/relay.go:69`).

Validação: `gofmt -l` vazio; `go vet ./...` e `go test` pelo `heavy-run`, com `-overlay` que aponta `packages/go-tracing/span-attributes.json` (gerado, ausente) para o de `packages/contracts/telemetry/`. Única falha: `process_routes_test.go` ainda espera 404 em `GET .../processes/p-1/draft/revisions/3`, rota que o desenho agora cria (teste é do qa).

### run

- `run/core`: porta `MigrationReceipts`, `MigrationKey`, `KeyedMigration`; criar plano, trocar o mapa e cancelar lote recebem a chave; `MigrationPlans` e `MigrationBatches` ganharam `save(..., NewReceipt, Instant)` (o de 2 argumentos continua).
- `run-persistence`: `DynamoMigrationReceipts`, `MigrationReceiptItem`, `MigrationViewImage`, `MigrationWrites.withReceipt` (mudança e recibo numa transação).
- `run`: `KeyedRequests` (log `Request replayed` e medida `ReplayedRequests`), cabeçalho obrigatório nas três rotas, `@APIResponse` 201/200/202 e erros, `UseCases`.
- Fakes: `InMemoryMigrationReceipts` (testFixtures); `InMemoryMigrationPlans`/`Batches` gravam o recibo nele; `MigrationFakes` com os três como `@Singleton`.

### task

- `task/core`: porta `FieldCheckReceipts` (reserva, conclusão, liberação) e `CheckTaskField` com `Key`.
- `task-persistence`: `DynamoFieldCheckReceipts`.
- `task`: `KeyedFieldChecks`, cabeçalho obrigatório, rota de log guardada em `IncomingRequest`, `UseCases`.
- Fake: `src/test/.../InMemoryFieldCheckReceipts`.

### board

- `AutomationsResource`: `x-idempotency-exempt` no ensaio de automação.

## Depende de outro papel

**devops**

- `apps/backend/run/core/build.gradle` e `apps/backend/task/core/build.gradle`: `api project(':idempotency')`. Sem isso não compila; os demais módulos recebem por transitividade.
- `tools/ai/check-idempotency.mjs`: tirar as entradas `board`, `run` e `task` de `PENDING`.
- `run/scripts/smoke-migration.sh`: mandar `Idempotency-Key` em criar plano, trocar mapa e cancelar.
- IAM do `task`: `dynamodb:DeleteItem` já está em `serverless.yml:86`. O IAM do `run` (transação com o recibo) e o TTL `expiresAt` das duas tabelas não foram conferidos.

**qa**

- `MigrationRequestsUseCasesTest`, `MigrationUseCaseGuardsTest` e `MigrationBatchEndToEndTest`: `Create`, `Update` e `Cancel` ganharam `MigrationReceipts` no construtor (antes do relógio) e `MigrationKey` no `execute`. Usar `plans.receipts()` / `InMemoryMigrationReceipts`.
- `FieldCheckUseCasesTest`: `CheckTaskField` ganhou `FieldCheckReceipts` como último argumento do construtor e `Key` no `execute`; precisa de um fake no `testFixtures` do `task-core` (o que existe está em `src/test` da aplicação).
- `process_routes_test.go`: tirar `draft/revisions/3` da lista de 404.
- Sem teste ainda: os adaptadores `DynamoMigrationReceipts` e `DynamoFieldCheckReceipts`, `MigrationViewImage`, a corrida de duas conferências simultâneas e o replay de cancelamento interrompido.

**frontend**

- Mandar `Idempotency-Key` em criar plano, trocar o mapa, cancelar lote (`shared/api/migration-api.ts`) e na conferência de campo (`shared/api/task-api.ts:245`). Sem a chave, as quatro respondem 400. **O pedido do frontend precisa incluir isto.**
- Limitar `durationMs` e valores a 600000 antes de enviar: um valor acima recusa o relato inteiro (400).

**orquestrador**

- Rodar `spotlessApply` e `testClasses`/`test` de `run`, `run-core`, `run-persistence`, `run-worker`, `task`, `task-core`, `task-persistence`, `task-consumer` e `board`.
- Regerar os OpenAPI de `run`, `task` e `board`.

## Decisões

| Questão                                                        | Opções                                                                                               | Escolhida                             | Porquê                                                                                                                                                                       |
| -------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Rota `/desconhecida` nas medidas                               | recusar; aceitar                                                                                     | aceitar                               | é a saída do `screenRouteOf` do painel; `/entrar*` fica fora porque o relato exige sessão                                                                                    |
| Teto de duração no abandono                                    | sem teto; 600000 ms                                                                                  | 600000 ms                             | mesmos limites de formato das outras medidas                                                                                                                                 |
| Medida de abandono                                             | duração; contagem com duração em propriedade                                                         | contagem                              | o que se quer saber é quantas vezes, por ação e motivo                                                                                                                       |
| Medidas acima da cota                                          | descartar em silêncio; contar                                                                        | `ClientMeasuresUnrecorded` por `Kind` | padrão de `ClientEventsUnwritten`; medidas não entram em `ClientEvents`                                                                                                      |
| `metric.value`                                                 | campo novo; `float64`                                                                                | `float64`                             | CLS é fracionário                                                                                                                                                            |
| Assinatura dos casos de uso do `run`                           | sobrecarga sem chave; assinatura nova                                                                | nova                                  | a rota sem chave deixa de existir; molde do `process`                                                                                                                        |
| Cancelamento, que não cabe numa transação                      | tudo numa transação (até 75 registros); recibo só no fim; recibo com o cabeçalho e completado no fim | a terceira                            | transação única muda o adaptador de registros; recibo no fim abre janela para duas execuções. A repetição sem a resposta termina o que ficou, porque o encerramento converge |
| Conferência: chamada externa                                   | só recibo depois da chamada; reserva antes                                                           | reserva de 30 s                       | duas simultâneas passariam as duas; a lib não tem reserva, então a porta é do `task`                                                                                         |
| Conferência em andamento                                       | esperar; 409 `conflict`                                                                              | 409                                   | o pedido aceita "dizem que há uma em andamento"                                                                                                                              |
| `UNAVAILABLE`, 429 e falha                                     | gravar; liberar                                                                                      | liberar                               | chamada sem veredito não impede nova tentativa                                                                                                                               |
| Ordem na conferência                                           | recusas da tarefa antes do recibo; recibo antes                                                      | permissão, recibo, tarefa             | a repetição devolve a primeira resposta mesmo que a tarefa tenha fechado                                                                                                     |
| `task-persistence` e `run-persistence`, não listados no pedido | levar ao lead; editar                                                                                | editar                                | os adaptadores das portas moram lá e `packages/**` é do backend                                                                                                              |

## Ponto que pede decisão

O recibo da conferência não guarda o valor, mas guarda o SHA-256 do pedido, que inclui o valor. Para valor de baixa entropia (CPF, telefone), quem lê a tabela consegue recuperá-lo por força bruta durante as 24 h do TTL. Opções: aceitar (quem lê a tabela já lê o rascunho da tarefa: não conferido); HMAC com segredo (precisa de segredo novo); TTL curto para este recibo. **Recomendo TTL curto** (por exemplo, 10 min), que é uma linha em `DynamoFieldCheckReceipts.complete`. Deixei 24 h, o padrão da lib, porque o desenho não pede outro.

## Fora deste passo

Guias de observabilidade e painel do Grafana (arquiteto e devops). A lista de rotas das medidas está duplicada entre o painel e o BFF.
