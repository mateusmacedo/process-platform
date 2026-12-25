# process

Serviço de definições de processo: rascunho com revisão, catálogo de nós, validação do grafo, simulação e versões publicadas, o grafo imutável que o motor lê ([ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), em Java 21 com Quarkus, acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

O serviço tem as definições de processo, o rascunho com revisões imutáveis, o catálogo de nós, a validação, a comparação e as versões publicadas ([ADR 0039](../../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). A simulação entra na mesma pasta quando o interpretador do grafo ficar pronto. Serve também o catálogo das atividades automáticas e administra as conexões do workspace, com o segredo delas no Secrets Manager ([ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)).

## Rotas

Todas as rotas de `/v1` ficam sob `/v1/workspaces/{workspaceId}`; o processo de outro workspace responde `404`. A permissão vem do `access`, consultado a cada pedido ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)).

| Rota (depois de `/v1/workspaces/{workspaceId}`)                         | Permissão                                                                   | O que faz                                                                                                                                                                                                                                                              |
| ----------------------------------------------------------------------- | --------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /health` (fora do `/v1`)                                           | nenhuma                                                                     | Health, sem token                                                                                                                                                                                                                                                      |
| `GET /processes?archived=&cursor=`                                      | `processes:read`                                                            | Página dos processos por nome (`items`, `nextCursor`), cada um com `revision`                                                                                                                                                                                          |
| `POST /processes`                                                       | `processes:create`                                                          | Cria o processo com o primeiro rascunho (`name`, `description?`, `document`): `201`, `Location`, `ETag`                                                                                                                                                                |
| `GET /processes/{id}`                                                   | `processes:read`                                                            | O processo; o `ETag` é a revisão da definição                                                                                                                                                                                                                          |
| `PATCH /processes/{id}`                                                 | `processes:update`                                                          | Nome e descrição, com `If-Match`; `409 name_taken`                                                                                                                                                                                                                     |
| `POST /processes/{id}/archive`, `POST /processes/{id}/restore`          | `processes:update`                                                          | Arquiva e restaura, com `If-Match`                                                                                                                                                                                                                                     |
| `POST /processes/{id}/duplicates`                                       | `processes:create`                                                          | Cópia com `(cópia N)` e o rascunho copiado; `Idempotency-Key` obrigatória                                                                                                                                                                                              |
| `GET`, `PUT /processes/{id}/draft`                                      | `processes:read`, `processes:update`                                        | O rascunho corrente (`ETag` é o id da revisão) e a gravação da revisão seguinte, com `If-Match`                                                                                                                                                                        |
| `GET /processes/{id}/draft/revisions`                                   | `processes:read`                                                            | O histórico, da revisão mais nova para a mais antiga                                                                                                                                                                                                                   |
| `GET /node-types`                                                       | `processes:read`                                                            | O catálogo dos 22 tipos de nó (versão 10), com portas e campos                                                                                                                                                                                                         |
| `POST /processes/{id}/validations`                                      | `processes:read`                                                            | `{ issues, levels }` do documento no corpo, sem gravar                                                                                                                                                                                                                 |
| `GET /processes/{id}/comparisons?from=&to=`                             | `processes:read`                                                            | O que mudou entre `draft` ou o número de uma versão                                                                                                                                                                                                                    |
| `POST /processes/{id}/simulations`                                      | `processes:read`                                                            | Simula o documento do corpo etapa a etapa (`{ document, input, answers }`): trilha, etapas abertas e problemas por nó, sem estado no servidor                                                                                                                          |
| `POST /processes/{id}/versions`                                         | `processes:publish`                                                         | Publica a revisão do `If-Match`, gravando a semântica corrente na versão: `201`, `Location`; `Idempotency-Key` obrigatória; `422 invalid_graph`                                                                                                                        |
| `GET /processes/{id}/versions`, `GET /processes/{id}/versions/{number}` | `processes:read`                                                            | As versões (cada uma com a `semantics`) e, na de uma, o nome atual do processo, o grafo exato e as `operations`; abertas também ao client de máquina do `run`                                                                                                          |
| `POST /processes/{id}/versions/{number}/deactivation`                   | `processes:publish`                                                         | Tira a versão de novos inícios (`204`); ela continua legível                                                                                                                                                                                                           |
| `GET /activity-types`                                                   | `processes:read`                                                            | O catálogo das atividades automáticas, uma entrada por versão (`items`), com os campos do `packages/contracts/activities`, e as interfaces embutidas (`interfaces`)                                                                                                    |
| `GET /connections`, `POST /connections`                                 | `processes:read` ou `workspace:manage` (`GET`); `workspace:manage` (`POST`) | As conexões por nome (`items`), que o editor lista para escolher a conexão do bloco, e a criação (`201`, `Location`, `ETag`); `409 connection_name_taken`, `422 invalid_destination`                                                                                   |
| `GET /connections/{connectionId}`                                       | `processes:read` ou `workspace:manage`                                      | A conexão, sem o segredo (o `ETag` é a `revision`); aberta também ao client de máquina do `run`, com o escopo de leitura                                                                                                                                               |
| `PATCH /connections/{connectionId}`                                     | `workspace:manage`                                                          | Altera a conexão, com `If-Match`; campo ausente fica, `null` ou texto vazio tira o cabeçalho, texto vazio tira o segredo; o tipo não muda                                                                                                                              |
| `DELETE /connections/{connectionId}`                                    | `workspace:manage`                                                          | Tira a conexão e o segredo (`204`), com `If-Match`; `409 connection_in_use` quando uma versão publicada a usa                                                                                                                                                          |
| `GET /partners`, `POST /partners`                                       | `processes:read` ou `workspace:manage` (`GET`); `workspace:manage` (`POST`) | Os parceiros do workspace por tipo e nome (`items`), com o filtro `?type=entity` (empresa, o `PartnerEntity` do BPMN) ou `role` (papel, o `PartnerRole`); o `POST` cadastra um deles (`201`, `Location`, `ETag`), e o nome repetido no mesmo tipo volta `409 conflict` |
| `GET /partners/{partnerId}`                                             | `processes:read` ou `workspace:manage`                                      | O parceiro, com a descrição e os valores de extensão (`extensionElements`); o `ETag` é a `revision`; `usedBy` diz os processos com versão publicada que o usam                                                                                                         |
| `PATCH /partners/{partnerId}`                                           | `workspace:manage`                                                          | Altera nome, descrição e extensões, com `If-Match`; campo ausente fica, `null` tira a descrição ou as extensões, e o tipo não muda                                                                                                                                     |
| `DELETE /partners/{partnerId}`                                          | `workspace:manage`                                                          | Tira o parceiro e a reserva do nome (`204`), com `If-Match`; o parceiro em uso responde `409 partner_in_use`                                                                                                                                                           |

Toda rota `/v1` exige o access token (`Bearer`), validado pelo `quarkus-oidc` com o emissor, as chaves e os claims exigidos lidos da configuração; sem ele, `401`. O `client_id` do token é o do painel (a pessoa, com as permissões lidas no `access`) ou o do client de máquina do `run` ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), conferido pelo validador `TokenClients`: a máquina não vai ao `access`, tem só `processes:read` e só com o escopo `process-platform-services/processes.read`, e qualquer rota fora da leitura de versões e da leitura de uma conexão recusa o token dela com `403 forbidden` (`MachineCallers`, pelas rotas marcadas com `@OpenToMachine`). A mudança sem `If-Match` responde `428`, e com revisão velha, `412` (no rascunho, com o `ETag` da corrente). O `ETag` sai entre aspas.

## Semântica da versão

Toda versão publicada leva o atributo `semantics`, um inteiro fora do grafo e do hash dele ([ADR 0043](../../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). A publicação grava a semântica corrente (hoje 5); a versão gravada antes do atributo é lida como 1. O worker do `run` lê o valor junto com o grafo para decidir como executar: na semântica 1, o temporizador e a espera por evento abrem tarefa de uma pessoa; na 2, o temporizador espera sozinho, a espera por evento espera um sinal e o subprocesso que chama uma versão publicada vira execução filha, com a própria execução, e não roda embutido na mãe; na 3, além disso, a tarefa automatizada e o envio de mensagem com atividade escolhida executam a atividade do catálogo no worker de atividades, e o resultado da etapa é a saída da atividade ([ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)); na 4, além disso, os eventos do BPMN executam: o erro e a escalação são lançados, sobem entre os escopos e são capturados na borda, a falha definitiva de uma atividade vira um erro capturável, o sinal é difundido e capturado, e a mensagem declarada é enviada e recebida, pelo nome e pelas chaves de correlação que o processo declara, aprendidas das mensagens ou calculadas pelos dados dele ([ADR 0057](../../../docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md)); na 5, além disso, a borda de tempo dispara sozinha, com o relógio armado no começo da atividade, e a borda que interrompe tira a atividade inteira, com todos os itens do "para cada" e a execução filha. O subprocesso desenhado no próprio bloco segue embutido em todas. A simulação usa a semântica corrente e continua percorrendo a versão chamada por dentro, também na 2 e na 3; na 3, a etapa que executa a atividade pede o resultado pelas propriedades da saída dela.

A validação avisa, sem bloquear a publicação, quando o temporizador de data tem data e hora sem o fuso (`until-without-offset`): o valor é lido como horário UTC, e salvar o rascunho de novo grava o fuso do navegador.

## Campos do catálogo e validação do controle da execução

Os campos do catálogo que o controle da execução usa ([ADR 0043](../../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)) e as regras de validação que são só do Java, sem par no painel:

| Campo                                   | Em quê                                                                                | O que faz                                                                                                                                                                           | Validação                                                                 |
| --------------------------------------- | ------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| `onExpiry` e `expiryAssignee`           | tarefa humana e aprovação, depois de `dueIn`                                          | O que o prazo vencido faz: `expired-path` (padrão), `open-incident` ou `reassign` (com o responsável em `expiryAssignee`); a saída `expired` só existe com `dueIn` e `expired-path` | `invalid-on-expiry`, `invalid-expiry-assignee`, `missing-expiry-assignee` |
| `cancelPropagation`                     | subprocesso, depois de `called`                                                       | O que a execução filha faz quando a mãe é cancelada: `cancel` (padrão) ou `let-finish`                                                                                              | `invalid-cancel-propagation`                                              |
| `compensation` e `compensationAssignee` | tarefa humana, aprovação, tarefa automatizada e envio de mensagem, depois de `fields` | O que desfazer, em até 500 caracteres, e quem desfaz (ausente vale o responsável do cartão), quando a execução é cancelada                                                          | `compensation-too-long`, `invalid-compensation-assignee`                  |

O limite de 5 níveis de subprocesso chamado (`call-too-deep`) vale também no desenho principal: recusa o subprocesso da raiz cujo canvas passa de 5 níveis.

## Conexões e segredo

A conexão ([ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)) tem nome único no workspace (até 80 caracteres, sem diferenciar maiúsculas), tipo (`http` ou `email`, que não muda depois de criada), destino (no HTTP, um endereço `http://` ou `https://` com o servidor, sem usuário, consulta nem fragmento, só nas portas 80 e 443; no e-mail, o endereço que recebe as respostas das mensagens, porque o remetente é sempre o da plataforma e não é configurado no `process`), capacidade de 1 a 100 chamadas simultâneas (padrão 5), limite de 1 a 600 chamadas por minuto (`ratePerMinute`, padrão 60, conferido pelo worker), só no HTTP, os nomes dos cabeçalhos de idempotência e de autenticação e, só no e-mail, a lista opcional de domínios de destinatário permitidos (`allowedRecipientDomains`, até 20 nomes de domínio, guardados em minúsculas e sem repetição; vazia aceita qualquer destinatário). Porta fora de 80 e 443 é `422 invalid_destination`. A alteração e a remoção exigem o `If-Match` com a `revision` lida, como as rotas de processo (`428` sem ele, `412` com revisão velha, inclusive quando outro pedido gravou entre a leitura e a gravação). No `PATCH`, os domínios ausentes ficam como estão, e `null` ou `[]` os tiram.

