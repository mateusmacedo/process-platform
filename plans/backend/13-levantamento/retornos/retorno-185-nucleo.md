# F7 (issue #185), núcleo da Interface e da Operation: retorno

Situação: FINAL

Os oito itens do pedido estão escritos, com teste. **Nada foi compilado, formatado nem testado**, e nada tem commit. Nenhum bloqueio: não toquei em `ProcessTable.java`, em `config/UseCases.java` nem fora da lista, e nenhuma assinatura que existia mudou (os registros que ganharam componente mantêm o construtor anterior).

Abaixo, `G` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`, `D` = `packages/process-document/src/main/java/dev/processplatform/process/document`, `C` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model`, `A` = `apps/backend/process/src/main/java/dev/processplatform/process/adapters`.

## Para conferir antes do painel e do PR

1. **O PR #243 da outra sessão já entrou na `main`** (25/12, 19:18 UTC). O rebase cruza com esta camada, além do que já cruzava com F4 a F6; a lista está em "Arquivos da base". Dois pontos pedem decisão de quem orquestra: a ordem dos componentes de `Declarations` (a `main` tem `collaboration` como 6º) e a **versão do catálogo de nós**: a `main` já está na 7, então a 6 deste pacote (D30) não pode ir como está.
2. **O painel de hoje apaga as interfaces ao salvar.** Em `apps/frontend/backoffice/src/app/(painel)/processos/model`, a função `readDeclarations` (`draft-declarations.ts`) só lê os membros que conhece, e `savedDeclarations` (`draft.ts`) só escreve esses. Os dois arquivos estão em edição agora, por isso sem linha. Enquanto o painel não ler `interfaces` e `supportedInterfaceRefs`, um rascunho gravado pela API com eles e aberto no editor os perde. Nenhum documento atual os tem.
3. **Na tarefa de envio com Operation declarada, a chave de correlação sai da entrada da atividade.** Se a atividade não tem os campos da mensagem do contrato (a `http.request` leva tudo em `body`), a expressão da chave não acha o campo, a chave fica sem valor e a execução avisa em `WARN`, como na F5. A publicação já avisa antes, com `operation-input-uncovered`.
4. **Tetos do Sonar, contados por script e não pela ferramenta.** `java:S6539`: nas classes que alterei, os tipos do mesmo pacote citados no código, mesmo só em chamada estática, vão no máximo a 18 (`GraphValidator`, `RunStep`), para um teto de 20; no `GraphValidator`, a `main` acrescenta `CollaborationRules`, `MessageFlowRules` e `CollaborationReferences`, e só a última aparece em declaração. O `RevisionDiff` tem 5 do pacote dele e 17 do modelo do grafo, e a `main` soma 3 a estes. `java:S107`: os construtores antigos que o pedido manda manter passam de 7 parâmetros (`Declarations` com 9, `C/ActivityType.java:48` com 13).
5. O `openapi.yaml` e o golden `node-types.json` foram editados à mão. Os dois abrem; não comparei com o gerado.

## Decisões

