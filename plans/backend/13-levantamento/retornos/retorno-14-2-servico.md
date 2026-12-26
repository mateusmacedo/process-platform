# Retorno da fatia 14.2, parte de serviço

Situação: FINAL

Só o contrato abaixo está fechado. O código, os testes e as demais seções estão em escrita.

## Contrato

### 1. A estrutura no documento

`declarations.itemDefinitions[].structure` continua sendo um objeto de JSON Schema. Cada propriedade é um campo simples (igual a hoje), um objeto ou uma lista.

```json
{
  "type": "object",
  "properties": {
    "numero": { "type": "string", "title": "Número" },
    "endereco": {
      "type": "object",
      "title": "Endereço",
      "properties": {
        "rua": { "type": "string" },
        "uf": { "type": "string", "enum": ["PR", "SP"] }
      },
      "required": ["rua"]
    },
    "itens": {
      "type": "array",
      "title": "Itens",
      "items": {
        "type": "object",
        "properties": {
          "produto": { "type": "string" },
          "preco": { "type": "number" }
        },
        "required": ["produto"]
      }
    },
    "etiquetas": { "type": "array", "items": { "type": "string" } }
  },
  "required": ["numero", "itens"]
}
```

- Campo simples, sem mudança: `type` (`string`, `number`, `boolean`), `title`, `format: "date"`, `enum` de textos, `default` (aceito e ignorado).
- Objeto: `type: "object"`, `title`, `properties`, `required`, `additionalProperties` (só `false`).
- Lista: `type: "array"`, `title`, `items` (obrigatório). O `items` é simples (`type`, `format`, `enum`, sem `title`) ou objeto (`type`, `properties`, `required`, `additionalProperties`, sem `title`).
- Lista de lista não entra. Membro fora destas listas recusa o documento com `invalid_input` e o caminho (`declarations.itemDefinitions[0].structure.properties.itens.items.properties.preco`).
- Sem `title`, o membro não é gravado e o rótulo é o nome, como já é hoje.
- Limites: 30 campos por objeto, 5 níveis de campos (os da raiz são o nível 1), 200 campos na estrutura inteira, nome de até 40 letras, números ou `_`, título de até 80 caracteres, 50 opções de até 80 caracteres.

### 2. A rota da conversão

`POST /v1/workspaces/{workspaceId}/schema-conversions` no `process`; no painel, `POST /panel-api/v1/workspaces/{workspaceId}/schema-conversions`. Permissão `processes:read`. Não grava nada.

Pedido: `{"schema": "<o texto do arquivo, inteiro>"}`.

Resposta 200:

```json
{
  "structure": { "type": "object", "properties": {} },
  "collection": false,
  "description": "Descrição da raiz do arquivo, ou null",
  "omissions": [
    {
      "code": "external-reference",
      "path": "itens[].imposto",
      "message": "..."
    }
  ]
}
```

`structure` já está no formato do documento, pronta para `declarations.itemDefinitions[].structure`; `collection` vai para o `collection` do item; `description`, para `documentation` do item, se a pessoa quiser. `path` vazio é a raiz do arquivo.

Erros, no corpo comum: 400 `invalid_input` (sem `schema`, texto acima de 512.000 caracteres, não é JSON, dialeto não aceito, raiz que não é objeto nem lista de objetos, referência da raiz que não se resolve, esquema que abre em partes demais), 403 `forbidden`, 500 `internal`. Pelo BFF, também 413 `payload_too_large`, quando o corpo passa do teto dele (`processMaxRequestBytes`), que o arquivo de até 512.000 caracteres não alcança em condição normal.

### 3. O conversor, para a importação de contratos

`dev.processplatform.process.document.JsonSchemaConverter`, em `packages/process-document`:

```java
static SchemaConversion convert(String text)
static SchemaConversion convert(JsonNode schema)
static SchemaConversion convert(JsonNode schema, JsonNode document)
```

O terceiro resolve os `$ref` (`#/components/schemas/Pedido`) em `document`. A recusa é `InvalidSchema`, com a mensagem em português pronta para exibir. `SchemaConversion` e `SchemaOmission` são do `process-graph`.

### 4. Cada motivo do que não coube (`omissions[].code`)

Todos saem de `packages/process-document/.../SchemaOmissions.java`. "X" abaixo é `O campo "<caminho>"`, ou `O esquema` quando o `path` é vazio. O caminho é o dos campos da estrutura, e a lista leva `[]` (`itens[].imposto`).