O segredo é só de escrita: vai no `POST` ou no `PATCH` (campo `secret`), exige o cabeçalho de autenticação (e o cabeçalho exige o segredo) e nunca volta em resposta, log ou mensagem de erro; a resposta diz só `secretConfigured`. Ele só viaja cifrado: a conexão com segredo exige destino `https://` (`422 invalid_destination`). O segredo com quebra de linha ou outro caractere de controle é recusado na gravação. Trocar o servidor do destino (esquema, nome ou porta) de uma conexão com segredo exige, no mesmo `PATCH`, o segredo de novo ou `secret: ""` com o cabeçalho de autenticação vazio, que tiram o segredo: sem isso, quem altera mandaria o segredo guardado a outro servidor. As recusas do segredo são `400 invalid_input` com o campo `secret` em `fields`.

No ambiente local, a propriedade `process.connections.local-destinations` (variável `PROCESS_CONNECTIONS_LOCAL_DESTINATIONS`, ligada só pelo stage `local` do `serverless.yml` e nos testes) libera a porta fora de 80 e 443 e o segredo em `http://`, para os destinos de teste, como o Floci e o servidor simulado.

O segredo mora no Secrets Manager com o nome `<prefixo><workspaceId>/<connectionId>`, e o valor guardado é o texto do cabeçalho de autenticação. O prefixo vem do SSM (`process/connections-secret-prefix/name`, da camada de dados), e a role do serviço só cria, troca e apaga segredos nele (`process/connections-secret-prefix/arn`); quem lê é o worker que faz a chamada. Como o cofre não entra na transação do DynamoDB, o segredo novo vai ao cofre antes da conexão, e o tirado sai depois dela: a conexão nunca diz ter um segredo que não existe. Na criação, se a conexão não grava, o segredo volta a sair; o `DELETE` apaga o segredo sem janela de recuperação.