| #   | Questão                                                                              | Opções                                                                                          | Escolhida                                                                                                                                                    | Por quê e fonte                                                                                                                                                      |
| --- | ------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| G1  | Quem envia quando a tarefa de envio tem `messageRef` e Operation                     | mudar `MessageTasks.sendsMessage`; predicado novo ao lado dele                                  | predicado novo, `sentByPlatform` (`G/MessageTasks.java:48`): sem Operation, ou com a da plataforma, publica a plataforma; com a declarada, chama a atividade | D21 e a decisão das 15:38. Mudar `sendsMessage` mudaria o sentido para quem já compila contra ele                                                                    |
| G2  | A mensagem levada pela atividade preenche a chave de correlação                      | não; sim, com `MessageSent`; sim, sem `MessageSent`                                             | sim, sem `MessageSent`, na chegada da ficha à etapa (`G/RunSettle.java:70`, `G/RunMessageEvents.java:35-43`)                                                 | D22: a mesma correlação pelos dois caminhos. `MessageSent` faria o `run` publicá-la. Na chegada, porque a resposta do serviço pode vir antes de a atividade terminar |
| G3  | A atividade do envio com Operation declarada precisa ser da categoria `message`      | sim; não                                                                                        | não (`G/ActivityRules.java:116`)                                                                                                                             | a categoria diz que a atividade é um envio; com o contrato declarado quem diz isso é a Operation, e a chamada SOAP ou HTTP é `request`                               |
| G4  | `activityType` com Operation escolhida                                               | dispensar quando a Operation é a do catálogo; continuar exigindo                                | continua exigido, e igual à Operation do catálogo                                                                                                            | a execução lê a atividade do bloco (`RunActivityCalls.java:170` e `:196`, no `run-worker`), e a F7 não muda a execução                                               |
| G5  | Ids reservados                                                                       | lista de ids; os prefixos `catalog.` e `platform.`; a forma `<nome>.v<versão>` inteira          | a forma inteira (`G/OperationRefs.java:50`)                                                                                                                  | é a de `ActivityRef`. Uma atividade nova no catálogo nunca vai colidir com um id já publicado                                                                        |
| G6  | O campo livre `operation` (`G/NodeField.java:37`)                                    | migrar para `operationRef`; remover; deixar                                                     | deixar como está, só descrição                                                                                                                               | é texto de documento salvo e não refere nada; o pedido manda não quebrá-lo. O painel pode mostrá-lo como descrição                                                   |
| D1  | `implementationRef` da Interface e da Operation                                      | aceitar e gravar já; deixar para a F8                                                           | deixar: a leitura estrita o recusa                                                                                                                           | 03:03-141 e 03:03-151 são da F8 no desenho. O exemplo da seção 4.1 o traz nulo: **o painel não pode enviá-lo**, nem nulo                                             |
| D2  | Membro vazio no documento                                                            | sempre escrever; escrever só com conteúdo; escrever quando há conteúdo ou o documento já trazia | a terceira (`D/InterfaceDeclarationWriter.java`)                                                                                                             | documento sem o membro volta igual, como os vizinhos                                                                                                                 |
| C1  | Tipos do contrato e da atividade                                                     | comparar o tipo do campo; comparar o tipo do valor em JSON                                      | o valor em JSON: texto, data e lista fechada são `string`                                                                                                    | a atividade recebe JSON (ADR 0044); data em campo de texto serve                                                                                                     |
| C2  | Campo do contrato que a atividade não tem                                            | erro; aviso; nada                                                                               | aviso, um por lado, com a lista                                                                                                                              | atividade genérica leva o contrato dentro de `body`; erro impediria todo uso com `http.request`                                                                      |
| C3  | Erros da Operation                                                                   | exigir borda que trate cada um; comparar com os códigos da atividade                            | referência inexistente e repetida são erro; código que a atividade não devolve é aviso; falta de borda não é problema                                        | especificação, 8.4.3: a Operation "MAY refer to zero or more Error"; nada exige tratá-los. Sem `errorCode`, ou sem códigos no catálogo, não há o que comparar        |
| C4  | Onde acusar a definição de evento reutilizável                                       | em cada evento que a refere; na definição                                                       | na definição, uma vez; no evento, só o que depende de ele lançar                                                                                             | o autor corrige num lugar só                                                                                                                                         |
| C5  | A mensagem só da Operation (sem `messageRef` no bloco) conta na cobertura das chaves | não; sim                                                                                        | sim (`C/CorrelationRules.java:363`)                                                                                                                          | ela é levada e preenche a chave (G2)                                                                                                                                 |
| C6  | `supportedInterfaceRefs` na comparação de revisões                                   | não comparar; um item só; um por Interface                                                      | um item, "Interfaces oferecidas" (`C/DeclarationChange.java:14`)                                                                                             | sem ele o hash mudaria e a comparação diria que nada mudou                                                                                                           |
| A1  | Forma da resposta das atividades                                                     | operações dentro de cada item; lista `interfaces` ao lado de `items`                            | `interfaces` ao lado                                                                                                                                         | aditivo: o painel de hoje lê só `items` (`activity-type-contract-readers.ts:141`)                                                                                    |
| A2  | As operações da plataforma na resposta                                               | uma por mensagem; vazia                                                                         | vazia                                                                                                                                                        | são do processo, e a rota é do workspace; o painel as deriva de `messages`                                                                                           |
| A3  | Como a versão publicada diz qual Operation vale                                      | gravar no documento; gravar ao lado; derivar na leitura                                         | derivar (`C/OperationInUse.java`), em `operations`                                                                                                           | não muda hash nem gravação. Os clientes do `run` ignoram membro desconhecido (`ProcessClient.java:38`, `VersionDocument.java:12`)                                    |
| A4  | `failureCodes` ausente numa entrada do catálogo                                      | aceitar como vazio; recusar                                                                     | recusar na leitura do `process` (`A/out/persistence/ClasspathActivityCatalog.java:128`)                                                                      | `activity-type.schema.json` o exige. Os catálogos de teste ganharam o campo                                                                                          |