| Código                    | O que aconteceu                                | Texto                                                                                                                                             |
| ------------------------- | ---------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| `external-reference`      | ficou de fora                                  | X refere "<endereço>", que está fora do arquivo. Nada é buscado em outro endereço, e essa parte ficou de fora.                                    |
| `unresolved-reference`    | ficou de fora                                  | X refere "<endereço>", que não existe no arquivo, e essa parte ficou de fora.                                                                     |
| `circular-reference`      | a repetição ficou de fora                      | X refere "<endereço>", que volta a si mesma, e a repetição ficou de fora.                                                                         |
| `depth-limit`             | ficou de fora                                  | X passa de 5 níveis de campos e ficou de fora.                                                                                                    |
| `field-limit`             | ficou de fora                                  | X ficou de fora: um objeto tem até 30 campos, e a estrutura inteira, até 200.                                                                     |
| `name-not-accepted`       | ficou de fora                                  | A propriedade "x" ficou de fora: o nome de um campo tem até 40 letras sem acento, números ou "_". Ela era obrigatória. / Ela não era obrigatória. |
| `type-missing`            | ficou de fora                                  | X não declara um tipo e ficou de fora.                                                                                                            |
| `type-not-supported`      | ficou de fora                                  | X tem o tipo "a ou b", que não cabe na estrutura, e ficou de fora.                                                                                |
| `keyword-not-supported`   | ficou de fora, ou entrou sem a parte           | X usa "oneOf", que não cabe na estrutura, e ficou de fora. / ... e entrou sem essa parte.                                                         |
| `list-item-not-supported` | ficou de fora                                  | X é uma lista cujos itens não cabem na estrutura e ficou de fora. Entram listas de valores simples ou de objetos.                                 |
| `list-in-list`            | ficou de fora                                  | X é uma lista dentro de outra, que não cabe na estrutura, e ficou de fora.                                                                        |
| `object-without-fields`   | ficou de fora (na raiz, a estrutura sai vazia) | X é um objeto sem nenhum campo que coubesse e ficou de fora. / O esquema não tem nenhum campo que coubesse na estrutura.                          |
| `options-not-accepted`    | entrou como texto                              | X entrou sem a lista de valores: ela aceita até 50 textos de até 80 caracteres.                                                                   |
| `title-too-long`          | entrou sem o título                            | X entrou sem o título, que tem mais de 80 caracteres; vale o nome.                                                                                |
| `format-as-text`          | entrou como texto                              | X tem o formato "date-time", que não cabe na estrutura, e entrou como texto.                                                                      |
| `conflicting-field`       | ficou a primeira forma                         | X aparece mais de uma vez com formas diferentes; ficou a primeira.                                                                                |
| `required-without-field`  | nada a pôr na estrutura                        | O arquivo exige "x", mas não declara essa propriedade.                                                                                            |
| `description-dropped`     | entrou sem a descrição                         | X entrou sem a descrição, que a estrutura não guarda.                                                                                             |
| `keywords-dropped`        | entrou sem as restrições                       | X entrou sem "minLength, maxLength", que a estrutura não guarda.                                                                                  |

Recusas do arquivo inteiro (400 `invalid_input`, `error.message`): "O arquivo tem mais de 512000 caracteres."; "O arquivo não é um JSON válido."; "O dialeto "..." não é aceito. Use o JSON Schema 2020-12, o 2019-09 ou o draft 7."; "O arquivo precisa descrever um objeto ou uma lista de objetos."; "O esquema abre em partes demais quando as referências são seguidas. Traga um esquema menor."; e, quando a própria raiz é uma referência que não se resolve, o texto da omissão dela.

### 5. Códigos de validação do documento

O id do problema (`itemId`) é `<item>.<caminho>`, com `[]` depois do nome da lista: `pedido.itens[].preco`. O painel já junta o problema à definição pelo prefixo `<id>.` (`model/issues.ts`, `declarationIssues`), e isso continua valendo.

| Código                     | Novo?                        | `itemId`                             | Texto                                                                                                                                |
| -------------------------- | ---------------------------- | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------ |
| `item-property-limit`      | não; agora em qualquer nível | `pedido` ou `pedido.endereco`        | A estrutura "pedido" tem mais de 30 campos. / O campo "endereco" da estrutura "pedido" tem mais de 30 campos.                        |
| `item-property-name`       | não; idem                    | `pedido.itens[].a-b`                 | O campo "itens[].a-b" da estrutura "pedido" precisa de um nome de até 40 letras, números ou "_".                                     |
| `item-property-title`      | não; idem                    | `pedido.endereco.rua`                | O campo "endereco.rua" da estrutura "pedido" tem um título com mais de 80 caracteres.                                                |
| `item-property-options`    | não; idem                    | `pedido.canais[]`                    | O campo "canais[]" da estrutura "pedido" aceita até 50 opções de até 80 caracteres.                                                  |
| `item-structure-depth`     | **sim**                      | `pedido.a.b.c.d.e`                   | O campo "a.b.c.d.e" da estrutura "pedido" passa de 5 níveis de campos.                                                               |
| `item-structure-size`      | **sim**                      | `pedido`                             | A estrutura "pedido" tem mais de 200 campos, contados os de dentro.                                                                  |
| `nested-payload-structure` | **sim**                      | id do erro, da escalação ou do sinal | O erro "Falha" precisa de uma estrutura só com campos simples: a carga de um evento não leva objeto nem lista ("endereco", "itens"). |

Os três novos são ERRO, como os vizinhos. Na raiz, os textos e as chaves de hoje não mudaram.

### 6. A comparação de revisões

`DeclarationChange(declarationId, name, kindLabel, change)`, sem membro novo. Depois da entrada do item (`CHANGED`, "Estrutura de dados") vem uma entrada por campo que mudou: `declarationId` e `name` iguais a `pedido.endereco.cep` e `kindLabel` "Campo da estrutura de dados". O objeto ou a lista que entrou ou saiu inteiro aparece uma vez, sem os campos de dentro. Isto vale também para a estrutura plana: quem mudou um campo dela passa a ver, além da entrada do item, a do campo. Nenhum teste existente cobre isso (no `RevisionDiffTest` l.175 a l.191 o item não tem estrutura e só é removido), e nenhum precisou mudar. No painel, quem mostra a comparação é o `revision-compare.tsx`.

## O que foi feito

1. **Modelo**: `ItemField` (selada) com `ActivityField`, `ObjectField` e `ListField`; limites em `StructureLimits`.
2. **Documento**: `StructureReader` e `StructureWriter`, que saíram do leitor e do gravador das definições e ganharam objeto e lista.
3. **Núcleo do process**: `StructureRules`, `CanonicalStructure` e `StructureDiff`, chamados por uma linha em cada arquivo da base.
4. **Expressões**: não coube em poucas linhas; o que falta está em "Expressões", abaixo.
5. **Conversor**: `JsonSchemaConverter` e as classes dele, só com Jackson.
6. **Rota**: `POST .../schema-conversions` no `process`, o evento no `serverless.yml` e a linha no BFF.
7. **ADR e páginas**: textos prontos em "Mudanças fora da lista".
8. **Testes** de cada camada. **Nada foi compilado nem rodado**, por ordem do pedido.
9. **Observabilidade**: em "Observabilidade", abaixo.

## Arquivos por projeto

