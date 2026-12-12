# task

Serviço de tarefas humanas: caixa de tarefas, assumir e decidir ([ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), em Java 21 com Quarkus, acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Hoje o serviço tem a tarefa humana mínima de uma etapa de execução ([ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)): a tarefa nasce do `task.dispatched.v1` que o `run` publica, é bloqueada, liberada, devolvida à decisão, superada ou fechada pelas mensagens da execução (funções do [`task-consumer`](./consumer/README.md)) e é decidida pela pessoa nesta API, que grava o `task.decided.v1` para o `run` e o `board`, ou pelo pedido de conclusão do `board` (`task.completion-requested.v1`), quando a pessoa leva para a coluna de conclusão o cartão filho que executa a etapa. Cada tarefa tem um responsável (uma pessoa, um papel do workspace ou qualquer membro com a permissão), pode ser assumida por quem responde por ela e tem o prazo que o `run` calculou; a pessoa vê a própria caixa de tarefas e quem distribui as tarefas (`tasks:assign`) as reatribui.

## Rotas

| Rota                                                                | Permissão                                                                   | O que faz                                                                                                                                                                                                                                                                           | Erros                                                                                                                                                                                         |
| ------------------------------------------------------------------- | --------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /health`                                                       | nenhuma                                                                     | Health, sem token                                                                                                                                                                                                                                                                   |                                                                                                                                                                                               |
| `GET /v1/workspaces/{workspaceId}/me/tasks?state=&cursor=`          | `tasks:read`                                                                | A caixa de quem pede: página de 20 tarefas (`items`, `nextCursor`) da própria pessoa, de cada papel que ela tem agora e sem responsável, num estado ou em todos, pelo estado e da aberta há mais tempo para a mais nova                                                             | `400 invalid_input` (estado desconhecido, cursor de outra lista), `403`                                                                                                                       |
| `GET /v1/workspaces/{workspaceId}/tasks?state=&boardId=&cursor=`    | `tasks:read`                                                                | Página de 20 tarefas do workspace ou, com `boardId`, do quadro (a visão "Etapas"), só as que a pessoa vê, num estado ou em todos, na mesma ordem                                                                                                                                    | `400 invalid_input`, `403`                                                                                                                                                                    |
| `GET /v1/workspaces/{workspaceId}/tasks/{taskId}`                   | `tasks:read`                                                                | A tarefa: execução, cartão, quadro, processo e versão, etapa, estado, o que dá para fazer nela, a decisão, o responsável, quem a assumiu e o prazo, sem dado técnico do motor                                                                                                       | `403`, `404 not_found` (também a que a pessoa não vê)                                                                                                                                         |
| `POST /v1/workspaces/{workspaceId}/tasks/{taskId}/claims`           | `tasks:complete` e responder pela tarefa                                    | Assume a tarefa; `200` com a tarefa como ficou; assumir de novo a que já é da pessoa não muda nada                                                                                                                                                                                  | `400`, `403 forbidden`, `403 not_eligible`, `404`, `409 task_already_claimed`, `409 task_expired`, `409 task_superseded`, `409 task_closed`, `409 idempotency_key_reused`, `409 conflict`     |
| `DELETE /v1/workspaces/{workspaceId}/tasks/{taskId}/claims/current` | `tasks:complete` e ter assumido                                             | Devolve a tarefa; `200` com a tarefa como ficou; a que ninguém assumiu fica como está                                                                                                                                                                                               | `400`, `403 forbidden`, `403 not_assignee`, `404`, `409 task_closed`, `409 task_superseded`, `409 task_expired`, `409 idempotency_key_reused`, `409 conflict`                                 |
| `POST /v1/workspaces/{workspaceId}/tasks/{taskId}/assignments`      | `tasks:assign`                                                              | Troca o responsável (`{"kind":"person"\|"role","id"}` ou `{"kind":"anyone"}`) e solta a tarefa de quem a tinha assumido; `200` com a tarefa como ficou                                                                                                                              | `400 invalid_input`, `403`, `404`, `409 task_closed`, `409 task_superseded`, `409 task_expired`, `409 idempotency_key_reused`, `409 conflict`, `422 assignee_not_member`                      |
| `POST /v1/workspaces/{workspaceId}/tasks/{taskId}/decisions`        | `tasks:complete`, responder pela tarefa e ela livre ou assumida pela pessoa | Decide a tarefa (`complete`, `choose` ou `raise`, com saídas, valores, nota e exceção) e grava o `task.decided.v1` na mesma transação; decidir assume a tarefa; a exceção não interruptiva deixa a tarefa aberta (o recibo diz `open`); `202` com o recibo e o `Location` da tarefa | `400 invalid_input`, `403 forbidden`, `403 not_assignee`, `404`, `409 task_closed`, `409 task_superseded`, `409 task_expired`, `409 run_paused`, `409 idempotency_key_reused`, `409 conflict` |

- O `taskId` é o da ativação, `<runId>.<activationId>`, com ponto, que nunca pede codificação no caminho.
- Parâmetro da lista vazio é o mesmo que ausente; os estados são `open`, `blocked` (a execução está pausada), `decided` (à espera do processo), `superseded` (o processo recusou a decisão ou a etapa fechou sem ela), `closed` (a execução terminou) e `expired` (o prazo venceu antes da decisão). As listas são eventuais: a tarefa aberta agora pode demorar um instante a aparecer.
- **Quem vê e quem responde**: responde pela tarefa quem é a pessoa dela, quem tem o papel dela agora (os papéis vêm do `access` a cada pedido, então o papel ganho ou perdido vale no pedido seguinte) ou qualquer membro, na tarefa sem responsável. Vê a tarefa quem responde por ela ou quem tem `tasks:assign`; a lista do workspace é filtrada página a página, e uma página pode vir com menos tarefas, até nenhuma, e ainda ter a seguinte. A caixa (`/me/tasks`) lê o índice por responsável e junta as tarefas da pessoa, de cada papel e as sem responsável; o papel ganho entre duas páginas entra a partir das tarefas mais antigas dele, e o perdido sai.
- **Assumir, devolver e reatribuir**: de duas pessoas assumindo ao mesmo tempo, uma vence e a outra recebe `409 task_already_claimed`. Só quem assumiu devolve. Reatribuir solta a tarefa; a pessoa escolhida precisa participar do workspace agora (o `access` responde se ela é membro), e o papel não é conferido. O responsável no corpo e na resposta é `{"kind":"person"|"role"|"anyone","id"}`, com `id` nulo em `anyone`; quem assumiu é `{"personId","claimedAt"}`, e o prazo, `dueAt` (ISO 8601), nulos quando não há.
- Toda escrita (decisão, assumir, devolver e reatribuir) exige `Idempotency-Key` (de 1 a 128 caracteres ASCII visíveis). A repetição com a mesma chave e o mesmo pedido devolve a mesma resposta, sem gravar de novo; com outro pedido, `409 idempotency_key_reused` ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). Cada valor da decisão é texto, número, booleano ou nulo.
- O recibo traz a tarefa, o estado (`decided`, ou `open` na exceção não interruptiva, que deixa a etapa aberta), a decisão gravada e `delivery: pending`: o processo aplica a decisão depois e, se a recusar, a tarefa volta à decisão (execução pausada, ou decisão que não cabe na etapa, com o texto da recusa em `rejection`, até a pessoa decidir de novo) ou fica superada; o estado de agora fica em `GET .../tasks/{taskId}`.
- A tarefa mostra o tipo do nó (`nodeKind`: os seis que esperam uma pessoa e os quatro que uma pessoa resolve até a execução real deles, `automated-task`, `send-message`, `timer` e `wait-event`) e, em cada exceção, se ela encerra a etapa (`interrupting`), e os valores com que os campos começam (`initialValues`, pelo id do campo: o texto do campo ou a marca da caixa, calculados pelo interpretador; `{}` quando nenhum foi calculado). A etapa que fecha sem a decisão da pessoa (`task.withdrawn.v1`) deixa a tarefa superada.
- Duas pessoas decidindo ao mesmo tempo: uma vence, e a outra recebe `409 task_closed`. A decisão confere primeiro o que não muda mais e depois o que pode mudar: a tarefa vencida ou com o prazo passado recusa com `409 task_expired`, a superada com `409 task_superseded`, a decidida ou fechada com `409 task_closed`, quem não responde por ela ou não a assumiu, quando outra pessoa assumiu, com `403 not_assignee`, e a bloqueada pela pausa com `409 run_paused`.

Toda rota `/v1` exige o access token (`Bearer`), validado pelo `quarkus-oidc` com o emissor, as chaves e os claims exigidos lidos da configuração ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); sem ele, `401`.

## Erros

O corpo comum dos serviços (`AGENTS.md` de `apps/backend`), `{"error":{"code","message","requestId"}}` com `fields` só em `invalid_input`, é escrito pela lib [`rest-errors`](../../../packages/rest-errors/README.md) ([ADR 0034](../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O `ErrorMapper` do serviço só traduz os `code` do núcleo (`TaskError`): `invalid_input` (400), `forbidden`, `not_eligible` e `not_assignee` (403), `not_found` (404), `conflict`, `task_closed`, `task_superseded`, `task_expired`, `task_already_claimed`, `run_paused` e `idempotency_key_reused` (409) e `assignee_not_member` (422). A entrada inválida e a falha inesperada ficam com a lib; a falha inesperada vira `internal` (500) e vai para o log uma vez. O `401` vem do `quarkus-oidc`, sem corpo, como no `access`.

## Contrato

O OpenAPI é gerado das rotas e versionado em `openapi/openapi.yaml` (o BFF confere a lista das rotas dele contra este arquivo) ([ADR 0031](../../../docs/adr/0031-contratos-entre-linguagens.md)); o `openapi.json` sai junto e fica fora do git. Só o build grava o contrato (`pnpm nx build task`); os testes não gravam, porque o gerariam com o emissor de teste.

## Configuração

| Variável             | Para quê                                       |
| -------------------- | ---------------------------------------------- |
| `TASK_OIDC_URL`      | Endereço pelo qual o serviço alcança o emissor |
| `TASK_JWT_ISSUER`    | Emissor esperado no `iss` do token             |
| `TASK_JWT_CLIENT_ID` | `client_id` exigido no token                   |
| `TASK_TABLE_NAME`    | Tabela do serviço (SSM `task/table/name`)      |
| `TASK_ACCESS_URL`    | Endereço do `access`, consultado a cada pedido |
| `LOG_LEVEL`          | Nível do log (padrão `INFO`)                   |

As permissões da pessoa vêm do `GET /me` do `access`, com o `Bearer` dela, a cada pedido ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), e os papéis dela, ou se a pessoa escolhida na reatribuição participa do workspace, do `GET /workspaces/{workspaceId}/members/{personId}` (a porta `People`; `404` é "não participa"), só quando a resposta depende deles e uma vez por pedido. As duas consultas têm o mesmo prazo (1 s para conectar e 5 s para responder) e cabem nos 29 s da função; a falha do `access` vira `500 internal`. A role da função lê a tarefa e os índices `gsi1`, `gsi2` e `gsi4` (`GetItem`, `Query`) e grava numa `TransactWriteItems` só de `Put` com condição (`PutItem`).

## Estrutura

São três projetos Gradle nesta pasta, que viram projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`, e a lib dos adaptadores da tabela:

- `task-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O erro do serviço, `TaskError`, com `code` estável, fica na raiz do núcleo; as camadas `domain/model`, `domain/port/out` e `application/service` ficam direto no pacote do núcleo (`dev.playground.task.core`).
- `task` (`src/`): a aplicação Quarkus. As rotas, os corpos, a conferência da chave de idempotência antes do caso de uso (`Commands`, com o hash do método, do caminho e do corpo em `IncomingRequest`) e a tradução de erro ficam em `adapters/in/rest`; as consultas ao `access` (`AccessGrants`, a porta `Grants`, e `AccessPeople`, a porta `People`), em `adapters/out/rest`; a configuração e a raiz de composição (`UseCases`), em `config`. As tarefas vêm da lib `task-persistence`, e `adapters/out/persistence` fica vazio.
- `task-consumer` (`consumer/`): a aplicação Quarkus de gatilhos não HTTP, só com `quarkus-amazon-lambda` e sobre o `task-core` ([ADR 0008](../../../docs/adr/0008-adapters-de-runtime.md) e [ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)): a função `commands` consome a fila de entrada do `task` e muda as tarefas pelas mensagens da execução, e o `publisher` e o `sweep` publicam a outbox ([README dele](./consumer/README.md)).
- `task-persistence` (`packages/task-persistence`): a lib dos adaptadores do DynamoDB (`DynamoTasks`, a porta `Tasks`, com o `CommandRecords`, o ponto único que junta o recibo da chave e a outbox à transação de cada gravação); a raiz de composição de cada aplicação produz o `TableName`, com o nome da tabela da própria configuração ([README da lib](../../../packages/task-persistence/README.md)).

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Dados

Desenho da tabela do serviço. Ela é criada pelo Terraform na camada de dados (`infra-local-data`), e o serviço a lê pelo SSM (`task/table/name`, `task/table/arn` e `task/table/stream-arn`). Os adaptadores da lib `task-persistence` gravam a tarefa, o índice das tarefas da execução, o recibo da chave e a outbox; a API os usa para listar, ler e decidir, e o `task-consumer`, para as mensagens da execução. Toda chave começa pelo workspace ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); `<ws>` é o id dele.

| Item               | `pk`                                  | `sk`            | `gsi1pk`        | `gsi1sk`                       | `gsi2pk`                        | `gsi2sk`                       | `gsi3pk`         | `gsi3sk`                | `gsi4pk`                         | `gsi4sk`                       |
| ------------------ | ------------------------------------- | --------------- | --------------- | ------------------------------ | ------------------------------- | ------------------------------ | ---------------- | ----------------------- | -------------------------------- | ------------------------------ |
| Tarefa             | `WS#<ws>#TASK#<taskId>`               | `TASK`          | `WS#<ws>#TASKS` | `<estado>#<abertaEm>#<taskId>` | `WS#<ws>#BOARD#<boardId>#TASKS` | `<estado>#<abertaEm>#<taskId>` |                  |                         | `WS#<ws>#ASSIGNEE#<responsável>` | `<estado>#<abertaEm>#<taskId>` |
| Tarefa da execução | `WS#<ws>#RUN#<runId>`                 | `TASK#<taskId>` |                 |                                |                                 |                                |                  |                         |                                  |                                |
| Idempotência       | `WS#<ws>#IDEMPOTENCY#<autor>#<chave>` | `TASK#<taskId>` |                 |                                |                                 |                                |                  |                         |                                  |                                |
| Outbox             | `WS#<ws>#OUTBOX#<eventId>`            | `EVENT`         |                 |                                |                                 |                                | `WS#<ws>#OUTBOX` | `<gravadoEm>#<eventId>` |                                  |                                |

- **Tarefa**: a tarefa humana de uma etapa ([ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), numa partição própria, lida pelo `taskId` sem decompô-lo. O item guarda `workspaceId`, `taskId`, `runId`, `activationId`, `cardId`, `boardId`, `processId` e `processVersion`, `step` e `stepName`, `state` (`open`, `blocked`, `decided`, `superseded`, `closed` ou `expired`), `runPaused` e `runVersion` (a pausa da execução e a revisão dela que a informou, para descartar a pausa ou a retomada mais velha), `openedAt` e `revision`, e em texto JSON `form` (o tipo do nó, a resolução, as saídas, as exceções, cada uma com `interrupting`, que falta nas gravadas antes da marca e conta como verdadeiro, os campos, na ordem da tela, e `initialValues`, que falta nas gravadas antes deles e conta como vazio) e `decided` (a ação, as saídas, os valores pelo id do campo, com o decimal sem passar por `double` e o valor recusado como nulo, a nota, a exceção, o autor e o instante), fora do item quando a tarefa não foi decidida, e `rejection`, o texto da última recusa `invalid_decision`, só quando há. Guarda também `assigneeKey`, a chave do responsável (`PERSON#<personId>`, `ROLE#<roleId>` ou `ANYONE`), `claimedBy` e `claimedAt`, quem assumiu e quando, e `dueAt`, o prazo, estes três só quando há; o item gravado antes deles lê como a tarefa sem responsável, sem quem a assumiu e sem prazo, e só entra no `gsi4` na gravação seguinte. A criação grava com a condição de a tarefa não existir, e as demais gravações com a condição de a revisão ainda ser a lida.
- **Tarefa da execução**: o índice das tarefas de cada execução, um item por tarefa na partição da execução, gravado na mesma transação que cria a tarefa. A pausa, a retomada e o fim da execução leem essa partição com leitura forte e depois cada tarefa, para a mensagem que chega logo depois da abertura achar a tarefa (o índice secundário é eventual).
- **`gsi1`**: as tarefas do workspace por estado e, dentro dele, pela abertura, com o id desempatando; **`gsi2`**: as do quadro, na mesma ordem; **`gsi4`**: as de cada responsável, na mesma ordem, uma partição por chave de responsável (cada tarefa tem um só, e a reatribuição troca a partição). A caixa da pessoa lê uma partição por chave (a pessoa, cada papel dela e `ANYONE`), até quatro de cada vez, e junta as páginas na ordem do índice, com um cursor que guarda a posição de cada partição. A lista de um estado é um `begins_with` na chave de ordenação, e o instante vai em largura fixa, para ordenar como texto.
- **Idempotência**: o recibo da chave do contexto de cada gravação, por autor, chave e tarefa, gravado na mesma `TransactWriteItems` com a condição de não existir ou ter expirado ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). A chave é a `Idempotency-Key` do pedido da API ou o `eventId` da mensagem consumida; o registro é por tarefa porque uma mensagem da execução muda todas as tarefas dela, cada uma na sua gravação. O item guarda `requestHash`, `outcome` (`CREATED` ou `CHANGED`), `result` (a imagem da tarefa gravada) e `expiresAt` (24 h). A repetição com o mesmo hash recebe a tarefa do recibo, sem efeito novo; com outro hash, `idempotency_key_reused`.
- **Outbox**: um evento por fato da gravação, na mesma transação, com o envelope do ADR 0032 (`origin` `task`), o `body` em texto JSON no formato do esquema do tipo em `packages/contracts` e `expiresAt` (7 dias). O `eventId` é determinístico (UUID por nome do serviço, do workspace, da tarefa, da revisão gravada e da posição do fato), e o item é gravado com a condição de não existir. Enquanto pendente, o evento leva `gsi3pk` e `gsi3sk`; o publicador tira os dois ao marcar o envio, e a varredura lê o índice esparso.
- **TTL**: `expiresAt`, em segundos. O DynamoDB apaga o item vencido com atraso, e a leitura trata o recibo vencido como ausente.

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :task:quarkusBuild -Pruntime=container
PORT=8080 java -jar apps/backend/task/build/quarkus-app/quarkus-run.jar
curl -i localhost:8080/health
```

## Comandos

```bash
pnpm nx run-many -t test -p task task-core task-consumer task-persistence
pnpm nx run-many -t spotlessCheck -p task task-core task-consumer task-persistence
pnpm nx build task     # zip JVM, para o Floci, e o openapi/openapi.yaml
pnpm nx deploy task    # deploy no Floci, depois do Terraform da tabela e do access
pnpm nx smoke task     # no Floci: health; lista e caixa (/me/tasks) com 401 sem token, 403 fora do workspace e 200 vazias; 404 ao assumir e reatribuir tarefa inexistente
```

A cobertura (acima de 90% em linhas e ramos) é cobrada com `-Pcoverage`: `./gradlew -Pcoverage :task-core:test :task:test :task-consumer:test :task-persistence:test`, que roda o `jacocoTestCoverageVerification` de cada um.

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :task:resolveAndLockAll :task-core:resolveAndLockAll :task-consumer:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :task:resolveAndLockAll --write-locks
```

A API usa a lib `task-persistence` (os adaptadores da tabela, com o cliente do DynamoDB), a `rest-errors` (o corpo de erro) e o REST Client do Quarkus (a consulta ao `access`); os testes usam os fakes das portas do `task-core` (`testFixtures`).