O que mudou no caminho: o andamento parcial dizia que a chave era aprendida "de novo na reabertura da etapa". Não é: `RunMessageEvents.sendAt` só roda na chegada da ficha.

## Os 28 requisitos

| Requisito                                                                        | Nesta camada                                                                                                                                                                                         | Fica para                                                               |
| -------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------- |
| 01:01-449, 03:03-145 (Operation)                                                 | `G/OperationDeclaration.java:17`; cada atividade do catálogo é uma operação embutida (`C/EmbeddedInterface.java`)                                                                                    | painel: declarar                                                        |
| 01:01-450, 03:03-146 (id e BaseElement)                                          | id, `documentation` e `extensionElements`; ids únicos entre todas as definições (`C/DeclarationRules.java:67`)                                                                                       | painel: documentação                                                    |
| 01:01-451, 03:03-147 (nome)                                                      | nome obrigatório e único na Interface                                                                                                                                                                | painel                                                                  |
| 01:01-452, 03:03-148 (`inMessageRef`)                                            | obrigatório, um só, e a mensagem existe                                                                                                                                                              | painel                                                                  |
| 01:01-453, 03:03-149 (`outMessageRef`)                                           | 0..1, e a mensagem existe                                                                                                                                                                            | painel                                                                  |
| 01:01-454, 03:03-150 (`errorRef`)                                                | 0..*, existentes e sem repetição; nas embutidas, os `failureCodes`. A falha já vira Error com o código do conector (D14, fatias anteriores)                                                          | painel                                                                  |
| 01:01-469, 11:11-053 (`operationRef` da MessageEventDefinition)                  | `G/EventDefinition.java:126`; sem escolha, vale a da plataforma (`G/OperationRefs.java:112`)                                                                                                         | painel: escolher e dizer qual vale                                      |
| 03:03-135 (pacote Service)                                                       | Interface e Operation                                                                                                                                                                                | F8: EndPoint                                                            |
| 03:03-136, 03:03-137, 03:03-138, 03:03-139 (Interface)                           | `G/InterfaceDeclaration.java:11`: elemento raiz, com nome e ao menos uma operação para publicar                                                                                                      | painel: administrar                                                     |
| 03:03-140, 08:08-072, 08:08-077, 04:04-122 (Interfaces do chamável e do Process) | `supportedInterfaceRefs` em `Declarations`, conferido, no hash e na comparação; não muda a execução (D25). `callableElements` é o lado inverso e não é gravado; a tarefa global não existe no modelo | painel: escolher e exibir                                               |
| 03:03-152, 03:03-153 (forma)                                                     | os membros do XSD no modelo e no documento JSON, menos `implementationRef`                                                                                                                           | F8: `implementationRef`. O XML é de outra parte, **não conferido** qual |
| 07:07-089 (ServiceTask)                                                          | `operationRef` na `automated-task` (`G/NodeTypes.java:183`)                                                                                                                                          | painel                                                                  |
| 07:07-102 (SendTask)                                                             | `operationRef` na `send-message` (`G/NodeTypes.java:200`), com a coerência de D21                                                                                                                    | painel                                                                  |
| 07:07-121 (ReceiveTask)                                                          | `operationRef` na `receive-task` (`G/NodeTypes.java:214`)                                                                                                                                            | painel                                                                  |

São os 28: 6 + 1 da sub-classe Common Executable (01:01), 14 do capítulo 3, 1 do 4, 3 do 7, 2 do 8 e 1 do 11.

## Contratos para o painel e para a F8

### Documento

