# run-worker

Worker do serviço `run`, em Java 21 com Quarkus: a aplicação só de container (ECS, EKS ou EC2), sem extensão de Lambda e sem rota HTTP de domínio, sobre o núcleo `run-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). É a única aplicação que fala com o Temporal ([ADR 0029](../../../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)) e a que lê a fila de entrada do `run` ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). Nasceu do gerador (`pnpm nx g ./tools/serverless:service-java run-worker --type=worker --service=run`); o build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a imagem segue o [guia de imagens de container](../../../../docs/guides/imagens-de-container.md).

## Estrutura

Pacotes da rule `services-java` de `apps/backend`, em `dev.playground.run.worker`:

- `adapters/out/engine/`: a cola do SDK do Temporal (`io.temporal:temporal-sdk` 1.42.0): `TemporalConnection` produz a conexão com o servidor (preguiçosa), o `WorkflowClient` do namespace e a `WorkerFactory`; `TemporalSettings` traz o endereço, o namespace, a fila de tarefas e o prazo de drenagem; `TemporalReadiness` é a prontidão diante do servidor. O `TemporalExecutionEngine` é o adaptador da porta `ExecutionEngine` do `run-core`: inicia o workflow interpretador com `workflowId` igual ao `runId`, a versão do grafo na entrada e o `workspaceId` como atributo de busca, e trata o "já iniciado" como sucesso; entrega a decisão como o update `decide`, com o `eventId` da mensagem como id do update, e traduz a recusa do validador (`run_paused`, `run_closed`, `step_already_resolved` e `invalid_decision`, este com a frase do interpretador) no veredito; manda a resposta do marco, a pausa e a retomada como sinais, cancela e descreve o workflow (o encerramento sem o Fim volta com um motivo legível: encerrada no motor, prazo esgotado ou falha). O `ClosedRuns` lista, na visibilidade do Temporal, os `RunWorkflow` encerrados numa janela, com o `workspaceId` de cada um, e o `ReconcilerSchedule` cria ou atualiza, na partida e em segundo plano até o Temporal responder, a agenda de sistema `run-reconciler` (sem workspace, a cada `RUN_RECONCILER_EVERY`, uma rodada por vez, `SKIP`).
- `adapters/out/rest/`: a consulta ao `process` com a credencial de máquina do `run` ([ADR 0033](../../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)): o `ProcessClient` (REST Client) lê `GET .../processes/{processId}/versions/{number}` com o token que o cliente OIDC do Quarkus pede por credenciais de cliente, com o escopo `playground-services/processes.read`, e renova 1 min antes de vencer; o `MachineSecret` lê o segredo do client no Secrets Manager; o `ProcessApi` é o adaptador da porta `ProcessVersions` e lê o documento da versão para a atividade.
- `adapters/in/engine/`: o `EngineWorker`, que registra os workflows e as atividades na fila de tarefas `run-worker`, começa a buscar tarefas na partida e drena na parada (com o build id, na versão `run-worker:<build id>` do Worker Versioning, cada workflow preso à versão em que começou, `PINNED`); o `VerificationWorkflow` (`EchoVerification`), que só prova o worker de ponta a ponta; e o workflow interpretador (`RunWorkflow`, `InterpreterWorkflow`, [ADR 0039](../../../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)): a atividade `loadVersions` carrega o documento da versão e o das versões que os subprocessos chamam (lido pela lib `process-document`), o workflow move o interpretador puro da `process-graph` com a CEL dentro dele (`process-cel`), e a atividade `project` grava cada passo na projeção da execução com as mensagens (`task.dispatched.v1`, `card.milestone-requested.v1`, `run.closed.v1`), pelos casos de uso do `run-core` (`EngineActivities`). A decisão entra na fila do workflow pelo update `decide`, cujo validador recusa a pausa, a execução encerrada, a etapa que já saiu e a decisão que não serve à etapa (esta grava o `run.decision-rejected.v1` com o motivo `invalid_decision` e a frase do interpretador, para a pessoa corrigir); o marco ligado a uma coluna para a projeção até a resposta do `board` (sinal `milestoneAnswered`), e a resposta, aplicada ou recusada com o motivo, fica no `run.milestone-settled.v1` da linha do tempo; a pausa e a retomada são sinais (a pausa recusa as decisões até a retomada, e a etapa concluída antes continua concluída), e o cancelamento encerra a projeção como cancelada. A etapa de uma pessoa que sai sem a decisão dela (interrompida por uma exceção, ou com o caminho terminado) grava o `task.withdrawn.v1` (`interrupted` ou `path_ended`), salvo no passo que encerra a execução, em que o `run.closed.v1` fecha as tarefas. A tarefa com prazo sai no `task.dispatched.v1` com o responsável resolvido e o `dueAt` (o relógio do workflow no despacho mais o prazo da etapa); com a fila vazia, o laço espera também o vencimento mais próximo (temporizador atrás do `Workflow.getVersion` `deadline-timers`, para o histórico gravado antes dele seguir sem temporizador no replay), e no vencimento a etapa segue o caminho de vencimento e grava o `task.withdrawn.v1` com o motivo `expired`, também no passo que encerra a execução. A decisão que já estava na fila vem antes do vencimento, e na pausa o prazo corre, mas a etapa só vence na retomada. O reconciliador (`ReconcilerWorkflow`, `ClosedRunsReconciliation`, e a atividade `ClosedRunsCheck`) confere, a cada rodada, os encerramentos desde a rodada anterior (a primeira volta 24 h) até 1 min atrás e entrega cada execução ao `ReconcileRun` do `run-core`, que encerra a projeção que ficou aberta, com o `run.closed.v1`.
- `adapters/in/queue/`: o driver de long-polling da `run-inbox` (`InboxPoller`, sobre o `SqsAsyncClient` da `quarkus-amazon-sqs`): recebe até 10 mensagens com espera de 20 s, lê o evento do EventBridge com o envelope do ADR 0032 (`InboxMessage`), monta o `CommandContext` com o `eventId` como chave e entrega à rota do tipo (`InboxRoute`, uma por tipo, em `InboxRoutes`); apaga só a mensagem que o caso de uso concluiu. A deduplicação é a do efeito: a lib `run-persistence` grava a chave na mesma transação, e o Temporal deduplica o início e as decisões. As rotas: `run.start-requested.v1` (`RecordRunStart`: a projeção primeiro, depois o motor), `task.decided.v1` (`DeliverDecision`; na execução encerrada, a recusa `run_closed` só é gravada se a linha do tempo ainda não tem um fato causado pela mesma entrega, para a decisão já aplicada que volta da fila não virar uma recusa), `card.milestone-applied.v1` (`ConfirmMilestone`) e os comandos internos da API, `run.cancel-requested.v1`, `run.pause-requested.v1` e `run.resume-requested.v1` (`ForwardIntervention`, só enquanto a execução ainda espera o pedido; `InterventionRoutes`).
- `config/`: o `WorkerLifecycle` (prontidão que cai no `SIGTERM`), a `LifecycleOrder` (ordem dos observadores da partida e da parada) e a raiz de composição (`UseCases`, com a tabela da projeção de `ProjectionSettings`).

## Contrato de container

- Porta de `PORT` (padrão `8080`); `/health` com as prontidões `worker`, `temporal` e `run-inbox`, `/health/live` e `/health/ready`. No ECS, o health check do container chama `/health/live`.
- Logs JSON no stdout, com o nível de `LOG_LEVEL`.
- `SIGTERM`: a prontidão cai, a leitura da fila para (o recebimento em espera é cancelado e o lote em curso termina em até 12 s), o worker do Temporal termina as tarefas recebidas (até 10 s) e a conexão fecha; cabe nos 30 s de parada do ECS e do `docker:run`. A JVM sai com 143.
- Mensagem que falha, passa do prazo de 30 s, não tem rota ou chega malformada fica na fila: volta pela visibilidade e, depois de 5 recebimentos, vai para a DLQ. A partida recusa uma fila cuja visibilidade não passe do prazo por mensagem.

## Configuração

| Variável                 | Para quê                                                                                       |
| ------------------------ | ---------------------------------------------------------------------------------------------- |
| `TEMPORAL_ADDRESS`       | `host:porta` do frontend do Temporal (SSM `temporal/frontend/address`)                         |
| `TEMPORAL_NAMESPACE`     | Namespace (SSM `temporal/namespace/name`)                                                      |
| `RUN_INBOX_QUEUE_URL`    | URL da `run-inbox` (SSM `run/inbox-queue/url`), obrigatória com a leitura ligada               |
| `RUN_INBOX_ENABLED`      | `false` deixa o worker sem ler a fila (padrão `true`)                                          |
| `RUN_RECONCILER_ENABLED` | `false` deixa o worker sem registrar a agenda do reconciliador (padrão `true`)                 |
| `RUN_RECONCILER_EVERY`   | Intervalo da agenda do reconciliador (padrão `5m`)                                             |
| `RUN_WORKER_BUILD_ID`    | Build id do Worker Versioning, a tag da imagem (no ECS, pelo Terraform); sem ele, sem versão   |
| `RUN_TABLE_NAME`         | Tabela do `run`, da projeção e da outbox (SSM `run/table/name`)                                |
| `PROCESS_BASE_URL`       | Base da API do `process` (SSM `process/api/base-url`)                                          |
| `OAUTH_BASE_URL`         | Base do OAuth do pool, com o `/oauth2/token` (SSM `platform/cognito-user-pool/oauth-base-url`) |
| `RUN_MACHINE_CLIENT_ID`  | Client de máquina do `run` (SSM `run/cognito-client/id`)                                       |
| `RUN_MACHINE_SECRET_ARN` | ARN do segredo do client no Secrets Manager (SSM `run/cognito-client/secret-arn`)              |
| `AWS_ENDPOINT_URL`       | Endpoint do Floci no ambiente local; sem valor na AWS                                          |
| `AWS_REGION`             | Região (padrão `us-east-1`)                                                                    |
| `LOG_LEVEL`              | Nível do log (padrão `INFO`)                                                                   |

No modo dev (`quarkusDev`), o endereço e o namespace têm o padrão do servidor local (`localhost:7233`, `playground-local`). No ECS, o Terraform do `infra-local-services` resolve as chaves do SSM e põe a tag da imagem em `RUN_WORKER_BUILD_ID`; no `docker:run`, o `scripts/container-env.sh`, sem build id.

### Worker Versioning

O worker do ECS trabalha na versão `run-worker:<tag da imagem>` da deployment `run-worker` do Temporal ([ADR 0029](../../../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)), e cada workflow fica preso à versão em que começou (`PINNED`). Um workflow novo só vai à versão **corrente**, que a implantação marca depois do `apply` com `pnpm nx promote run-worker` (`scripts/promote-version.sh`: espera a versão aparecer na deployment e roda `temporal worker deployment set-current-version` pela CLI do container do Temporal local). Até essa marca, os workflows novos esperam. A troca da imagem tira do ar a versão antiga, e as execuções abertas nela param até essa versão voltar a ter worker ou serem movidas de versão (`temporal workflow update-options`); no Floci, os dados são locais. O `docker:run` e os testes rodam sem versão: com uma versão corrente marcada, o worker sem versão não recebe workflow novo da fila `run-worker`.

## Comandos

```bash
pnpm nx test run-worker
pnpm nx spotlessCheck run-worker
./gradlew --no-daemon -Pcoverage :run-worker:test :run-worker:jacocoTestCoverageVerification
pnpm nx docker:build run-worker       # imagem playground/run-worker:<tag>
pnpm nx docker:run run-worker         # na rede playground-floci, com as variáveis de scripts/container-env.sh
pnpm nx smoke run-worker              # /health e um workflow de verificação pela CLI do Temporal local
docker stop playground-run-worker     # SIGTERM: drena e sai
pnpm nx docker:push-floci run-worker  # publica no ECR do Floci (playground-run-worker)
pnpm nx apply infra-local-services    # serviço ECS do worker, sem ALB (services.auto.tfvars)
pnpm nx promote run-worker            # a versão da tag vira a corrente da deployment run-worker
bash apps/backend/run/worker/scripts/prove-start.sh   # flociTest: início, intervenções, reconciliador, token de máquina, recuperação e vencimento
```

O `prove-start.sh` precisa do Floci, do Temporal local, do `access` e do `process` implantados: cria uma pessoa e um workspace descartáveis, publica a versão 1 de um processo (duas etapas, a segunda com o marco `Em conferência`) e a 2 desativada, e a versão 1 de um processo de prazo curto (uma tarefa humana que vence em 1 min, com o caminho de vencimento ligado; o `process` implantado precisa aceitar a porta `expired` da tarefa humana), roda o `flociTest` (tag `floci`, fora do `test`) e apaga o que criou. O `FlociInterventionsTest` grava o pedido pelo caso de uso da API e entrega o comando interno à rota da fila (sem passar pelo barramento); o `FlociReconcilerTest` termina um workflow, corrige a projeção pela atividade do reconciliador numa janela em volta dele e cria, atualiza e apaga a agenda com um id só da prova. O `FlociRecoveryTest` entrega de novo o início, a resposta do marco e a decisão e reinicia o worker no meio da execução (um worker do teste, na fila `run-worker-floci-restart`), conferindo um efeito só em cada caso, e cancela uma execução cujo workflow nunca começou, nas duas ordens de chegada do início e do cancelamento. O `FlociExpiryTest` espera o temporizador do workflow vencer a tarefa de prazo curto (cerca de 1 min), confere que a etapa seguiu o caminho de vencimento e que a linha do tempo tem o `task.withdrawn.v1` com o motivo `expired`. O teste usa uma fila de tarefas própria (`run-worker-floci-test`), para a task do ECS não pegar os workflows dele. Se o ECS tiver uma versão corrente marcada, os workflows dessas filas, que não fazem parte da deployment, continuam indo ao worker sem versão do teste.

O `RecordedHistoriesReplayTest` refaz os históricos gravados em `src/test/resources/histories` com o código de hoje, para pegar não determinismo antes de qualquer troca do workflow, da `process-graph` ou da CEL ([ADR 0029](../../../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)). Os históricos saem do `SimulationEquivalenceTest` (equivalência entre a simulação do `process-core` e o workflow, nos 18 tipos de nó) com `RECORD_HISTORIES` apontando para a pasta, e só mudam junto de uma versão nova do worker:

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*SimulationEquivalenceTest'
```

O `smoke` aceita `HEALTH_URL` para conferir outro endereço.

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :run-worker:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 -Pcoverage :run-worker:test :run-worker:quarkusBuild
```
