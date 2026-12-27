# Parte 1b: importação de contratos de serviço (#186)

Situação: FINAL

A pessoa envia um arquivo de contrato (OpenAPI, Swagger, exemplo de JSON, WSDL ou coleção do Postman) e recebe, no rascunho do processo, a interface, as operações, as mensagens e as estruturas de dados. A tarefa automatizada escolhe a operação, preenche os campos dela e executa. O resto do sistema não sabe de que formato o contrato veio.

Este desenho continua a [parte 1](./01-mensagens-sinais-erros.md) (fatia F8) e depende da F7 (#185), que trouxe `Interface` e `Operation` ao documento.

## 1. Como ler

### 1.1. Siglas dos caminhos

| Sigla | Caminho                                                                               |
| ----- | ------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`        |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`            |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`             |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                |
| IC    | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`    |
| AW    | `apps/backend/activity-worker`                                                        |
| CT    | `packages/contracts`                                                                  |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                 |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                    |

As linhas citadas são as do commit `04fb05ae`. O que só existe na branch da #185 (a aba "Interfaces de serviço") ou na da parte 14 (o conversor de JSON Schema) leva a marca "(#185)" ou "(parte 14)", e a linha pode mudar até a junção. O que não deu para conferir está na seção 12.

### 1.2. O que já está decidido (25/12/2026)

- Entra um arquivo; saem `Interface`, `Operation`, mensagens e itens de dados. O critério é o uso prático num processo interno de empresa.
- Formatos, em ordem: OpenAPI 3 e Swagger 2; exemplo de JSON, para o webhook; WSDL 1.1, com o envio SOAP e o `EndPoint` ligado à conexão; coleção do Postman.
- O vínculo com o transporte (método, caminho, parâmetros, autenticação) mora em lugar próprio, neutro de formato, fora da `Operation` do BPMN.
- Fora: WSDL 2.0, XML Schema como linguagem de estrutura do processo, AsyncAPI, GraphQL e gRPC.
- Biblioteca nova é escolha do mantenedor. OpenAPI 3.0 e 3.1 usa o `smallrye-open-api-core`, que o `process` já traz (`apps/backend/process/gradle.lockfile:341`). Exemplo de JSON e Postman usam o Jackson. As de WSDL 1.1 (DC-16) e de Swagger 2 (DC-15) o mantenedor escolheu em 27/12/2026.
- O servidor não busca nenhum endereço citado no arquivo.
- Estrutura com objeto ou lista (`nested-payload-structure`) é erro na mensagem que a plataforma envia ou recebe, e aviso na mensagem que só descreve a operação de um serviço (25/12/2026, 17:44).
- Levar objeto e lista na execução é das fatias 8.7 e 8.8 da [parte 8](./08-tarefas.md) (25/12/2026, 17:01).

### 1.3. O que condiciona o desenho

| Fato conferido                                                                                   | Fonte                                                                               | Consequência                                                                              |
| ------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------- |
| A expressão da entrada só produz texto, número ou verdadeiro/falso                               | PG/RunExpressions.java:149-158                                                      | Objeto e lista não entram numa operação hoje                                              |
| O campo da entrada da atividade só tem tipos simples                                             | PG/ActivityField.java:22                                                            | O mesmo, do lado do catálogo                                                              |
| A saída da atividade é completada com os campos simples do catálogo                              | PG/RunSignals.java:21, PG/RunFieldValues.java:90                                    | Objeto e lista não saem de uma operação hoje                                              |
| A leitura do documento recusa membro desconhecido                                                | PD/InterfaceDeclarationReader.java:26-29, 51, 78                                    | Todo membro novo precisa do leitor novo em quem lê a versão, antes da primeira publicação |
| `http.request` recebe `path` e `body` como texto e devolve o corpo como texto, cortado em 64 KiB | `CT/activities/http.request.v1.json`, AW/internal/httpcall/connector.go:35, 165-170 | O bloco não lê um campo da resposta                                                       |
| A entrada do webhook recusa objeto no valor                                                      | IC/domain/model/InboundPayload.java:206-227                                         | Exemplo de JSON com objeto não vira mensagem que chegue pelo webhook                      |

Por isso a primeira entrega vertical trata **campos simples na raiz** (parâmetros, corpo e resposta planos), de ponta a ponta, sem depender das fatias 8.7 e 8.8 nem de biblioteca nova. Objeto e lista entram numa fatia própria (I10). Enquanto ela não entra, o que não é levado aparece na validação, com o nome do campo, e nunca se perde calado na execução.

## 2. Modelo do vínculo

### 2.1. Onde mora

Duas listas novas em `declarations`, ao lado de `interfaces`:

- `endPoints`: o elemento raiz `EndPoint` do BPMN. Diz qual conexão do workspace serve o serviço.
- `serviceContracts`: o contrato importado. Guarda a origem e um vínculo (`binding`) por operação.

`Interface.implementationRef` aponta o contrato, e `Operation.implementationRef` aponta o vínculo. A `Operation` continua com o que é dela no BPMN: nome, mensagens e erros. Quem não tem contrato importado não ganha membro nenhum.

### 2.2. Exemplo: HTTP com campos simples

```json
{
  "declarations": {
    "endPoints": [
      {
        "id": "EndPoint_estoque",
        "name": "Estoque",
        "connectionId": "con-7f3a"
      }
    ],
    "serviceContracts": [
      {
        "id": "Contract_estoque",
        "name": "API de estoque",
        "source": {
          "format": "openapi",
          "title": "Estoque",
          "version": "2.3.0"
        },
        "endPointRef": "EndPoint_estoque",
        "bindings": [
          {
            "id": "Binding_reservar",
            "sourceKey": "POST /produtos/{codigo}/reservas",
            "transport": "http",
            "http": {
              "method": "POST",
              "path": "/produtos/{codigo}/reservas",
              "contentType": "application/json",
              "input": [
                { "field": "codigo", "in": "path", "name": "codigo" },
                { "field": "deposito", "in": "query", "name": "warehouse-id" },
                { "field": "quantidade", "in": "body", "name": "quantity" }
              ],
              "output": [
                { "field": "reserva", "name": "reservationId" },
                { "field": "validade", "name": "expiresAt" }
              ],
              "faults": [{ "errorRef": "Error_reservar409", "status": 409 }]
            }
          }
        ]
      }
    ],
    "interfaces": [
      {
        "id": "Interface_estoque",
        "name": "Estoque",
        "implementationRef": "Contract_estoque",
        "operations": [
          {
            "id": "Operation_reservar",
            "name": "Reservar produto",
            "implementationRef": "Binding_reservar",
            "inMessageRef": "Message_reservarEntrada",
            "outMessageRef": "Message_reservarSaida",
            "errorRefs": ["Error_reservar409"]
          }
        ]
      }
    ]
  }
}
```

Os ids estão escritos assim só para a leitura. O painel gera ids opacos (`crypto.randomUUID()`, `FE/use-process-editor.ts:27-28`), e por isso o id da operação pode ir ao log sem levar nada do contrato.

### 2.3. Exemplo: o mesmo lugar para SOAP

```json
{
  "id": "Binding_consultarSaldo",
  "sourceKey": "SaldoPort.ConsultarSaldo",
  "transport": "soap",
  "soap": {
    "version": "1.1",
    "action": "urn:estoque/ConsultarSaldo",
    "input": {
      "element": { "name": "ConsultarSaldo", "namespace": "urn:estoque" },
      "parts": [
        { "path": "codigo", "name": "Codigo", "namespace": "urn:estoque" },
        { "path": "deposito", "name": "Deposito", "namespace": "urn:estoque" }
      ]
    },
    "output": {
      "element": {
        "name": "ConsultarSaldoResponse",
        "namespace": "urn:estoque"
      },
      "parts": [
        { "path": "saldo", "name": "Saldo", "namespace": "urn:estoque" }
      ]
    },
    "faults": [
      {
        "errorRef": "Error_produtoInexistente",
        "element": { "name": "ProdutoInexistente", "namespace": "urn:estoque" }
      }
    ]
  }
}
```

A ordem de `parts` é a ordem dos elementos no envelope: a sequência do XML Schema a exige. `path` aceita ponto (`pedido.itens`) para o campo de dentro de um objeto, usado só a partir da I10. Assim o documento do SOAP não muda de forma quando objeto e lista entrarem.

### 2.4. Regras do modelo

- **Todo campo tem lugar escrito.** Cada campo da mensagem de entrada aparece em `input` com o lugar (`path`, `query`, `header` ou `body`) e o nome no transporte. Nada é deduzido na execução. Isso resolve de uma vez o nome que a plataforma não aceita (`warehouse-id`; o padrão é `^[A-Za-z][A-Za-z0-9_]{0,39}$`, `CT/activities/activity-type.schema.json:150`) e o mesmo nome em dois lugares (o `id` do caminho e o do corpo).
- **Raiz que não é objeto.** Corpo ou resposta cuja raiz é lista ou valor simples ocupa um campo só, com `"name": ""` no lugar do nome. O valor do campo é o corpo inteiro.
- **`sourceKey`** é a chave da operação no arquivo de origem. Serve só à reimportação (seção 5.6) e nunca à execução.
- **`source`** guarda formato, título e versão, para a tela dizer de onde veio. Não guarda o arquivo nem o endereço do servidor.
- **`transport`** é `http` ou `soap`, com um único bloco correspondente.
- **Segredo não tem onde entrar.** O vínculo guarda nome e lugar, e não tem membro de valor. O leitor é fechado, no padrão de `DeclarationReader.closed` (PD/DeclarationReader.java:97): um membro `value`, `default` ou `example` é recusado. O endereço (`servers`, `host`, `soap:address`) também não entra: o destino é o da conexão.

### 2.5. Leitura, escrita e forma canônica

- Leitura e escrita estritas em dois arquivos novos, no molde de `InterfaceDeclarationReader` e `InterfaceDeclarationWriter`: `ServiceContractReader`/`ServiceContractWriter` (com o `EndPoint`). `implementationRef` entra em `INTERFACE_MEMBERS` e `OPERATION_MEMBERS`.
- **O resumo das versões publicadas não muda.** `CanonicalInterfaces` só escreve o membro que existe (PC/domain/model/CanonicalInterfaces.java:25-36) e `putText` só grava com valor (linha 58). As listas novas seguem o mesmo cuidado, e `CanonicalGraph.FORMAT` continua 1 (PC/domain/model/CanonicalGraph.java:43). Prova: um caso com o documento de cada versão de exemplo já publicada e o resumo gravado antes da mudança.
- O nome exibido, a origem e a `sourceKey` entram na forma canônica: mudam o documento e, portanto, a comparação entre versões os mostra.

### 2.6. Validação

Arquivo novo `PC/domain/model/ServiceContractRules.java`, chamado por quem já chama as regras de interface.

| Código                          | Gravidade       | Quando                                                                                                                                      |
| ------------------------------- | --------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `unknown-implementation`        | erro            | `implementationRef` aponta contrato ou vínculo que não existe, ou vínculo de outro contrato                                                 |
| `unknown-endpoint`              | erro            | `endPointRef` aponta `EndPoint` que não existe                                                                                              |
| `endpoint-connection-missing`   | aviso           | o `EndPoint` está sem conexão                                                                                                               |
| `endpoint-connection-unknown`   | aviso           | a conexão do `EndPoint` foi removida do workspace; o índice de uso só vê os blocos, então ela pode ser removida enquanto nenhum bloco a usa |
| `binding-field-without-place`   | erro            | campo da mensagem fora de `input` ou `output`                                                                                               |
| `binding-unknown-field`         | erro            | `field` ou `path` que a mensagem não tem                                                                                                    |
| `binding-path-mismatch`         | erro            | `{param}` do caminho sem campo, ou campo de caminho sem `{param}`                                                                           |
| `binding-optional-path-field`   | erro            | campo do caminho não obrigatório                                                                                                            |
| `binding-reserved-header`       | erro            | cabeçalho reservado (seção 3.5)                                                                                                             |
| `binding-fault-error`           | erro            | `errorRef` fora dos `errorRefs` da operação, ou erro sem código                                                                             |
| `binding-repeated-fault`        | erro            | o mesmo estado HTTP, ou o mesmo elemento de `Fault`, em dois erros                                                                          |
| `binding-structure-not-carried` | aviso           | campo com objeto ou lista, enquanto a I10 não entra; diz os campos                                                                          |
| `activity-without-binding`      | erro, no bloco  | bloco com atividade guiada por operação, sem operação com vínculo do mesmo transporte                                                       |
| `operation-structure-required`  | erro, no bloco  | a operação escolhida exige um objeto ou uma lista, enquanto a I10 não entra                                                                 |
| `operation-connection-mismatch` | aviso, no bloco | a conexão do bloco difere da do `EndPoint`                                                                                                  |

### 2.7. `EndPoint` e conexão

A conexão do workspace tem o destino, o cabeçalho de autenticação, o de idempotência, a vazão e a capacidade (PC/domain/model/ConnectionSettings.java:27-29); o segredo fica no Secrets Manager. O `EndPoint` guarda só o `connectionId`.

**Quem vale na execução é a conexão do bloco**, como hoje. O `EndPoint` a preenche: ao escolher a operação, o painel grava no bloco a conexão do `EndPoint`; ao trocar a conexão do `EndPoint`, o painel troca a dos blocos que ainda usavam a antiga, na mesma edição. A comparação com a alternativa está na decisão DC-02. O ganho é que nada muda no índice de uso que impede remover uma conexão (`ActivityRules.connectionUses`, PG/ActivityRules.java:45-67, lido por PC/domain/model/VersionConnections.java:32), na leitura da conexão pela execução (RW/adapters/in/engine/RunActivityCalls.java:181-185) nem na obrigatoriedade do campo no catálogo de nós (PG/NodeTypes.java:184, 200).

## 3. Execução

### 3.1. As três formas comparadas

|                                      | (a) Expressão monta `path` e `body` no bloco         | (b) Estender `http.request`                           | (c) Atividade nova, guiada pela operação |
| ------------------------------------ | ---------------------------------------------------- | ----------------------------------------------------- | ---------------------------------------- |
| O que a pessoa preenche              | O caminho e o JSON do corpo, em texto, por expressão | Os mesmos textos, mais cabeçalhos e consulta          | Um campo por dado da operação            |
| Quem escapa caminho, consulta e JSON | A pessoa                                             | A pessoa, menos na consulta                           | O conector                               |
| Resposta                             | Texto; o bloco seguinte não lê um campo              | Texto, a menos que ganhe a estrutura                  | Os campos da mensagem de saída           |
| Erro da operação                     | Só `http_client_error`                               | Só `http_client_error`                                | O erro declarado, por estado HTTP        |
| Código novo                          | Nenhum no conector; montagem no painel               | Conector e catálogo                                   | Conector, catálogo, `run` e validação    |
| Versões publicadas                   | Iguais                                               | `v1` não pode mudar de forma: seria `http.request.v2` | Iguais; `http.request.v1` não é tocada   |
| Serve ao SOAP                        | Não                                                  | Não                                                   | O mesmo caminho, com outro conector      |

**Recomendada: (c).** Só ela entrega o que a importação promete, que é escolher a operação e preencher os campos. (a) devolve texto que nenhuma expressão lê, porque o valor da etapa é simples (PG/RunStepData.java:23), e uma aspa num dado quebra o JSON montado à mão. (b) obriga a uma `v2` de qualquer modo, porque a versão da atividade faz parte do documento publicado, e continua sem estrutura na saída. O que (c) perde: é a que mais toca código, e a entrada e a saída deixam de vir do catálogo (3.3).

`http.request.v1` continua como está, para quem quer chamar um endereço sem contrato.

### 3.2. As atividades novas

Duas entradas no catálogo, uma por transporte:

|                                               | `http.operation.v1`                                                                                                      | `soap.call.v1`                                                      |
| --------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------- |
| Título                                        | Chamar operação HTTP                                                                                                     | Chamar operação SOAP                                                |
| `connectionType`                              | `http`                                                                                                                   | `http` (SOAP vai por HTTP, com o mesmo destino e o mesmo cabeçalho) |
| `input` e `output`                            | vazios: vêm da operação                                                                                                  | vazios: vêm da operação                                             |
| `timeoutSeconds`, `heartbeatSeconds`, `retry` | os de `http.request.v1`                                                                                                  | os de `http.request.v1`                                             |
| `failureCodes`                                | os de `http.request.v1` (sem os que não se aplicam), mais `response_invalid`, `response_too_large` e `operation_invalid` | os mesmos, mais `soap_fault`                                        |

O esquema do catálogo é fechado (`CT/activities/activity-type.schema.json:7`). Ele ganha um membro opcional, `"contract": "operation"`, que diz: a entrada, a saída e os erros vêm da operação do bloco. Sem o membro, tudo segue como hoje. `http.request.v1` e `email.send.v1` não mudam.

`soap.call.v1` não pede tipo de conexão novo: não muda `ConnectionType` (PC/domain/model/ConnectionType.java:11-12), a tela de conexões nem `knownConnectionTypes` (AW/internal/catalog/catalog.go:150).

### 3.3. Entrada, saída e erros deixam de vir do catálogo

Hoje cinco lugares procuram a atividade do bloco no catálogo e usam a entrada, a saída ou os códigos dela:

| Lugar                                   | Usa                                                                                                                   |
| --------------------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| PG/ActivityRules.java:64 e :97          | tipo da conexão; campos da entrada                                                                                    |
| PG/ActivityBlocks.java:58               | campos do resultado, que chegam a `OfferedStep` (PG/OfferedStep.java:208) e a `RunCompiler` (PG/RunCompiler.java:436) |
| PC/domain/model/DataRules.java:327      | campos da entrada                                                                                                     |
| PC/domain/model/OperationRules.java:122 | comparação do contrato com a atividade                                                                                |

A mudança é uma só: uma função `ActivityShape.of(node, declarations, activities)`, em PG, no lugar das cinco buscas. Na atividade comum ela devolve a entrada do catálogo. Na guiada por operação, devolve um `ActivityType` com o mesmo nome e a mesma conexão, e com:

- `input`: os campos simples da mensagem de entrada;
- `output`: os da mensagem de saída;
- `failureCodes`: os do catálogo mais os códigos dos erros vinculados.

Funciona sem converter nada, porque o campo simples do item já é um `ActivityField` (`ItemDeclaration.properties()`, usado em PC/domain/model/OperationContractRules.java:58-62). As expressões, os campos oferecidos aos blocos seguintes, a validação da entrada e a chave de correlação da mensagem enviada passam a enxergar os campos da operação sem outra mudança. O subprocesso embutido recebe as declarações do processo (PG/RunCompiler.java:546).

`OperationContractRules` (linhas 47-117) compara o contrato com a atividade. Na guiada por operação os dois lados são o mesmo, então ela não se aplica, e vale `ServiceContractRules`.

As atividades guiadas por operação ficam fora das interfaces embutidas do catálogo. Hoje toda atividade vira uma operação embutida com a entrada e a saída dela (`EmbeddedInterface.of`, em PC/domain/model/EmbeddedInterface.java); sem o filtro, `http.operation.v1` apareceria como operação sem dado nenhum. `GET /activity-types` devolve o membro `contract` em cada item (hoje `ActivityTypesResponse.Item` não o tem), para o painel saber quais são guiadas. No painel, só aparecem depois de escolhida uma operação com vínculo (4.3 e 6.4).

### 3.4. Como o vínculo chega ao conector

1. O `run-worker` já carrega o documento da versão (RW/adapters/in/engine/RunActivityCalls.java:73) e o compila. `RunStep` ganha `OperationCall call`, resolvido na compilação a partir das declarações, como `RunMessageCompiler.sentBy` resolve a mensagem enviada (PG/RunCompiler.java, no `new RunStep`; PG/RunMessageCompiler.java:22). Sem operação vinculada, é nulo.
2. `startActivity` já tem a etapa compilada (RW/adapters/in/engine/InterpreterWorkflow.java:2148-2151) e passa `call()` a `calls.runActivity`.
3. `callOf` (RW/adapters/in/engine/RunActivityCalls.java:224-236) põe em `ActivityCall` o membro `operation`, omitido quando nulo, como já é feito com a pessoa de origem (RW/adapters/in/engine/ActivityCall.java:34). A chamada de `http.request.v1` e a de `email.send.v1` continuam com o mesmo JSON.
4. O `activity-worker` lê `operation` em `core.Request` (AW/internal/core/request.go:41-50).

```json
{
  "workspaceId": "ws-1",
  "runId": "run-1",
  "activationId": "act-1",
  "effectKey": "...",
  "activity": { "name": "http.operation", "version": 1 },
  "connection": { "id": "con-7f3a", "type": "http" },
  "input": { "codigo": "A-10", "deposito": "SP", "quantidade": 2 },
  "operation": {
    "ref": "Operation_reservar",
    "input": [{ "name": "codigo", "type": "text", "required": true }],
    "output": [{ "name": "reserva", "type": "text", "required": true }],
    "http": {
      "method": "POST",
      "path": "/produtos/{codigo}/reservas",
      "contentType": "application/json",
      "input": [{ "field": "codigo", "in": "path", "name": "codigo" }],
      "output": [{ "field": "reserva", "name": "reservationId" }],
      "faults": [{ "status": 409, "code": "reservar_produto_409" }]
    }
  }
}
```

O código do erro já vai resolvido: a declaração `Error` é a fonte única dele.

Não há etapa nova no fluxo do Temporal, comando novo nem espera nova: só um membro a mais no argumento de uma atividade que a versão antiga do documento não tem como usar. Por isso não se propõe `Workflow.getVersion` nem número novo de semântica (PG/Semantics.java). Que o replay não compara o argumento da atividade não foi conferido; ele fica igual de qualquer modo nas execuções em andamento.

### 3.5. O conector HTTP da operação

Fica no mesmo pacote de `http.request` (`AW/internal/httpcall/`), porque `joinTarget` (call.go:52), `newGuardedClient` (guard.go:38) e o tratamento de falha (outcome.go) não são exportados e valem por inteiro.

**Antes do envio**

- A validação da entrada, que hoje usa o esquema do catálogo (AW/internal/core/runner.go:128), usa os campos da operação: obrigatório, tipo e opções. A falha é a mesma (`invalid_input`, com os nomes dos campos).
- Caminho: cada valor é escapado como **um** segmento. Valor vazio, `.` e `..` são recusados, para o dado não trocar de rota.
- Número no caminho e na consulta sai sem expoente e sem `.0`. Campo opcional sem valor não vai.
- Corpo: objeto JSON com os campos de `body`, ou `application/x-www-form-urlencoded`. Outro tipo de conteúdo não é importado (5.4).
- Cabeçalho: os do contrato entram primeiro; o de idempotência e o de autenticação da conexão entram por último, como em AW/internal/httpcall/connector.go:104-112, e por isso não há como o contrato sobrescrevê-los. São reservados e recusados já na validação: `Authorization`, `Cookie`, `Host`, `Content-Type`, `Content-Length`, `Transfer-Encoding`, `Connection`, `Proxy-*`, `traceparent`, `tracestate` e `baggage`. O nome igual ao do cabeçalho de autenticação ou de idempotência da conexão é recusado na execução, com `operation_invalid`, porque a conexão pode mudar depois da publicação.
- Proteção de destino, vaga, taxa, marca de efeito, segredo e ausência de rastro para o terceiro: os mesmos, sem código novo.

**Resposta**

- Lê até 1 MiB, interpreta o JSON e devolve **só os campos declarados** na saída. O que sobra não é gravado nem levado.
- A saída tem o limite de 64 KiB. Acima de qualquer um dos dois limites, a falha é `response_too_large`. Não há corte: um JSON cortado não se lê, e um dado cortado engana.
- Corpo que não é JSON, campo obrigatório ausente ou de outro tipo: `response_invalid`, com os nomes dos campos e sem os valores.
- Sem mensagem de saída, o corpo é ignorado, e a etapa termina.
- `response_too_large` e `response_invalid` acontecem **depois** do efeito, e por isso são `CallUnanswered`, e não recusa. O núcleo do worker já faz o certo com isso (AW/internal/core/runner.go, `classify`): numa chamada que se repete sem risco, tenta de novo; nas outras, o efeito fica marcado como enviado, sem conclusão, e a falha sai como incerta. A incerta abre o incidente `uncertain-effect`, que não vai à borda de erro e cuja primeira resolução é confirmar (`apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/Incident.java:40-41`). Como recusa, uma reserva já feita seguiria pelo caminho do erro.
- O incidente diz "O serviço respondeu com sucesso, mas a resposta não segue o contrato". Tentar de novo pela tela é uma tentativa nova, com outra chave de efeito (RW/adapters/in/engine/RunActivityCalls.java:160-163), e **chama o serviço outra vez**: o texto avisa.

**Falha**

- Estado declarado em `faults` (só 4xx, menos 408 e 429): recusa definitiva com o código do `Error` da operação. `core.CallError` ganha o código declarado à parte: ele vai ao processo, e a linha de log leva `code` igual a `operation_error`, porque o código do erro é texto que a pessoa edita. O caminho até a borda já existe: o código da falha é o código do erro do processo (RW/adapters/in/engine/ActivityFailures.java:96) e `thrownToProcess` (InterpreterWorkflow.java:2273) o lança.
- Demais estados: como hoje, `http_client_error`, `http_throttled` e `http_server_error` (AW/internal/httpcall/outcome.go:79-83). O 5xx continua incerto mesmo quando o contrato o declara, porque o efeito pode ter acontecido.
- `GET` e `HEAD` contam como seguros para repetir: entram em `repeatable` (AW/internal/core/runner.go:137), que hoje só olha o catálogo e o cabeçalho de idempotência.

### 3.6. Compatibilidade e implantação

| Quem                                           | Efeito                                                                                                                                                |
| ---------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| Versão publicada antes                         | Nada muda: documento, resumo, chamada e resultado iguais                                                                                              |
| Execução em andamento                          | A mesma chamada, sem o membro novo                                                                                                                    |
| `run` e `run-worker` antigos lendo versão nova | Recusam o membro novo na leitura estrita. São os únicos leitores do documento além do `process` (`packages/process-document` nos três `build.gradle`) |

Ordem: `activity-worker` (a partida recusa versão do catálogo sem conector, AW/internal/core/runner.go:32), depois `run` e `run-worker`, depois `process`, depois o BFF e o painel. **Passo sem volta:** publicada a primeira versão com vínculo, `run` e `run-worker` não podem voltar à versão anterior enquanto houver execução dela.

## 4. SOAP

### 4.1. O que o conector faz

Pacote novo `AW/internal/soapcall/`. O cliente protegido e o tratamento de falha de transporte saem de `httpcall` para um pacote comum (`AW/internal/outbound/`), sem mudança de comportamento: é uma extração com os testes atuais, numa entrega própria, revisada como mudança de segurança.

- **Envelope** pela biblioteca padrão (`encoding/xml`), por `EncodeToken`, na ordem de `parts`. Nenhum texto é concatenado. Sem biblioteca nova: as duas que o levantamento encontrou estão paradas (`gowsdl` desde 04/2021 e `gosoap` desde 11/2020, [relatório de decisões](../13-relatorio-de-decisoes.md)).
- **SOAP 1.1**: `Content-Type: text/xml; charset=utf-8` e o cabeçalho `SOAPAction`. **SOAP 1.2**: `application/soap+xml; charset=utf-8; action="..."`.
- **Leitura da resposta** com o mesmo limite de 1 MiB, mais: `DOCTYPE` recusado (o leitor devolve a diretiva como item, e o conector para nela), até 32 níveis, só os elementos de `parts`, pelo nome com o espaço de nomes. O leitor da biblioteca padrão só troca as entidades que o programa registra; em modo estrito, a desconhecida é erro.
- **Codificação**: o leitor supõe UTF-8 e falha na outra, a menos que receba um conversor (`CharsetReader`). `ISO-8859-1` é tratado, por ser comum em serviço antigo, com um conversor de poucas linhas do próprio pacote (DC-24). Outra codificação é `response_invalid`.
- **Estilo**: `document/literal`. Os outros aparecem na lista da importação como não aceitos (5.4 e DC-17).
- Autenticação, idempotência, destino, vaga, taxa e prazo: os da conexão, iguais aos de HTTP.

### 4.2. `Fault` como erro da operação

| Resposta                                              | Resultado                                                           |
| ----------------------------------------------------- | ------------------------------------------------------------------- |
| `Fault` com o detalhe igual a um elemento de `faults` | Recusa definitiva, com o código do `Error` da operação: vai à borda |
| `Fault` sem detalhe declarado                         | Recusa definitiva `soap_fault`                                      |
| 5xx sem envelope SOAP                                 | `http_server_error`, incerto, como em HTTP                          |
| 4xx sem envelope SOAP                                 | `http_client_error`                                                 |

A resposta 500 com `Fault` é a forma normal do SOAP 1.1 de dizer erro: o conector lê o corpo antes de classificar pelo estado. O texto do `Fault` (`faultstring`, `Reason`, detalhe) nunca vai a log, à medida, ao rastro nem ao incidente. O incidente diz "O serviço recusou a operação com um Fault." e o código.

### 4.3. No painel

O bloco é o mesmo da operação HTTP. O transporte aparece só como rótulo na operação ("HTTP" ou "SOAP"), e a atividade do bloco é preenchida por ele.

## 5. Importador

### 5.1. A porta

A porta fica no núcleo e fala a língua do processo, sem formato:

```java
/** Lê um contrato de serviço enviado como arquivo. */
public interface ServiceContracts {

  /** As operações do arquivo, sem converter as estruturas. */
  ContractIndex list(ContractFile file);

  /** As operações escolhidas, com mensagens, estruturas e vínculos. */
  ContractProposal propose(ContractFile file, Set<String> sourceKeys);
}
```

- `ContractFile(name, content)`: o texto do arquivo e o nome, usado só para o título quando o formato não traz um.
- `ContractIndex(format, title, version, operations, notices)`: cada operação com `sourceKey`, nome, transporte, um resumo (`POST /produtos/{codigo}/reservas`) e, quando ela não é aceita, o motivo.
- `ContractProposal(source, interfaces, notices)`: os registros que já existem no núcleo (`InterfaceDeclaration`, `MessageDeclaration`, `ItemDeclaration`, `ErrorDeclaration`) e o vínculo da seção 2, ligados por **chaves locais** da proposta, e não por ids do documento.
- O que o arquivo tem de errado vira `InvalidContract(code, message)`, no molde de `InvalidSchema` (parte 14).

Um adaptador por formato, em `PA/out/contract/`: `OpenApiContracts`, `JsonExampleContracts`, `PostmanContracts` e, quando as bibliotecas forem escolhidas, `SwaggerContracts` e `WsdlContracts`. Um `DetectedContracts` implementa a porta, reconhece o formato e entrega ao adaptador. O núcleo, a rota, o BFF, o painel e a execução não mudam quando um formato entra.

As estruturas passam todas pelo `JsonSchemaConverter` da parte 14, que recebe o esquema e o documento em volta (`convert(JsonNode schema, JsonNode document)`) e devolve a estrutura com as omissões. Cada formato só precisa chegar a um esquema JSON. O conversor omite o campo cujo nome a plataforma não aceita; por isso, no primeiro nível, o adaptador troca o nome antes de converter e guarda o original no vínculo, com o aviso `field-renamed`. Nos níveis de dentro, vale a omissão com aviso.

### 5.2. Reconhecer o formato

| Primeiro sinal                                            | Formato                                                        |
| --------------------------------------------------------- | -------------------------------------------------------------- |
| JSON ou YAML com `openapi: 3.x`                           | OpenAPI 3                                                      |
| JSON ou YAML com `swagger: "2.0"`                         | Swagger 2                                                      |
| JSON com `info.schema` da coleção v2.0 ou v2.1 do Postman | Postman                                                        |
| XML com raiz `definitions` do espaço de nomes do WSDL 1.1 | WSDL 1.1                                                       |
| XML com raiz `description` do WSDL 2.0                    | recusado: `contract_format_not_supported`                      |
| Outro JSON com objeto na raiz                             | Exemplo de JSON, só quando a pessoa escolheu "Exemplo de JSON" |
| O resto                                                   | recusado: `contract_format_unknown`                            |

O Swagger 2 é reconhecido **antes** de o leitor de OpenAPI rodar. O `smallrye-open-api-core` aceita um Swagger 2.0 sem falhar e perde o endereço, o corpo e os esquemas em silêncio ([relatório de decisões](../13-relatorio-de-decisoes.md), "Leitor de OpenAPI, medido"). Enquanto o adaptador do formato não existe, a resposta é `contract_format_not_supported`, com o texto do que fazer ("Exporte o contrato em OpenAPI 3").

### 5.3. O que cada formato entrega

|             | OpenAPI 3                                     | Exemplo de JSON         | Postman                                                       | WSDL 1.1                             | Swagger 2                       |
| ----------- | --------------------------------------------- | ----------------------- | ------------------------------------------------------------- | ------------------------------------ | ------------------------------- |
| Operação    | cada método de cada caminho                   | nenhuma                 | cada pedido, também nas pastas                                | cada operação de cada `binding` SOAP | como OpenAPI 3                  |
| `sourceKey` | `MÉTODO caminho`                              | não há                  | `MÉTODO caminho`, com o nome do pedido quando repete          | `vínculo.operação` (o `binding`)     | `MÉTODO caminho`                |
| Nome        | `summary`, senão `operationId`, senão a chave | o que a pessoa escrever | nome do pedido                                                | nome da operação                     | como OpenAPI 3                  |
| Entrada     | parâmetros e corpo, numa mensagem só          | a mensagem do exemplo   | variáveis do caminho, consulta, cabeçalhos e corpo de exemplo | elemento de entrada                  | parâmetros, `body` e `formData` |
| Saída       | a primeira resposta 2xx com conteúdo aceito   | não há                  | o primeiro exemplo de resposta 2xx                            | elemento de saída                    | a primeira 2xx                  |
| Erros       | cada resposta 4xx declarada com número        | não há                  | cada exemplo de resposta 4xx                                  | cada `fault`                         | cada 4xx com número             |
| Biblioteca  | `smallrye-open-api-core`, já no `process`     | Jackson                 | Jackson                                                       | `wsdl4j` com `xmlschema-core`        | a escolher                      |

**OpenAPI 3.** A biblioteca dá as operações, os parâmetros e as referências dentro do documento. O conversor pede o esquema em `JsonNode`, então o mesmo texto é lido também pelo Jackson (JSON, ou YAML pelo `jackson-dataformat-yaml`, já no `process`: `apps/backend/process/gradle.lockfile:14`), e o esquema de cada operação sai da posição dela na árvore. A leitura é isolada da do próprio serviço, que tem a configuração dele em `application.properties:156-167`: sem leitor de modelo, sem arquivos padrão, sem varredura de anotações e sem filtro. `nullable: true` do 3.0 vira campo opcional antes da conversão, porque o conversor o deixa de fora. Cada resposta 4xx de cada operação vira um `Error` próprio, com o código `<operação>_<estado>` (`reservar_produto_409`) e o nome tirado da operação e da descrição da resposta. Duas operações com 409 ficam com dois erros, e a borda de um subprocesso distingue um do outro. O código pode repetir e o nome não (`repeated-error-name`, PC/domain/model/DeclarationRules.java:139), então o nome repetido ganha um número.

**Exemplo de JSON.** Um esquema é inferido do exemplo (texto, número, verdadeiro/falso, objeto e lista; numa lista de objetos, a união dos campos, obrigatório só o que aparece em todos) e passa pelo conversor. A saída é uma mensagem com o item dela, pronta para o início por mensagem, a tarefa de recebimento e o evento de recebimento. Dois limites que a tela diz com todas as letras:

- A entrada externa da plataforma recebe um envelope próprio, com `messageName` e `values` (IC/domain/model/InboundPayload.java:40-41). O sistema de fora precisa mandar esse envelope, e não o corpo que ele já manda. Depois de importar, a tela mostra o envelope pronto, com os campos do exemplo, para copiar.
- `values` recusa objeto (IC/domain/model/InboundPayload.java:206-227), e a mensagem recebida com objeto é erro de validação (1.2). Um exemplo com objeto é lido, mas a mensagem não publica. Ver DC-13.

**Postman.** Um pedido vira uma operação. A coleção traz exemplos, e não esquemas: a estrutura é inferida como no exemplo de JSON, e todo campo entra como opcional, menos o do caminho. `{{variavel}}` no endereço sai com o servidor; no caminho vira campo do caminho. Autenticação, cabeçalhos com valor e variáveis da coleção costumam ter segredo: o importador lê só os nomes.

**WSDL 1.1.** Cada operação de cada `binding` SOAP 1.1 ou 1.2. O XML Schema é só a entrada do leitor: elementos, `complexType` com `sequence` ou `all`, tipos simples, `enumeration`, `minOccurs` e `maxOccurs` viram um esquema JSON e passam pelo conversor. `choice`, `any`, extensão de tipo e atributo viram aviso.

### 5.4. Limites e recusas

| Limite                                                                             | Valor                                                             | Motivo                                                                                                                                                                                                                                                                                                                                                                                 |
| ---------------------------------------------------------------------------------- | ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Tamanho do arquivo                                                                 | 2 MiB                                                             | Contrato real passa dos 512.000 caracteres do conversor (que só vale para texto), e o corpo do pedido, com o arquivo dentro do JSON, cabe nos 5 MiB do BFF (`apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go:45`). A Lambda do `process` tem 256 MB e 29 s (`apps/backend/process/serverless.yml:63-64`): o valor é medido no Floci na fatia I5 e baixa se não couber |
| Operações no arquivo                                                               | 1.000                                                             | Acima, `contract_too_many_operations`                                                                                                                                                                                                                                                                                                                                                  |
| Operações por importação                                                           | 50                                                                | A resposta cabe com folga nos 5 MiB que o BFF devolve (linha 50)                                                                                                                                                                                                                                                                                                                       |
| Estrutura                                                                          | a do conversor: 30 campos por objeto, 5 níveis, 200 campos        | Um limite só, na parte 14                                                                                                                                                                                                                                                                                                                                                              |
| Referência externa (`$ref` para arquivo ou endereço, `import` e `include` do WSDL) | nunca buscada                                                     | Decidido. A operação que depende dela aparece na lista, sem poder ser escolhida                                                                                                                                                                                                                                                                                                        |
| XML                                                                                | sem `DOCTYPE`, sem entidade externa, sem acesso a arquivo ou rede | O arquivo é de quem envia                                                                                                                                                                                                                                                                                                                                                              |
| YAML                                                                               | um documento só, com o limite de referências internas do leitor   | O valor padrão do leitor não foi conferido; entra teste com o arquivo que se multiplica                                                                                                                                                                                                                                                                                                |

| Situação                                                                                                                                                                                                                   | Resposta                                                               |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- |
| Arquivo inteiro inválido, formato desconhecido ou grande demais                                                                                                                                                            | Recusa, com código (6.1)                                               |
| Contrato sem nenhuma operação                                                                                                                                                                                              | Recusa: `contract_without_operations`                                  |
| Operação com corpo `multipart`, binário ou GraphQL; `rpc` ou `encoded` no SOAP; referência externa; campo obrigatório que não pode ser levado (limite do conversor ou tipo não aceito), porque a chamada nunca daria certo | A operação aparece na lista, **sem poder ser escolhida**, com o motivo |
| Cabeçalho reservado, autenticação não coberta, parâmetro em `cookie`, resposta `default`, cabeçalho de resposta, campo que o conversor omitiu                                                                              | A operação entra, com **aviso**                                        |

### 5.5. Avisos

Um aviso tem `code`, `path` (a operação e o campo) e `message` em português. Os do conversor passam como estão. Os novos: `server-ignored` (o endereço do arquivo não é usado; a conexão diz o destino), `auth-not-covered`, `reserved-header-dropped`, `cookie-parameter-dropped`, `default-response-dropped`, `response-header-dropped`, `other-content-type-dropped`, `value-dropped` (havia valor de exemplo ou segredo, não levado), `field-renamed` e `structure-not-carried` (enquanto a I10 não entra).

A autenticação do contrato vira texto na prévia, nunca dado do documento: "Este serviço pede uma chave no cabeçalho `X-Api-Key`. Configure-a na conexão." A conexão cobre um cabeçalho com valor secreto, o que atende chave no cabeçalho, `Bearer` fixo e `Basic`. Ver DC-14 para o que ela não cobre.

### 5.6. Reimportação

A reimportação parte do contrato, pelo botão "Atualizar com novo arquivo" no cartão dele, e nunca de adivinhação por nome:

1. O painel envia o arquivo e recebe a lista. Casa cada operação pela `sourceKey`.
2. A lista mostra quatro grupos: iguais, mudadas (com o que mudou), novas (não marcadas) e as que sumiram do arquivo.
3. Na operação marcada, o id da `Operation`, da mensagem, do item e do erro é **mantido**, e o conteúdo passa a ser o do arquivo. Nenhuma referência de bloco, mapeamento ou correlação quebra por troca de id.
4. Campo que sumiu e ainda é usado por uma expressão aparece como o erro de validação que já existe. O painel não apaga expressão.
5. Operação que sumiu do arquivo fica no documento, com a marca "não está mais no contrato". Quem quiser a remove; a remoção em uso já é recusada (`operationUsage`, `FE/model/interface-usage.ts:12`, #185).
6. A `sourceKey` que mudou (o serviço renomeou o caminho) aparece como uma que sumiu e uma nova. A pessoa pode ligar a nova à antiga na lista, e o id da antiga fica.

Importar o mesmo arquivo como contrato novo é permitido e cria outro contrato: pode ser outro ambiente. A tela avisa quando já existe um contrato com o mesmo título.

## 6. Rota, BFF e tela

### 6.1. A rota

`POST /v1/workspaces/{workspaceId}/processes/{processId}/contract-readings`

- Só calcula: lê o arquivo, responde e não grava nada. Quem grava é a rota do rascunho, que já existe.
- Fica sob o processo, como `.../validations` (`apps/backend/process/openapi/openapi.yaml:3161`), porque a linha de log pedida na issue leva o processo. A do conversor de JSON Schema fica no workspace, e a diferença está em DC-09.
- Permissão `processes:read`, a mesma de `.../validations` (PC/application/service/ValidateProcess.java:85) e a do conversor. Gravar o rascunho continua pedindo `processes:update` (PC/application/service/SaveDraft.java:61), e o painel só mostra o botão a quem edita.

Pedido, para listar (sem `operations`) e para converter as escolhidas:

```json
{
  "fileName": "estoque.yaml",
  "content": "openapi: 3.0.3\n...",
  "kind": "contract",
  "operations": ["POST /produtos/{codigo}/reservas"]
}
```

`kind` é `contract` ou `json-example`. O servidor não guarda estado entre as duas chamadas: o painel reenvia o arquivo.

| Resposta | Quando                                                                                                                                                                                                                       |
| -------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 200      | A lista, ou a proposta com os avisos                                                                                                                                                                                         |
| 400      | `contract_format_unknown`, `contract_format_not_supported`, `contract_not_readable` (com linha e coluna, quando o leitor as dá), `contract_without_operations`, `contract_too_many_operations`, `contract_selection_invalid` |
| 403, 404 | Sem a permissão; processo que não existe no workspace                                                                                                                                                                        |
| 413      | Arquivo acima do limite: do BFF, ou `contract_too_large` do serviço                                                                                                                                                          |

Peças, no molde de `schema-conversions` (parte 14): `ContractReadingsResource` em `PA/in/rest/`, caso de uso `PC/application/service/ReadContract.java`, porta `PC/domain/port/out/ServiceContracts.java`, ligação em `UseCases`, evento em `apps/backend/process/serverless.yml` e o OpenAPI gerado.

O arquivo vai no JSON, e não em `multipart`, porque é o que o BFF e o conversor já fazem.

### 6.2. O BFF

Uma linha na lista fixa de `apps/backend/backoffice-bff/cmd/backoffice-bff/process_routes.go:9-39`: `"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/contract-readings"`. O teste de contrato que confere a lista contra o OpenAPI do `process` já existe. Nenhuma tradução.

### 6.3. A tela de importação

Fica em "Definições", na aba "Interfaces de serviço" da #185 (`FE/definitions/interfaces-tab.tsx:66`), ao lado de "Nova interface": o botão **"Importar contrato"** abre um diálogo de três passos.

| Passo        | A pessoa vê                                                                                                                                                                          | Estados                                                                                                               |
| ------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------- |
| 1. Arquivo   | Escolha entre "Contrato de serviço" e "Exemplo de JSON", o campo de arquivo e a lista dos formatos aceitos                                                                           | lendo; recusado, com o texto do código; falha de rede, com "Tentar de novo"; grande demais, conferido antes de enviar |
| 2. Operações | Título e versão do contrato, busca, a lista com caixa de escolha, o resumo do transporte e, nas não aceitas, o motivo no lugar da caixa. A conexão do serviço, entre as do workspace | vazio na busca; nenhuma conexão no workspace, com o caminho para criar uma                                            |
| 3. Prévia    | O que vai entrar: interface, operações, mensagens com os campos, erros e os avisos, agrupados por operação                                                                           | convertendo; falha, com "Tentar de novo"                                                                              |

Nada muda no processo até **"Usar no processo"**, a mesma promessa da tela de estrutura da parte 14 ("Prévia pronta. Nada muda no item até você usar a estrutura."). O botão aplica tudo numa edição só do rascunho, que se desfaz de uma vez. O painel dá os ids, resolve o nome repetido com um número no fim e grava pelo caminho do rascunho que já existe. Id gerado nunca termina em `.v<número>`, que é reservado às atividades (PG/OperationRefs.java).

O exemplo de JSON pula o passo 2 e pede o nome da mensagem no 3.

### 6.4. O que a pessoa vê depois

- **Na aba**: um cartão por contrato, acima das interfaces dele, com origem, título, versão, conexão (que se troca ali), quantas operações, "Atualizar com novo arquivo" e "Remover". No cartão da operação, uma linha a mais com o transporte ("POST /produtos/{codigo}/reservas") e uma tabela somente leitura de onde cada campo vai.
- **No bloco** (tarefa automatizada e envio): ela escolhe a operação. O painel preenche a atividade pelo transporte e a conexão pelo `EndPoint`, e o editor de entradas mostra um campo por dado da operação, com nome, tipo e obrigatoriedade. É o mesmo editor (`FE/properties/activity-inputs-editor.tsx`), porque ele já desenha a lista `input` da atividade; o painel monta essa lista a partir da operação, com a regra de 3.3.
- **Nos blocos seguintes**: os campos da resposta aparecem entre os dados que a expressão pode ler.
- **Na borda de erro**: os erros da operação aparecem na lista de erros do processo.
- **Na versão publicada e na execução**: a operação do bloco já aparece (#185); entra a linha do transporte. A linha do tempo segue com o título da atividade e a conexão.

O vínculo é somente leitura na tela. Editar método e caminho à mão não foi pedido, e o arquivo é a fonte.

## 7. Observabilidade

Segue o [guia de recurso novo](../../../docs/guides/observabilidade-de-recurso-novo.md).

### 7.1. O que a base já registra

- Rota: `request_completed` com `requestId`, estado e duração; o código da recusa; a falha inesperada; o span; a duração por rota; e a contagem de recusas, que o `process` já faz (`MetricLines.REQUEST_REFUSALS`, em `apps/backend/process/src/main/java/dev/processplatform/process/config/UseCases.java:78`).
- BFF: a linha e a medida da rota, só por ela estar na lista.
- Worker: uma linha por tentativa, `activity_completed` ou `activity_failed` com `kind` e `code` (AW/cmd/activity-worker/activities.go:105-110); `ConnectorCallDuration` e `ConnectorFailures`; e o span da atividade.
- Execução: os fatos da atividade na linha do tempo e o incidente.

### 7.2. O que este recurso escreve

| Onde              | Sinal                                                                                       | Conteúdo                                                                                                                                                                                                                                                                                          |
| ----------------- | ------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `process`         | linha `INFO` `Contrato de serviço lido`, só na chamada que converte as operações escolhidas | workspace, processo, formato e as contagens: operações no arquivo, escolhidas, avisos e referências externas ignoradas; o `requestId` vem do contexto. A chamada que só lista fica com a linha da rota                                                                                            |
| `activity-worker` | chave `operationRef` nas linhas da atividade                                                | o id da operação. Precisa entrar em `safeKeys` (AW/cmd/activity-worker/runtime.go:197); sem isso sai `[redacted]`                                                                                                                                                                                 |
| `activity-worker` | `Connector` com o valor `soap`                                                              | `measured` recebe hoje o tipo da conexão como rótulo (AW/cmd/activity-worker/connector_metrics.go:39; engine.go:90-91). O primeiro parâmetro passa a ser o rótulo do conector, para `soap` não virar tipo de conexão. `http.operation` conta em `http`, e a propriedade `activity` separa as duas |
| Painel            | texto de cada código novo em `shared/api/process-errors.ts`                                 | recusas da rota e falhas da atividade no incidente                                                                                                                                                                                                                                                |
| `activity-worker` | `code` igual a `operation_error`                                                            | o erro declarado da operação; o código próprio dele vai só ao processo                                                                                                                                                                                                                            |

- Dois critérios da issue mudam de forma: não há `WARN` de documento externo, porque nada é buscado, e a linha `INFO` diz que o contrato foi lido, e não que foi importado, porque quem aplica é o painel. Ver DC-23.
- Nenhuma medida de negócio nova: a contagem da rota já diz quantas importações, e a de recusas diz quantas falharam e por quê.
- Painel de observabilidade: `grafana-dashboard-integrations.json` já usa `ConnectorCallDuration` e `ConnectorFailures`. Que o quadro mostre um valor novo de `Connector` sem edição não foi conferido.

### 7.3. O que nunca é registrado

O conteúdo e o nome do arquivo; título, caminho e campos do contrato; a entrada e a saída da atividade; o corpo, o texto do `Fault`, o endereço com a consulta e a credencial. O leitor não registra o texto da falha da biblioteca, que costuma citar trecho do arquivo: só o código. Prova: um teste no molde de `neverLogsWhatTheFileSays` (parte 14), com uma marca no arquivo, e um no conector com a marca na entrada, na resposta e no `Fault`.

O terceiro continua sem receber cabeçalho de rastro.

## 8. Camadas e ordem

### 8.1. As fatias

Uma fatia é o trabalho de uma pessoa numa camada, com a lista de arquivos dela. Fatias do mesmo passo não dividem arquivo.

| Fatia | Conteúdo                                                                                                          | Camada                     | Depende de                                               | Sai sem a resposta das bibliotecas? | Pontos |
| ----- | ----------------------------------------------------------------------------------------------------------------- | -------------------------- | -------------------------------------------------------- | ----------------------------------- | -----: |
| I1    | Modelo do vínculo e validação                                                                                     | núcleo e documento         | junção da #185 e da parte 14                             | sim                                 |      3 |
| I2    | Atividade guiada por operação: catálogo, forma e compilação                                                       | núcleo e `process`         | I1                                                       | sim                                 |      3 |
| I3    | A operação na chamada                                                                                             | `run-worker`               | I2                                                       | sim                                 |      2 |
| I4    | Conector HTTP da operação                                                                                         | `activity-worker`          | I2                                                       | sim                                 |      5 |
| I5    | Porta, leitor de OpenAPI 3 e rota                                                                                 | `process` e a linha do BFF | I2 e o conversor da parte 14                             | sim                                 |      5 |
| I6    | Tela de importação, contrato na aba e reimportação                                                                | painel                     | I5                                                       | sim                                 |      5 |
| I7    | Bloco guiado pela operação                                                                                        | painel                     | I2, I6                                                   | sim                                 |      2 |
| I8    | Leitor do exemplo de JSON                                                                                         | `process`                  | I5                                                       | sim                                 |      2 |
| I9    | Leitor da coleção do Postman                                                                                      | `process`                  | I8                                                       | sim                                 |      2 |
| I10   | Objeto e lista na operação, em três partes: I10a (núcleo e `run-worker`), I10b (`activity-worker`), I10c (painel) | uma por parte              | I7 e valores estruturados na execução (fatias 8.7 e 8.8) | sim                                 |      3 |
| I11   | Conector SOAP                                                                                                     | `activity-worker`          | I4                                                       | sim                                 |      5 |
| I12   | Leitor de WSDL 1.1                                                                                                | `process`                  | I5, I11                                                  | **não**: DC-16                      |      5 |
| I13   | Leitor de Swagger 2                                                                                               | `process`                  | I5                                                       | **não**: DC-15                      |      2 |
| I14   | E2E, serviço de teste, documentação e conferência no Floci                                                        | e2e e docs                 | I3 a I9; depois I11 a I13                                | sim, a parte de HTTP                |      3 |

**Ordem:**

1. I1, sozinha: todas leem o modelo.
2. I2, sozinha: fixa o catálogo, o formato de `operation` (3.4) e a primeira mudança do OpenAPI do `process`.
3. I3, I4 e I5 juntas: três projetos separados.
4. I6, depois I7: as duas são do painel, e a I7 usa o modelo da I6.
5. I14 para HTTP. Aqui a **primeira entrega vertical** está completa: OpenAPI 3 com campos simples, da tela à chamada.
6. I8 e depois I9, no `process`; I11 ao lado, no `activity-worker`, começando pela extração do cliente protegido.
7. I10, quando a execução levar objeto e lista.
8. I12 e I13, quando a biblioteca for escolhida. A I14 fecha com elas.

Dois arquivos passam por mais de uma fatia, sempre em passos diferentes: `apps/backend/process/openapi/openapi.yaml` (I2, depois I5) e o `gradle.lockfile` do `process` (I5, depois I12 e I13).

As três que tocam o catálogo (I2, I3 e I4) vão no mesmo pacote. A entrada nova sem o conector impede a partida do worker (AW/internal/core/runner.go:32).

A soma é 47, e a issue está em 32. A diferença está em DC-18.

### 8.2. Arquivos, observabilidade e prova por fatia

#### I1. Modelo do vínculo e validação

- **Arquivos:** PG: `EndPointDeclaration.java`, `ServiceContract.java`, `ServiceBinding.java`, `HttpBinding.java`, `SoapBinding.java` (novos), `Declarations.java`, `InterfaceDeclaration.java`, `OperationDeclaration.java`. PD: `ServiceContractReader.java`, `ServiceContractWriter.java` (novos), `InterfaceDeclarationReader.java`, `InterfaceDeclarationWriter.java`, `DeclarationReader.java`, `DeclarationWriter.java`. PC: `domain/model/ServiceContractRules.java`, `CanonicalContracts.java` (novos), `CanonicalInterfaces.java`.
- **Observabilidade:** nada novo; os problemas saem na validação.
- **Prova:** ida e volta do documento da seção 2; recusa de `value`, `default` e de membro desconhecido; um teste por código de 2.6; resumo de versão já publicada igual ao gravado.

#### I2. Atividade guiada por operação: catálogo, forma e compilação

- **Arquivos:** CT: `activities/activity-type.schema.json` (`contract`) e `activities/http.operation.v1.json`, com exemplos; esta fatia é a dona dos dois. PG: `ActivityShape.java`, `OperationCall.java` (novos), `ActivityType.java`, `ActivityRules.java`, `ActivityBlocks.java`, `RunStep.java`, `RunCompiler.java`, `OfferedStep.java`. PC: `domain/model/DataRules.java`, `OperationRules.java`, `EmbeddedInterface.java`. PA: `out/persistence/ClasspathActivityCatalog.java`, `in/rest/ActivityTypesResponse.java`, e o OpenAPI gerado.
- **Observabilidade:** nada novo.
- **Prova:** cada um dos cinco lugares de 3.3 com atividade comum e guiada; a guiada fora das interfaces embutidas; `activity-without-binding`; a simulação com a operação.

#### I3. A operação na chamada

- **Arquivos:** RW: `adapters/in/engine/ActivityCall.java`, `RunActivityCalls.java`, `InterpreterWorkflow.java`, `ActivityCatalog.java`.
- **Observabilidade:** os fatos da atividade e o incidente, sem linha nova.
- **Prova:** o JSON de `http.request.v1` e o de `email.send.v1` iguais aos de antes; workflow com sucesso, com erro declarado indo à borda, com erro não declarado abrindo `activity-failed` e com resposta fora do contrato abrindo `uncertain-effect`, sem passar pela borda.

#### I4. Conector HTTP da operação

- **Arquivos:** AW: `internal/httpcall/operation.go`, `operation_request.go`, `operation_response.go` (novos, com testes), `internal/core/request.go`, `internal/core/runner.go`, `internal/catalog/catalog.go`, `cmd/activity-worker/engine.go`, `activities.go` e `runtime.go`. A cópia do catálogo no worker vem do alvo `sync-go` de `packages/contracts`, e não é editada.
- **Observabilidade:** `operationRef` em `safeKeys`; `operation_error` na linha; a duração e a falha por conector vêm de `measured`. Teste vizinho: `connector_metrics_test.go`.
- **Prova:** tabela de casos para caminho com `/`, `..`, espaço e acento; número grande; opcional ausente; corpo e formulário; cabeçalho reservado; o cabeçalho da conexão prevalecendo; 409 declarado e não declarado; 503 declarado; resposta acima do limite, não JSON e sem campo obrigatório, com o efeito marcado como enviado; `GET` repetido depois de falha incerta; destino bloqueado; destino com caminho base. Revisão de segurança antes do PR.

#### I5. Porta, leitor de OpenAPI 3 e rota

- **Arquivos:** PC: `domain/port/out/ServiceContracts.java`, `domain/model/ContractFile.java`, `ContractIndex.java`, `ContractProposal.java`, `InvalidContract.java`, `application/service/ReadContract.java` (novos). PA: `out/contract/DetectedContracts.java`, `OpenApiContracts.java`, `in/rest/ContractReadingsResource.java` e as respostas (novos). No projeto `process`: `config/UseCases.java`, `serverless.yml`, `openapi/openapi.yaml` e `application.properties`, este só se a leitura isolada pedir. BFF: `process_routes.go` e o teste.
- **Primeiro passo:** medir a leitura pelo construtor `SmallRyeOpenAPI` e ver se a árvore de `toJSON()` serve ao conversor. Se servir, sai a segunda leitura pelo Jackson (5.3).
- **Dependência:** o `smallrye-open-api-core` e o `jackson-dataformat-yaml` já estão no classpath de compilação pelo Quarkus; declará-los em `build.gradle` não muda a versão, e as duas travas são conferidas.
- **Observabilidade:** a linha `INFO` e o teste da marca que não aparece em log.
- **Prova:** o OpenAPI do próprio `process` como arquivo real; um 3.0.3 com `nullable`; um 3.1; YAML e JSON; referência local em parâmetro, corpo e resposta; referência externa; Swagger 2 e WSDL recusados com o código; arquivo no limite; a rota na matriz de permissões (`PermissionMatrixTest`).

#### I6. Tela de importação, contrato na aba e reimportação

- **Arquivos:** FE: `definitions/contract-import/` (diálogo, passos, prévia e o `hook`, novos), `definitions/contract-card.tsx` (novo), `definitions/interfaces-tab.tsx`, `operation-card.tsx`, `model/service-contracts.ts`, `draft-contracts.ts`, `contract-edits.ts`, `contract-refresh.ts` (novos), `model/draft-interfaces.ts`, `draft.ts`, `interfaces.ts`. `src/shared/api/`: contrato e leitor da rota nova, `process-api.ts`, o falso e `process-errors.ts`.
- **Cuidado:** `draft-interfaces.ts` só leva os membros que conhece. Sem a leitura de `implementationRef` e das listas novas, abrir e salvar um rascunho apagaria o vínculo. É o primeiro teste da fatia, e ele entra antes de qualquer versão com vínculo existir.
- **Já inclui o exemplo de JSON:** a escolha no passo 1, o nome da mensagem no 3 e o quadro do envelope para copiar. A I8 só acrescenta o leitor no servidor.
- **Observabilidade:** o texto de cada código novo.
- **Prova:** teste por estado de cada passo; uma edição só para aplicar e uma só para desfazer; ids mantidos na reimportação; troca da conexão do `EndPoint` refletida nos blocos.

#### I7. Bloco guiado pela operação

- **Arquivos:** FE: `model/operation-activity.ts` (novo), `properties/activity-fields.tsx`, `activity-switch.ts`, `activity-problems.ts`, `viewer/step-operations.ts`. `src/shared/api/`: `activity-type-contract.ts` e o leitor dele, com o membro `contract`.
- **Observabilidade:** nada novo.
- **Prova:** escolher a operação preenche atividade, conexão e campos; trocar de operação limpa os campos que não existem mais; a atividade guiada fora da lista sem operação; os campos da resposta oferecidos ao bloco seguinte.

#### I8. Leitor do exemplo de JSON

- **Arquivos:** PA: `out/contract/JsonExampleContracts.java`, `JsonExampleSchema.java`.
- **Observabilidade:** a mesma linha, com o formato.
- **Prova:** exemplo plano; lista de linhas simples; lista de objetos com campos diferentes; exemplo com objeto e o motivo; raiz que não é objeto.

#### I9. Leitor da coleção do Postman

- **Arquivos:** PA: `out/contract/PostmanContracts.java`, reusando `JsonExampleSchema`.
- **Observabilidade:** a mesma linha, com o formato.
- **Prova:** v2.0 e v2.1; pastas; endereço em texto e em partes; variável no servidor e no caminho; formulário; coleção com autenticação e variável secreta, com a marca ausente da resposta e do log.

#### I10. Objeto e lista na operação

- **Arquivos:** I10a: PG `ActivityShape.java`, `OperationCall.java`; PC `ServiceContractRules.java`; RW `ActivityCall.java`. I10b: AW `internal/httpcall/operation_*.go` e `internal/soapcall/`. I10c: FE `properties/activity-inputs-editor.tsx`.
- **O que precisa existir antes, e hoje não tem dono:** valor com objeto e lista na expressão (`RunExpressions`), nos dados da etapa (`RunStepData`), na conferência do resultado (`RunFieldValues`) e nos caminhos que a validação aceita (`ExpressionFinding`: hoje o caminho para no terceiro nome, PC/domain/model/ExpressionFinding.java:82-103, e a parte 14 já o muda). Quem lê os dados da etapa precisa aceitar a forma nova: `RunParts`, `MigrationVerdicts`, `RunMigrationAnalyzer`, `StepStatesView`, `EffectTranslation` e `RunRules`. Isso foi atribuído às fatias 8.7 e 8.8, mas o texto delas não fala disso ([parte 8](./08-tarefas.md), linhas 951 a 1025). A fatia 14.3 da [parte 14](./14-dados.md) mexe nos mesmos arquivos (linha 1207).
- **Observabilidade:** nada novo.
- **Prova:** pedido com itens; resposta com lista de objetos; resposta com lista na raiz; retirada dos dois códigos provisórios de 2.6.

#### I11. Conector SOAP

- **Arquivos:** CT: `activities/soap.call.v1.json`. AW: `internal/outbound/` (extração), `internal/soapcall/` (envelope, leitura, `Fault`), `cmd/activity-worker/engine.go`, `connector_metrics.go`.
- **Observabilidade:** `Connector` com `soap`; texto do `Fault` fora de tudo.
- **Prova:** envelope 1.1 e 1.2 comparado com arquivo de exemplo; texto com `<`, `&` e acento; `Fault` declarado, não declarado e com estado 500; `DOCTYPE`; aninhamento fundo; `ISO-8859-1`. O vínculo SOAP é escrito à mão no teste, e por isso a fatia não espera o leitor de WSDL.
- **Sem mudança no núcleo nem no `run-worker`:** `OperationCall` (I2) e o membro `operation` (I3) já nascem com os dois transportes; os dois projetos só são implantados de novo, por causa da entrada nova do catálogo.

#### I12. Leitor de WSDL 1.1 e I13. Leitor de Swagger 2

- **Arquivos:** I12: PA `out/contract/WsdlContracts.java` e `XsdSchema.java`. I13: PA `out/contract/SwaggerContracts.java`. As duas: `build.gradle` e as travas do `process`, se entrar biblioteca; por isso não rodam juntas.
- **Observabilidade:** a mesma linha, com o formato.
- **Prova:** WSDL com `Fault`, com tipos em outro espaço de nomes, com `import` externo e com `rpc`; entidade externa que aponta para um arquivo, com a leitura recusada; Swagger 2 com `body`, `formData` e `definitions`. Tempo e memória na Lambda, no Floci.

#### I14. E2E, serviço de teste, documentação e conferência

- **Arquivos:** E2E: `process-contract-import.spec.ts`, `process-contract-refresh.spec.ts`, `process-run-operation.spec.ts` (novos), `support/panel-api-routes.ts`, `support/process-service/contract-reading-handlers.ts`. O serviço de teste e o roteiro (8.3). `docs/`: guia de uso e o ADR.
- **ADR novo**: "Operação importada: vínculo com o transporte e atividade guiada por operação", com o número livre na junção (o último nesta árvore é o 0059). Revê o 0044 (entrada e saída deixam de ser só do catálogo) e o 0057 (o erro da operação como código da falha).

### 8.3. O serviço de teste no Floci

O destino precisa ser público ou estar na lista local, e a lista do worker em container tem só `floci:4566` (`infra/terraform/envs/local/services/services.auto.tfvars:98`). O roteiro que já existe, `smoke:activities` do `run-worker`, usa esse destino com o caminho `/_floci/health` (`apps/backend/run/worker/scripts/smoke-activities.sh:13-14`). Ele cobre a consulta com sucesso, e a I14 o estende com um contrato de uma operação só. Faltam o erro declarado, o corpo enviado e o SOAP.

Para esses, um serviço pequeno no Floci, atrás de uma API HTTP, chamado em `http://floci:4566/_aws/execute-api/<id>/$default`, o formato que a plataforma já usa para as APIs locais (AW/serverless.yml:25-28). A conexão aceita destino com porta e caminho (PC/domain/model/ConnectionSettings.java:108-137), e o conector mantém o caminho base (AW/internal/httpcall/call.go:52-64). Um receptor aberto pelo teste na máquina, como o de `apps/backend/integration/scripts/smoke-local.sh`, não está na lista. O dono do serviço está em DC-22.

O que o serviço responde:

| Rota                                   | Resposta                                                          |
| -------------------------------------- | ----------------------------------------------------------------- |
| `GET /produtos/{codigo}?warehouse-id=` | 200 com campos simples; 404 declarado                             |
| `POST /produtos/{codigo}/reservas`     | 201; 409 declarado; 503 pela metade dos pedidos, para a repetição |
| `GET /grande`                          | acima do limite                                                   |
| `POST /soap`                           | envelope 1.1: sucesso, `Fault` declarado e não declarado          |

Roteiro da conferência, pela tela: criar a conexão, importar o contrato, escolher duas operações, montar o processo com a borda de erro, publicar, executar o caminho feliz e o do 409, reimportar com um campo novo, e ver a linha, a medida e o rastro na pilha de observabilidade.

## 9. Requisitos da F8

| Requisito | O que pede                                          | O que o fecha                                                                                         | Fatia    | Prova                                                                               |
| --------- | --------------------------------------------------- | ----------------------------------------------------------------------------------------------------- | -------- | ----------------------------------------------------------------------------------- |
| 01:01-287 | A linguagem de definição de interface deve ser WSDL | A importação de WSDL 1.1 e a chamada SOAP. WSDL 2.0 fica fora, por decisão                            | I11, I12 | teste do leitor com um WSDL real; e2e da importação ao bloco; chamada SOAP no Floci |
| 03:03-141 | `Interface.implementationRef`                       | Aponta o contrato importado; lido, gravado, validado e mostrado no cartão                             | I1, I6   | ida e volta do documento; `unknown-implementation`; e2e do cartão do contrato       |
| 03:03-142 | `EndPoint`                                          | Declaração raiz, escolhida na importação e ligada à conexão; o endereço fica na conexão               | I1, I6   | ida e volta; `unknown-endpoint`; e2e que escolhe e troca a conexão do contrato      |
| 03:03-143 | `EndPoint` extensível                               | O `EndPoint` aceita `extensionElements`, como as outras declarações, e leva a conexão                 | I1       | ida e volta com `extensionElements` no `EndPoint`                                   |
| 03:03-151 | `Operation.implementationRef`                       | Aponta o vínculo; é o que a execução usa                                                              | I1, I2   | teste do workflow que executa a operação vinculada; e2e da execução                 |
| 03:03-154 | `tEndPoint`: raiz, sem conteúdo próprio, extensível | Só `id`, documentação e extensões são do BPMN; nome e conexão são da plataforma, e isso é dito no ADR | I1       | leitura de um `EndPoint` só com `id`                                                |

Herdados da F7:

| Requisito             | Falta                                          | Fatia | Prova                       |
| --------------------- | ---------------------------------------------- | ----- | --------------------------- |
| 03:03-135             | O pacote Service sem `EndPoint`                | I1    | a de 03:03-142              |
| 03:03-152 e 03:03-153 | `implementationRef` na interface e na operação | I1    | as de 03:03-141 e 03:03-151 |

O que o corte deixou de fora desta parte, e para onde vai:

| Tirado                                                                    | Destino                                                                                    |
| ------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------ |
| WSDL 2.0, AsyncAPI, GraphQL, gRPC, XML Schema como linguagem de estrutura | Fora da entrega; a milestone separada para o que foi tirado (decisão de 25/12/2026, 16:44) |
| `EndPoint` referenciado por participante                                  | Fatia 16.11 da [parte 16](./16-colaboracao.md), que já depende desta                       |
| Editar o vínculo à mão                                                    | Não pedido                                                                                 |

## 10. Decisões

Marcadas com **[mantenedor]** as que mudam escopo ou dependem dele. As demais são o caminho recomendado.

#### DC-01. Onde mora o vínculo

- **Opções:** (1) membro na `Operation`; (2) `extensionElements` da `Operation`; (3) lista própria, apontada por `implementationRef`.
- **Escolhida:** 3.
- **Por quê:** a decisão de 25/12 pede lugar próprio. (1) mistura o transporte com o contrato. (2) é aceita pelo leitor hoje, mas é conteúdo livre, sem validação. (3) usa o ponto que o BPMN reserva para isso, e a reimportação tem onde guardar a origem. Perde: uma busca a mais para resolver o vínculo.
- **Fonte:** requisitos 03:03-141 e 03:03-151; PD/InterfaceDeclarationReader.java:26-29.

#### DC-02. Quem diz a conexão na execução

- **Opções:** (1) o bloco, preenchido e conferido a partir do `EndPoint`; (2) só o `EndPoint`, e o bloco fica sem conexão.
- **Escolhida:** 1.
- **Por quê:** (2) tem um lugar só, mas muda o índice de uso das conexões, a leitura na execução, a obrigatoriedade no catálogo de nós e a versão dele, e cria dois jeitos de achar a conexão. (1) não muda nada disso e deixa um bloco usar outra conexão do mesmo serviço. Perde: a conexão fica escrita em dois lugares; o aviso `operation-connection-mismatch` cobre a diferença.
- **Fonte:** PG/ActivityRules.java:45-74; PC/domain/model/VersionConnections.java:32; RW/adapters/in/engine/RunActivityCalls.java:181-185; PG/NodeTypes.java:184, 200.

#### DC-03. Como a operação é executada

- **Opções:** (1) montar os textos por expressão; (2) estender `http.request`; (3) atividade nova, guiada pela operação.
- **Escolhida:** 3. Comparação em 3.1.
- **Fonte:** `CT/activities/http.request.v1.json`; PG/RunExpressions.java:149-158; PG/RunStepData.java:23.

#### DC-04. Uma atividade ou uma por transporte

- **Opções:** (1) uma, que decide pelo vínculo; (2) `http.operation` e `soap.call`.
- **Escolhida:** 2.
- **Por quê:** o núcleo do worker liga uma versão do catálogo a um conector, e a medida, o prazo e os códigos de falha são por atividade. A issue pede `soap.call`. Perde: o painel escolhe a atividade pelo transporte, o que já é automático.
- **Fonte:** AW/cmd/activity-worker/engine.go:85-93; critérios da #186.

#### DC-05. Como o vínculo chega ao conector

- **Opções:** (1) compilado da versão e levado na chamada; (2) o worker lê a versão no `process`.
- **Escolhida:** 1.
- **Por quê:** o `run-worker` já tem o documento. (2) acrescenta uma chamada de rede, uma permissão de máquina e uma falha nova por atividade. Perde: a chamada fica maior, com alguns KB por tentativa no histórico do Temporal.
- **Fonte:** RW/adapters/in/engine/RunActivityCalls.java:73, 224-236.

#### DC-06. Que resposta é erro da operação

- **Opções:** (1) todo estado declarado; (2) só 4xx declarado, menos 408 e 429; (3) nenhum, com `http_client_error` para todos.
- **Escolhida:** 2.
- **Por quê:** 408, 429 e 5xx dizem respeito ao momento, e não ao negócio. Hoje o 429 é repetido e o 5xx é incerto: levar o 5xx a uma borda como erro definitivo esconderia um efeito que talvez tenha acontecido. O 408 segue como `http_client_error`, que é o de hoje.
- **Fonte:** AW/internal/httpcall/outcome.go:76-87.

#### DC-07. O que o erro leva ao processo

- **Opções:** (1) código e mensagem da plataforma, como hoje; (2) também os campos do corpo do erro, quando declarados.
- **Escolhida:** 1.
- **Por quê:** a borda precisa do código para escolher o caminho. (2) põe texto do terceiro no incidente e no erro, e muda `Incident.Detail` e `errorValues`. Perde: o processo não lê, por exemplo, o saldo restante devolvido num 409. A estrutura do erro importado fica declarada, com o aviso `structure-not-carried`.
- **Fonte:** RW/adapters/in/engine/ActivityFailures.java:96-103.

#### DC-08. Repetição de `GET` e `HEAD`

- **Opções:** (1) como hoje, só com cabeçalho de idempotência; (2) repetir leitura sem o cabeçalho.
- **Escolhida:** 2.
- **Por quê:** consulta não tem efeito, e sem isso uma falha de rede numa leitura abre incidente. Perde: um serviço que grava em `GET` seria chamado de novo.
- **Fonte:** AW/internal/core/runner.go:137.

#### DC-09. Onde fica a rota

- **Opções:** (1) no workspace, como a do conversor de JSON Schema; (2) no processo, como a de validação.
- **Escolhida:** 2.
- **Por quê:** a issue pede o processo na linha de log. (1) serviria a uma importação sem processo aberto, que não existe na tela.
- **Fonte:** critério de observabilidade da F8; `apps/backend/process/openapi/openapi.yaml:3161`.

#### DC-10. Quem junta a proposta ao rascunho

- **Opções:** (1) o painel; (2) o `process`, recebendo o rascunho e devolvendo-o alterado.
- **Escolhida:** 1.
- **Por quê:** o rascunho aberto tem edições não salvas, e é o painel que dá ids e desfaz. A tela de estrutura da parte 14 já trabalha assim. O servidor valida tudo de novo ao salvar. Perde: a regra da reimportação fica no painel, com teste lá.
- **Fonte:** `FE/model/interface-edits.ts` (#185); tela de estrutura (parte 14).

#### DC-11. Limites do arquivo

- **Opções:** (1) os 512.000 caracteres do conversor; (2) 2 MiB; (3) os 5 MiB do BFF.
- **Escolhida:** 2, com medida na I5.
- **Por quê:** (1) barra contrato comum em YAML. (3) não cabe: o arquivo vai dentro de um JSON, que o aumenta. Não há medida do custo na Lambda de 256 MB.
- **Fonte:** `process_routes.go:45, 50`; `apps/backend/process/serverless.yml:63-64`.

#### DC-12. Reimportação sobre estrutura editada à mão

- **Opções:** (1) o arquivo vale, na operação marcada; (2) a edição à mão vale; (3) juntar campo a campo.
- **Escolhida:** 1.
- **Por quê:** a pessoa marca cada operação e vê a diferença antes. (3) pede uma tela de conflito que ninguém pediu. Perde: o título de campo ajustado à mão volta ao do arquivo.
- **Fonte:** seção 5.6.

#### DC-13. Webhook com objeto no exemplo **[mantenedor]**

- **Situação:** o exemplo de um webhook real costuma ter objeto. A entrada externa recusa objeto em `values`, e a mensagem recebida com objeto não publica. E o remetente precisa mandar o envelope da plataforma, o que um sistema de terceiros não faz sem intermediário.
- **Opções:** (1) entregar a I8 com exemplo plano, lista de linhas e o envelope para copiar, e dizer o motivo no resto; (2) aceitar objeto na entrada externa, quando a execução o levar (8.7); (3) uma entrada que recebe o corpo do próprio remetente e o traduz pela estrutura importada.
- **Recomendada:** 1 agora e 2 junto da I10. A 3 é recurso novo do `integration` (rota, segurança e tela) e fica fora da #186, a menos que o mantenedor a inclua.
- **Fonte:** IC/domain/model/InboundPayload.java:40-41, 206-227; decisão de 25/12, 17:44.

#### DC-14. Autenticação que a conexão não cobre **[mantenedor]**

- **Situação:** a conexão leva um cabeçalho com valor secreto. Isso cobre chave no cabeçalho, `Bearer` fixo e `Basic`. Não cobre chave na consulta ou em `cookie`, OAuth 2 com credencial de cliente (o token vence), certificado de cliente e WS-Security.
- **Opções:** (1) importar assim mesmo, com aviso; (2) recusar a operação; (3) acrescentar OAuth 2 com credencial de cliente à conexão.
- **Recomendada:** 1. A 3 é a que mais falta faria num serviço interno, mas é recurso da conexão (formulário, segredo, renovação do token) e não da importação.
- **Fonte:** PC/domain/model/ConnectionSettings.java:27-29; AW/internal/httpcall/connector.go:104-112.

#### DC-15. Biblioteca do Swagger 2 **[mantenedor]**

**Respondida pelo mantenedor em 27/12/2026, às 11:52: opção 1, só com as partes necessárias** ([relatório de decisões](../13-relatorio-de-decisoes.md)). Versões e dependências lidas no Maven Central em 25/12/2026.

| Opção                                                                      | Ganha                                             | Perde                                                                                                                                                                                             | O que muda na I13                                                  |
| -------------------------------------------------------------------------- | ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| (1) `io.swagger.parser.v3:swagger-parser-v2-converter` 2.1.49 (17/11/2026) | Converte Swagger 2.0 para o modelo 3.0; mantida   | Traz o leitor antigo e o novo do Swagger, os modelos dos dois, `guava`, `commons-lang3`, `commons-io` e `jakarta.xml.bind-api`. Sabe buscar referência na rede: precisa ficar desligado e provado | O adaptador converte e entrega ao de OpenAPI pelo texto convertido |
| (2) `io.swagger:swagger-parser` 1.0.77 (17/11/2026)                        | Só o leitor do 2.0                                | Modelo próprio: o adaptador repete o trabalho do de OpenAPI; a mesma busca na rede a desligar                                                                                                     | Adaptador inteiro                                                  |
| (3) Conversão própria para OpenAPI 3, sobre o Jackson                      | Sem dependência; o resto é o adaptador de OpenAPI | Reescreve o que uma biblioteca faz. O recorte usado é pequeno (`definitions`, `body`, `formData`, `produces`, `consumes`, `$ref`)                                                                 | Um conversor de árvore, com testes                                 |
| (4) Não ler o 2.0 e pedir a exportação em OpenAPI 3                        | Nada a manter                                     | A decisão de 25/12 inclui o formato                                                                                                                                                               | A I13 sai                                                          |

Compilação nativa das bibliotecas: não conferida.

#### DC-16. Biblioteca do WSDL 1.1 **[mantenedor]**

**Respondida pelo mantenedor em 27/12/2026, às 10:03: a recomendada, opção 1** ([relatório de decisões](../13-relatorio-de-decisoes.md)).

| Opção                                                                    | Ganha                                                                                                                  | Perde                                                             | O que muda na I12                                                |
| ------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------- | ---------------------------------------------------------------- |
| (1) `wsdl4j` 1.6.3 com `xmlschema-core` 2.3.3 (recomendada no relatório) | Dois modelos prontos, usados pelo Apache CXF; 187 KB e 193 KB; sem outras dependências de execução no `xmlschema-core` | WSDL4J parada desde 2017 e com licença CPL                        | O adaptador percorre os dois modelos                             |
| (2) Quarkus CXF 3.40.3                                                   | Integrada ao Quarkus                                                                                                   | Um motor SOAP inteiro para ler um arquivo                         | O mesmo da 1, com mais peso                                      |
| (3) Leitor próprio sobre o XML do JDK                                    | Sem dependência; controle total sobre entidade externa                                                                 | Reescreve a resolução de nomes, tipos e referências do XML Schema | O adaptador e um modelo próprio de tipos: soma cerca de 3 pontos |
| (4) `easywsdl-wsdl` 2.9.0 (12/02/2026)                                   | Publicada em 2026; BSD                                                                                                 | 521 KB e o JAXB inteiro na execução                               | O adaptador percorre um modelo só                                |

O resto da parte não depende da resposta: o vínculo SOAP, o conector e a tela não veem a biblioteca.

#### DC-17. Estilos do SOAP

- **Opções:** (1) só `document/literal`; (2) também `rpc/literal`; (3) também `encoded`.
- **Escolhida:** 1.
- **Por quê:** o corpo é o elemento do esquema, sem regra a mais. (2) e (3) pedem envelope montado de outro jeito. As operações desses estilos aparecem na lista com o motivo. Perde: serviço antigo em `rpc` não entra; se o mantenedor tiver um, (2) cabe na I11 com mais um ponto.
- **Fonte:** não há serviço real citado na issue.

#### DC-18. Estimativa **[mantenedor]**

- **Situação:** a issue tem 32 pontos: 13 da F8 original e 19 dos formatos que entraram em 25/12. A conta por fatia dá 47.
- **De onde vem a diferença:** a execução guiada por operação (I2, I3, I4 e I7, 12 pontos) e objeto e lista (I10, 3) não estavam em nenhuma das duas contas.
- **Opções:** (1) atualizar a estimativa da #186; (2) manter 32 e tirar formato.
- **Recomendada:** 1. Sem a execução, importar um contrato não daria uma chamada que a tarefa use, que é o critério decidido. Se algo tiver de sair, os que menos fazem falta são Postman (2) e Swagger 2 (2).

#### DC-19. Resposta grande

- **Opções:** (1) cortar em 64 KiB, como `http.request`; (2) falhar acima do limite; (3) guardar o corpo como arquivo.
- **Escolhida:** 2.
- **Por quê:** a saída é estruturada, e um pedaço dela não se lê. (3) é útil, e não foi pedida. Só os campos declarados contam no limite de 64 KiB, então o corpo pode ter até 1 MiB.
- **Fonte:** AW/internal/httpcall/connector.go:35, 165-170.

#### DC-20. Leitor do OpenAPI

- **Opções:** (1) `OpenApiParser`; (2) o construtor `SmallRyeOpenAPI`; (3) só o Jackson.
- **Escolhida:** 2, com o Jackson para os esquemas.
- **Por quê:** a documentação marca `OpenApiParser` como obsoleto. O construtor permite desligar o leitor de modelo, os arquivos padrão, a varredura e o filtro, e receber uma configuração própria, o que isola a leitura da do serviço. (3) reescreve o modelo do OpenAPI. O relatório não diz qual das duas classes foi medida; a I5 começa repetindo a medida com a 2.
- **Fonte:** documentação do `smallrye-open-api`; [relatório de decisões](../13-relatorio-de-decisoes.md).

#### DC-21. Atividade guiada sem mudar a semântica

- **Opções:** (1) número novo de semântica; (2) nenhum.
- **Escolhida:** 2.
- **Por quê:** a semântica separa versões que têm o mesmo desenho e executam diferente (PG/Semantics.java). Aqui o desenho é outro: só documento com o vínculo usa a atividade. A I10 segue o número que as fatias 8.7 e 8.8 definirem.

#### DC-22. De quem é o serviço de teste

- **Opções:** (1) só os endereços do próprio Floci; (2) um projeto Serverless pequeno, com implantação só no stage `local`; (3) uma Lambda criada e removida por comandos no roteiro.
- **Escolhida:** 1 para a consulta, que já funciona, e 2 para o resto.
- **Por quê:** (1) não devolve erro declarado nem SOAP. (3) cria recurso sem dono, contra o [ADR 0004](../../../docs/adr/0004-serverless-e-terraform.md): a Lambda que morre com o serviço é do Serverless. Perde: um projeto a mais no repositório, só para a conferência.
- **Fonte:** `apps/backend/run/worker/scripts/smoke-activities.sh:13-14`; ADR 0004.

#### DC-23. Critérios de log da issue que mudam **[mantenedor]**

- **Situação:** a issue pede uma linha `INFO` da importação aceita e um `WARN` do documento externo que falhou ou foi barrado.
- **O que muda:** (1) sai o `WARN`: a decisão de 25/12 proíbe buscar, então nada falha; a quantidade de referências externas vai na linha `INFO`, e cada uma aparece na tela. (2) A linha diz "contrato lido", na chamada que converte as escolhidas. O servidor não sabe se a pessoa aplicou a prévia; o que chega a ele depois é o rascunho salvo.
- **Opções para (2):** (a) aceitar "contrato lido"; (b) o painel avisar o servidor quando aplica; (c) comparar os contratos do rascunho salvo com os do anterior e escrever a linha ali.
- **Recomendada:** (a). (b) é uma chamada só para log. (c) é a mais fiel, e põe em toda gravação de rascunho uma comparação que só interessa às poucas com contrato.
- **Fonte:** critérios de observabilidade da F8, na [parte 1](./01-mensagens-sinais-erros.md).

#### DC-24. Resposta SOAP em `ISO-8859-1`

- **Opções:** (1) `golang.org/x/text`, hoje dependência indireta (AW/go.mod:67); (2) conversor próprio; (3) recusar.
- **Escolhida:** 2.
- **Por quê:** nessa codificação cada byte é o próprio código do caractere, e a conversão é um laço. (1) passa uma dependência a direta para isso. (3) recusa serviço antigo comum. Se aparecer outra codificação, a escolha passa a ser a 1.
- **Fonte:** documentação de `encoding/xml` (`CharsetReader`).

## 11. O que vai ao mantenedor

1. DC-16: a biblioteca do WSDL (respondida em 27/12/2026).
2. DC-15: a biblioteca do Swagger 2 (respondida em 27/12/2026).
3. DC-13: webhook com objeto no exemplo e o corpo do próprio remetente.
4. DC-14: autenticação que a conexão não cobre.
5. DC-18: a estimativa, de 32 para 47.
6. DC-23: os dois critérios de log da issue que mudam.
7. Quem faz objeto e lista na execução. A decisão de 25/12 (17:01) os atribuiu às fatias 8.7 e 8.8, o texto delas não fala disso, e a 14.3 mexe nos mesmos arquivos: falta dizer de quem é. Sem isso, a I10 não começa, e operação com objeto ou lista obrigatórios é importada mas não executa. Contrato real quase sempre tem alguma.

Nenhuma delas impede I1 a I9, I11 e a parte de HTTP da I14.

## 12. O que não foi conferido

- Compilação nativa do `process` com qualquer uma das bibliotecas.
- Tempo e memória da leitura de um arquivo de 2 MiB na Lambda do `process`.
- O limite de referências internas do leitor de YAML na versão do projeto.
- Se `smallrye-open-api-core` resolve sozinho a referência local de parâmetro, corpo e resposta, ou se o adaptador a segue.
- Se o replay do Temporal olha o argumento da atividade.
- Se o quadro de integrações do Grafana mostra um valor novo de `Connector` sem edição.
- Que linguagem de Lambda o serviço de teste pode usar no Floci sem baixar imagem, e se o endereço da API dele responde de dentro da rede do Floci (o do próprio Floci responde: é o do `smoke:activities`).
- Se `SmallRyeOpenAPI.toJSON()` devolve uma árvore que sirva ao conversor.
- O esquema oficial da coleção do Postman: a página recusou a leitura (403). Os campos usados vêm da documentação da biblioteca de coleções do próprio Postman.
- Os números de linha das branches da #185 e da parte 14 depois da junção.
