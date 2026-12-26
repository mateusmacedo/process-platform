# Retorno: importação de contratos, núcleo (I1 e I2 da #186)

Situação: FINAL

Base: `b43484d40`. Nada foi compilado nem executado: quem orquestra formata, compila e valida.

Siglas, as mesmas do desenho (`plans/backend/13-partes/01b-importacao-de-contratos.md`, seção 1.1): PG, PD, PC, PA, CT, RW, AW.

## 1. O que já existia

Conferido no código da base. `implementationRef`, `EndPoint` e `serviceContracts` não aparecem em nenhum arquivo Java de `packages/` nem de `apps/backend/` antes desta entrega, fora o exemplo de membro desconhecido em `GraphDocumentInterfaceTest.java:146`.

| Requisito             | O que pede                                    | Antes   | Onde                                                                                                                            |
| --------------------- | --------------------------------------------- | ------- | ------------------------------------------------------------------------------------------------------------------------------- |
| 03:03-141             | `Interface.implementationRef`                 | ausente | `PG/InterfaceDeclaration.java` não tem o campo; `PD/InterfaceDeclarationReader.java:26-27` (`INTERFACE_MEMBERS`) o recusa       |
| 03:03-142             | `EndPoint`                                    | ausente | `PG/Declarations.java` não tem a lista; `PD/DeclarationReader.java:56-59` (`MEMBERS`) recusa `endPoints`                        |
| 03:03-143             | `EndPoint` extensível                         | ausente | não havia `EndPoint`; a base das extensões existe em `PG/BaseElement.java` e `PD/DeclarationReader.java` (`extensions`)         |
| 03:03-151             | `Operation.implementationRef`                 | ausente | `PG/OperationDeclaration.java:18-22` não tem o campo; `PD/InterfaceDeclarationReader.java:28-29` (`OPERATION_MEMBERS`) o recusa |
| 03:03-154             | `tEndPoint`: raiz, sem conteúdo próprio       | ausente | como 03:03-142                                                                                                                  |
| 03:03-135             | O pacote Service                              | parcial | Interface e Operation existem (`PG/InterfaceDeclaration.java`, `PG/OperationDeclaration.java`); faltava o `EndPoint`            |
| 03:03-152 e 03:03-153 | Os membros de `tInterface` e `tOperation`     | parcial | todos os membros do XSD, menos `implementationRef`: `PD/InterfaceDeclarationReader.java:26-29`                                  |
| 01:01-287             | WSDL como linguagem de definição de interface | ausente | fatias I11 e I12; o vínculo SOAP do documento entra aqui para o modelo não mudar de forma depois                                |

## Andamento

- Item 1 (tabela): pronto.
- Item 2 (I1, modelo): escrito. PG `EndPointDeclaration`, `ServiceContract`, `ServiceBinding`, `HttpBinding`, `SoapBinding`; PD `ServiceContractReader`, `ServiceContractWriter`, `HttpBindingJson`, `SoapBindingJson`; PC `CanonicalContracts`, `CanonicalInterfaces`, `RevisionDiff`; testes `ServiceContractTest`, `GraphDocumentContractTest`, `ContractHashTest`, `RevisionDiffTest`.
- Item 3 (I1, validação): escrito. PC `ServiceContractRules` (referências e ponto de acesso) e `ServiceBindingRules` (campos do vínculo), `VersionConnections.withEndPoints` na leitura de `PublishVersion` e `ValidateProcess`; testes `ServiceContractRulesTest` (um por código) e `ConnectionUsageTest`.
- Item 4 (I2, catálogo): escrito. CT `activity-type.schema.json` (`contract`) e `http.operation.v1.json`.
- Item 5 (I2, forma da atividade): escrito. PG `ActivityInForce`, `OperationCall`, `OperationCallCompiler`, `RunStep.call`; PC `GuidedActivityRules`, `DataRules`, `OperationRules`, `EmbeddedInterface`, `ActivityType.guidedByOperation`; PA `ClasspathActivityCatalog`, `ActivityShapes`, `ActivityTypesResponse`; OpenAPI. Testes `ActivityInForceTest`, `OperationCallTest`, `ActivityRulesTest`, `ActivityBlocksTest`, `GuidedActivityRulesTest`, `SimulationTest`, `EmbeddedInterfaceTest`, `ClasspathActivityCatalogTest`, `ActivityTypesResourceTest`.
- Item 6 (conformidade): escrito. Três casos novos em `OperationCases` (07:07-231, 07:07-232 e 08:08-193), provados no interpretador puro.

