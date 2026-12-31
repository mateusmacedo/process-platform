# Retorno P0a (#278, backend): contrato e assinaturas de "Descrever processo"

**Não compilado, não testado, sem `spotlessApply`.** Rodei só `tools/ai/check-idempotency.mjs` (ok) e conferi que `openapi.yaml` e `openapi.json` são iguais como dados. Nada de commit.

## O que rodar (quem orquestra)

1. `testClasses` de `assistance-core`, `assistance`, `assistance-consumer` e `assistance-persistence`.
2. `spotlessApply` nesses projetos.
3. Testes dos quatro; o `OpenApiContractTest` e a regeneração de `openapi/`, comparando com o espelho que escrevi à mão. O `openapi.json` é ignorado pelo git (`apps/backend/assistance/.gitignore:5`).

## Arquivos

Base `asst` = `apps/backend/assistance`; `core` = `asst/core/src/main/java/dev/processplatform/assistance/core`.

- Novos: `core/domain/model/{SuggestionResolution,ValidationTally,RecordedResolution,ResolutionReport}.java`, `core/domain/port/out/SuggestionResolutions.java`, `core/application/service/ResolveSuggestion.java`, `asst/src/.../adapters/in/rest/ResolutionBody.java`.
- Alterados: `core/AssistanceError.java`, `core/domain/model/{OperationType,ProposalContract,ProposalReview}.java`, `asst/src/.../{ErrorMapper,SuggestionBody,SuggestionsResource,UseCases}.java`, `packages/assistance-persistence/.../DynamoSuggestions.java`, `asst/openapi/openapi.{yaml,json}`.

## Assinaturas

```java
// core.domain.model
enum OperationType { ..., SET_FIELD_RULE, SET_DEFAULT_BRANCH("setDefaultBranch"), SET_ASSIGNEE }
enum SuggestionResolution { APPLIED, PARTIAL, DISCARDED, OBSOLETE;
  public String value(); public static Optional<SuggestionResolution> of(String value) }
record ValidationTally(int errors, int warnings)
record RecordedResolution(SuggestionResolution resolution, ValidationTally validation /* nulo */, Instant resolvedAt)
record ResolutionReport(SuggestionId suggestion, SuggestionIntent intent, SuggestionResolution resolution,
    ValidationTally validation /* nulo */, boolean recorded /* false na repetição */)

// core.domain.port.out
interface SuggestionResolutions {
  Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id, RecordedResolution resolution); // false: já há um, ou a sugestão sumiu
  Uni<RecordedResolution> resolutionOf(WorkspaceId workspace, SuggestionId id);                 // item nulo sem desfecho
}

// core.application.service
public final class ResolveSuggestion {
  record Command(WorkspaceId workspace, SuggestionId suggestion, SuggestionResolution resolution, ValidationTally validation)
  ResolveSuggestion(Grants grants, Suggestions suggestions, SuggestionResolutions resolutions, Clock clock)
  Uni<ResolutionReport> execute(Command command)          // throw #278
}

// core
static AssistanceError AssistanceError.resolutionConflict()  // Code.RESOLUTION_CONFLICT, "resolution_conflict", 409

// persistência
DynamoSuggestions implements SuggestionResolutions      // resolve e resolutionOf: throw #278

// REST
record SuggestionBody(String intent, String text, List<Answer> answers, Base base, Selection selection, JsonNode document)
  Graph editingDesign()   // nulo sem document; com document: throw #278
record ResolutionBody(String resolution, Validation validation) { record Validation(Integer errors, Integer warnings) }
  ResolveSuggestion.Command toCommand(String workspaceId, String suggestionId)   // throw #278
Uni<Void> SuggestionsResource.resolve(workspaceId, suggestionId, @RestHeader idempotencyKey, ResolutionBody body)  // 204
```

Também `throw #278`: `ProposalReview.requireDefaultBranch` (toda operação `setDefaultBranch` numa proposta) e `SuggestionsResource.recordResolution`.

## Para o qa fazer nos fakes (não editei testes)

