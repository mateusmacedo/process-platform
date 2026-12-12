# run

Serviço de execuções de processo: início, estado, intervenções e migração, pela porta `ExecutionEngine`, e o worker do interpretador do grafo ([ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), em Java 21 com Quarkus, acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

A API (Lambda) lê a projeção das execuções e grava os pedidos de cancelar, pausar e retomar; quem fala com o Temporal é o `run-worker` ([ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). O início é do `board` (`POST .../cards/{cardId}/runs` e o movimento para a coluna de gatilho).

## Rotas

Todas sob `/v1/workspaces/{workspaceId}`:

| Rota                                  | Permissão           | O que faz                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| ------------------------------------- | ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /health`                         |                     | Health, sem token                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `GET .../runs?state=&cursor=`         | `executions:read`   | Página de 20 execuções do workspace, pelo ciclo de vida e, dentro dele, da iniciada há mais tempo; `state` (`active`, `paused`, `cancelling`, `closed`) filtra; valor desconhecido ou cursor de outra lista, `400`                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `GET .../runs/{runId}`                | `executions:read`   | A execução: cartão, versão do processo e do vínculo, ciclo de vida, etapas em curso (com o `taskId` da etapa de uma pessoa), estado de cada etapa para o diagrama (`stepStates`: `states` com `active`, `waiting` ou `done` pelo endereço da etapa e `takenExits`, como a simulação do `process`), os dados do processo (`data`: pelo endereço da etapa, o que ela deixou para as seguintes, com `values` pela chave do dado, `exit`, `note` e `inputs`, como o `data` da simulação; os dois `null` antes do primeiro passo do workflow e nas execuções gravadas antes deles), pedido pendente e encerramento; `404` enquanto o início está pendente |
| `GET .../runs/{runId}/timeline`       | `executions:read`   | Página de 20 registros da linha do tempo, do mais recente ao mais antigo (`eventId`, `type`, `occurredAt`, `actor`, `correlationId`, `causationId`, `body`); `404` como a leitura da execução                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `GET .../cards/{cardId}/runs`         | `executions:read`   | Página de 20 execuções do cartão, da mais antiga para a mais nova                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `POST .../runs/{runId}/cancellations` | `executions:manage` | Pede o cancelamento: `202` com a execução em cancelamento e `Location`; `409 run_closed`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| `POST .../runs/{runId}/pauses`        | `executions:manage` | Pede a pausa: `202` com a pausa pendente; `409 run_closed` (encerrada ou em cancelamento), `409 run_paused`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| `POST .../runs/{runId}/resumptions`   | `executions:manage` | Pede a retomada: `202` com a retomada pendente; `409 run_closed`, `409 run_not_paused`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |

Toda rota `/v1` exige o access token (`Bearer`), validado pelo `quarkus-oidc` com o emissor, as chaves e os claims exigidos lidos da configuração ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); sem ele, `401`. A permissão vem do `access` (`GET /me` com o `Bearer` da pessoa), a cada pedido.

As três intervenções recebem o corpo `{"reason": "..."}` (motivo opcional, até 500 caracteres) e a `Idempotency-Key`; a repetição com o mesmo pedido responde de novo do recibo, sem gravar, e outro pedido com a mesma chave recebe `409 idempotency_key_reused` ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). A gravação leva, na mesma transação, o pedido (quem pediu, o motivo, a chave) e o comando interno para o worker (`run.cancel-requested.v1`, `run.pause-requested.v1` ou `run.resume-requested.v1`); o cancelamento põe a execução em cancelamento na hora, e a pausa e a retomada ficam pendentes até o motor cumprir. O cancelamento de uma execução cujo workflow nunca começou (o início ainda na fila ou na DLQ) a fecha como cancelada no worker, e o início que chega depois não inicia o workflow.

## Erros

O corpo comum dos serviços (`AGENTS.md` de `apps/backend`), `{"error":{"code","message","requestId"}}` com `fields` só em `invalid_input`, é escrito pela lib [`rest-errors`](../../../packages/rest-errors/README.md) ([ADR 0034](../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O `ErrorMapper` do serviço só traduz os `code` do núcleo (`RunError`): `invalid_input` (400), `forbidden` (403), `not_found` (404) e `conflict`, `run_closed`, `run_paused`, `run_not_paused` e `idempotency_key_reused` (409). A entrada inválida e a falha inesperada ficam com a lib; a falha inesperada vira `internal` (500) e vai para o log uma vez. O `401` vem do `quarkus-oidc`, sem corpo, como no `access`.

## Contrato

O OpenAPI é gerado das rotas e versionado em `openapi/openapi.yaml` ([ADR 0031](../../../docs/adr/0031-contratos-entre-linguagens.md)); o `openapi.json` sai junto e fica fora do git. Só o build grava o contrato (`pnpm nx build run`); os testes não gravam, porque o gerariam com o emissor de teste.

## Configuração

| Variável            | Para quê                                              |
| ------------------- | ----------------------------------------------------- |
| `RUN_OIDC_URL`      | Endereço pelo qual o serviço alcança o emissor        |
| `RUN_JWT_ISSUER`    | Emissor esperado no `iss` do token                    |
| `RUN_JWT_CLIENT_ID` | `client_id` exigido no token                          |
| `RUN_TABLE_NAME`    | Tabela do `run` (SSM `run/table/name`)                |
| `RUN_ACCESS_URL`    | Base da API do `access`, para as permissões da pessoa |
| `AWS_ENDPOINT_URL`  | Endpoint do Floci no ambiente local; sem valor na AWS |
| `LOG_LEVEL`         | Nível do log (padrão `INFO`)                          |

## Estrutura

São quatro projetos Gradle nesta pasta, que viram projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`, e a lib dos adaptadores da tabela:

- `run-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O erro do serviço, `RunError`, com `code` estável, fica na raiz do núcleo; as camadas `domain/model`, `domain/port/out` e `application/service` ficam direto no pacote do núcleo (`dev.playground.run.core`).
- `run` (`src/`): a aplicação Quarkus. As rotas, a tradução de erro e a conferência da `Idempotency-Key` (`Commands`) ficam em `adapters/in/rest`; a consulta das permissões ao `access`, em `adapters/out/rest`; a projeção e a linha do tempo vêm da lib `run-persistence`, ligadas na raiz de composição (`config/UseCases`).
- `run-consumer` (`consumer/`): a aplicação Quarkus de gatilhos não HTTP, só com `quarkus-amazon-lambda` e sobre o `run-core` ([ADR 0008](../../../docs/adr/0008-adapters-de-runtime.md) e [ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)); por ora com o ponto de partida do gerador, que só registra cada mudança do stream ([README dele](./consumer/README.md)).
- `run-worker` (`worker/`): a aplicação Quarkus só de container, com o worker do Temporal (o workflow interpretador do grafo e as atividades em `adapters/in/engine`, o cliente em `adapters/out/engine`), a consulta ao `process` com a credencial de máquina (`adapters/out/rest`) e o long-polling da `run-inbox` (`adapters/in/queue`) ([ADR 0029](../../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md), [ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). O workflow despacha a tarefa com o responsável resolvido e o `dueAt`, e um temporizador vence a etapa de prazo, que segue o caminho de vencimento e avisa o `task` com o `task.withdrawn.v1` de motivo `expired`; o `FlociExpiryTest` prova o vencimento no Floci (detalhes no [README do worker](./worker/README.md)).
- `run-persistence` (`packages/run-persistence`): a lib dos adaptadores do DynamoDB (`DynamoRuns`, a porta `Runs`, com o `CommandRecords`, o ponto único que junta o recibo da chave e a outbox à transação de cada gravação); a raiz de composição de cada aplicação produz o `TableName`, com o nome da tabela da própria configuração ([README da lib](../../../packages/run-persistence/README.md)).

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Dados

Desenho da tabela do serviço. Ela é criada pelo Terraform na camada de dados (`infra-local-data`), e o serviço a lê pelo SSM (`run/table/name`, `run/table/arn` e `run/table/stream-arn`). Os adaptadores da lib `run-persistence` gravam a execução, o recibo da chave e a outbox; o `run-worker` os usa para registrar o início e projetar cada passo do workflow. Toda chave começa pelo workspace ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); `<ws>` é o id dele.

| Item           | `pk`                                  | `sk`                           | `gsi1pk`       | `gsi1sk`                               | `gsi2pk`                     | `gsi2sk`               | `gsi3pk`         | `gsi3sk`                |
| -------------- | ------------------------------------- | ------------------------------ | -------------- | -------------------------------------- | ---------------------------- | ---------------------- | ---------------- | ----------------------- |
| Execução       | `WS#<ws>#RUN#<runId>`                 | `RUN`                          | `WS#<ws>#RUNS` | `<ciclo de vida>#<iniciadaEm>#<runId>` | `WS#<ws>#CARD#<cardId>#RUNS` | `<iniciadaEm>#<runId>` |                  |                         |
| Idempotência   | `WS#<ws>#IDEMPOTENCY#<autor>#<chave>` | `RUN#<runId>`                  |                |                                        |                              |                        |                  |                         |
| Outbox         | `WS#<ws>#OUTBOX#<eventId>`            | `EVENT`                        |                |                                        |                              |                        | `WS#<ws>#OUTBOX` | `<gravadoEm>#<eventId>` |
| Linha do tempo | `WS#<ws>#RUN#<runId>`                 | `TIMELINE#<revisão>#<posição>` |                |                                        |                              |                        |                  |                         |

- **Execução**: a projeção que a API lê e o workflow mantém ([ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), numa partição própria. O item guarda `workspaceId`, `runId`, `cardId`, `boardId`, `processId` e `processVersion`, `processName` (fora do item quando o `process` não deu o nome), `bindingKey` e `bindingVersion`, `milestones` (as chaves dos marcos, na ordem em que o `board` as mandou), `trigger` (`column` ou `manual`), `startedBy` (o id da pessoa ou `system`), `startedAt`, `lifecycle` (`active`, `paused`, `cancelling` ou `closed`) e `revision`, e em texto JSON `activations` (as etapas em curso: a ativação, a etapa, o nome e se espera uma pessoa ou um marco, com a chave dele), `steps` (o estado de cada etapa, as saídas percorridas e os dados do processo que o workflow mandou com os efeitos do último passo, gravado na mesma transação dos fatos dele; na execução encerrada, só as etapas resolvidas, com os dados; o gravado antes dos dados lê sem eles), `pending` (o pedido de cancelar, pausar ou retomar que o motor ainda não cumpriu: o tipo, o autor, o motivo, a chave do pedido e o instante) e `closing` (a causa, o desfecho do Fim, o motivo e o instante), esses três fora do item quando ausentes. A criação grava com a condição de a execução não existir, e as demais gravações com a condição de a revisão ainda ser a lida.
- **`gsi1`**: as execuções do workspace por ciclo de vida e, dentro dele, pelo início, com o id desempatando; a lista de um estado é um `begins_with` na chave de ordenação. **`gsi2`**: as execuções do cartão, pelo início. O instante vai em largura fixa, para ordenar como texto.
- **Idempotência**: o recibo da chave do contexto de cada gravação, por autor, chave e execução, gravado na mesma `TransactWriteItems` com a condição de não existir ou ter expirado ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)). A chave é a `Idempotency-Key` do pedido da API ou o `eventId` da mensagem consumida, que assim fica registrado na transação do efeito. O item guarda `requestHash`, `outcome` (`CREATED` ou `CHANGED`), `result` (a imagem da execução gravada) e `expiresAt` (24 h). A repetição com o mesmo hash recebe a execução do recibo, sem efeito novo; com outro hash, `conflict`.
- **Outbox**: um evento por fato da gravação, na mesma transação, com o envelope do ADR 0032 (`eventId`, `type`, `workspaceId`, `aggregateId`, `aggregateVersion`, `actor`, `correlationId`, `causationId`, `origin` `run` e `occurredAt`), o `body` em texto JSON no formato do esquema do tipo em `packages/contracts` e `expiresAt` (7 dias). O autor e a causa são os do fato: o `run.paused.v1` leva quem pediu a pausa e a chave do pedido. O `eventId` é determinístico (UUID por nome do serviço, do workspace, da execução, da revisão gravada e da posição do fato), e o item é gravado com a condição de não existir ([ADR 0040](../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). Enquanto pendente, o evento leva `gsi3pk` e `gsi3sk`; o publicador tira os dois ao marcar o envio, e a varredura lê o índice esparso.
- **Linha do tempo**: um registro por fato, na partição da execução, gravado na mesma transação do fato, com o mesmo `eventId` do evento da outbox, o tipo, o autor, o instante, a correlação, a causa e o corpo (o mesmo da outbox); a revisão e a posição em largura fixa ordenam os registros na ordem em que foram gravados. Não expira. A rota da linha do tempo a lê da mais recente para a mais antiga, com leitura forte.
- **TTL**: `expiresAt`, em segundos. O DynamoDB apaga o item vencido com atraso, e a leitura trata o recibo vencido como ausente.

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :run:quarkusBuild -Pruntime=container
PORT=8080 java -jar apps/backend/run/build/quarkus-app/quarkus-run.jar
curl -i localhost:8080/health
```

## Comandos

```bash
pnpm nx run-many -t test -p run run-core
pnpm nx run-many -t spotlessCheck -p run run-core
pnpm nx build run     # zip JVM, para o Floci
pnpm nx deploy run    # deploy no Floci
pnpm nx smoke run     # health, 401 sem token e 200 com token de verdade, no Floci
pnpm nx smoke:journey run        # o percurso inteiro no Floci: vínculo, movimento, tarefa com o valor inicial, tarefa de um papel com duas pessoas, decisões, marco, encerramento e dados
pnpm nx test run-worker
pnpm nx docker:run run-worker    # o worker em container, na rede do Floci e do Temporal local
pnpm nx smoke run-worker         # health e um workflow de verificação no Temporal local
```

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`. O `run-worker` não tem build de Lambda: a imagem, o `docker:push-floci`, o serviço ECS e a versão corrente do Worker Versioning estão no [README dele](./worker/README.md).

O `smoke:journey` precisa de tudo implantado no Floci, nesta ordem (o serviço consultado antes de quem consulta): `access`, `process`, `run` e `run-consumer`, a imagem do `run-worker` com o `apply` do `infra-local-services` e o `promote`, `task` e `task-consumer`, `board` e `board-consumer`, e o `backoffice-bff`. Com uma pessoa e um workspace descartáveis, ele cria os papéis `Aprovadores` e `Conferentes` (os dois com `tasks:read` e `tasks:complete`) e duas pessoas de teste pela administração do Cognito, fora de `platform-admins`: A, membro com `Aprovadores`, e B, membro só com `Conferentes`. Publica um processo com uma tarefa, uma tarefa humana atribuída ao papel `Aprovadores` e o marco `Concluído` no Fim, cria um quadro com as colunas `Entrada`, `Triagem` e `Concluído`, vincula o processo (gatilho em `Triagem`, marco na coluna `Concluído`), move o cartão para `Triagem`, espera a primeira tarefa no `task` e a decide; depois confere que a tarefa do papel está na caixa de A (`/me/tasks`) e não na de B, que B recebe `403 not_eligible` ao assumi-la, que A a assume e decide, e por fim o cartão na coluna do marco, sem a reserva, e a execução encerrada como concluída, com o tempo de cada trecho; na saída, apaga o que criou: as três pessoas, os papéis e os membros, e o que ficou nas tabelas e no bucket. `JOURNEY_WAIT_SECONDS` (padrão 90) é o prazo de cada espera.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :run:resolveAndLockAll :run-core:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :run:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 :run-worker:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 -Pcoverage :run-worker:test :run-worker:quarkusBuild
```

O `run-worker` tem só o `gradle.lockfile`, porque roda só em container; o SDK do Temporal (`temporal-sdk` e `temporal-testing`) tem a versão fixada no `build.gradle` dele.