```json
{
  "declarations": {
    "interfaces": [
      {
        "id": "if-pedidos",
        "name": "Pedidos",
        "operations": [
          {
            "id": "op-consultar",
            "name": "Consultar",
            "inMessageRef": "pedido",
            "outMessageRef": "pago",
            "errorRefs": ["sem-pedido"]
          }
        ]
      }
    ],
    "supportedInterfaceRefs": ["if-pedidos"]
  }
}
```

- `documentation` e `extensionElements` são opcionais nos dois, no formato das outras definições. Qualquer outro membro é recusado, inclusive `implementationRef`.
- `id`, `name` e `inMessageRef` são texto obrigatório; podem ir vazios (`""`) no rascunho, e a validação acusa o nome e a mensagem. `outMessageRef` falta quando não há resposta. `operations` e `errorRefs` podem faltar na leitura; a escrita sempre os traz.
- No nó: `data.operationRef`, texto, em `automated-task`, `send-message` e `receive-task`. Na definição de mensagem, contida ou reutilizável: `operationRef`, ao lado de `messageRef`.
- No catálogo de nós, o campo é `{"name":"operationRef","type":"operation-reference","required":false,"requirement":"optional"}`. O tipo `operation-reference` é novo.

### Ids reservados

Nenhuma Interface nem Operation declarada pode ter id na forma `<nome>.v<versão>`.

| Id                                         | O que é                                                           |
| ------------------------------------------ | ----------------------------------------------------------------- |
| `catalog.activities.v1`                    | Interface embutida das atividades                                 |
| `<atividade>.v<n>`, como `http.request.v1` | a operação de cada atividade: o mesmo texto do `activityType`     |
| `platform.messages.v1`                     | Interface embutida das mensagens                                  |
| `platform.message.<id da mensagem>.v1`     | a operação de cada mensagem declarada; usa o **id**, e não o nome |

### Qual operação vale sem escolha

`automated-task` e `send-message` sem `messageRef`: a do `activityType`. `send-message` com `messageRef`, `receive-task` e definição de mensagem: `platform.message.<messageRef>.v1`. Sem nenhum dos dois, nenhuma.

### Respostas

`GET /activity-types`: `items`, como hoje, e `interfaces: [{id, name, operations: [{id, name, input, output, errors}]}]`. `input` e `output` são os esquemas da atividade; `errors`, os `failureCodes`. Os nomes são "Atividades do catálogo" e "Mensagens da plataforma" (esta com `operations` vazia).

`GET /processes/{id}/versions/{number}`: `operations: [{path, nodeId, definitionId, interfaceRef, operationRef, chosen}]`. `path` são os ids dos subprocessos até o bloco, vazio no principal; `definitionId` é `null` quando a escolha é do nó; `chosen` diz se o autor escolheu.

### Códigos de validação novos

O texto do bloco sai com o prefixo `<nome do bloco>: ` e ponto final. Chave: `codigo:<id>`; na definição contida, `codigo:<nó>:<definição>`; no campo, `codigo:<nó>:<campo>`.