A publicação grava, na mesma transação da versão, o índice de uso de cada conexão que a versão usa: o item de uso e a marca `inUse` na conexão, que exige a conexão existente (`409 conflict` na publicação, se ela saiu no meio) e impede o `DELETE` dela (`409 connection_in_use`). As conexões da versão vêm de `VersionConnections.of`: as dos blocos com atividade do catálogo e conexão escrita, também nos canvas internos dos subprocessos.

## Blocos de atividade

Na semântica 3, a tarefa automatizada e o envio de mensagem guardam a atividade (`activityType`, `<nome>.v<versão>`), a conexão (`connectionId`) e uma expressão por campo da entrada (`inputMappings`) ([ADR 0044](../../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)). A validação e a publicação recusam, pelas regras da lib [`process-graph`](../../../packages/process-graph/README.md): bloco sem atividade (`activity-missing`), com atividade fora do catálogo (`activity-unknown`) ou, no envio de mensagem, com atividade que não é de mensagem (`activity-not-message`); bloco sem conexão (`connection-missing`); campo obrigatório da entrada sem expressão (`activity-input-missing`), expressão de campo que a atividade não tem (`activity-input-unknown`) e duas expressões para o mesmo campo (`activity-input-repeated`). O serviço confere também a escrita e os dados lidos de cada expressão da entrada, como nas entradas do subprocesso (`activity-input-expression`). Os problemas de um campo da entrada levam o nome do campo em `itemId` e `inputMappings` em `field`.