## 2. Fora da minha camada: o que precisa mudar junto

Itens que quebram ou ficam errados quando a terceira entrada do catálogo e o membro `contract` entrarem. Nenhum foi alterado por mim.

- `packages/contracts/src/activity-check.spec.ts`, bloco "catálogo do projeto": espera 2 entradas e a lista de 3 arquivos. Passam a 3 entradas e 4 arquivos.
- `packages/contracts/README.md`, seção "Catálogo de atividades": a tabela das entradas (texto pronto adiante).
- `RW/adapters/in/engine/ActivityCatalog.java:149-159`: monta o `ActivityType` pelo construtor de 6 e não lê `contract` (nem `failureCodes`). Sem ler `contract`, o `run-worker` trataria `http.operation.v1` como atividade comum de saída vazia.
- `AW/internal/core/runner.go:32`: o worker recusa subir com versão do catálogo sem conector. I2, I3 e I4 vão no mesmo pacote.
- `apps/frontend/backoffice-e2e/src/support/process-service/activity-catalog.ts`: o catálogo simulado do e2e. A resposta é conferida contra o OpenAPI do `process`, em que `contract` é um membro novo que aceita nulo.
- `RW` `ActivityCatalogTest.java:29`: espera só `http.request.v1` e `email.send.v1`.
- `AW/internal/catalog/catalog.go:125`: lê com `json.Unmarshal`, sem recusar membro desconhecido; o membro `contract` não o quebra, mas ele também não o conhece.
- Painel: `apps/frontend/backoffice/src/shared/api/activity-type-contract.ts` e `activity-type-contract-readers.ts` não leem `contract`. Enquanto não lerem, `http.operation` aparece como atividade sem campos.
- READMEs que citam as entradas do catálogo: `apps/backend/activity-worker/README.md` e `apps/backend/run/README.md`.
- `switch` fora da camada que precise de caso novo: nenhum. `ItemField`, `NodeKind` e `RunEvent` não mudaram. Os tipos selados novos (`ServiceBinding.Transport` e `OperationCall.Transport`) ainda não têm leitor fora da camada; quem os ler escreve o `switch` completo.
- Construtores mantidos: `RunStep` de 19 campos, `ActivityType` do grafo de 7 e de 6 (o do `run-worker`), `ActivityType` do `process` de 14 e de 13, e os anteriores de `Declarations`, `InterfaceDeclaration` e `OperationDeclaration`. `ActivityBlocks.activityResult` mudou de assinatura (entrou `Declarations`): só `RunCompiler.java:444` e `OfferedStep.java:236` a chamam em produção, os dois na própria lib.

**Ordem de entrada na `main`**: a entrada `http.operation.v1` não pode chegar antes do conector (I4) nem da leitura no `run-worker` (I3). Sem o conector, o `activity-worker` não sobe.

### Texto pronto para `packages/contracts/README.md`

Linha da tabela, depois de `http.request.v1`:

```md
| [`http.operation.v1`](./activities/http.operation.v1.json) | `request` | `http` | Chama a operação de um contrato importado; os campos e os erros são os da operação escolhida no bloco (`contract`: `operation`) |
```

Frase no fim do parágrafo do meta-esquema:

```md
O membro opcional `contract`, com o valor `operation`, marca a atividade guiada por operação: ela não tem campos próprios (`properties` vazio), porque a entrada, a saída e os erros vêm da operação de contrato importado que o bloco escolheu.
```

## 3. Decisões

