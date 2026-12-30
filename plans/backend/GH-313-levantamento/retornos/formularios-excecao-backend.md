# Retorno: conferência e exceção na resolução do incidente (passo D2), #352

## Estado

Código dos sete itens escrito. Go conferido (`go vet ./...` e testes de `cmd/` e `machineauth`, verdes). **Java não compilado, não formatado e não testado**: assinaturas e importações conferidas só por leitura.

## Atenção do orquestrador

1. **Espaço que já existe**: ninguém do espaço consegue se dar a permissão nova. O papel Administrador é gravado na criação (`Role.administrator` = `Permission.all()` daquele momento), não há migração, e `Grants.changedRole` faz `requireAll(permissions)`: só concede quem já tem. Nos espaços existentes, só o administrador da plataforma pode incluí-la no papel. Espaço novo: o Administrador já nasce com ela. O painel precisa do nome e da descrição (abaixo). Se o mantenedor quiser outra coisa para os existentes (migração do papel), é decisão dele.
2. **Volta atrás**: `JsonText` usa `ObjectMapper` estrito. A versão anterior do código não lê um incidente gravado com `notChecked` ou `override` (só existem quando não vazios). Desfazer o deploy do `run` depois de um uso exige corrigir esses itens ou voltar adiante.
3. **Locks e checksums**: o `run` ganhou `:process-cel` e `:machine-client`.

## Arquivos alterados (meus)

- `apps/backend/activity-worker`: `internal/machineauth/verifier.go` e `_test`; `cmd/activity-worker/{check_config,check_function,check_routes,check_batch_routes,runtime}.go` e os testes `check_{config,function,routes,batch_routes}_test.go`; `README.md`.
- `apps/backend/access/core/.../domain/model/Permission.java`.
- `apps/backend/run/core` (`src/main`): `RunError`; `domain/model/{RunPermission,ResolutionRequest,IncidentResolution,RunFact,ProcessRun}`; novos `domain/model/{FieldVerdict,PendingCheck,PendingChecks,CheckOverride,ResolutionChecks,FieldVerdicts}`, `domain/port/out/{FieldChecker,CheckReports}`, `application/service/FieldChecks`; `application/service/{RunInterventions,RequestResolution}`.
- `apps/backend/run`: `build.gradle`, `application.properties`, `openapi/openapi.yaml` (editado à mão); `adapters/in/rest/{ErrorMapper,ResolutionBody,RunIncidentResolutionsResource}`; novos `adapters/out/rest/{ActivityWorkerClient,HttpFieldChecker}`, `config/LoggedCheckReports`; `config/UseCases`.
- `packages/run-persistence`: `RunParts`, `EventBodies`.
- `packages/outbox`: `MetricLines` (constante `FIELD_CHECK_OVERRIDES`).
- BFF: nada; `internal/relay` repassa o corpo cru.

## Contrato para o painel

`POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/incidents/{incidentId}/resolutions`, `Idempotency-Key` como hoje.

```json
{
  "kind": "confirm",
  "values": { "cnpj": "..." },
  "override": { "justification": "10 a 500 caracteres" }
}
```

| Resposta                                                     | Quando                                                                                                                                  |
| ------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------- |
| `422 field_check_refused`, `error.fields: [{name, message}]` | recusado, ou indisponível em campo `block`; `name` é o id do campo ou o endereço da célula (`grupo.linha.subcampo`, o de `CellAddress`) |
| `400 invalid_input`                                          | exceção sem campo barrado, fora de `confirm`, justificativa fora de 10 a 500, valor de campo conferido que não é texto ou passa de 200  |
| `400 too_many_checked_values`                                | mais de 50 valores distintos                                                                                                            |
| `429 too_many_checks`                                        | limite do conferidor                                                                                                                    |
| `403 forbidden`                                              | `override` sem `executions:override-check` (além de `executions:manage`)                                                                |

Histórico (`run.incident-resolution-requested.v1`), opcionais: `notChecked: [endereço]` e `override: {justification, fields}`. A listagem de incidentes não mudou.

Permissão `executions:override-check`, texto proposto: nome "Passar por cima da conferência", descrição "Concluir um incidente com um valor que a API de conferência recusou ou não respondeu, com justificativa." Vai em `apps/frontend/backoffice/src/shared/api/permission-labels.ts`.

## Assinaturas novas

- `ProcessRun.requestResolution(IncidentId, ResolutionRequest, Authorship, ResolutionChecks)` (a de 3 argumentos segue) e `ProcessRun.checksFor(IncidentId, ResolutionRequest, ExpressionEngine): List<PendingCheck>`.
- `new RequestResolution(Grants, Runs, Clock, ExpressionEngine, FieldChecks, CheckReports)` (a de 3 segue, sem conferir).
- `new FieldChecks(FieldChecker, Duration)`; `FieldChecker.checkAll(Batch(workspace, run, values, cells, person)): Uni<List<FieldVerdict>>`; `CheckReports.refused/overridden(workspace, run, incident, int fields)`.
- `ResolutionRequest(..., Optional<String> override)`; `IncidentResolution(..., List<String> notChecked, Optional<CheckOverride>)`; `RunFact.IncidentResolutionRequested(..., notChecked, override)`; as três com o construtor antigo mantido.
- `RunError.fieldCheckRefused(List<Field>)`, `tooManyChecks`, `tooManyCheckedValues`, `fields()`.
- Go: `machineauth.Config{Issuer, JWKSURL, TaskClientID, RunClientID}`; `Verify(ctx, token) (Caller, error)`.