A conexão escolhida é lida do workspace antes da validação, na rota de validação e na publicação, e precisa existir nele (`connection-unknown`, também para a conexão de outro workspace) e ser do tipo de conexão da atividade (`connection-type-mismatch`). O problema do bloco de um canvas interno fica no nível dele e entra no resumo `inner-issues` do subprocesso, como os demais.

No bloco que executa a atividade, os campos a preencher desenhados (`fields`), o sistema, o destinatário e o canal ficam só como descrição: as regras deles e os avisos `incomplete-system`, `incomplete-recipient` e `incomplete-channel` não se aplicam, e as etapas seguintes leem o resultado pelas propriedades da saída da atividade (`etapas.<bloco>.<propriedade>`). O catálogo de atividades vem do `packages/contracts`, copiado para o classpath no build, e serve à rota `GET /activity-types`, à validação e à simulação.

## Interfaces e operações

O processo declara as interfaces de serviço dele em `declarations.interfaces`, cada uma com as operações (mensagem de entrada, mensagem de saída opcional e erros), e diz em `supportedInterfaceRefs` as que ele mesmo oferece. A tarefa automatizada, o envio de mensagem, a "Receber mensagem" e a definição de evento de mensagem escolhem a operação em `operationRef`; sem a escolha vale uma embutida, a da atividade ou a da mensagem na plataforma (lib [`process-graph`](../../../packages/process-graph/README.md)).