| Código                                 | Texto                                                                                                                                                                     |
| -------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `missing-interface-name`               | Uma interface está sem nome.                                                                                                                                              |
| `repeated-interface-name`              | Mais de uma interface se chama "X".                                                                                                                                       |
| `reserved-interface-id`                | O id "X" da interface "Y" é reservado às interfaces da plataforma.                                                                                                        |
| `interface-without-operations`         | A interface "X" precisa de ao menos uma operação.                                                                                                                         |
| `missing-operation-name`               | Uma operação da interface "X" está sem nome.                                                                                                                              |
| `repeated-operation-name`              | Mais de uma operação da interface "X" se chama "Y".                                                                                                                       |
| `reserved-operation-id`                | O id "X" da operação "Y" é reservado às operações da plataforma.                                                                                                          |
| `missing-operation-input`              | A operação "X" da interface "Y" precisa de uma mensagem de entrada.                                                                                                       |
| `unknown-operation-input`              | A operação "X" da interface "Y" refere uma mensagem de entrada que não existe.                                                                                            |
| `unknown-operation-output`             | A operação "X" da interface "Y" refere uma mensagem de saída que não existe.                                                                                              |
| `unknown-operation-error`              | A operação "X" da interface "Y" refere um erro que não existe.                                                                                                            |
| `repeated-operation-error`             | A operação "X" da interface "Y" refere o mesmo erro mais de uma vez.                                                                                                      |
| `unknown-supported-interface`          | O processo diz oferecer uma interface que não existe.                                                                                                                     |
| `repeated-supported-interface`         | O processo diz oferecer a mesma interface mais de uma vez.                                                                                                                |
| `unknown-operation`                    | a operação escolhida não existe                                                                                                                                           |
| `operation-not-message`                | a operação de uma atividade do catálogo não recebe nem lança uma mensagem declarada                                                                                       |
| `operation-not-callable`               | a operação da plataforma só envia e recebe mensagens; escolha a de uma interface do processo ou a da atividade                                                            |
| `operation-activity-mismatch`          | a operação escolhida é a da atividade "X", e o bloco executa outra                                                                                                        |
| `operation-message-mismatch`           | no envio: a mensagem escolhida não é a de entrada da operação                                                                                                             |
| `operation-message-mismatch`           | no recebimento: a mensagem escolhida não é a de entrada nem a de saída da operação                                                                                        |
| `operation-message-mismatch`           | envio com operação do catálogo: a operação de uma atividade do catálogo não leva a mensagem declarada; tire a mensagem ou escolha a operação de uma interface do processo |
| `operation-input-type`                 | o campo "X" da mensagem de entrada da operação tem outro tipo na atividade                                                                                                |
| `operation-output-type`                | o campo "X" da mensagem de saída da operação tem outro tipo na atividade                                                                                                  |
| `operation-input-uncovered` (aviso)    | a atividade não tem na entrada os campos da mensagem da operação: X, Y                                                                                                    |
| `operation-output-uncovered` (aviso)   | a atividade não tem na saída os campos da mensagem da operação: X, Y                                                                                                      |
| `operation-error-not-returned` (aviso) | a atividade não devolve estes erros da operação: X, Y                                                                                                                     |

Na definição reutilizável, `unknown-operation`, `operation-not-message` e `operation-message-mismatch` saem com o prefixo `A definição de evento "<id>": ` e a chave `codigo:<definição>`. `duplicate-declaration-id` passa a valer também para Interface e Operation. `activity-missing` ganha um texto quando há Operation declarada: "escolha a atividade que chama a operação do serviço".

### O que a tela precisa fazer

1. Ler e gravar `interfaces`, `supportedInterfaceRefs` e os `operationRef` (item 2 do começo).
2. Declarar Interface e Operation, com mensagens e erros escolhidos entre os do processo, e escolher as que o processo oferece.
3. No bloco e na definição de evento, escolher a operação por Interface: as declaradas; a do catálogo só em `automated-task` e `send-message`; a da plataforma só para mensagem. Escolher a do catálogo preenche também o `activityType`.
4. Sem escolha, dizer qual vale. Com Operation declarada na `send-message` com `messageRef`, mostrar atividade, conexão e entrada, que voltam a valer, no lugar da carga da mensagem.
5. Ao trocar o id de uma mensagem, trocar também o `operationRef` da plataforma que a cita.
6. Golden do e2e: `cp apps/backend/process/src/test/resources/node-types.json apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`. O mock do `process` precisa responder `interfaces` e `operations` para a tela ter o que mostrar; o OpenAPI não os marca como obrigatórios, então a conferência dele não acusa a falta.

### Onde a F8 liga

- `implementationRef`: um componente em `InterfaceDeclaration` e em `OperationDeclaration`, com leitor, escritor e `C/CanonicalInterfaces.java`; só entra na forma canônica quando existe.
- O importador de WSDL cria Interface, Operation, Message e ItemDefinition por essas mesmas declarações, sem ids terminados em `.v<n>`.
- `soap.call.v1` entra no catálogo e vira operação embutida sozinha. O bloco usa `activityType: soap.call.v1` e `operationRef` da operação importada: o caminho de G1, sem mudança na lib.
- `C/OperationContractRules.java` é o único lugar que compara o contrato com a atividade. Se a `soap.call` levar os dados num campo genérico, é ali que ela dispensa os avisos `*-uncovered`; e é em `G/RunMessageEvents.java:35` que a chave de correlação lê a entrada do bloco (item 3 do começo).

