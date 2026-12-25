# Retorno: fatia 16.2, parte de serviço (issue #242)

Situação: FINAL

**Nada foi compilado nem testado.** O código e os testes foram escritos pela leitura, como o pedido manda. Conferi por script só imports faltando ou sobrando nos 76 arquivos Java (nenhum) e o hash de referência, calculado à parte.

## 0. Os oito arquivos fora da lista, com o aval de 25/12 (09:36 e 09:46)

| Arquivo do `process`                                   | O que mudou                                                                                                        |
| ------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------ |
| `core/.../application/service/GraphCheck.java`         | o componente `partners`, por último, com a conferência de nulo                                                     |
| `core/.../application/service/ValidateProcess.java`    | a terceira leitura (`CollaborationReads`), o componente `references` em `Reads` e o quarto argumento do `validate` |
| `core/.../application/service/ViewPartner.java`        | recebe `Definitions` e devolve `Result(partner, usedBy)`                                                           |
| `core/.../domain/port/out/Partners.java`               | o método `uses(workspace, id)` e a nota do `partner_in_use`                                                        |
| `src/.../adapters/out/persistence/DynamoPartners.java` | `uses(...)`; a remoção exige que não haja a marca `inUse` e pede o item de volta na recusa                         |
| `src/.../config/UseCases.java`                         | três montagens: `graphCheck` (`Partners`), `viewPartner` e `removePartner` (`Definitions`)                         |
| `core/src/test/.../application/service/Scenario.java`  | o campo `partners`, passado ao `InMemoryVersions` e ao `GraphCheck`                                                |
| `build.gradle`                                         | uma linha, `implementation project(':outbox')`, depois de `:tracing`, como no `access`                             |

**A lib `outbox` no `process`, pela leitura: não quebra a montagem do Quarkus.** O único bean dela é o `OutboxProducers`, e os dois produtores pedem `EventBridgeAsyncClient` e `OutboxSettings`, que o `process` não tem. Mas o Quarkus não o descobre: a lib não tem `META-INF/beans.xml` nem índice do Jandex, ao contrário da `rest-errors` e da `tracing`, e só as aplicações `consumer` a indexam (`quarkus.index-dependency.outbox`). O `access` usa a lib assim, sem indexá-la. Não acrescente essa configuração ao `process`.

O `eventbridge` é `compileOnly` na lib e não entra no pacote (o lock do `access` também não o tem); eu tinha dito o contrário na mensagem. O que entra em execução é o `com.networknt:json-schema-validator:2.0.8` e o que ele puxa. O `process` já usa essa mesma versão nos testes, então o lock não tem conflito.

## 1. O que foi feito

- **Modelo**: `Collaboration`, `Participant`, `ParticipantProcess`, `MessageFlow` (com `End`), `InteractionNode` (com `FlowElement`) e `MessageFlowSide`; a colaboração por último em `Declarations`, com a conta de vazio; o lado do fluxo por tipo no catálogo, que vai à versão 7.
- **Documento**: leitura estrita e gravação de `declarations.collaboration`.
- **Forma canônica, hash e comparação**: a colaboração entra só com conteúdo; participante, fluxo e a própria colaboração na comparação.
- **Regras**: os sete códigos da seção 4.3 que são da 16.2, mais os ids na regra de id repetido.
- **Uso dos parceiros**: gravado na publicação, lido em `GET .../partners/{id}` (`usedBy`), e a remoção recusada com `409 partner_in_use`, decidida dentro da transação.
- **Contrato REST**: `messageFlowSide` no catálogo, `usedBy` e o `409` novo no parceiro; golden atualizado; exemplos da Tabela 7.4 em JSON.
- **ADR 0059** novo, a linha no índice e o trecho da forma canônica no ADR 0039.
- **`RequestCapture`** do `process`, com teste, e a prova do `X-Request-Id`.

## 2. Arquivos, por projeto

**process-graph** (12)