| #   | Questão                                               | Opções                                                          | Escolhida                                                                     | Por quê e fonte                                                                                                                                                                                                                                 |
| --- | ----------------------------------------------------- | --------------------------------------------------------------- | ----------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| N1  | Nome da classe que dá os campos da atividade no bloco | `ActivityShape`, do desenho; outro nome                         | `ActivityInForce`                                                             | Já existe `ActivityShapes` em `PA/out/persistence/ActivityShapes.java`, com outro papel. "In force" é o termo que `OperationRefs.inForce` já usa                                                                                                |
| N2  | Como marcar a atividade guiada                        | texto `contract` em todas as camadas; booleano no modelo        | `guidedByOperation` no grafo e no `process`; `contract` no catálogo e na API  | O modelo só pergunta sim ou não; o texto fica na fronteira                                                                                                                                                                                      |
| N3  | Valor desconhecido em `contract`                      | tratar como ausente; recusar                                    | recusa na partida do `process` (`ActivityShapes.isGuidedByOperation`)         | Tratado como ausente, a atividade perderia os campos em silêncio                                                                                                                                                                                |
| N4  | Atividade guiada sem operação do processo             | devolver a do catálogo, sem campos; devolver vazio              | vazio (`PG/ActivityInForce.java:30-37`)                                       | Com a do catálogo, cada expressão já escrita viraria `activity-input-unknown`, em cascata do mesmo problema                                                                                                                                     |
| N5  | Operação escolhida que não existe                     | `unknown-operation` e `activity-without-binding`; só o primeiro | só `unknown-operation`                                                        | É a mesma causa. Padrão de `ServiceContractRules` com o contrato desconhecido                                                                                                                                                                   |
| N6  | Onde pôr os três códigos do bloco                     | em `ActivityProblem`, na lib; no `process`                      | `PC/domain/model/GuidedActivityRules.java`                                    | O pedido manda o mínimo de linhas em `ActivityRules`, e os avisos precisam de `ValidationIssue`                                                                                                                                                 |
| N7  | `OperationCall` com tipos próprios ou os do vínculo   | copiar; reusar `HttpBinding.InputField`, `SoapBinding.Message`  | reusar, com a falha própria (código no lugar da referência)                   | Só a falha muda de forma entre o documento e a chamada                                                                                                                                                                                          |
| N8  | O que a chamada leva                                  | todos os campos da operação; só os simples                      | só os simples, e os lugares só deles                                          | Seção 2.6 do desenho: objeto e lista esperam a I10, e até lá a validação avisa (`binding-structure-not-carried`) ou recusa (`operation-structure-required`)                                                                                     |
| N9  | `activityResult` sem `Declarations`                   | manter a assinatura antiga como atalho; trocar                  | trocar                                                                        | O atalho daria resultado vazio à guiada, sem erro                                                                                                                                                                                               |
| N10 | `connectionUses`                                      | ler por `ActivityInForce`; manter o catálogo                    | manter o catálogo (`PG/ActivityRules.java`)                                   | Só usa `connectionType`, igual nos dois, e percorre canvas internos, que não trazem as declarações                                                                                                                                              |
| N11 | Conexão do ponto de acesso no índice de uso           | contar; não contar                                              | não contar                                                                    | DC-02 do desenho: vale a do bloco. A validação lê a do ponto de acesso (`VersionConnections.withEndPoints`), e o índice não                                                                                                                     |
| N12 | `EndPoint` incompleto                                 | exigir nome e conexão; só o id                                  | só o `id`                                                                     | 03:03-154: o `tEndPoint` não tem conteúdo próprio. A falta da conexão é aviso                                                                                                                                                                   |
| N13 | Extensão no contrato e no vínculo                     | aceitar `documentation` e `extensionElements`; recusar          | recusar nos dois; o `EndPoint` aceita (03:03-143)                             | A extensão é livre, e nela caberia um segredo ou um exemplo do arquivo importado                                                                                                                                                                |
| N14 | Métodos HTTP aceitos                                  | todos; sem `OPTIONS` e `TRACE`                                  | GET, HEAD, POST, PUT, PATCH e DELETE                                          | Os outros dois não são operação de negócio. O leitor precisa deixá-los de fora                                                                                                                                                                  |
| N15 | Estado de falha fora de 4xx, ou 408 e 429             | código de validação novo; recusar na leitura                    | recusar na leitura (`PG/HttpBinding.java:112`, `isDeclarable`)                | DC-06: esses estados são da retentativa, e não do processo                                                                                                                                                                                      |
| N16 | A quem o problema do vínculo pertence                 | ao vínculo; à operação que o usa                                | à operação, um por código, com os campos listados                             | A pessoa vê a operação na tela; o campo existe na mensagem, que é da operação. Vínculo que nenhuma operação usa não é conferido                                                                                                                 |
| N17 | Onde chamar `ServiceContractRules`                    | em `DeclarationRules`; em `GraphValidator.validate`             | `GraphValidator` (linha 82)                                                   | As regras do ponto de acesso precisam das conexões do workspace                                                                                                                                                                                 |
| N18 | `operation-structure-required` e a saída              | entrada e saída; só a entrada                                   | só a entrada                                                                  | A saída que não é levada só falta para quem a lê, e já há o aviso `binding-structure-not-carried`                                                                                                                                               |
| N19 | `failureCodes` de `http.operation.v1`                 | podar já; copiar os 20 de `http.request.v1` e somar 3           | copiar e somar `response_invalid`, `response_too_large` e `operation_invalid` | O desenho (seção 3.2, linha 241) pede os de `http.request.v1` "sem os que não se aplicam", e não diz quais. Quem sabe é a I4, que escreve o conector; a poda fica com ela, **antes de a entrada chegar à `main`**, porque depois ela é imutável |
| N20 | Guiada nas operações embutidas                        | manter; tirar                                                   | tirar (`PC/domain/model/EmbeddedInterface.java:57`)                           | Ela chama uma operação e não é uma                                                                                                                                                                                                              |
| N21 | `soap.call.v1`                                        | criar já; deixar                                                | não criar                                                                     | O pedido a deixa de fora. O modelo e a chamada já nascem com o SOAP                                                                                                                                                                             |
| N22 | Exemplos do membro `contract`                         | em `packages/contracts/examples`; no próprio meta-esquema       | `examples` no meta-esquema                                                    | A pasta de exemplos está fora da minha lista                                                                                                                                                                                                    |
| N23 | Bloco sem escolha na leitura da versão (`operations`) | tratar a guiada à parte; deixar                                 | deixar                                                                        | O bloco aparece com `http.operation.v1` na interface do catálogo só no rascunho: `activity-without-binding` impede publicar                                                                                                                     |