**process-graph** (`packages/process-graph/src`, pacote `graph.domain.model`)

- novos: `ItemField`, `ItemFields`, `ObjectField`, `ListField`, `StructureLimits`, `SchemaConversion`, `SchemaOmission`; testes `ItemFieldsTest`, `StructureLimitsTest`, `SchemaConversionTest`
- da base: `ActivityField`, `ItemDeclaration`. O `OfferedStep` não precisou mudar.

**process-document** (`packages/process-document/src`)

- novos: `StructureReader`, `StructureWriter`, `JsonSchemaConverter`, `InvalidSchema`, `FlatSchema`, `SchemaFields`, `SchemaFlattener`, `SchemaLosses`, `SchemaOmissions`, `SchemaOptions`, `SchemaPlace`, `SchemaShape`; testes `StructureDocumentTest`, `JsonSchemaConverterTest`, `JsonSchemaOmissionsTest`, `JsonSchemaLimitsTest` e o auxiliar `SchemaSamples`
- da base: `DeclarationReader`, `DeclarationWriter`

**process-core** (`apps/backend/process/core/src`)

- novos: `domain/model/StructureRules`, `CanonicalStructure`, `StructureDiff`; `domain/port/out/SchemaConverter`; `application/service/ConvertSchema`; testes `StructureRulesTest`, `CanonicalStructureTest`, `StructureDiffTest`, `ConvertSchemaTest` e o auxiliar `TestStructures`
- da base: `DeclarationRules`, `CanonicalDeclarations`, `RevisionDiff`; teste `PermissionsTest`

**process** (`apps/backend/process`)

- novos: `adapters/in/rest/SchemaConversionsResource`, `SchemaConversionRequest`, `SchemaConversionResponse`; `adapters/out/validation/JsonSchemaStructures`; testes `SchemaConversionsResourceTest`, `JsonSchemaStructuresTest` e o auxiliar `CapturedLog`
- da base: `config/UseCases.java`, `serverless.yml`; testes `PermissionMatrixTest`, `OpenApiResponsesTest`

**backoffice-bff** (`apps/backend/backoffice-bff`)

- da base: `cmd/backoffice-bff/process_routes.go`, `process_routes_test.go`, `README.md` (a rota na lista da linha 65)

**Na worktree, e não são meus** (de outros agentes, que ainda escrevem; tudo o que não está nas listas acima, por exemplo): `NodeField`, `NodeTypes`, `Semantics`, `RunTaskData`, `RunTaskPresentation`, `TaskBrief`, `TaskBriefs`, `TaskData`, `TaskPresentation`, `DataRules`, `PresentationRules`, os testes deles, `TaskPresentationDocumentTest`, `HumanTaskCases`, `requirements.tsv` e `plans/**`.

## As linhas em cada arquivo da base

| Arquivo                                             | Entrou                                                                                                                                                                        | Saiu                                                             |
| --------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| `ActivityField.java` l.16                           | `implements ItemField`                                                                                                                                                        | nada                                                             |
| `ItemDeclaration.java` l.3, l.48, l.51, l.62 a l.79 | `Structure(List<? extends ItemField> fields)` com `fields = ItemFields.withoutRepeatedNames(fields);`, o método `fields()` e o corpo de `properties()`, que filtra os simples | a conferência de nome repetido (foi para `ItemFields`)           |
| `DeclarationReader.java` l.153 e l.180              | `requireTypeLanguage(JsonNode json, DocumentPath path)` sem `private` nem mudança de corpo, e `StructureReader.read(item.get(STRUCTURE), path.member(STRUCTURE))`             | constantes e métodos da estrutura (foram para `StructureReader`) |
| `DeclarationWriter.java` l.123                      | `StructureWriter.write(item.structure(), written.get(STRUCTURE))`                                                                                                             | constantes e métodos da estrutura (foram para `StructureWriter`) |
| `DeclarationRules.java` l.34 e l.157                | `issues.addAll(StructureRules.of(item));` e `return StructureRules.ofPayload(item.get(), id, subject);`                                                                       | as constantes de limite, `itemIssues` e 2 imports                |
| `CanonicalDeclarations.java` l.109                  | `members.put("properties", CanonicalStructure.fields(item.fields()));`                                                                                                        | o laço dos campos, `property()` e 1 import                       |
| `RevisionDiff.java` l.193                           | `changes.addAll(StructureDiff.between(previous, element));`                                                                                                                   | nada                                                             |
| `UseCases.java` l.13, l.56 e l.269 a l.274          | 2 imports e o produtor `convertSchema`                                                                                                                                        | nada                                                             |
| `serverless.yml` l.182                              | 3 linhas do evento `httpApi`, depois de `activity-types`                                                                                                                      | nada                                                             |
| `process_routes.go` l.29                            | 1 linha, depois de `activity-types`                                                                                                                                           | nada                                                             |
| `process_routes_test.go` l.145 e l.323              | dois casos de 404 e um de erro repassado (4 linhas)                                                                                                                           | nada                                                             |
| `PermissionsTest.java` l.8, l.20 e l.68             | 3 imports e o comando `convertSchema`                                                                                                                                         | nada                                                             |
| `PermissionMatrixTest.java` l.107                   | a rota, com corpo válido (a linha anterior trocou `);` por `),`)                                                                                                              | nada                                                             |
| `OpenApiResponsesTest.java` l.34 e l.142            | a contagem do Javadoc (27) e o teste da rota                                                                                                                                  | nada                                                             |

**Junção com `feat/GH-182-bpmn-messages`** (branch local, `df849399`, lida por `git show`): lá o `DeclarationReader`, o `DeclarationWriter` e o `DeclarationRules` crescem em outros pontos (constantes depois de `SIGNALS`, `MessageDeclarationRules`). Não há nome repetido. Dois pontos pedem atenção na junção:

- as mensagens de lá chamam `DeclarationRules.structureIssues` (`MessageDeclarationRules` l.36), que lá deixou de ser `private`. Mantida a minha última linha do método, a carga da mensagem com objeto ou lista também vira `nested-payload-structure`, sem mais nada;
- lá há usos novos de `properties()`: três pedem um trecho na junção, prontos em "Trechos prontos para a junção". O 4 pede uma decisão.

O que saiu do `DeclarationReader` e do `DeclarationWriter` era todo `private`, e a outra frente só chama deles `closed`, `documentation`, `extensions`, `texts`, `baseElement`, `read` e `write`, que continuam aqui.

## Cada uso de `properties()` (a condição de quem orquestra)

`ItemDeclaration.properties()` traz só os campos simples da raiz, e o Javadoc dele diz isso e aponta o `fields()`. Levantei os usos na GH-234 e na branch local `feat/GH-182-bpmn-messages` (`df849399`). As linhas da segunda coluna são as da outra frente, salvo indicação.

| Uso em produção                                     | Linha         | Precisa de                                      | Situação                                                                                          |
| --------------------------------------------------- | ------------- | ----------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| `DeclarationReader` (leitura)                       | GH-234 l.180  | `fields()`                                      | feito, pelo `StructureReader`                                                                     |
| `DeclarationWriter` (escrita)                       | l.150         | `fields()`                                      | feito, pelo `StructureWriter`                                                                     |
| `CanonicalDeclarations` (documento canônico e hash) | l.118         | `fields()`                                      | feito, pelo `CanonicalStructure`                                                                  |
| `RevisionDiff` (comparação)                         | l.197         | `fields()`                                      | feito, pelo `StructureDiff`; compara também o registro inteiro                                    |
| `DeclarationRules` (nome, título, opções, limites)  | l.100 e l.105 | `fields()`                                      | feito, pelo `StructureRules`; o nome repetido é recusado na leitura, em cada nível (`ItemFields`) |
| `PayloadRules.of`                                   | l.31 e l.49   | `fields()`                                      | **trecho 1, abaixo**. Na GH-234 é o `EventRules` l.385 e l.401, fora da minha lista               |
| `OperationContractRules.fieldsOf`                   | l.61          | `fields()`                                      | **trecho 2, abaixo**. Hoje o campo sumiria sem aviso                                              |
| `RunKeyType.of`                                     | l.49          | `properties()`, com a validação do **trecho 3** | sem ela, some em silêncio                                                                         |
| `CorrelationRules.pathIssue`                        | l.167         | `properties()` por enquanto                     | não some: a leitura do campo é recusada ("a mensagem não tem o campo")                            |
| `OfferedStep.propertyNames`                         | l.94          | `properties()` por enquanto                     | não some: a expressão que lê o campo é recusada                                                   |
| `RunCompiler.payloadOf`                             | l.371         | `properties()` até a 8.7                        | não chega aqui: `nested-payload-structure` impede publicar                                        |
| `RunMessageCompiler.usable`                         | l.112         | `properties()` até a 8.7                        | idem, pela mensagem                                                                               |

Os outros resultados da busca são de tipos diferentes (`JsonNode`, `RequestRefusal`, `CorrelationMatch`, medidas).

A simulação não confere os problemas antes de rodar (`SimulateProcess`): um rascunho com `nested-payload-structure` simula sem o campo, com o problema visível na validação.

**Quebra de compilação fora da lista**: nenhuma encontrada por leitura. `new ItemDeclaration.Structure(List.of(ActivityField...))` continua aceito (`ErrorGraphs`, `SignalGraphs`, `EscalationGraphs` e `InterpreterWorkflowErrorsTest`). Nenhum `switch` sobre `ActivityField.Type` quebra, na GH-234 nem na outra frente, porque o tipo não cresceu. Isso inclui `CorrelationRules.serves` l.226, `OperationContractRules.valueKindOf` l.92, `PayloadValues.fit` l.22 e `DeclarationWriter.schemaType` l.180. Este último sai na junção, no lugar do `StructureWriter`.

### Trechos prontos para a junção (arquivos fora da minha lista)

Escritos por leitura, não compilados.

**Trecho 1: `PayloadRules.java`, l.31 e l.49.** Troca `ActivityField` por `ItemField` e `properties()` por `fields()` nos dois laços. Assim o objeto obrigatório sem expressão é apontado, e o mapeado não é chamado de inexistente:

```java
    for (ItemField property : item.fields()) {
```

**Trecho 2: `OperationContractRules.java`, l.58 a l.77.** O contrato da operação passa a ver cada campo da raiz. O objeto e a lista nunca casam com a atividade, que só tem campos simples:

```java
  private static List<ItemField> fieldsOf(String messageRef,
      Declarations declarations) {
    return declarations.message(messageRef).flatMap(declarations::structureOf)
        .map(ItemDeclaration::fields).orElse(List.of());
  }

  /** O objeto e a lista não casam com nenhum campo da atividade. */
  private static boolean sameKind(ItemField contract, ActivityField activity) {
    return contract instanceof ActivityField simple
        && valueKindOf(simple).equals(valueKindOf(activity));
  }
```

Em `dataIssues`, `List<ItemField> contract`, `for (ItemField field : contract)` e `else if (!sameKind(field, match.get()))`. O campo sem par já cai em `operation-input-uncovered`, com o nome. A comparação dos campos de dentro só faz sentido quando a atividade do catálogo tiver objeto.

**Trecho 3: `CorrelationRules.typeIssue`, l.105.** A propriedade de correlação pode ter uma estrutura como tipo, e o `RunKeyType` guarda só os campos simples dela. Com objeto ou lista, duas mensagens diferentes casariam. Se só houver objeto ou lista, o tipo vira `ANY` (l.22) e serve qualquer valor simples:

```java
    return item.get().collection()
        ? Optional.of(ValidationIssue.ofDeclaration(
            "collection-correlation-type", property.id(),
            PROPERTY + quoted(property.displayName())
                + " precisa de uma estrutura que não seja uma coleção."))
        : nestedType(property, item.get());
  }

  /** WHY: a chave só compara valores simples; o resto sumiria dela. */
  private static Optional<ValidationIssue> nestedType(
      CorrelationProperty property, ItemDeclaration item) {
    List<String> nested = item.fields().stream()
        .filter(field -> !(field instanceof ActivityField))
        .map(field -> quoted(field.name())).toList();
    return nested.isEmpty()
        ? Optional.empty()
        : Optional.of(ValidationIssue.ofDeclaration("nested-correlation-type",
            property.id(), PROPERTY + quoted(property.displayName())
                + " precisa de uma estrutura só com campos simples; não cabem"
                + " na chave: " + String.join(", ", nested) + "."));
  }
```

**Trecho 4: `MessageDeclarationRules.java`, l.36. Precisa da decisão de quem orquestra.** Erro, escalação, sinal e, na junção, mensagem recebem `nested-payload-structure` como ERRO, com o nome de cada campo, sempre que a definição existe, mesmo sem nenhum evento que a use. Na importação de contratos isso atrapalha: a mensagem de uma operação costuma ter objeto, e o ERRO impediria publicar o processo que só chama a operação.

- **Recomendo**: ERRO quando a plataforma leva ou recebe a mensagem, e AVISO quando ela serve só a uma operação. O ERRO precisa ficar no primeiro caso (o motivo está em "Para a 8.7 e a 8.8", item 5).
- As mensagens que a plataforma leva, em qualquer nível (o `usedMessages` do `CorrelationRules` não serve, porque inclui a da operação):

```java
  private static void collectCarried(Graph level, Declarations declarations,
      Set<String> refs) {
    for (Node node : level.nodes()) {
      if (!MessageTasks.callsOperation(node)) {
        MessageTasks.messageRefOf(node).ifPresent(refs::add);
      }
      for (EventDefinition definition : EventDefinitions.of(node,
          declarations)) {
        declarations.messageOf(definition).map(MessageDeclaration::id)
            .ifPresent(refs::add);
      }
      Graph inner = node.data().process();
      if (inner != null) {
        collectCarried(inner, declarations, refs);
      }
    }
  }
```

- `of` passa a receber o `Graph` (a chamada em `DeclarationRules.of` já o tem) e, para a mensagem fora desse conjunto, troca o problema por `issue.warning()` quando `issue.code()` é `nested-payload-structure`.
- O erro declarado só para `errorRefs` de uma operação tem o mesmo caso, em `DeclarationRules.errorIssues`.

## Expressões (item 4)

Hoje a conferência não aceita o campo objeto nem a lista: `ExpressionFinding.stepFinding` (l.81) responde `o bloco X não tem o dado "endereco"`, porque o `OfferedStep` só oferece os simples. Ela também só olha os três primeiros trechos do caminho, e não confere o campo de dentro.

Não coube em poucas linhas: aceitar na conferência sem a execução entregar o valor deixaria passar uma expressão que falha ao rodar. As duas pontas entram juntas, na 8.7 e na 8.8.

## Para a 8.7 e a 8.8: objeto e lista na carga

Linhas da branch local `feat/GH-182-bpmn-messages`; entre parênteses, as da GH-234 quando mudam. Não editei nenhum destes arquivos.

**1. O que acontece hoje, sem o `nested-payload-structure`**

| Onde                                        | O que acontece                                                                                                                                                                                                 |
| ------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `RunPayloads.thrown` l.31 (l.29)            | a expressão que resulta em objeto ou lista falha em `RunExpressions.asData` l.149 (l.148), e a etapa ganha o problema `payload-not-evaluated`, com "A expressão precisa resultar em texto...". O campo não vai |
| `RunPayloads.fitted` l.112                  | o campo objeto não está em `payload`: o valor, mesmo simples, vira "o valor não é do tipo do campo"                                                                                                            |
| `RunPayloads.store` l.98 (`keep` na GH-234) | percorre só `caught.payload()`. O valor de um campo que não está ali **some sem nenhum problema**. É a perda silenciosa                                                                                        |
| `RunKeyType.structured` l.80                | idem: só os campos simples entram na chave                                                                                                                                                                     |
| `RunExpressions.addCaptured` l.75           | funciona como está: guarda `<chave>.<campo>`, e o valor pode ser `Map` ou `List`                                                                                                                               |

**2. O que precisa mudar**

1. `RunCompiler.payloadOf` l.368 e `RunMessageCompiler.usable` l.111: `fields()`, com `List<ItemField>` em `RunStep.Catch`, `RunStep.SentMessage` e nos lançamentos (`RunStep` l.610 a l.685).
2. `PayloadValues`: um `fit(ItemField, Object)` novo, recursivo. Objeto: `Map` com cada campo ajustado. Lista: cada item ajustado. Número sempre `Double` em qualquer nível, porque o JSON do histórico devolve `Integer`. Cópia imutável em cada nível. Decidir se um campo de dentro que não serve derruba o objeto ou só sai dele, com o caminho no problema.
3. `RunExpressions`: um método **novo** para o campo de destino objeto ou lista (`structured(engine, expression, scope)`), que aceita `Map` e `List`. **Não ampliar o `asData`**: `value` e `asItems` (l.133) dependem dele. Uma expressão já publicada que hoje falha passaria a dar valor, e `asItems` aceitaria lista dentro de lista (ADR 0041).
4. `RunPayloads.thrown`: escolher entre `value` e o método novo pelo tipo do campo.
5. `RunPayloads.store`: `ItemField`, e o problema também para o valor recebido que a estrutura não tem.
6. `RunKeyType` l.18: continua só com simples, com a validação do trecho 3.
7. `OfferedStep.propertyNames` l.94 e `ExpressionFinding.stepFinding` l.81: oferecer cada campo e conferir do quarto trecho em diante, com o caminho no texto.
8. Contratos: `run.message-publication-requested.v1`, `run.message-requested.v1` e `run.signal-publication-requested.v1` recusam objeto dentro de `values`, e há exemplo inválido para isso (`invalid/nested-object-in-values.json`). Pede versão nova do contrato, com o consumidor antes do publicador.
9. Entrada de fora: `MessageBody` da fila (`run/worker/adapters/in/queue`) e `FieldValue` da API do `run` precisam aceitar o objeto. A fila aceita hoje texto, número, sim ou não, lista e linhas de um nível.
10. Tirar o `nested-payload-structure` por último, na mesma entrega.