- alterado: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Declarations.java`
- alterado: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeType.java`
- alterado: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java`
- alterado: `packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/DeclarationsTest.java`
- alterado: `packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/NodeTypesTest.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Collaboration.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/InteractionNode.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/MessageFlow.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/MessageFlowSide.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Participant.java`
- novo: `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/ParticipantProcess.java`
- novo: `packages/process-graph/src/test/java/dev/processplatform/process/graph/domain/model/CollaborationTest.java`

**process-document** (5)

- alterado: `packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationReader.java`
- alterado: `packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationWriter.java`
- novo: `packages/process-document/src/main/java/dev/processplatform/process/document/CollaborationReader.java`
- novo: `packages/process-document/src/main/java/dev/processplatform/process/document/CollaborationWriter.java`
- novo: `packages/process-document/src/test/java/dev/processplatform/process/document/GraphDocumentCollaborationTest.java`

**process-core** (36)

- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/ProcessError.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/GraphCheck.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/PublishVersion.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/RemovePartner.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ValidateProcess.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/ViewPartner.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalDeclarations.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DeclarationRules.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/port/out/Partners.java`
- alterado: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/port/out/Versions.java`
- alterado: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/ProcessErrorTest.java`
- alterado: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/PartnersTest.java`
- alterado: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/Scenario.java`
- alterado: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/GraphHashTest.java`
- alterado: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/RevisionDiffTest.java`
- alterado: `apps/backend/process/core/src/testFixtures/java/dev/processplatform/process/core/application/service/InMemoryPartners.java`
- alterado: `apps/backend/process/core/src/testFixtures/java/dev/processplatform/process/core/application/service/InMemoryVersions.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/CollaborationReads.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/application/service/PartnerUsages.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalCollaboration.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CollaborationIssues.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CollaborationReferences.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CollaborationRules.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/MessageFlowRules.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/PartnerUsage.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/PartnerUse.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/VersionPartners.java`
- novo: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/VersionUses.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/CollaborationReadsTest.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/application/service/PartnerUsageTest.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/CollaborationHashTest.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/CollaborationRulesTest.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/MessageFlowRulesTest.java`
- novo: `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/TestCollaborations.java`

**process** (26)

- alterado: `apps/backend/process/build.gradle`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/ErrorMapper.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/NodeTypesResponse.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/PartnerResponse.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/PartnersResource.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoPartners.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoVersions.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/ProcessTable.java`
- alterado: `apps/backend/process/src/main/java/dev/processplatform/process/config/UseCases.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/Documents.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/ErrorMapperTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/OpenApiResponsesTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/PartnersResourceTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/VersionsResourceTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/DynamoPartnersTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/DynamoVersionsTest.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/FlociProfile.java`
- alterado: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/InMemoryVersions.java`
- alterado: `apps/backend/process/src/test/resources/node-types.json`
- novo: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/RequestCapture.java`
- novo: `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/PartnerUsageItems.java`
- novo: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/CollaborationResourceTest.java`
- novo: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/MessageFlowTableTest.java`
- novo: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/in/rest/RequestCaptureLogContextTest.java`
- novo: `apps/backend/process/src/test/java/dev/processplatform/process/adapters/out/persistence/FlociPartnerUsageTest.java`
- novo: `apps/backend/process/src/test/resources/message-flow-table.json`

**docs** (3)

- alterado: `docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md`
- alterado: `docs/adr/README.md`
- novo: `docs/adr/0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md`

## 3. Para o painel e o e2e

Nenhuma rota nova e nenhuma permissão nova. O que muda em cada operação:

| Operação                                                                      | Pedido                                                | Resposta                                                                                              |
| ----------------------------------------------------------------------------- | ----------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| `POST` e `GET .../processes`, `GET` e `PUT .../draft`, `GET .../versions/{n}` | o `document` pode trazer `declarations.collaboration` | o `document` volta como foi gravado                                                                   |
| `POST .../validations`                                                        | o mesmo                                               | códigos novos em `issues`                                                                             |
| `POST .../versions`                                                           | igual                                                 | `422 invalid_graph` com os códigos novos em `error.issues`; `409 conflict` se um parceiro citado saiu |
| `GET .../comparisons`                                                         | igual                                                 | `kindLabel` novos em `declarations`                                                                   |
| `GET .../node-types`                                                          | igual                                                 | `messageFlowSide` em cada item                                                                        |
| `GET .../partners/{partnerId}`                                                | igual                                                 | `usedBy`                                                                                              |
| `DELETE .../partners/{partnerId}`                                             | igual                                                 | `409 partner_in_use`                                                                                  |

### `declarations.collaboration` no documento

```json
{
  "id": "col-compra",
  "name": "Compra com o fornecedor",
  "documentation": [{ "text": "Quem participa da compra" }],
  "extensionElements": { "area": "compras" },
  "participants": [
    { "id": "p-loja", "name": "Loja", "processRef": { "self": true } },
    {
      "id": "p-fornecedor",
      "name": "Fornecedor",
      "partnerEntityRefs": ["<partnerId do tipo entity>"],
      "partnerRoleRefs": ["<partnerId do tipo role>"]
    },
    {
      "id": "p-entrega",
      "processRef": {
        "definitionId": "<id do processo>",
        "name": "Entregar",
        "version": 2
      }
    }
  ],
  "messageFlows": [
    {
      "id": "mf-pedido",
      "name": "Pedido",
      "sourceRef": {
        "participantRef": "p-loja",
        "elementRef": "compra/enviar"
      },
      "targetRef": { "participantRef": "p-fornecedor" }
    }
  ]
}
```

- Só `id` é obrigatório na colaboração e no participante; no fluxo, `id`, `sourceRef` e `targetRef`; na ponta, `participantRef`.
- `processRef`: `{ "self": true }`, a versão (`definitionId`, `name`, `version`, os três) ou ausente. `self: false`, ou `self` com outro membro, recusa.
- `outlined` (lógico, no participante) diz se o Pool tem contorno e só aparece quando difere do padrão: o próprio processo nasce sem contorno (`false`) e os outros, com (`true`). Um só Pool pode ficar sem.
- `elementRef` usa `/` entre os níveis de subprocesso. Raia não é elemento: recusa.
- `documentation` e `extensionElements` valem nos três, como nas outras definições.
- Membro fora desses recusa o documento com `400 invalid_input` e o caminho, por exemplo `declarations.collaboration.messageFlows[0].messageRef`.
- Colaboração só com `id` conta como nenhuma: a conta de vazio do painel precisa dizer o mesmo (participantes, fluxos, nome, documentação e extensões, todos vazios).
- O painel de hoje descarta o membro que não conhece ao gravar: ele precisa ler e gravar a colaboração, inclusive o `outlined`, antes de abrir um documento com ela.

### Códigos de validação

Todos são erro. `itemId` é o id do participante ou do fluxo. `field`, quando há, é o membro do documento.

| Código                                  | Chave                                        | `field`                                  | Texto                                                                                                                                                                                                                                                                  |
| --------------------------------------- | -------------------------------------------- | ---------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `duplicate-declaration-id` (já existia) | `<código>:<id>`                              |                                          | O id "x" é usado por mais de uma definição.                                                                                                                                                                                                                            |
| `participant-self-repeated`             | `<código>:<participante>`                    |                                          | O participante "X" repete o próprio processo, que só pode ser um participante.                                                                                                                                                                                         |
| `pool-outline-repeated`                 | `<código>:<participante>`                    |                                          | O Pool do participante "X" está sem contorno, e só um Pool pode ficar assim.                                                                                                                                                                                           |
| `participant-process-unknown`           | `<código>:<participante>`                    |                                          | O participante "X" usa a versão 2 do processo "Vender", que não existe neste espaço de trabalho.                                                                                                                                                                       |
| `partner-unknown`                       | `<código>:<participante>:<field>:<parceiro>` | `partnerEntityRefs` ou `partnerRoleRefs` | O participante "X" cita uma empresa (ou: um papel) que não existe nos parceiros deste espaço de trabalho.                                                                                                                                                              |
| `message-flow-same-pool`                | `<código>:<fluxo>`                           |                                          | O fluxo de mensagem "Y" liga dois pontos do mesmo participante, e ele só liga participantes diferentes.                                                                                                                                                                |
| `message-flow-end-unknown`              | `<código>:<fluxo>:<field>`                   | `sourceRef` ou `targetRef`               | A origem (ou: O destino) do fluxo de mensagem "Y" é um participante que não existe. / é um elemento que não existe no processo do participante "X". / aponta um elemento do participante "X", que não tem processo.                                                    |
| `message-flow-end-not-allowed`          | `<código>:<fluxo>:<field>`                   | `sourceRef` ou `targetRef`               | A origem do fluxo de mensagem "Y" é o bloco "B" (Início), que só pode ser o destino de um fluxo de mensagem. / é o bloco "B" (Decisão exclusiva), e só participante, atividade e evento de mensagem se ligam a fluxo de mensagem. / é uma raia, e só participante, ... |
| `version-uses-limit`                    | `<código>`                                   |                                          | O processo usa mais de 48 conexões e parceiros, o máximo de uma versão. (só na publicação)                                                                                                                                                                             |

Sem nome, a mensagem usa o id. O parceiro do tipo errado (um papel em `partnerEntityRefs`) também é `partner-unknown`.

Resposta de `POST .../validations`, com um parceiro que não existe e o Início na origem:

```json
{
  "issues": [
    {
      "key": "partner-unknown:p-fornecedor:partnerEntityRefs:pe-sumiu",
      "code": "partner-unknown",
      "severity": "error",
      "itemId": "p-fornecedor",
      "field": "partnerEntityRefs",
      "message": "O participante \"Fornecedor\" cita uma empresa que não existe nos parceiros deste espaço de trabalho."
    },
    {
      "key": "message-flow-end-not-allowed:mf-pedido:sourceRef",
      "code": "message-flow-end-not-allowed",
      "severity": "error",
      "itemId": "mf-pedido",
      "field": "sourceRef",
      "message": "A origem do fluxo de mensagem \"Pedido\" é o bloco \"Início\" (Início), que só pode ser o destino de um fluxo de mensagem."
    }
  ],
  "levels": []
}
```

Na publicação, a mesma lista vem em `error.issues`:

```json
{
  "error": {
    "code": "invalid_graph",
    "message": "O grafo tem erros que impedem a publicação.",
    "requestId": "...",
    "issues": [
      {
        "key": "message-flow-same-pool:mf-pedido",
        "code": "message-flow-same-pool",
        "severity": "error",
        "itemId": "mf-pedido",
        "message": "O fluxo de mensagem \"Pedido\" liga dois pontos do mesmo participante, e ele só liga participantes diferentes."
      }
    ]
  }
}
```

### Catálogo de nós

Cada item de `GET /node-types` ganha `messageFlowSide`, por último:

```json
{
  "kind": "annotation",
  "inputLimit": 0,
  "outputMode": "none",
  "ports": [],
  "fields": [],
  "eventDefinitionTypes": [],
  "messageFlowSide": "none"
}
```

- `both`: `task`, `human-task`, `approval`, `automated-task`, `send-message`, `subprocess`, `for-each`;
- `target`: `start`, `wait-event`, `exception`;
- `source`: `throw-event`, `end`;
- `none`: `timer`, `decision`, `merge`, `inclusive-split`, `inclusive-join`, `parallel-split`, `parallel-join`, `loop`, `annotation`.

O golden é `apps/backend/process/src/test/resources/node-types.json`: a cópia do e2e precisa da mesma mudança.

### Comparação de versões

Em `declarations.added`, `removed` e `changed`, com `declarationId`, `name` (o id, sem nome) e `kindLabel`: `Participante`, `Fluxo de mensagem` ou `Colaboração` (só quando ela tem nome, documentação ou extensões, e isso mudou).

```json
{
  "from": "1",
  "to": "draft",
  "nodes": { "added": [], "removed": [], "changed": [] },
  "edges": { "added": [], "removed": [], "changed": [] },
  "lanes": { "added": [], "removed": [], "changed": [] },
  "declarations": {
    "added": [
      {
        "declarationId": "p-fornecedor",
        "name": "Fornecedor",
        "kindLabel": "Participante"
      },
      {
        "declarationId": "mf-pedido",
        "name": "Pedido",
        "kindLabel": "Fluxo de mensagem"
      }
    ],
    "removed": [],
    "changed": [
      {
        "declarationId": "col-compra",
        "name": "Compra",
        "kindLabel": "Colaboração"
      }
    ]
  }
}
```

### Parceiro

`GET .../partners/{partnerId}` ganha `usedBy`, por nome do processo e com as versões em ordem crescente; `[]` quando ninguém usa. A lista, a criação e a alteração **não** trazem o membro, embora o esquema seja o mesmo.

```json
{
  "partnerId": "...",
  "workspaceId": "w-1",
  "type": "entity",
  "name": "Acme",
  "description": null,
  "extensionElements": {},
  "createdAt": "2026-12-25T12:00:00Z",
  "updatedAt": "2026-12-25T12:00:00Z",
  "revision": 1,
  "usedBy": [{ "processId": "...", "name": "Comprar", "versions": [1, 2] }]
}
```
`DELETE .../partners/{partnerId}`, com o `If-Match` da revisão, responde `409` no corpo de erro comum:

```json
{
  "error": {
    "code": "partner_in_use",
    "message": "O parceiro não pode sair, porque versões publicadas o usam. Processos: \"Comprar\", \"Vender\".",
    "requestId": "..."
  }
}
```

A mensagem diz até cinco processos, e depois "e mais N".

### O que muda no `openapi.yaml`

- **Operações**: `DELETE /v1/workspaces/{workspaceId}/partners/{partnerId}` ganha a resposta `409` (`ErrorResponse`); `GET` da mesma rota muda só a descrição do `200`.
- **Esquemas**: `PartnerResponse` ganha `usedBy`; `UsingProcess` é novo (`processId`, `name`, `versions`); `Item1`, o item do catálogo de nós, ganha `messageFlowSide` (texto, com os quatro valores). `PartnersResponse` só referencia o `PartnerResponse`.
- **Sem mudança de esquema**: validação, publicação, comparação e documento (os códigos são texto, e o documento é livre).
- **Testes do contrato**: caso novo em `OpenApiResponsesTest`, `answersThePartnerInUseAsTheContractDeclares`, com o `200` com `usedBy` preenchido e o `409`. `OpenApiContractTest` e `PermissionMatrixTest` não mudam, porque não há operação nem permissão nova.

### Exemplos da Tabela 7.4

`apps/backend/process/src/test/resources/message-flow-table.json`: `cells` tem as 36 células (`from`, `to`, `allowed`; `pool` é o participante, `throw-event` é o intermediário na origem e `wait-event`, no destino), e `kinds` tem os 21 tipos e a raia (`kind`, `source`, `target`). Copie para o painel; `MessageFlowTableTest` confere que ele cobre tudo.

## 4. O que mudou nos arquivos da base, para a junção com a F4

As linhas da jarvis vêm antes e as minhas depois, em cada ponto. Onde as duas mexem na mesma linha:

- **`Declarations.java`**: o registro fica com `messages` e, por último, `collaboration`. O construtor de 5 parâmetros existe nas duas frentes ("sem mensagens" na dela, "sem colaboração" na minha): fica um só, que passa `List.of()` e `Optional.empty()`, e o de 6 (com mensagens) passa `Optional.empty()`. **`withCollaboration` precisa levar `messages`**, ou as perde. `isEmpty` soma as duas condições.
- **`DeclarationReader.java`**: `MEMBERS` e a chamada do construtor ganham as duas linhas. As três visibilidades (`documentation`, `extensions`, `closed`) mudaram igual nas duas frentes, como `baseElement` no gravador e `base` em `CanonicalDeclarations`.
- **`NodeTypes.java`**: o `receive-task` dela usa `activity(...)`, que já devolve `both`: nada a escrever. O golden dela precisa de `"messageFlowSide": "both"` nesse item, e `message-flow-table.json`, de uma linha em `kinds`. `NodeTypesTest.catalogsTheSideOfAMessageFlowOfEachKind` e o `VERSION` também: subi para 7, e a branch dela segue em 6 com 22 tipos.
- **`MessageFlowRulesTest`** lista as atividades pelo nome: acrescente `RECEIVE_TASK`.

#### `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/Declarations.java`

```diff
@@ -10,0 +11,4 @@ import java.util.Optional;
+ *
+ * <p>
+ * NOTE: a colaboração sem conteúdo conta como nenhuma: o processo que não diz
+ * com quem conversa continua sem o membro.
@@ -14 +18,2 @@ public record Declarations(List<ItemDeclaration> itemDefinitions,
-    List<EscalationDeclaration> escalations, List<SignalDeclaration> signals) {
+    List<EscalationDeclaration> escalations, List<SignalDeclaration> signals,
+    Optional<Collaboration> collaboration) {
@@ -30,0 +36,10 @@ public record Declarations(List<ItemDeclaration> itemDefinitions,
+    collaboration = collaboration.filter(Collaboration::hasContent);
+  }
+
+  /** As definições de um processo sem colaboração. */
+  public Declarations(List<ItemDeclaration> itemDefinitions,
+      List<ErrorDeclaration> errors, List<EventDefinition> eventDefinitions,
+      List<EscalationDeclaration> escalations,
+      List<SignalDeclaration> signals) {
+    this(itemDefinitions, errors, eventDefinitions, escalations, signals,
+        Optional.empty());
@@ -53 +68 @@ public record Declarations(List<ItemDeclaration> itemDefinitions,
-        && signals.isEmpty();
+        && signals.isEmpty() && collaboration.isEmpty();
@@ -122,0 +138,6 @@ public record Declarations(List<ItemDeclaration> itemDefinitions,
+  /** As mesmas definições, com a colaboração dada. */
+  public Declarations withCollaboration(Collaboration newCollaboration) {
+    return new Declarations(itemDefinitions, errors, eventDefinitions,
+        escalations, signals, Optional.of(newCollaboration));
+  }
+
```

#### `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeType.java`

```diff
@@ -10 +10 @@ import java.util.Optional;
- * evento de exceção preso, nas junções o tipo da abertura que forma par e, nos
+ * evento de exceção preso, nas junções o tipo da abertura que forma par, nos
@@ -12 +12,2 @@ import java.util.Optional;
- * EventDefinition por posição).
+ * EventDefinition por posição) e de que lado de um fluxo de mensagem ele pode
+ * ficar.
@@ -16 +17,3 @@ import java.util.Optional;
- * nó, e {@code outputPorts} fica vazio.
+ * nó, e {@code outputPorts} fica vazio. Só atividade e evento se ligam a fluxo
+ * de mensagem (BPMN 9.3.1): o gateway e o artefato são recusados pela
+ * categoria, qualquer que seja o tipo.
@@ -21 +24,2 @@ public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
-    List<EventDefinition.Type> eventDefinitionTypes) {
+    List<EventDefinition.Type> eventDefinitionTypes,
+    MessageFlowSide messageFlowSide) {
@@ -28,0 +33,5 @@ public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
+    Objects.requireNonNull(messageFlowSide, "messageFlowSide");
+    if (messageFlowSide != MessageFlowSide.NONE && !connectsTo(category)) {
+      throw new IllegalArgumentException(
+          "a categoria não se liga a fluxo de mensagem: " + category.value());
+    }
@@ -33,0 +43,10 @@ public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
+  /** O tipo que não se liga a fluxo de mensagem. */
+  public NodeType(NodeKind kind, NodeCategory category, InputLimit input,
+      OutputMode output, List<PortSpec> outputPorts, List<FieldSpec> fields,
+      boolean acceptsExceptions, Optional<NodeKind> pairedSplit,
+      List<EventDefinition.Type> eventDefinitionTypes) {
+    this(kind, category, input, output, outputPorts, fields,
+        acceptsExceptions, pairedSplit, eventDefinitionTypes,
+        MessageFlowSide.NONE);
+  }
+
@@ -41,0 +61,6 @@ public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
+  /** O mesmo tipo, no lado dado de um fluxo de mensagem. */
+  public NodeType onMessageFlow(MessageFlowSide side) {
+    return new NodeType(kind, category, input, output, outputPorts, fields,
+        acceptsExceptions, pairedSplit, eventDefinitionTypes, side);
+  }
+
@@ -69,0 +95,5 @@ public record NodeType(NodeKind kind, NodeCategory category, InputLimit input,
+
+  private static boolean connectsTo(NodeCategory category) {
+    return category == NodeCategory.ACTIVITIES
+        || category == NodeCategory.EVENTS;
+  }
```

#### `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/NodeTypes.java`

```diff
@@ -79 +79 @@ public final class NodeTypes {
-  public static final int VERSION = 6;
+  public static final int VERSION = 7;
@@ -140 +140 @@ public final class NodeTypes {
-        false, Optional.empty());
+        false, Optional.empty()).onMessageFlow(MessageFlowSide.TARGET);
@@ -204 +204,2 @@ public final class NodeTypes {
-        false, Optional.empty(), AWAITED_DEFINITIONS);
+        false, Optional.empty(), AWAITED_DEFINITIONS)
+        .onMessageFlow(MessageFlowSide.TARGET);
@@ -217 +218,2 @@ public final class NodeTypes {
-        false, Optional.empty(), THROWN_DEFINITIONS);
+        false, Optional.empty(), THROWN_DEFINITIONS)
+        .onMessageFlow(MessageFlowSide.SOURCE);
@@ -295 +297,2 @@ public final class NodeTypes {
-        false, Optional.empty(), ENDING_DEFINITIONS);
+        false, Optional.empty(), ENDING_DEFINITIONS)
+        .onMessageFlow(MessageFlowSide.TARGET);
@@ -313 +316,2 @@ public final class NodeTypes {
-        false, Optional.empty(), ENDING_DEFINITIONS);
+        false, Optional.empty(), ENDING_DEFINITIONS)
+        .onMessageFlow(MessageFlowSide.SOURCE);
@@ -325 +329,2 @@ public final class NodeTypes {
-        activityOutputs(output), fields, acceptsExceptions, Optional.empty());
+        activityOutputs(output), fields, acceptsExceptions, Optional.empty())
+        .onMessageFlow(MessageFlowSide.BOTH);
@@ -337 +342,2 @@ public final class NodeTypes {
-        ports, fields, true, Optional.empty());
+        ports, fields, true, Optional.empty())
+        .onMessageFlow(MessageFlowSide.BOTH);
```

#### `packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationReader.java`

```diff
@@ -61 +61,2 @@ final class DeclarationReader {
-      ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS);
+      ITEM_DEFINITIONS, ERRORS, EVENT_DEFINITIONS, ESCALATIONS, SIGNALS,
+      CollaborationReader.COLLABORATION);
@@ -100 +101,2 @@ final class DeclarationReader {
-        signals(declarations.get(SIGNALS), path.member(SIGNALS)));
+        signals(declarations.get(SIGNALS), path.member(SIGNALS)),
+        CollaborationReader.read(declarations, path));
@@ -355 +357 @@ final class DeclarationReader {
-  private static List<Documentation> documentation(JsonNode json,
+  static List<Documentation> documentation(JsonNode json,
@@ -373 +375 @@ final class DeclarationReader {
-  private static Map<String, Object> extensions(JsonNode json,
+  static Map<String, Object> extensions(JsonNode json,
@@ -423 +425 @@ final class DeclarationReader {
-  private static JsonNode closed(JsonNode json, DocumentPath path,
+  static JsonNode closed(JsonNode json, DocumentPath path,
```

#### `packages/process-document/src/main/java/dev/processplatform/process/document/DeclarationWriter.java`

```diff
@@ -63,0 +64 @@ final class DeclarationWriter {
+    CollaborationWriter.write(written, declarations.collaboration());
@@ -210 +211 @@ final class DeclarationWriter {
-  private static void baseElement(ObjectNode target, BaseElement element) {
+  static void baseElement(ObjectNode target, BaseElement element) {
```

#### `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/CanonicalDeclarations.java`

```diff
@@ -54,0 +55 @@ final class CanonicalDeclarations {
+    CanonicalCollaboration.put(members, declarations.collaboration());
@@ -155 +156 @@ final class CanonicalDeclarations {
-  private static Map<String, String> base(BaseElement element) {
+  static Map<String, String> base(BaseElement element) {
```

#### `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/DeclarationRules.java`

```diff
@@ -61,0 +62,4 @@ final class DeclarationRules {
+    declarations.collaboration().ifPresent(collaboration -> {
+      elements.add(collaboration);
+      elements.addAll(collaboration.elements());
+    });
```

#### `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/RevisionDiff.java`

```diff
@@ -11,0 +12 @@ import dev.processplatform.process.graph.domain.model.BaseElement;
+import dev.processplatform.process.graph.domain.model.Collaboration;
@@ -19,0 +21 @@ import dev.processplatform.process.graph.domain.model.Lane;
+import dev.processplatform.process.graph.domain.model.MessageFlow;
@@ -22,0 +25 @@ import dev.processplatform.process.graph.domain.model.NodeField;
+import dev.processplatform.process.graph.domain.model.Participant;
@@ -206,0 +210,2 @@ public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,
+    declarations.collaboration().ifPresent(
+        collaboration -> elements.addAll(comparedIn(collaboration)));
@@ -209,0 +215,14 @@ public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,
+  /**
+   * Os participantes e os fluxos e, antes deles, a colaboração, quando ela tem
+   * nome, documentação ou extensões: sem ela, mudar só isso mudaria o resumo
+   * da versão, e a comparação diria que nada mudou.
+   */
+  private static List<BaseElement> comparedIn(Collaboration collaboration) {
+    List<BaseElement> compared = new ArrayList<>();
+    if (collaboration.describesItself()) {
+      compared.add(collaboration.withoutElements());
+    }
+    compared.addAll(collaboration.elements());
+    return compared;
+  }
+
@@ -229,0 +249,6 @@ public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,
+      case Collaboration collaboration -> named(collaboration.id(),
+          collaboration.name(), "Colaboração", change);
+      case Participant participant -> named(participant.id(),
+          participant.name(), "Participante", change);
+      case MessageFlow flow -> named(flow.id(), flow.name(),
+          "Fluxo de mensagem", change);
@@ -234,0 +260,7 @@ public record RevisionDiff(List<NodeChange> nodes, List<EdgeChange> edges,
+  /** A definição cujo nome pode faltar: sem ele, a mudança leva o id. */
+  private static DeclarationChange named(String id, String name,
+      String kindLabel, RevisionChange change) {
+    return new DeclarationChange(id, CollaborationIssues.nameOrId(name, id),
+        kindLabel, change);
+  }
+
```

#### `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphValidator.java`

```diff
@@ -25 +25,2 @@ import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
- * {@link PublishedGraphs} e {@link WorkspaceConnections}.
+ * {@link PublishedGraphs} e {@link WorkspaceConnections}; os parceiros e as
+ * versões que a colaboração cita, em {@link CollaborationReferences}.
@@ -64 +65 @@ public final class GraphValidator {
-  /** O processo principal: as raias e o nível raiz. */
+  /** O processo principal, sem parceiros nem versões da colaboração lidos. */
@@ -66,0 +68,8 @@ public final class GraphValidator {
+    return validate(graph, published, connections,
+        CollaborationReferences.none());
+  }
+
+  /** O processo principal: as raias, as definições e o nível raiz. */
+  public List<ValidationIssue> validate(Graph graph,
+      PublishedGraphs published, WorkspaceConnections connections,
+      CollaborationReferences references) {
@@ -69,0 +79,2 @@ public final class GraphValidator {
+    issues.addAll(CollaborationRules.of(graph, references));
+    issues.addAll(MessageFlowRules.of(graph, references));
```

## 5. Decisões

1. **`outlined` no participante** (de acordo, 25/12, 09:36). A lista de membros do pedido não o cita, nem entre os que ficam fora. Opções: incluir, e `pool-outline-repeated` existe; ou deixar para a 16.3, e o código da tabela 4.3 não nasce. Escolhida: incluir. Por quê: a D05 está entre as que a fatia segue, a tabela 4.3 põe o código na 16.2, e a 16.3 não tem nenhum arquivo de serviço. Fonte: `16-colaboracao.md`, linhas 181, 651, 688 e 993 a 1003.
2. **O que é "ter conteúdo".** Opções: só participantes e fluxos; ou também nome, documentação e extensões. Escolhida: a segunda, porque o nome digitado se perderia ao gravar. O próprio `Declarations` descarta a vazia, e o gravador, o hash e a conta de vazio dizem o mesmo sem repetir a regra.
3. **A colaboração na comparação.** O pedido cita participante e fluxo. Opções: só os dois; ou também a colaboração quando o que ela diz de si muda. Escolhida: a segunda. Sem ela, mudar o nome mudaria o hash, e a comparação diria que nada mudou.
4. **Onde mora o lado do fluxo.** Opções: um parâmetro em cada tipo; ou o padrão `none` e um método que o troca. Escolhida: a segunda, que mexe em menos linhas dos arquivos divididos e recusa por padrão o tipo novo. O `NodeType` ainda proíbe o lado em gateway e artefato, pela categoria.
5. **Chave do problema com o membro.** As duas pontas podem ter o mesmo código, e a chave é o contrato com a tela. Opções: repetir a chave; ou acrescentar o membro. Escolhida: a segunda, com `field` igual ao membro.
6. **Raia na ponta.** Ela não é nó, e sairia como elemento que não existe. A prova dos requisitos pede `message-flow-end-not-allowed`: o serviço procura o endereço entre as raias antes de dizer que ele não existe.
7. **Quem decide a recusa do parceiro em uso.** Opções: ler o uso antes de remover, com corrida entre a leitura e a gravação; deixar a transação recusar e ler o parceiro de novo para saber o motivo (era a minha primeira versão); ou pedir à transação o item que ela viu (`ReturnValuesOnConditionCheckFailure = ALL_OLD`) e tirar o motivo dele. Escolhida: a terceira, sem nenhuma leitura que decida. O caso de uso lê o índice de uso depois, só para escrever o nome dos processos na mensagem. Fonte: a [API do DynamoDB](https://docs.aws.amazon.com/amazondynamodb/latest/APIReference/API_Delete.html) e as assinaturas do SDK 2.54.13.
8. **Nome do processo em `usedBy`.** Opções: gravar o nome no item de uso, que envelhece; ou ler o nome atual. Escolhida: a segunda, quatro leituras de cada vez.
9. **`usedBy` só na leitura de um parceiro.** Na lista, seriam N consultas por página. O membro falta nas outras respostas, em vez de vir vazio, para não dizer que ninguém usa.
10. **Limite da transação.** Cada conexão e cada parceiro são duas das 100 ações do DynamoDB; acima de 48 somados, a gravação falharia com 500. Opções: deixar assim, como já era com as conexões; ou recusar antes. Escolhida: recusar com `422 invalid_graph` e `version-uses-limit`. O código não está no desenho.
11. **`VersionUses`** junta conexões e parceiros na porta `Versions.publish`, em vez de um sexto parâmetro.
12. **`LogContext` pela lib `outbox`** (sua escolha, opção 1). A outra era pôr as duas chaves no MDC direto no filtro.

## 6. Prova de cada requisito

Classes: `CT` = `CollaborationTest`, `GDC` = `GraphDocumentCollaborationTest`, `CR` = `CollaborationRulesTest`, `MF` = `MessageFlowRulesTest`, `MFT` = `MessageFlowTableTest`, `PU` = `PartnerUsageTest`, `CRT` = `CollaborationResourceTest`. A parte de tela e o e2e são do agente do painel.

| Requisito                                                        | Prova no serviço                                                                                                                                                                                                                                                                                                                       |
| ---------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-047, 01:01-061                                             | `GDC.readsTheParticipantsAndTheirProcesses`, `readsTheMessageFlowsAndTheirEnds`, `writesTheSameCollaborationBack`, `keepsTheMemberOfAProcessThatOnlyDeclaresParticipants`, `refusesAnUnknownMemberWithItsPath`; `CR.theIdsOfTheCollaborationAreUniqueAmongAllDeclarations`; `CRT.savesReopensAndPublishesTheCollaborationAsItWasDrawn` |
| 04:04-056, 04:04-098                                             | `GDC.readsTheParticipantsAndTheirProcesses`, `readsTheMessageFlowsAndTheirEnds`, `writesTheSameCollaborationBack` (descrição e extensões)                                                                                                                                                                                              |
| 04:04-035, 04:04-059, 04:04-060                                  | `CR.aParticipantCitesCompaniesAndRolesOfTheWorkspace`, `refusesThePartnerThatDoesNotExistOrIsOfTheOtherType`; `PU.aPublishedVersionUsesTheCompaniesAndTheRolesItCites`; `CRT.saysInWhichProcessesAPartnerIsUsed`                                                                                                                       |
| 04:04-064, 04:04-068                                             | os mesmos da linha acima, e `CRT.refusesToRemoveThePartnerAPublishedVersionCites`                                                                                                                                                                                                                                                      |
| 01:01-723, 04:04-104, 07:07-037                                  | `MF.followsEachCellOfTheConnectionTable`; `MFT.followsEachCellOfTheTable`, `followsTheSidesOfEachKind`                                                                                                                                                                                                                                 |
| 01:01-724                                                        | `MF.limitsNoQuantityOfFlowsOfAnElement`                                                                                                                                                                                                                                                                                                |
| 01:01-725, 04:04-092, 07:07-038, 10:10-135, 10:10-179, 10:10-298 | `MF.neverConnectsTwoPointsOfTheSamePool` (atividade, Início, Fim, intermediário e Pool)                                                                                                                                                                                                                                                |
| 01:01-726                                                        | `MF.refusesALaneOnBothEnds`                                                                                                                                                                                                                                                                                                            |
| 01:01-727                                                        | `MF.refusesGatewaysArtifactsAndTimersOnBothEnds`                                                                                                                                                                                                                                                                                       |
| 01:01-730, 02:02-011, 02:02-012                                  | o mesmo, com a Anotação; `NodeTypesTest.noArtifactOrGatewayMayBeOnAMessageFlow` (a categoria)                                                                                                                                                                                                                                          |
| 01:01-731                                                        | `MF.aParticipantIsASourceAndATarget`                                                                                                                                                                                                                                                                                                   |
| 04:04-105                                                        | `CT.theInteractionNodeDeclaresNothingAndHasOnlyTwoCases`                                                                                                                                                                                                                                                                               |
| 10:10-136                                                        | `MF.aStartReceivesMoreThanOneFlow`                                                                                                                                                                                                                                                                                                     |
| 10:10-138, 10:10-180                                             | `MF.theStartIsNeverASourceAndTheEndIsNeverATarget`                                                                                                                                                                                                                                                                                     |
| Hash e comparação                                                | `GraphHashTest.keepsTheHashOfAProcessPublishedWithoutACollaboration`; `CollaborationHashTest` (3 casos); `RevisionDiffTest.findsTheParticipantsAndFlowsAddedChangedAndRemoved`, `findsTheChangeOfWhatTheCollaborationSaysOfItself`                                                                                                     |

**A disputa do parceiro em uso** (lido livre, usado antes da remoção):

- `DynamoPartnersTest.refusesThePartnerThatCameIntoUseBetweenTheReadAndTheRemoval`: a recusa sai do item devolvido, e o teste confere que nenhum `GetItem` foi feito;
- `PartnerUsageTest.refusesThePartnerThatCameIntoUseWhileItWasBeingRemoved`: a publicação entra entre a leitura e a remoção do caso de uso;
- `FlociPartnerUsageTest.refusesThePartnerThatCameIntoUseAfterItWasRead`: no motor, pela task `flociTest`.

## 7. ADR 0059, em resumo

As duas casas do modelo, das quais só a do documento existe; os membros e as três formas do `processRef`; só entra o que tem efeito; o fluxo fora de `graph.edges`; a forma canônica só com conteúdo; a tabela de conexão no catálogo; os parceiros como cadastro do espaço, com o uso gravado na publicação; e a lista do que ainda não existe (desenho dos Pools, colaboração do espaço, execução).

## 8. O `run` e o `run-worker`

Nenhuma linha de código muda neles. Os dois leem o documento por `GraphDocument.read`, da lib que mudou, e o interpretador não olha a colaboração. Eles precisam ser **reconstruídos e implantados antes do painel**: a versão antiga da lib recusa a versão publicada com o membro.

## 9. Testes que já existiam e mudaram

- `NodeTypesTest`: a versão do catálogo, de 6 para 7.
- `PartnersResourceTest.createsAPartnerAndReadsItBackEqual`: a leitura traz `usedBy` vazio, e a criação não.
- `DynamoPartnersTest`: a condição da remoção ganhou a marca de uso, e a recusa traz o item que a transação viu.
- `FlociProfile`: `InMemoryPartners` sai da descoberta, para o Floci usar o `DynamoPartners`.
- `DynamoVersionsTest` e `PartnersTest`: as assinaturas novas (`VersionUses`; `Definitions` em `ViewPartner` e `RemovePartner`).
- Substitutos `InMemoryVersions` (os dois) e `InMemoryPartners`: o uso dos parceiros.

## 10. Observabilidade

- **Lacuna 4**: `RequestCapture` e `RequestCaptureLogContextTest` escritos. O `process` não tem rota com `cardId` nem `runId`. As rotas `/processes/{processId}`, `/partners/{partnerId}` e `/connections/{connectionId}` têm ids que o `LogContext` não conhece (`processId`, `partnerId`, `connectionId`): não acrescentei nenhum, e a linha sai com o workspace e o id do pedido.
- **Frase nova do item 4 do guia** (`docs/guides/observabilidade-de-recurso-novo.md`, linha 536): "4. **`integration` sem `workspaceId` e `operationId` no `mdc`.** O `access`, o `board`, o `process`, o `run` e o `task` têm o `RequestCapture`. As rotas antigas do `access` no BFF usam `{id}` ([access_routes.go:20](../../apps/backend/backoffice-bff/cmd/backoffice-bff/access_routes.go#L20) (`"GET /access/workspaces/{id}",`)), então a linha do BFF delas sai sem o `workspaceId`; as do diretório usam `{workspaceId}`."
- **Lacuna 5, `X-Request-Id`**: a lib provava o filtro e o corpo em separado (`RequestIdsTest`, `ErrorRepliesTest`), o `integration` provava o cabeçalho devolvido num pedido aceito, e o `process` só a linha de log (`TracingTest`). Faltava a recusa com o id recebido: `VersionsResourceTest.answersARefusalWithTheRequestIdItReceived`, na rota que o `run-worker` lê, com id válido e com id fora do formato. O cliente do `run-worker` continua sem mandar o cabeçalho (lista da outra frente).
- **Na fatia**: nenhuma linha de log nova.

## 11. Para a sessão fazer, fora da minha lista

- **`apps/backend/process/openapi/openapi.yaml`** precisa ser regerado antes dos testes: `OpenApiResponsesTest` confere as respostas contra ele, e `messageFlowSide`, `usedBy`, `UsingProcess` e o `409` do `DELETE` ainda não estão lá. O perfil de teste não o grava (`application.properties:138`); quem o grava é o build.
- **`packages/process-graph/README.md`**: acrescentar "**Catálogo de nós, versão 7**: cada tipo diz de que lado de um fluxo de mensagem pode ficar (`messageFlowSide`), pela Table 7.4 do BPMN ([ADR 0059](../../docs/adr/0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md))."
- **`apps/backend/process/README.md`**, na tabela da persistência: "Uso do parceiro: `WS#<ws>#PARTNER#<id>`, `USAGE#<processo>#<n>`, gravado na publicação, com a marca `inUse` no parceiro"; e, nas rotas de parceiro: "a leitura de um parceiro diz os processos que o usam, e a remoção do que está em uso responde `409 partner_in_use`".
- **`docs/adr/0030`**, linha 19: a frase dos parceiros pode citar o ADR 0059. Nada nela ficou errado.

## 12. O que não foi conferido

- Compilação, formatação e testes de tudo. A linha do record pattern em `CollaborationRules.processIssue` passa de 80 colunas: o Spotless a quebra.
- A resposta do SmallRye OpenAPI ao `@Schema` com `@JsonInclude` no mesmo membro (há o mesmo par no `task`, em `TaskResponse.java:144`).
- **Se o Floci 2.7.0 devolve o item na recusa** (`ALL_OLD`): não achei na documentação dele. Se não devolver, a remoção do parceiro em uso responde `412` no ambiente local, em vez de `409`, embora continue recusada. O `FlociPartnerUsageTest` mostra isso na conferência final. Na AWS o comportamento é documentado.
- A gravação da marca de uso num DynamoDB de verdade: por ora, só o cliente simulado.
- A cobertura, que estimei pela leitura dos ramos.

## 13. Validação, um comando por vez

Pela trava e pelo `heavy-run`, nesta ordem:

```bash
./gradlew --no-daemon :process:resolveAndLockAll --write-locks
./gradlew --no-daemon -Pruntime=container :process:resolveAndLockAll --write-locks
./gradlew --no-daemon --max-workers=2 :process-graph:spotlessApply :process-document:spotlessApply :process-core:spotlessApply :process:spotlessApply
./gradlew --no-daemon --max-workers=2 :process-graph:testClasses :process-document:testClasses :process-core:testClasses :process:testClasses
./gradlew --no-daemon --max-workers=2 :run:testClasses :run-worker:testClasses
./gradlew --no-daemon --max-workers=2 :process:quarkusBuild
git diff --stat apps/backend/process/openapi/openapi.yaml
./gradlew --no-daemon --max-workers=2 :process-graph:test
./gradlew --no-daemon --max-workers=2 :process-document:test
./gradlew --no-daemon --max-workers=2 :process-core:test
./gradlew --no-daemon --max-workers=2 :process:test
pnpm format:check
node tools/ai/check-instructions.mjs
node tools/ai/check-legacy-name.mjs
```

No fim da entrega, com o Floci no ar e a tabela do `process` provisionada:

```bash
./gradlew --no-daemon -Pruntime=container :process:flociTest
```

Testes novos, por classe: `CollaborationTest`, `GraphDocumentCollaborationTest`, `CollaborationRulesTest`, `MessageFlowRulesTest`, `CollaborationHashTest`, `PartnerUsageTest`, `CollaborationReadsTest`, `MessageFlowTableTest`, `CollaborationResourceTest`, `RequestCaptureLogContextTest` e, no Floci, `FlociPartnerUsageTest`; e casos novos em `DeclarationsTest`, `NodeTypesTest`, `GraphHashTest`, `RevisionDiffTest`, `ProcessErrorTest`, `DynamoVersionsTest`, `DynamoPartnersTest`, `ErrorMapperTest`, `VersionsResourceTest` e `OpenApiResponsesTest`.