## 4. Códigos de validação e os testes

Os da I1 estão em `ServiceContractRulesTest`; os da I2, em `GuidedActivityRulesTest`. A chave é `código:id`.

| Código                          | Gravidade | Sobre                       | Teste                                                                                                                                                                                             |
| ------------------------------- | --------- | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `unknown-implementation`        | erro      | interface ou operação       | `refusesAnInterfaceOfAnUnknownContractOnce`, `refusesAnOperationOfABindingThatIsNotInItsContract`, `refusesABindingWhenTheInterfaceHasNoContract`                                                 |
| `unknown-endpoint`              | erro      | contrato                    | `requiresTheEndPointOfTheContract`                                                                                                                                                                |
| `endpoint-connection-missing`   | aviso     | ponto de acesso             | `warnsThatTheEndPointHasNoConnection`                                                                                                                                                             |
| `endpoint-connection-unknown`   | aviso     | ponto de acesso             | `warnsThatTheConnectionOfTheEndPointLeftTheWorkspace`, `theValidatorChecksTheContractsOfTheProcess` e, no caso de uso, `ConnectionUsageTest.readsTheConnectionOfAnEndPointWithoutMarkingItAsUsed` |
| `binding-field-without-place`   | erro      | operação                    | `requiresAPlaceForEachFieldOfTheTwoMessages`                                                                                                                                                      |
| `binding-unknown-field`         | erro      | operação                    | `refusesAPlaceForAFieldThatTheMessageDoesNotHave`, `refusesASoapPathThatTheMessageDoesNotHave`                                                                                                    |
| `binding-path-mismatch`         | erro      | operação                    | `requiresTheParametersOfThePathToMatchItsFields`                                                                                                                                                  |
| `binding-optional-path-field`   | erro      | operação                    | `requiresTheFieldOfThePathToBeRequired`                                                                                                                                                           |
| `binding-reserved-header`       | erro      | operação                    | `refusesAHeaderOfTheConnectionOrOfThePlatform`                                                                                                                                                    |
| `binding-fault-error`           | erro      | operação                    | `refusesAFaultOfAnErrorThatTheOperationDoesNotDeclare`, `refusesAFaultOfAnErrorWithoutACode`                                                                                                      |
| `binding-repeated-fault`        | erro      | operação                    | `refusesTheSameStatusInTwoErrors`, `refusesTheSameFaultElementInTwoErrors`                                                                                                                        |
| `binding-structure-not-carried` | aviso     | operação                    | `warnsThatObjectsAndListsAreNotCarriedYet`                                                                                                                                                        |
| `activity-without-binding`      | erro      | bloco, campo `operationRef` | `asksTheGuidedActivityForAnOperationAndNothingElse`, `refusesAnOperationThatTheActivityCannotCall`                                                                                                |
| `operation-structure-required`  | erro      | bloco, campo `operationRef` | `refusesAnOperationThatRequiresAnObject`                                                                                                                                                          |
| `operation-connection-mismatch` | aviso     | bloco, campo `connectionId` | `warnsThatTheBlockUsesAnotherConnection`                                                                                                                                                          |