- `asst/src/test/.../StubStore.java` (`@Mock`): implementar também `SuggestionResolutions`. Sem isso a porta cai no `DynamoSuggestions` real, que lança.
- `core/src/testFixtures/.../InMemoryAssistance.java`: implementar `SuggestionResolutions`.
- `Suggestions` não mudou; os demais fakes seguem como estão.

## Formato JSON

### Pedido com o desenho em edição

`POST /v1/workspaces/{workspaceId}/assistance/suggestions`, com `Idempotency-Key`. `document` é opcional, o mesmo objeto do rascunho do `process`.

```json
{
  "intent": "describeProcess",
  "text": "Compras acima de mil passam pela Diretoria",
  "answers": [{ "question": "Qual a alçada?", "answer": "acima de mil" }],
  "base": {
    "processId": "p-1",
    "draftRevision": 3,
    "editorChange": 7,
    "levelPath": []
  },
  "document": {
    "version": 2,
    "lanes": [],
    "graph": {
      "nodes": [
        {
          "id": "start",
          "type": "start",
          "position": { "x": 40, "y": 0 },
          "data": { "label": "Início", "trigger": "manual" }
        },
        {
          "id": "end",
          "type": "end",
          "position": { "x": 40, "y": 280 },
          "data": { "label": "Fim", "outcome": "completed" }
        }
      ],
      "edges": [
        {
          "id": "start-end",
          "source": "start",
          "target": "end",
          "sourceHandle": "out",
          "targetHandle": "in"
        }
      ]
    }
  }
}
```

A forma de `document` segue `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/Documents.java:6-19`. Resposta: `202 {"suggestionId":"..."}`, como hoje. `document` ilegível: `400 invalid_input` (P2). Sem `document`, o `@JsonInclude(NON_NULL)` deve manter o `requestHash` de antes (**não conferido**: conferir que vale no `ObjectMapper` injetado).

### Operações

`type` e `kind` são `string` no OpenAPI, sem enum (`asst/openapi/openapi.yaml`, `OperationView`): nada mudou no contrato para elas. Os campos não usados vêm vazios.

```json
{"type":"setDefaultBranch","nodeId":"n3","branchId":"b2"}
{"type":"addStep","id":"n6","kind":"merge","label":"Reunião dos caminhos"}
```

Nos testes de núcleo: `new ProposalJson().operation("setDefaultBranch", "nodeId", "n3", "branchId", "b2")`. A ferramenta do modelo passa a se chamar `set_default_branch` (só em `describeProcess`), gerada pelo `PartTool`.

### Desfecho

`POST /v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}/resolution`, com `Idempotency-Key`.

```json
{"resolution":"applied","validation":{"errors":0,"warnings":2}}
{"resolution":"partial","validation":{"errors":1,"warnings":0}}
{"resolution":"discarded","validation":null}
{"resolution":"obsolete","validation":null}
```

`204` sem corpo, também na repetição igual.

### Erros

Corpo `{"error":{"code":"...","message":"...","requestId":"..."}}`.

| Status | `code`                                                                    | Quando                                                                                                              |
| ------ | ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| 400    | `invalid_input`                                                           | sem corpo ("Informe o desfecho."), `resolution` desconhecida, contagem negativa ou incompleta (as duas últimas: P2) |
| 400    | `invalid_input`                                                           | sem `Idempotency-Key` válida (`ErrorMapper.repetition`)                                                             |
| 403    | `forbidden` ("Você não tem permissão para fazer isso.")                   | vê a sugestão, mas não é o autor                                                                                    |
| 404    | `not_found` ("Não encontrado.")                                           | não existe, é de outro espaço, ou é de outra pessoa sem leitura                                                     |
| 409    | `resolution_conflict` ("Esta sugestão já tem outro desfecho registrado.") | desfecho diferente do gravado                                                                                       |
| 503    | os de hoje                                                                | autorização indisponível                                                                                            |

## O que não fiz, de propósito (vermelho do P1)

- `merge`: `StepBlocks.KINDS` não mudou; hoje a proposta é recusada com `OUT_OF_CONTRACT`. É o motivo certo do vermelho.
- Ramo automático sem condição nem padrão (E3), `automatic = true` e as instruções (E4): P2, sem método novo.
- `ChangedSteps`: `SET_DEFAULT_BRANCH` precisa entrar em `INSIDE_A_STEP` e nas mudanças por bloco no P2.
- Caso D-01, `TestConversations` e consumidor: intocados.
- Log `suggestion_resolved`, medida `SuggestionResolutions`, README e painel: P2 e P8.