**3. Correlação gravada**: `CorrelationEntries` (l.136 e l.147) grava nome, título, tipo, obrigatoriedade e opções de cada campo. Com a validação do trecho 3, não muda.

**4. Versão da semântica**: `CURRENT` é 4 nas duas frentes. O motor guarda no histórico o texto do documento e o número da semântica, e recompila o plano no replay (`RunDocuments`).

**5. Históricos gravados**

- Enquanto o `nested-payload-structure` for ERRO, nenhuma versão publicada tem objeto ou lista na carga, e a leitura antiga recusava essa estrutura. Então ligar o suporte não muda o replay de nenhum histórico, e **não pede número novo de semântica por isso**.
- Se ele virar AVISO para carga que a plataforma leva, passam a existir versões publicadas que perdem o campo. Aí ligar o suporte muda o replay delas, e é preciso um número novo.
- Ampliar o `asData` também mudaria o replay de versões de hoje (item 2.3).
- `Workflow.getVersion` só é preciso se a mudança criar ou reordenar comandos do Temporal. Levar um valor maior no comando que já existe não cria, mas confirme com o teste de replay.

**6. Testes que provariam**

- `InterpreterErrorsTest`, `InterpreterEscalationsTest`, `InterpreterSignalEventsTest` e `InterpreterWorkflowMessagesTest`: carga com objeto e com lista de objetos chega a quem captura, e `etapas.<chave>.endereco.rua` lê o valor.
- Um teste do `PayloadValues`: `Integer` de dentro vira `Double`; tipo errado no segundo nível aponta o caminho; item de lista inválido; a cópia não muda com a origem.
- `RunExpressions`: a expressão que resulta em lista ou objeto num campo simples continua falhando com o texto de hoje.
- `RecordedHistoriesReplayTest`: os históricos de hoje (`run/worker/src/test/resources/histories`) passam sem regravar, e um novo com objeto na carga.
- `RunKeyTypeTest`: estrutura só com objeto não vira `ANY`.
- Contratos: exemplo válido e inválido na versão nova, em Java, Go e TypeScript.

## Observabilidade (item 9)

- A rota já tem a linha `request_completed` da lib `rest-errors`. A recusa esperada (400) é resposta, sem linha de erro.
- Nada do conteúdo do arquivo vai ao log: o `InvalidSchema` do JSON inválido não leva a exceção do Jackson, que cita o trecho. Prova: `SchemaConversionsResourceTest.neverLogsWhatTheFileSays`.
- Nenhuma medida pede o nome da rota numa lista. A única lista de rotas é a do BFF (`process_routes.go`), já atualizada.

## Decisões

1. **Modelo da estrutura.**
   - A. Crescer `ActivityField.Type` com objeto e lista: menos tipos; mas todo `switch` sobre o tipo quebra, dentro e fora da lista (`PayloadValues.fit` e, na outra frente, `CorrelationRules` e `PayloadValues`).
   - B. Registros próprios, com `properties()` devolvendo todos: um método só; mas muda o tipo em `RunCompiler`, `RunPayloads`, `EventRules` e nos fixtures.
   - C. Registros próprios, com `properties()` só dos simples e `fields()` com tudo: nada quebra; em troca há dois métodos parecidos, e quem usa o errado perde campos em silêncio.
   - **Escolhida: C**, por quem orquestra, com a condição de nada sumir em silêncio. A autorização anterior, de editar `PayloadValues` e `ExpressionFinding`, foi retirada, e não os editei.
2. **Carga de evento com objeto ou lista.** Erro na validação, aviso, ou nada. **Erro**: a execução não leva o valor, e o aviso deixaria publicar um processo que perde dado e que mudaria de comportamento no replay quando o suporte entrasse. Para a mensagem que serve só a uma operação, recomendo aviso (trecho 4): **precisa de quem orquestra**.
3. **Profundidade: 5 níveis.** 3 não cobre pedido, itens, produto e imposto com folga; 10 abre demais o ciclo de referências (2 por nível dá 1.023 objetos). **5**, o mesmo teto de `SubprocessCalls.MAX_DEPTH` l.16. **Precisa do mantenedor**: o número é proposta minha.
4. **Total: 200 campos.** Sem total, 30 por nível em 5 níveis passa de 24 milhões. 100 aperta um contrato real; 200 não tem precedente no repositório. **Precisa do mantenedor**: o número é proposta minha.
5. **Tamanho do texto: 512.000 caracteres**, o número de `FileRules.MAX_BYTES` l.18. A alternativa, sem teto próprio, dependeria do limite do servidor.
6. **Teto do trabalho: 10.000 partes e 100 referências encadeadas** (`SchemaFlattener` l.31 e l.34). Sem ele, um arquivo pequeno com `allOf` e `$ref` repetidos cresce de forma exponencial. Limita também a lista de omissões, que no pior caso, patológico, estimo em 4,5 MB.
7. **`title` ausente fica vazio**, e não copiado do nome: quem exibe já mostra o nome (`ActivityField.asResultField`; no painel, `event-payload-fields.tsx` l.82), e copiar gravaria um rótulo que ninguém escreveu. A alternativa, copiar, deixaria o rótulo explícito no documento.
8. **`description`**: a da raiz sai em `description`, para o `documentation` do item. A de campo não cabe, porque o campo não tem onde guardá-la, e vai para `description-dropped`. A alternativa, um membro novo no campo, mudaria a forma canônica e o contrato.
9. **Ciclo de `$ref`**: repete até o 5º nível e o resto vai para a lista. A alternativa, cortar na primeira volta, perderia "chefe do chefe", que cabe.
10. **Onde fica a rota**: no workspace (`/schema-conversions`) ou no processo (`/processes/{id}/schema-conversions`). **No workspace**: a conversão não lê processo nenhum, e a importação de contratos usa a mesma.
11. **Permissão**: `processes:read` ou `processes:update`. **`processes:read`**, a das vizinhas que não gravam (`/node-types`, `/activity-types`).
12. **Porta e adaptador**: `SchemaConverter` no núcleo e `JsonSchemaStructures` em `adapters/out/validation`, porque o conversor usa Jackson e o núcleo é puro (rule `services-java`). A alternativa, chamar o conversor no recurso, deixaria a permissão fora de um caso de uso.
13. **`networknt`**: fica de fora. Ele valida um valor contra um esquema, e não traduz o esquema; no `process` está só nos testes (`build.gradle` l.58).
14. **Fora do recorte, com registro na lista**: `nullable` do OpenAPI 3.0 (em `keywords-dropped`: o campo entra, mas a obrigatoriedade não muda), `$anchor` e a referência pelo próprio `$id`. A importação de OpenAPI 3.0 vai precisar tratar `nullable` antes de chamar o conversor.