Os ids do ponto de acesso, do contrato e do vínculo entram na conferência de id repetido que já existia (`duplicate-declaration-id`): `theContractsShareTheIdsOfTheOtherDefinitions`.

Provas pedidas:

- **ida e volta das seções 2.2 e 2.3**: `GraphDocumentContractTest.writesTheSameContractsBack`;
- **membro de valor recusado**: `refusesAnInputFieldThatCarriesAnythingBesidesNameAndPlace`, `refusesASoapPartThatCarriesAnythingBesidesPathAndElement`, `refusesABindingOutOfShapeNamingWhereItIs`;
- **hash da versão já publicada**: `ContractHashTest.keepsTheHashOfAProcessPublishedWithoutAnImportedContract`;
- **atividade comum e guiada nos cinco lugares**:

| Lugar                                                             | Guiada                                                                                                                                                                                                                                       | Comum                                                                                                                                                                          |
| ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Entrada do bloco (`ActivityRules`)                                | `ActivityRulesTest.theInputOfTheGuidedActivityIsTheOneOfItsOperation`                                                                                                                                                                        | os demais de `ActivityRulesTest`                                                                                                                                               |
| Expressões da entrada (`DataRules`)                               | `GuidedActivityRulesTest.checksTheExpressionOfEachFieldOfTheOperation`                                                                                                                                                                       | `ActivityValidationTest.checksTheExpressionOfEachInputWithWhatTheStepSees`                                                                                                     |
| Resultado (`ActivityBlocks.activityResult`, `OfferedStep`, plano) | `ActivityBlocksTest.theResultOfTheGuidedActivityIsTheOutputOfItsOperation`, `GuidedActivityRulesTest.readsTheResultOfTheGuidedActivityByTheOutputOfItsOperation`, `SimulationTest.asksTheResultOfTheGuidedActivityByTheOutputOfItsOperation` | `ActivityBlocksTest`, `ActivityValidationTest.readsTheActivityResultOfAnEarlierBlockByTheOutputNames`, `SimulationTest.asksTheResultOfTheActivityStepByTheOutputOfTheActivity` |
| Comparação com o contrato (`OperationRules`)                      | `GuidedActivityRulesTest.onlyTheCommonActivityIsComparedWithTheContractOfTheOperation`                                                                                                                                                       | o mesmo teste e `OperationRulesTest`                                                                                                                                           |
| Interface embutida (`EmbeddedInterface`)                          | `EmbeddedInterfaceTest.theActivityGuidedByAnOperationIsNotAnOperationItself`                                                                                                                                                                 | o mesmo teste                                                                                                                                                                  |

- **compilado para o mesmo passo, com a conexão do bloco**: `OperationCallTest.compilesTheHttpOperationWithTheConnectionOfTheBlock` e `compilesTheSoapOperationOfTheSameContract`; no canvas interno, `theInnerCanvasReadsTheContractsOfTheProcess`; nas cópias do passo, `theCopiesOfTheStepKeepTheCall`.

## 5. O que mudou em relação ao desenho