## Texto para os ADRs

**ADR 0057**, bloco novo depois de "Correlação por contexto e por predicado":

> **Interfaces e operações.** A `Interface` do BPMN 2.0 é declarada no processo, com as `Operation` dela: a mensagem de entrada, a de saída, opcional, e os erros.
>
> - **Embutidas**: as atividades do catálogo são operações da interface `catalog.activities.v1`, e cada mensagem declarada tem uma operação na `platform.messages.v1`. A forma de id `<nome>.v<versão>` é reservada a elas.
> - **Quem escolhe**: `operationRef`, na tarefa automatizada, na de envio, na de recebimento e na definição de mensagem. Sem a escolha vale a embutida, e a leitura da versão publicada diz qual, em `operations`, fora do hash.
> - **Com `messageRef`**: os dois convivem quando a mensagem é a da operação: no envio, a de entrada; no recebimento, a de saída ou a de entrada.
> - **Envio**: com uma operação declarada, a tarefa de envio chama a atividade do bloco em vez de publicar a mensagem, que ainda assim preenche as chaves de correlação. O evento que lança a mensagem usa sempre a plataforma.
> - **Oferecidas**: `supportedInterfaceRefs` diz as interfaces que o próprio processo oferece. É gravado, conferido e exibido, e não muda a execução.

No "Decidido e ainda não implementado" do mesmo ADR, o item "Interfaces e colaboração" perde a primeira oração e a última frase, sobre a convivência de `operationRef` com `messageRef`; ficam a importação de WSDL e o conector SOAP. A parte da colaboração já entrou pelo PR #243: conferir o texto que ele deixou.

**ADR 0044**, adendo novo no fim, com a data do merge:

> ## Adendo: atividades como operações
>
> Cada versão de atividade é também uma operação da interface embutida `catalog.activities.v1` ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)): a entrada é a mensagem de entrada, a saída é a de saída, os `failureCodes` são os erros, e a conexão é o endereço do serviço. A `GET /activity-types` as devolve em `interfaces`.
>
> O bloco pode escolher uma operação declarada no processo. Ela é o contrato, e a atividade com a conexão é quem a chama. A publicação recusa o campo de mesmo nome com outro tipo e avisa sobre o campo e o erro do contrato que a atividade não tem. No envio de mensagem com operação declarada, a atividade não precisa ser da categoria `message`.

## Observabilidade

Nenhuma linha nem medida nova. As operações saem nas duas rotas que já existiam, cobertas pela `request_completed`. A chave preenchida pela mensagem que a atividade leva fica em `RunState.keys`, que o worker projeta quando muda (`MessageExchange.withKeys`), e a que fica sem valor ou diverge já sai em `WARN` (`MessageExchange.reported`). Lido no código, não visto em execução.

## Testes

Escritos e não rodados:

- `process-graph`: `OperationRefsTest`, `MessageTasksTest`, `InterpreterOperationsTest` e `OperationCases` (conformidade 07:07-091, 07:07-231, 07:07-232 e 08:08-192 com Operation), novos; `NodeTypesTest`, `DeclarationsTest`, `ActivityRulesTest`, `ActivityTypeTest` e `ConformanceCases`, alterados. Fixture nova: `OperationGraphs`.
- `process-document`: `GraphDocumentInterfaceTest`, novo.
- `process-core`: `InterfaceRulesTest`, `OperationRulesTest` (inclui o contrato e o caminho pelo validador), `OperationInUseTest` e `EmbeddedInterfaceTest`, novos; `GraphHashTest`, `RevisionDiffTest` e `SimulationTest`, alterados. Nenhum hash esperado que existia mudou.
- `process`: `ActivityTypesResourceTest`, `ClasspathActivityCatalogTest`, `VersionsResourceTest` e `Documents`, alterados.

O interpretador cobre os dois envios com Operation declarada, com e sem `messageRef` no bloco. Cobertura não medida. Conferi por leitura e por script: assinaturas, imports sem uso e tipos sem import, 80 colunas e o JSON do documento de teste.