15. **Comparação do campo de dentro**: uma entrada por campo, com o caminho no `declarationId` e no `name`, ou um membro novo no `DeclarationChange`. **Uma entrada por campo**: o contrato da comparação não muda. O que perde: a lista cresce quando muitos campos mudam.

## A prova de cada item

| Item                               | Testes                                                                                                                                                                                                                |
| ---------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1 modelo                           | `ItemFieldsTest` (8 testes; `givesOnlyTheSimpleFieldsOfTheRootAsProperties` fixa o `properties()`), `StructureLimitsTest`                                                                                             |
| 2 documento                        | `StructureDocumentTest`: `readsObjectsAndListsInsideTheStructure`, `writesTheSameNestedStructureBackWithoutLosingAnything`, `writesAFlatStructureWithTheSameText`, `refusesANestedStructureOutOfShapeNamingWhereItIs` |
| 3 hash                             | `CanonicalStructureTest.keepsTheHashOfAProcessPublishedWithAFlatStructure` (resumo fixo `11b791ef...`), `writesTheObjectAndTheListWithTheFieldsInside`, `hashesEachChangeInsideTheStructureToAnotherValue`            |
| 3 comparação                       | `StructureDiffTest` (6 testes; `namesTheFieldThatChangedInsideTheStructure` traz o caminho)                                                                                                                           |
| 3 regras                           | `StructureRulesTest` (10 testes), inclusive `refusesAnObjectOrAListInThePayloadOfAnEvent`                                                                                                                             |
| 5 pedido de compra                 | `JsonSchemaConverterTest.convertsAPurchaseOrderWithAddressAndItems`                                                                                                                                                   |
| 5 `$defs` e `#/components/schemas` | `followsTheReferencesToTheDefinitionsOfTheFile`, `resolvesTheReferencesInTheDocumentThatCarriesTheSchema`                                                                                                             |
| 5 `oneOf` e `$ref` externo         | `JsonSchemaOmissionsTest.leavesOutOnlyTheFieldThatDoesNotFit`                                                                                                                                                         |
| 5 ciclo                            | `JsonSchemaLimitsTest.stopsACycleOfReferencesAtTheDepthLimit`                                                                                                                                                         |
| 5 acima do limite                  | `JsonSchemaLimitsTest`: `leavesOutTheObjectBeyondTheDepthLimit`, `leavesOutTheFieldsBeyondTheLimitOfAnObject`, `leavesOutTheFieldsBeyondTheLimitOfTheWholeStructure`, `refusesATextBeyondTheLimit`                    |
| 6 rota                             | `SchemaConversionsResourceTest` (`answersAStructureThatTheValidationAccepts` leva a resposta a um documento e valida), `ConvertSchemaTest`, `PermissionsTest`, `PermissionMatrixTest`, `JsonSchemaStructuresTest`     |
| 6 BFF                              | `TestProcessRoutesRecusamComNotFoundOQueNaoEstaNaLista`, `TestProcessRoutesRepassamOErroDoProcessComoVeio` e `TestProcessRoutesSeguemOContratoDoProcess`                                                              |
| 9 log                              | `SchemaConversionsResourceTest.neverLogsWhatTheFileSays`                                                                                                                                                              |

O resumo fixo do hash foi calculado com `sha256sum` sobre o texto que o `CanonicalDeclarations` do HEAD produz, lido no código. O método reproduziu o resumo do grafo vazio que já estava no `GraphHashTest`.

**Testes que já existiam e mudaram** (só acréscimo; nenhuma asserção mudou): `PermissionsTest` (um comando), `PermissionMatrixTest` (uma rota), `OpenApiResponsesTest` (um teste, e a contagem do Javadoc de 26 para 27), `process_routes_test.go` (três casos).

## O que não foi testado nem conferido

- **Nada foi compilado, formatado nem rodado.** Os testes foram conferidos só por leitura. Erro de compilação, cobertura e Sonar não estão medidos.
- Sonar: em parte dos `switch` sobre `ItemField` uso a variável de padrão (`case ObjectField object -> object.fields()`), como o repositório já faz quando lê só parte dos componentes (`CanonicalDeclarations` l.95). Se a análise pedir o padrão de registro, são `StructureRules.check`, `CanonicalStructure.field`, `StructureWriter.field` e `StructureDiff.compareField`.
- O `spotlessApply` vai mexer em quebras de linha dos arquivos novos.
- A rota no Floci e pelo BFF de verdade.
- O tempo e a memória do conversor no pior caso (10.000 partes): não medidos.
- O build nativo: `SchemaConversionRequest` e `SchemaConversionResponse` são corpos JAX-RS como os vizinhos, mas não conferi o nativo.
- Como o painel de hoje trata um documento com estrutura aninhada (`readStructure`, em `model/draft-declarations.ts` l.220): não conferido. O agente do painel precisa garantir que abrir e salvar não perde os campos de dentro.