- `ActivityShape` virou `ActivityInForce` (N1).
- O desenho foi escrito antes da junção das outras partes. `Declarations` já tinha `collaboration` como último campo, as cargas são `List<ItemField>`, e `RunStep` já tinha `closesCycle` e `flowEvent`; os campos novos entraram depois deles.
- Arquivos que o desenho não listava e que precisaram mudar: `RevisionDiff`, `DeclarationRules`, `PublishVersion`, `ValidateProcess`, `VersionConnections`, `GraphValidator` e `OperationContractRules` (este só troca a leitura dos campos por `Declarations.messageFields`).
- Leitura e escrita do contrato ficaram em quatro arquivos, e não em dois: `ServiceContractReader`, `ServiceContractWriter`, `HttpBindingJson` e `SoapBindingJson`. As regras ficaram em três: `ServiceContractRules`, `ServiceBindingRules` e `GuidedActivityRules`.
- `GraphDocumentInterfaceTest` usava `implementationRef` como exemplo de membro desconhecido da interface. O membro passou a existir, e o exemplo virou `implementation` (linha 146). O que o teste prova não mudou.
- `OperationCall` é compilado por uma classe própria, `OperationCallCompiler`, para `RunCompiler` ganhar só uma linha.

## 6. Contratos para as outras camadas

### Documento (leitores de arquivo e painel)

Os três lugares novos são os das seções 2.2 e 2.3 do desenho, sem diferença de forma: `declarations.endPoints[]`, `declarations.serviceContracts[]` e `implementationRef` na interface (id do contrato) e na operação (id do vínculo). Nenhum é obrigatório, e o vazio não é escrito.

O que a leitura exige, além do exemplo:

- `endPoints[]`: só `id`. `name`, `connectionId`, `documentation` e `extensionElements` são opcionais.
- `serviceContracts[]`: `id`, `name`, `source.format` (texto livre) e `endPointRef`. `source.title`, `source.version` e `bindings` são opcionais.
- `bindings[]`: `id`, `sourceKey`, `transport` (`http` ou `soap`) e só o bloco desse transporte.
- `http`: método entre GET, HEAD, POST, PUT, PATCH e DELETE; `in` entre `path`, `query`, `header` e `body`; `contentType` opcional; estado de falha de 400 a 499, menos 408 e 429. **O leitor precisa deixar os demais estados e métodos de fora**, senão o documento é recusado inteiro.
- `soap`: `version` `1.1` ou `1.2`; `action` e `output` opcionais; `namespace` opcional no elemento; a ordem de `parts` é a do envelope.
- Todo membro fora desses recusa o documento, com o caminho na mensagem (`declarations.serviceContracts[0].bindings[0]...`).
- Raiz que não é objeto usa `"name": ""`.
- Cabeçalhos reservados (`PG/HttpBinding.java:34-36`, em minúsculas): `authorization`, `cookie`, `host`, `content-type`, `content-length`, `transfer-encoding`, `connection`, `traceparent`, `tracestate`, `baggage` e os de prefixo `proxy-`.

### Passo compilado (execução)

`RunLevel.of(..., activities)` põe a chamada em `RunStep.call()`: `null` na atividade comum, `OperationCall` na guiada com vínculo do transporte dela.

```java
OperationCall(String ref, List<ActivityField> input, List<ActivityField> output, Transport transport)
  Transport.Http(HttpBinding.Method method, String path, String contentType,
      List<HttpBinding.InputField> input, List<HttpBinding.OutputField> output, List<HttpFault> faults)
  Transport.Soap(SoapBinding.Version version, String action,
      SoapBinding.Message input, SoapBinding.Message output, List<SoapFault> faults)
  HttpFault(int status, String code)
  SoapFault(SoapBinding.ElementName element, String code)
```

- O `run-worker` serializa a chamada no membro `operation` da seção 3.4 do desenho; o núcleo não escreve JSON.
- `contentType`, `action`, `output` do SOAP e `namespace` podem ser `null`.
- A conexão continua em `step.node().data().text(NodeField.CONNECTION_ID)`, a do bloco.
- `call()` nulo numa atividade guiada não acontece em versão publicada (`activity-without-binding`), mas o código da execução precisa dizer o que faz nesse caso.
- O `run-worker` precisa passar `guidedByOperation` ao `ActivityType` (construtor de 8), senão `call()` fica sempre nulo e a etapa não tem campos.
- Semântica: nenhuma nova. A chamada só existe onde o bloco executa a atividade (`ActivityBlocks.runsActivity`).

### Conector