## Observabilidade

| Sinal                                                                                        | Onde                     |
| -------------------------------------------------------------------------------------------- | ------------------------ |
| `field_check_batch ... caller=task\|run`                                                     | log do `activity-worker` |
| `field_check_batch workspaceId runId cells distinct result durationMs`, `field_check_failed` | log do `run`             |
| `WARN Field check refused` / `Field check overridden workspaceId runId incidentId fields`    | log do `run`             |
| `RequestRefusals` com o código                                                               | recusa (já existia)      |
| `FieldCheckOverrides` (soma de campos, dimensão `workspaceId` como propriedade)              | medida nova              |

Nenhum leva valor, justificativa nem pessoa (o `run`). Sem painel nem alerta novo para `FieldCheckOverrides`: a infraestrutura não é minha.

## Decisões

| Questão                          | Opções                                                          | Escolhida e porquê                                                                                                                                           |
| -------------------------------- | --------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Ids iguais nos dois clientes     | aceitar; falhar na partida                                      | falhar: o nome do chamador ficaria ambíguo                                                                                                                   |
| Onde conferir                    | agregado; só o caso de uso                                      | o caso de uso pede os vereditos fora da gravação (uma vez, mesmo no conflito); o agregado exige um por campo e decide (desenho 3.3)                          |
| Campo oculto                     | conferir tudo; ocultar como o `task`                            | ocultar: traz `:process-cel` para a API do `run`; conferir oculto recusaria o que o motor descarta                                                           |
| Interpretador (`UncheckedMarks`) | marcar o dado da etapa; não mexer                               | não mexer: o pedido fala de fato e persistência, e mudar o `ResolutionInput` mexe no replay. **Lacuna**: o `confirm` não marca o dado como não conferido     |
| Indisponível que barra           | `409 field_check_unavailable` (task); `422 field_check_refused` | 422, como o desenho; a mensagem do campo diz que a API não respondeu                                                                                         |
| Nome do campo no erro            | `address` (desenho); `name`                                     | `name`, o formato comum de `ErrorResponse.Field`                                                                                                             |
| Repetição com `override`         | reexigir a permissão; devolver o recibo                         | recibo (`Commands.run` confere só `executions:manage`): mesma pessoa, mesma chave, sem efeito novo                                                           |
| Medida da recusa                 | medida nova; `RequestRefusals`                                  | a existente, por código                                                                                                                                      |
| Reuso com o `task`               | mover para lib; duplicar                                        | duplicados `ActivityWorkerClient` e `HttpFieldChecker` (só lote), o veredito e o teto de 50 valores e 8 s: o `task` não é meu e um serviço não importa outro |

## Casos a provar

- Recusado, indisponível `block` e `allow` (grava `notChecked`), `429`, mais de 50 distintos, valor repetido conferido uma vez, célula de grupo (endereço), campo e célula ocultos fora do lote.
- Exceção: 403 sem a permissão; 400 sem campo barrado, fora de `confirm`, justificativa de 9 e 501 (inclusive com espaços nas pontas); com ela, grava `override.fields`; obrigatório ausente e tipo inválido seguem recusados pelo worker.
- Sem chamada à API quando a execução está pausada, o incidente resolvido ou o tipo não é aceito; `retry` não lê a execução a mais.
- Conflito de gravação não chama a API de novo; repetição com a mesma chave devolve o recibo sem conferir.
- Persistência: ida e volta com e sem os campos; item antigo lido como vazio.
- Dublê de `FieldChecker` para os testes do `run` (o qa escreve). `CheckReports.NONE` serve aos testes do núcleo.

## Vai falhar ou falta (testes e arquivos fora do meu escopo)

- `access`: `PermissionsResourceTest` e `ValueObjectsTest` (catálogo); `run`: `PermissionMatrixTest`, se listar as permissões.
- `apps/backend/run/README.md` (rota de resoluções) e o painel não foram tocados.

## O que rodar

```bash
./gradlew resolveAndLockAll --write-locks
./gradlew -Pruntime=container :run:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 classes testClasses spotlessCheck :run:quarkusBuild
./gradlew spotlessApply
./gradlew :run-core:test :run:test :run-worker:test :run-persistence:test :access-core:test :access:test
```

Conferir depois do build se o `openapi.yaml` gerado bate com o editado à mão. O `go test` rodou em `./cmd/...` e `./internal/machineauth/`.