## Mudanças fora da lista

**Ordem que importa**

1. Regerar `apps/backend/process/openapi/openapi.yaml` (o build do `process` o grava). Antes disso falham, por falta da rota no contrato: `GatewayRoutesParityTest`, `OpenApiContractTest`, `OpenApiResponsesTest`, `PermissionMatrixTest` e, no BFF, `TestProcessRoutesSeguemOContratoDoProcess`.
2. Na implantação, `run` e `run-worker` antes do `process` ou junto: eles leem a versão publicada com a `process-document`, e a versão antiga da lib recusa a estrutura com objeto ou lista (`InvalidDocument`).

**ADR 0035** (`docs/adr/0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md`)

Acrescentar no fim da "Decisão", antes de "Alternativas que ficaram de fora":

```md
- **Na estrutura de um item de dados do processo** ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), o recorte tem mais dois tipos de campo, que o tipo de cartão não aceita:
  - objeto: `type: object`, com `properties` e `required`;
  - lista: `type: array`, com `items` de um tipo simples ou de um objeto. Lista dentro de lista não entra;
  - limites: 5 níveis de campos, 30 campos por objeto e 200 na estrutura inteira; nome, rótulo e lista de opções têm os mesmos limites em qualquer nível;
  - a carga de um evento (erro, escalação e sinal) só aceita estrutura de campos simples: a execução ainda não leva objeto nem lista, e a validação recusa com `nested-payload-structure`.
- **A estrutura pode nascer de um arquivo JSON Schema** (2020-12, 2019-09 ou draft 7), convertido por `POST {ws}/schema-conversions` do `process`, que não grava nada. O que cabe no recorte entra, e o que não cabe volta numa lista com o caminho e o motivo. O `$ref` só é seguido dentro do próprio arquivo: nenhum endereço de fora é buscado.
```

No "Gatilho de revisão" (l.37), trocar o começo por:

```md
- **Gatilho de revisão**: necessidade de um tipo de campo do cartão fora do recorte (lista de valores, pessoa, arquivo, objeto aninhado; [o resto do parêntese fica como está]), de objeto ou lista na carga de um evento, ou a adoção de um gerador de formulários por esquema que peça outro formato.
```

**ADR 0057** l.18, trocar "A carga de um evento não pode ser uma coleção." por:

```md
A estrutura aceita objeto dentro de objeto e lista. A carga de um evento não pode ser uma coleção nem ter campo que seja objeto ou lista.
```

**`apps/backend/process/README.md`**, depois da linha 29 (`GET /activity-types`):

```md
| `POST /schema-conversions` | `processes:read` | Converte o texto de um arquivo JSON Schema (`schema`) na estrutura de um item de dados (`structure`), se é coleção (`collection`), a descrição da raiz (`description`) e o que não coube (`omissions`, com `code`, `path` e `message`). Não grava nada |
```

**`docs/guides/permissoes-por-rota.md`**, depois da linha 112:

```md
| POST | `/schema-conversions` | `processes:read` | 403 `forbidden` | Não grava nada |
```

**`docs/guides/backoffice-api.md`**: a linha da conversão na tabela da l.39 e `/schema-conversions` na lista da l.106 entram com a tela e o e2e, que são do outro agente.

**`packages/process-graph/README.md`** l.31, trocar "(a estrutura da carga, com os campos de `ActivityField`)" por:

```md
(a estrutura, com campos simples, `ActivityField`, objeto, `ObjectField`, e lista, `ListField`; `fields()` traz todos, e `properties()`, só os simples da raiz, os que a carga de um evento leva)
```

**`packages/process-document/README.md`**, depois do parágrafo da l.5:

```md
A lib também converte um arquivo JSON Schema na estrutura de um item de dados (`JsonSchemaConverter`), só com o Jackson. O que não cabe volta em `omissions`, com o caminho e o motivo, e o arquivo que não dá para converter recusa com `InvalidSchema`. Os `$ref` são seguidos só dentro do documento recebido.
```

`AGENTS.md`: nenhum precisa mudar.

## Comandos de validação

Um por vez, pela trava da máquina e pelo `heavy-run`, nesta ordem:

```bash
./gradlew --no-daemon --max-workers=2 :process-graph:spotlessApply :process-document:spotlessApply :process-core:spotlessApply :process:spotlessApply
gofmt -l apps/backend/backoffice-bff
./gradlew --no-daemon --max-workers=2 :process-graph:testClasses :process-document:testClasses :process-core:testClasses :process:testClasses
./gradlew --no-daemon --max-workers=2 :process-cel:testClasses :run-core:testClasses :run:testClasses :run-worker:testClasses
./gradlew --no-daemon --max-workers=2 :process-graph:test
./gradlew --no-daemon --max-workers=2 :process-document:test
./gradlew --no-daemon --max-workers=2 :process-core:test
GRADLE_OPTS=-Dorg.gradle.daemon=false pnpm nx build process
./gradlew --no-daemon --max-workers=2 :process:test
(cd apps/backend/backoffice-bff && go vet ./... && go test ./cmd/backoffice-bff/)
```

O `pnpm nx build process` vem antes do `:process:test` e do `go test` porque é ele que regrava o `openapi.yaml` (README do `process`, l.85). O `spotlessApply` formata o projeto inteiro, inclusive os arquivos da outra fatia na mesma worktree. A segunda linha de `testClasses` é só para confirmar que os dependentes compilam.