- A entrada chega em `values` com os nomes dos campos do processo; o lugar e o nome de cada um no serviço estão em `transport.input`.
- Um estado ou elemento de falha que está em `faults` devolve o `code` dele; os demais seguem os códigos do catálogo.
- Ficam com o conector: a validade do `path`, a do nome de cabeçalho e o destino (SSRF). O núcleo só confere os marcadores entre chaves.

### Painel e API

- `GET /activity-types`: cada item ganha `contract`, `"operation"` ou `null` (`PA/in/rest/ActivityTypesResponse.java:85`). Na guiada, `input` e `output` vêm sem propriedades: o formulário sai das mensagens da operação escolhida.
- `interfaces[0].operations` não traz `http.operation.v1`.
- Códigos novos: os 15 da seção 4. Os do bloco levam `field` (`operationRef` ou `connectionId`); os das definições levam `itemId`.

## 7. Conformidade

Três casos em `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/OperationCases.java`: a operação importada é chamada com os dados da mensagem de entrada (07:07-231), a saída dela vira o dado da tarefa (07:07-232) e o fault dela segue pela borda (08:08-193). Os 03:03 da seção 1 são requisitos de modelo e não estão no índice da suíte (`src/test/resources/conformance/requirements.tsv`), então não podem ter caso nela.

Falta, para o agente da execução: provar que a chamada chega ao conector com o membro `operation` e que o estado declarado volta como o código do erro.

## 8. Observabilidade

Nada novo a escrever nesta camada, como o desenho previu para I1 e I2 (seção 8.2). A lib é pura e não loga.

O que a base já registra: a linha `request_completed` da rota, com o código da recusa e a duração, o trace, e a contagem de recusas do `process` (`MetricLines.REQUEST_REFUSALS`, em `apps/backend/process/src/main/java/dev/processplatform/process/config/UseCases.java:78`), conforme a seção 7.1 do desenho. Os 15 códigos saem na resposta da validação e da publicação, e a contagem é pelo código da recusa do pedido, não por código de problema.

Fica para a execução e o conector: a `operationRef` nas chaves seguras do log e o erro da operação na linha da atividade (seção 7.2 do desenho).

## 9. Texto para o ADR

Sugestão de título: "Operação importada: vínculo com o transporte e atividade guiada por operação". Revê o 0044 (os campos de uma atividade podem não estar no catálogo) e o 0057. O número é de quem orquestra.

> **Contexto.** O processo já declara interfaces, operações e mensagens, e o bloco escolhe a operação. Mas a chamada era sempre montada à mão na requisição HTTP: o autor repetia método, caminho e corpo em cada bloco, e nada ligava os campos da mensagem ao serviço.
>
> **Decisão.**
>
> 1. O contrato importado fica no documento do processo, separado da interface. `serviceContracts` guarda a origem e um vínculo por operação; `implementationRef`, da interface e da operação, aponta para ele. `endPoints` é o `EndPoint` do BPMN, com a conexão do workspace.
> 2. O vínculo tem um transporte só (HTTP ou SOAP) e diz apenas onde cada campo da mensagem vai. A leitura recusa membro desconhecido em todo nível, o que deixa sem lugar um valor, um exemplo ou um segredo do arquivo importado.
> 3. O catálogo ganha a atividade guiada por operação (`contract: "operation"`), sem campos próprios: a entrada, a saída e os erros são os da operação que o bloco escolheu. Há uma por transporte, e `http.request.v1` não muda.
> 4. A versão compilada leva a chamada pronta em cada etapa, com o código do erro já resolvido. O conector não lê o documento.
> 5. Vale a conexão do bloco. A do ponto de acesso é a sugerida, e a diferença entre as duas é aviso. Só a do bloco conta como uso da conexão.
> 6. O processo sem contrato importado tem o mesmo documento e o mesmo hash. Não há semântica nova.
>
> **Consequências.** Importar um serviço passa a preencher o bloco, e a validação aponta o campo sem lugar antes de publicar. Reimportar muda o hash, porque o contrato faz parte da versão. Objeto e lista ainda não são levados na chamada: a operação que os exige não pode ser publicada num bloco, e a que só os aceita avisa. A atividade guiada só pode entrar no catálogo junto do conector dela.
>
> **Alternativas.** Montar o caminho e o corpo de `http.request.v1` por expressão não pede código no conector, mas a resposta volta como texto que nenhuma expressão lê, o erro declarado vira só `http_client_error`, e uma aspa num dado quebra o JSON montado à mão. Estender `http.request` obrigaria a uma `v2`, porque a versão da atividade faz parte do documento publicado, e continuaria sem estrutura na saída. Nenhuma das duas serve ao SOAP.