A validação e a publicação recusam:

- **na interface e na operação**: nome que falta ou se repete (`missing-interface-name`, `repeated-interface-name`, `missing-operation-name`, `repeated-operation-name`), interface sem operação (`interface-without-operations`), id na forma reservada `<nome>.v<versão>` (`reserved-interface-id`, `reserved-operation-id`), mensagem de entrada que falta (`missing-operation-input`), mensagem ou erro que não existe (`unknown-operation-input`, `unknown-operation-output`, `unknown-operation-error`) e erro repetido (`repeated-operation-error`);
- **nas interfaces oferecidas**: a que não existe (`unknown-supported-interface`) e a repetida (`repeated-supported-interface`);
- **no bloco e na definição de evento**: operação que não existe (`unknown-operation`), a de uma atividade onde só cabe mensagem (`operation-not-message`), a da plataforma na tarefa automatizada (`operation-not-callable`), a de uma atividade que o bloco não executa (`operation-activity-mismatch`) e a mensagem que não é a da operação (`operation-message-mismatch`): no envio, a de entrada; no recebimento, a de saída ou a de entrada;
- **no contrato com a atividade que o bloco executa**: o campo de mesmo nome com outro tipo (`operation-input-type`, `operation-output-type`). O campo que a atividade não tem (`operation-input-uncovered`, `operation-output-uncovered`) e o erro que ela não devolve (`operation-error-not-returned`) são avisos.

A leitura da versão publicada diz em `operations` a operação de cada bloco: o caminho dele (`path`, os ids dos subprocessos), a definição de evento, a interface, a operação e se o autor a escolheu (`chosen`). Ela é calculada na leitura e fica fora do hash. A `GET /activity-types` traz as duas interfaces embutidas: `catalog.activities.v1`, com cada atividade como operação (entrada, saída e códigos de falha), e `platform.messages.v1`, sem operações na resposta, porque as dela são do processo, uma por mensagem declarada.

## Eventos de borda

O evento de borda é o nó `exception` preso a uma atividade em `parentId`; toda atividade o aceita. Ele captura as definições de `eventDefinitions` e `eventDefinitionRefs` (erro, escalação, sinal, mensagem ou tempo) e interrompe a atividade, a não ser que `interrupting` seja `false` (lib [`process-graph`](../../../packages/process-graph/README.md)). O formato antigo, com `exceptionTrigger` e `timeout`, continua lido. A decisão está no [ADR 0060](../../../docs/adr/0060-eventos-de-borda.md).

A validação e a publicação recusam:

- **na borda**: a que não está presa a uma atividade (`detached-exception`), a que não diz o evento (`boundary-without-definition`) e a que captura a mesma declaração de outra borda da atividade quando uma das duas interrompe (`repeated-boundary-declaration`);
- **na definição de tempo**: sem data nem duração (`timer-without-time`), com mais de um dos três campos (`timer-with-many-times`), com a repetição, que ainda não executa (`timer-cycle-unsupported`), a segunda definição de tempo da mesma borda (`repeated-timer-definition`), o texto constante que não é ISO 8601 (`timer-not-iso`) e a expressão que não se lê (`timer-expression`).

A validação avisa, sem bloquear, quando o caminho de uma borda que não interrompe volta ao fluxo principal (`boundary-path-rejoins`): o que vem depois pode executar mais de uma vez.

A simulação arma os mesmos relógios da execução: a etapa aberta os mostra em `boundaryTimers`, e a resposta `{ "type": "deadline", "step", "exception" }` faz um deles vencer. A pessoa não aciona a borda de tempo (`by-clock-only`).