## Depende de outro papel

- **P3 (BFF):** acrescentar `POST /v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}/resolution` em `assistanceRoutePatterns`. Até lá `TestAssistanceRoutesSeguemOContratoDoAssistance` (`backoffice-bff/cmd/backoffice-bff/assistance_routes_test.go:33-48`) fica **vermelho**, porque o contrato já tem a rota.
- **P0b/P5 (painel):** `document` no pedido, a rota `resolution`, o `code` `resolution_conflict`, `setDefaultBranch` e `kind: "merge"` em `assistance-contract.ts`.
- **P1 (qa):** os dois fakes acima. Se os `@QuarkusTest` do desfecho lançarem `UnsupportedOperationException` na persistência, é o `StubStore` ainda sem a porta.
- **P9 (docs):** ADR 0065 (`setDefaultBranch`, rota `resolution`).

## Conferido por leitura

- Entrega parte a parte: `Suggestion.refusalOf` chama `ProposalReview.refusalSoFar`, que passa por `requireContents` e `requireMeaning` e só captura `RefusedProposal`. A parte `setDefaultBranch` lança `#278`, sem falso verde.
- `switch` sobre `AssistanceError.Code`: só `ErrorMapper.statusOf`, já com o código novo.
- `PartToolTest.java:32` conta `OperationType.values().length + 7`: acompanha a constante nova.

## Decisões

| Questão                              | Opções                                                                 | Escolhida, porquê e fonte                                                                                                                                                           |
| ------------------------------------ | ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Porta do desfecho                    | método em `Suggestions`; porta nova                                    | Porta nova, como `SuggestionStops`: não quebra quem implementa `Suggestions` (`StaleSuggestions.java:13`, `StubStore.java:46`)                                                      |
| Quem implementa                      | classe nova; `DynamoSuggestions`                                       | `DynamoSuggestions`: o desfecho é atributo do item dela (desenho-descrever-processo.md, 2.5)                                                                                        |
| `setDefaultBranch` sem comportamento | sem constante; aceitação silenciosa; recusa                            | Constante e `throw #278`: o qa compila e não há falso verde (`ProposalReview.requireMeaning`)                                                                                       |
| Enum de `type` e `kind` no OpenAPI   | `@Schema(enumeration)`, como em `PartView.java:19-21`; manter `string` | Manter: os dois já são `string` sem enum, o pedido manda seguir a forma vizinha, e fechar a lista muda o contrato que já existe. Se quiser o enum, é uma anotação em `ProposalView` |
| `403` x `404`                        | `404` para todo não autor; `403` para quem vê                          | `403` para quem vê (`Suggestion.requireReadableBy`), `404` para os demais: cumpre o `403` do pedido sem revelar identificador (`AssistanceError.notFound`)                          |
| Repetição igual                      | comparar também a validação; só o desfecho                             | Só `resolution` (desenho E8: "desfecho diferente responde `409`"); vale o gravado primeiro                                                                                          |
| Sugestão ainda pendente              | recusar; aceitar                                                       | Aceitar: o desenho não restringe (E8) e parar e aplicar pode chegar antes do encerramento. Confirmar no P2                                                                          |
| Chave do espaço desligada            | recusar; aceitar                                                       | Aceitar, como cancelar e parar (`StopSuggestion.java`, NOTE)                                                                                                                        |
| `validation`                         | contagens; lista de problemas                                          | Contagens inteiras: a tabela guarda `validationErrors` e `validationWarnings` (desenho 2.5)                                                                                         |
| Código do `409`                      | reusar `idempotency_key_reused`; novo                                  | `resolution_conflict`: o painel distingue os dois casos (`AssistanceError.Code`)                                                                                                    |
| `document: null` explícito           | erro; igual a ausente                                                  | Igual a ausente, como `selection` e `answers` (`SuggestionBody.selected`)                                                                                                           |