Para validar: `./gradlew --no-daemon :process-graph:spotlessApply :process-document:spotlessApply :process-core:spotlessApply :process:spotlessApply`, depois `testClasses` dos quatro. `pnpm nx build process` regrava o `openapi.yaml`. O golden do catálogo de nós não tem comando que o regrave; o `NodeTypesResponseTest` o confere.

## Arquivos da base

O mínimo de linhas em cada um, sem reordenar. O que a `main` mudou nos mesmos arquivos, lido no PR #243:

| Arquivo                        | Linhas (+/-) | O que entrou aqui                                                                                        | Cruza com a `main`                                                                 |
| ------------------------------ | ------------ | -------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| `G/Declarations.java`          | 38/5         | `interfaces` e `supportedInterfaceRefs` no fim, o construtor anterior, `declaredInterface` e `operation` | sim: `collaboration` no construtor canônico, no `isEmpty` e no `withCollaboration` |
| `D/DeclarationReader.java`     | 8/2          | dois nomes, o conjunto de membros e duas leituras                                                        | sim: o mesmo conjunto e a mesma chamada                                            |
| `D/DeclarationWriter.java`     | 7/2          | uma chamada e `operationRef` da definição                                                                | vizinho: uma chamada                                                               |
| `C/CanonicalDeclarations.java` | 4/1          | uma chamada e `operationRef` da definição                                                                | vizinho: uma chamada                                                               |
| `C/DeclarationRules.java`      | 2/0          | uma chamada e uma linha em `elementsOf`                                                                  | vizinho, em `elementsOf`                                                           |
| `C/RevisionDiff.java`          | 8/0          | `interfaces`, um caso do `switch` e as oferecidas                                                        | sim: `elementsOf` e o `switch`                                                     |
| `G/NodeTypes.java`             | 14/12        | `OPERATION_REF` em três tipos                                                                            | sim: `VERSION` 7 e `onMessageFlow` nos construtores                                |
| `G/NodeField.java`             | 2/0          | `OPERATION_REF`                                                                                          | não                                                                                |
| `C/GraphValidator.java`        | 1/0          | uma chamada                                                                                              | vizinho                                                                            |

O `switch` do `RevisionDiff` tem `default`: o caso que se perder no rebase **não aparece na compilação**, só no `RevisionDiffTest`, em que a definição sai com o id no lugar do nome. Os de `EventDefinition` (interface selada) no `DeclarationWriter` e no `CanonicalDeclarations` não têm `default` e acusam na compilação.

## Arquivos alterados ou criados

- **process-graph**, criados: `InterfaceDeclaration`, `OperationDeclaration`, `OperationRefs`; fixture `OperationGraphs`; testes acima. Alterados: `ActivityBlocks` (só javadoc), `ActivityRules`, `ActivityType`, `Declarations`, `EventDefinition`, `FieldType`, `MessageTasks`, `NodeField`, `NodeTypes`, `RunMessageCompiler`, `RunMessageEvents`, `RunStep`, `README.md`.
- **process-document**, criados: `InterfaceDeclarationReader`, `InterfaceDeclarationWriter`, teste. Alterados: `DeclarationReader`, `DeclarationWriter`, `MessageDeclarationReader`.
- **process-core**, criados: `CanonicalInterfaces`, `InterfaceRules`, `OperationRules`, `OperationContractRules`, `EmbeddedInterface`, `OperationInUse`; testes acima. Alterados: `ActivityIssues` (só javadoc), `ActivityType`, `CanonicalDeclarations`, `CorrelationRules`, `DataRules`, `DeclarationChange`, `DeclarationRules`, `GraphValidator`, `MessageRules`, `RevisionDiff`.
- **process**, criado: `OperationInUseResponse`. Alterados: `ActivityTypesResource`, `ActivityTypesResponse`, `VersionResponse`, `ActivityShapes`, `ClasspathActivityCatalog`, `openapi/openapi.yaml`, `README.md`; nos recursos de teste, `node-types.json` e seis entradas de catálogo de atividades; testes acima.

## Achados fora do escopo

- As tabelas deste retorno não estão alinhadas como o Biome as deixa: o `pnpm format` as muda.
- `apps/backend/process/README.md`, linha da `GET /node-types`: diz "20 tipos de nó (versão 5)", e o catálogo já está na 6 (`G/NodeTypes.java:82`). Não alterei.