## Erros

O corpo comum dos serviços (`AGENTS.md` de `apps/backend`), `{"error":{"code","message","requestId"}}` com `fields` só em `invalid_input`, é escrito pela lib [`rest-errors`](../../../packages/rest-errors/README.md) ([ADR 0034](../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O `ErrorMapper` do serviço só traduz os `code` do núcleo (`ProcessError`): `invalid_input` (400), `forbidden` (403), `not_found` (404), `conflict`, `name_taken`, `revision_already_published` e `idempotency_key_reused` (409), `precondition_failed` (412), `invalid_graph` (422, com a lista `issues` dentro de `error`) e `precondition_required` (428); nas conexões, `connection_not_found` (404), `connection_name_taken` e `connection_in_use` (409) e `invalid_destination` (422). A entrada inválida e a falha inesperada ficam com a lib; a falha inesperada vira `internal` (500) e vai para o log uma vez. O `401` vem do `quarkus-oidc`, sem corpo, como no `access`.

## Contrato

O OpenAPI é gerado das rotas e versionado em `openapi/openapi.yaml` ([ADR 0031](../../../docs/adr/0031-contratos-entre-linguagens.md)); o `openapi.json` sai junto e fica fora do git. Só o build grava o contrato (`pnpm nx build process`); os testes não gravam, porque o gerariam com o emissor de teste. O `GatewayRoutesParityTest` confere que cada operação do contrato tem um evento `httpApi` no `serverless.yml`, e que cada evento tem uma operação. O `OpenApiResponsesTest` confere cada resposta de sucesso e uma amostra por status de erro contra este arquivo, com os esquemas fechados em memória: o campo que o contrato não lista reprova a resposta.

## Configuração

| Variável                            | Para quê                                                                                                              |
| ----------------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| `PROCESS_OIDC_URL`                  | Endereço pelo qual o serviço alcança o emissor                                                                        |
| `PROCESS_JWT_ISSUER`                | Emissor esperado no `iss` do token                                                                                    |
| `PROCESS_JWT_CLIENT_ID`             | `client_id` do painel aceito no token                                                                                 |
| `PROCESS_MACHINE_CLIENT_ID`         | `client_id` do client de máquina do `run`, que lê versões e conexões (SSM `run/cognito-client/id`)                    |
| `PROCESS_WORKER_CLIENT_ID`          | `client_id` do client do `activity-worker`, que só lê conexões (SSM `activity-worker/cognito-client/id`)              |
| `PROCESS_TABLE_NAME`                | Tabela do serviço (L2, pelo SSM)                                                                                      |
| `PROCESS_DRAFTS_BUCKET`             | Bucket dos rascunhos (L2, pelo SSM)                                                                                   |
| `PROCESS_S3_PATH_STYLE`             | Endereço do bucket por caminho (Floci)                                                                                |
| `PROCESS_ACCESS_URL`                | Endereço do `access`, consultado a cada pedido                                                                        |
| `PROCESS_CONNECTIONS_SECRET_PREFIX` | Prefixo dos segredos das conexões no Secrets Manager, terminado em `/` (SSM `process/connections-secret-prefix/name`) |
| `LOG_LEVEL`                         | Nível do log (padrão `INFO`)                                                                                          |
| `OTEL_EXPORTER_OTLP_ENDPOINT`       | Opcional: endereço do Collector (OTLP sobre HTTP); vazio desliga o trace                                              |

A aplicação HTTP usa a lib `tracing` ([ADR 0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, o pedido continua o trace de quem chamou, o repassa ao `access`, e o log leva `mdc.traceId` e `mdc.spanId`; `/health` fica sem span. As chamadas ao DynamoDB, ao S3 e ao Secrets Manager entram no mesmo trace. O pedido recusado leva o código em `mdc.code` da `request_completed` e conta na medida `RequestRefusals`, com `code`, `status` e `route`.

## Dados

Desenho da tabela do serviço. Ela é criada pelo Terraform na camada de dados (`infra-local-data`), e o serviço a lê pelo SSM (`process/table/name` e `process/table/arn`); o bucket dos rascunhos também é da camada de dados (`process/drafts-bucket/name` e `arn`). Toda chave começa pelo workspace ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); `<ws>` é o id dele, e `<n>` é um número com zeros à esquerda (10 dígitos), para a ordem do texto ser a ordem do número.

| Item                | `pk`                                  | `sk`                     | `gsi1pk`                                  | `gsi1sk`                       |
| ------------------- | ------------------------------------- | ------------------------ | ----------------------------------------- | ------------------------------ |
| Definição           | `WS#<ws>#PROCESS#<id>`                | `PROCESS`                | `WS#<ws>#PROCESSES#ACTIVE` ou `#ARCHIVED` | `NAME#<nome>#<id>`             |
| Nome da definição   | `WS#<ws>#PROCESSNAME#<nome>`          | `NAME`                   |                                           |                                |
| Revisão do rascunho | `WS#<ws>#PROCESS#<id>`                | `REVISION#<n>`           |                                           |                                |
| Versão publicada    | `WS#<ws>#PROCESS#<id>`                | `VERSION#<n>`            |                                           |                                |
| Revisão publicada   | `WS#<ws>#PROCESS#<id>`                | `PUBLISHED#<revisionId>` |                                           |                                |
| Idempotência        | `WS#<ws>#IDEMPOTENCY#<autor>#<chave>` | `RECEIPT`                |                                           |                                |
| Conexão             | `WS#<ws>#CONNECTION#<id>`             | `CONNECTION`             | `WS#<ws>#CONNECTIONS`                     | `NAME#<nome>#<id>`             |
| Nome da conexão     | `WS#<ws>#CONNECTIONNAME#<nome>`       | `NAME`                   |                                           |                                |
| Uso da conexão      | `WS#<ws>#CONNECTION#<id>`             | `USAGE#<processo>#<n>`   |                                           |                                |
| Parceiro            | `WS#<ws>#PARTNER#<id>`                | `PARTNER`                | `WS#<ws>#PARTNERS`                        | `TYPE#<tipo>#NAME#<nome>#<id>` |
| Nome do parceiro    | `WS#<ws>#PARTNERNAME#<tipo>#<nome>`   | `NAME`                   |                                           |                                |
| Uso do parceiro     | `WS#<ws>#PARTNER#<id>`                | `USAGE#<processo>#<n>`   |                                           |                                |

- **Partição da definição**: a definição, as revisões do rascunho e as versões ficam juntas, e o histórico é uma `Query` só. O item `PROCESS` guarda nome, descrição, se está arquivada, a revisão corrente do rascunho (`draftRevisionId`, `draftRevisionNumber`, autor, instante e resumo do grafo, o ponteiro), o número da última versão, `updatedAt` e `revision`, a versão gravada que o `If-Match` confere. O `gsi1` tem uma partição para as definições ativas e outra para as arquivadas, o que dá página exata sem filtro; arquivar e restaurar trocam a partição. `<nome>` nas chaves é o nome sem caixa, como o painel compara.
- **Nome único**: o item do nome reserva o nome no workspace, contando as definições arquivadas; criar, renomear e duplicar gravam a definição e o nome numa transação, com a condição de o nome não existir.
- **Rascunho**: cada gravação grava o grafo num objeto novo e imutável do bucket (`<ws>/<id>/revisions/<id da revisão>.json`, o documento do editor inteiro, com a apresentação; a chave leva o id, e não o número, para duas gravações simultâneas sobre a mesma revisão nunca sobrescreverem o objeto uma da outra) e, numa transação, o item da revisão e o ponteiro da definição, com a condição de a revisão corrente ser a do `If-Match` ([ADR 0039](../../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O objeto gravado sem o ponteiro (transação recusada) fica órfão e não é lido por ninguém.
- **Versão**: guarda o número, o hash do grafo, a revisão de origem (cujo objeto imutável é o grafo da versão, sem cópia), o autor, o instante, se está ativa e a `semantics` (a versão sem o atributo é da semântica 1). A publicação grava a versão, o item da revisão publicada (condição de não existir: a mesma revisão não vira duas versões) e o número da última versão na definição, numa transação.
- **Conexão**: o item guarda tipo, destino, capacidade, cabeçalhos, `secretConfigured`, `createdAt`, `updatedAt` e `revision`, que a alteração confere; nunca o segredo. Criar grava a conexão e o nome numa transação (condição de nenhum dos dois existir), renomear troca o item do nome, e tirar apaga os dois com a condição de a conexão não ter `inUse`. O `gsi1` lista as conexões do workspace por nome. O item de uso (`processId` e `version`) fica na partição da conexão.
- **Idempotência**: o recibo da chave guarda a resposta da primeira execução e expira pelo TTL (`expiresAt`), como no `board` ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). Não há outbox: a publicação não emite evento enquanto não houver consumidor.

## Estrutura

São dois projetos Gradle, que viram dois projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`:

- `process-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O erro do serviço, `ProcessError`, com `code` estável, fica na raiz do núcleo; as camadas `domain/model`, `domain/port/out` (as portas `Grants`, `Definitions`, `DraftDocuments`, `Versions`, `Receipts`, `Connections`, `ConnectionSecrets` e `ActivityCatalog`) e `application/service` (um caso de uso por classe) ficam direto no pacote do núcleo (`dev.processplatform.process.core`). O que é só da modelagem (rascunho, revisões, publicação, simulação e validação do desenho) fica aqui e usa o grafo da `process-graph`. Os fakes em memória das portas ficam nos test fixtures do núcleo e servem aos testes dos dois projetos.
- `process` (`src/`): a aplicação Quarkus. Os recursos JAX-RS, a tradução do documento do editor no núcleo (`ProcessDocuments`, sobre a lib `process-document`) e a tradução de erro ficam em `adapters/in/rest`; o DynamoDB (cliente de baixo nível, em transações condicionais), o S3, o Secrets Manager dos segredos das conexões e o catálogo de atividades que o build copia de `packages/contracts/activities` para o classpath (`contracts/activities/`, com o índice `index.txt`), em `adapters/out/persistence`; a consulta de permissões ao `access`, em `adapters/out/rest`; e a montagem dos casos de uso, em `config`, que também produz o `ExpressionEngine` com o `CelExpressionEngine` da lib `process-cel`.

O grafo, o interpretador, o leitor do documento do editor e o adaptador do CEL moram em três libs de `packages/`, que o worker do `run` também usa ([ADR 0039](../../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)):

- [`process-graph`](../../../packages/process-graph/README.md): o grafo, os 20 tipos de nó e o catálogo, o compilador e o interpretador puro da execução (`RunCompiler`, `Interpreter` e as classes `Run*`) e a porta `ExpressionEngine`. É Java puro, sem dependência de produção.
- [`process-document`](../../../packages/process-document/README.md): o leitor e o escritor do documento do editor (`GraphDocument`), que recusa a estrutura quebrada com `InvalidDocument`; o `process` a traduz em `invalid_input`.
- [`process-cel`](../../../packages/process-cel/README.md): o adaptador `CelExpressionEngine` da porta, com o `dev.cel:cel`, e os testes de conformidade do dialeto.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :process:quarkusBuild -Pruntime=container
```

O artefato de container roda no Floci, e não no host ([ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)): com imagem, ele entra no env `infra-local-services` (registro em `infra/terraform/envs/local/services/services.auto.tfvars`) e sobe por `pnpm nx docker:run process`.

## Comandos

```bash
pnpm nx run-many -t test -p process process-core process-graph process-cel
pnpm nx run-many -t spotlessCheck -p process process-core process-graph process-cel
pnpm nx build process     # zip JVM, para o Floci
pnpm nx deploy process    # deploy no Floci
pnpm nx smoke process     # health, 401 sem token e 200 com token de verdade, no Floci
./gradlew -Pruntime=container :process:flociTest   # a persistência contra o Floci (tag `floci`)
```

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :process:resolveAndLockAll :process-core:resolveAndLockAll :process-graph:resolveAndLockAll :process-cel:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :process:resolveAndLockAll --write-locks
```