## 10. O que não foi testado nem conferido

- **Nada foi compilado, formatado nem executado**, por regra do pedido. Conferi cada API lendo a declaração, e as linhas de até 80 colunas por contagem. O Spotless ainda pode mudar quebras no Java, e o Biome, o alinhamento das tabelas dos READMEs e deste retorno.
- O texto de `apps/backend/process/openapi/openapi.yaml` (`contract`, linha 1026) foi escrito à mão, e o build o regrava das anotações (`quarkus.smallrye-openapi.store-schema-directory`, `application.properties:158`). Se a forma gerada for outra, vale a gerada.
- O `examples` do meta-esquema com o `ajv` em `strict: true` (`packages/contracts/src/check-contracts.ts:37`) não foi executado.
- Sem código na tabela 2.6 do desenho, e por isso **não conferidos pela validação**: dois campos no mesmo lugar e nome; o mesmo `field` duas vezes; `"name": ""` ao lado de outros campos de corpo; ponto de acesso com conexão de tipo diferente do transporte. Um importador correto não os produz, mas um documento escrito à mão passa.
- O caminho SOAP por dentro de uma lista (`pedido.itens.sku`) sai como `binding-unknown-field`. A I10 define.
- Avisos do hook de higiene em `ActivityBlocks.java` e `RunStep.java` (blocos de Javadoc longos) já existiam e não foram tocados.

## 11. Arquivos por projeto

**`packages/process-graph`**: `README.md`.

- Novos em `domain/model`: `EndPointDeclaration`, `ServiceContract`, `ServiceBinding`, `HttpBinding`, `SoapBinding`, `ActivityInForce`, `OperationCall`, `OperationCallCompiler`.
- Alterados em `domain/model`: `ActivityBlocks`, `ActivityRules`, `ActivityType`, `Declarations`, `InterfaceDeclaration`, `OfferedStep`, `OperationDeclaration`, `RunCompiler`, `RunStep`.
- Fixture nova: `ContractGraphs`. Testes novos: `ActivityInForceTest`, `OperationCallTest`, `ServiceContractTest`. Testes alterados: `ActivityBlocksTest`, `ActivityRulesTest`, `conformance/OperationCases`.

**`packages/process-document`**: `README.md`.

- Novos: `ServiceContractReader`, `ServiceContractWriter`, `HttpBindingJson`, `SoapBindingJson`. Alterados: `DeclarationReader`, `DeclarationWriter`, `InterfaceDeclarationReader`, `InterfaceDeclarationWriter`.
- Teste novo: `GraphDocumentContractTest`. Teste alterado: `GraphDocumentInterfaceTest`.

**`packages/contracts/activities`**: `activity-type.schema.json` (alterado) e `http.operation.v1.json` (novo).

**`apps/backend/process/core`**

- Novos em `domain/model`: `CanonicalContracts`, `ServiceContractRules`, `ServiceBindingRules`, `GuidedActivityRules`.
- Alterados em `domain/model`: `ActivityType`, `CanonicalDeclarations`, `CanonicalInterfaces`, `DataRules`, `DeclarationRules`, `EmbeddedInterface`, `GraphValidator`, `OperationContractRules`, `OperationRules`, `RevisionDiff`, `VersionConnections`. Em `application/service`: `PublishVersion`, `ValidateProcess`.
- Testes novos: `ContractHashTest`, `GuidedActivityRulesTest`, `ServiceContractRulesTest`. Testes alterados: `EmbeddedInterfaceTest`, `RevisionDiffTest`, `SimulationTest`, `ConnectionUsageTest`.

**`apps/backend/process`**: `README.md` e `openapi/openapi.yaml`.

- Alterados: `ActivityTypesResponse`, `ActivityShapes`, `ClasspathActivityCatalog`.
- Testes alterados: `ActivityTypesResourceTest`, `ClasspathActivityCatalogTest`. Recurso de teste novo: `activity-catalog-unknown-contract/` (`index.txt` e `sample.do.v1.json`).
