# task-consumer

Consumidor do DynamoDB Streams e da fila de entrada do serviço `task`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `task-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Ela publica também a outbox da tabela do `task` no barramento de domínio, pelas funções `publisher` e `sweep` da lib [`outbox`](../../../../packages/outbox/README.md) ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), do mesmo jeito que o [`board-consumer`](../../board/consumer/README.md).

A função `commands` consome a fila de entrada do `task` (`process-platform-<stage>-task-inbox`), que recebe do barramento de domínio as mensagens da execução e o pedido de conclusão do `board` ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)):

| Mensagem                       | Caso de uso do `task-core` | Efeito nas tarefas                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| ------------------------------ | -------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `task.dispatched.v1`           | `OpenTask`                 | abre a tarefa ligada à ativação, ao cartão, ao quadro e à execução, com a marca de cada exceção (`interrupting`, verdadeiro quando falta), os valores iniciais dos campos (`initialValues`, vazio quando falta), a chave e a regra de exibição de cada campo (`key` e `visibleWhen`, que faltam no formulário sem regra), os subcampos do grupo (`fields`), o responsável (`assignee`, pessoa ou papel pelo ID; sem ele, qualquer membro com a permissão) e o prazo (`dueAt`; sem ele, a tarefa não vence); a mesma mensagem não cria outra |
| `run.paused.v1`                | `BlockRunTasks`            | bloqueia as tarefas abertas da execução; a pausa mais velha que a última pausa ou retomada não muda nada                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `run.resumed.v1`               | `ReleaseRunTasks`          | libera as tarefas bloqueadas da execução                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `run.decision-rejected.v1`     | `ApplyDecisionRejection`   | a tarefa volta à decisão (`run_paused`; `invalid_decision`, com o texto da recusa em `rejection`, ou um genérico sem `message`) ou fica superada (`run_closed`, `step_already_resolved`)                                                                                                                                                                                                                                                                                                                                                    |
| `run.closed.v1`                | `CloseRunTasks`            | fecha as tarefas da execução que não são finais                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| `task.completion-requested.v1` | `CompleteDelegatedTask`    | conclui a tarefa aberta da execução do corpo, com a nota "Concluída pelo cartão filho ...", em nome da pessoa do `actor` (quem levou o cartão filho para a conclusão; o `board` conferiu o `tasks:complete` dela); a tarefa que já não está aberta fica como está, e a etapa que pede escolha ou campo obrigatório faz a mensagem falhar                                                                                                                                                                                                    |
| `task.withdrawn.v1`            | `WithdrawTask`             | fecha a tarefa da ativação cuja etapa terminou sem a decisão da pessoa: vencida pelo prazo (`expired`) ou superada (`interrupted` ou `path_ended`); a final, ou de outra execução, fica como está; a que ainda não existe faz a mensagem falhar e voltar pela fila                                                                                                                                                                                                                                                                          |

## Estrutura

- `adapters/in/stream/`: o `StreamHandler` (o handler de lote da Lambda, escolhido por `QUARKUS_LAMBDA_HANDLER=stream`), que entrega o lote ao `StreamBatch` da lib `outbox`. O registro (`StreamRecord`) e a porta `StreamChanges`, que traduz cada registro e chama o caso de uso do núcleo, também são da lib. O `LoggedChanges` é o ponto de partida do gerador, que só registra cada mudança.
- O handler para no primeiro registro que falha e o devolve em `batchItemFailures`, e a Lambda entrega de novo o lote a partir dele; quem implementa `StreamChanges` precisa ser idempotente.
- `adapters/in/queue/`: o `CommandsHandler` (o handler de lote do SQS, escolhido por `QUARKUS_LAMBDA_HANDLER=commands`), o `InboxMessage` (o evento do EventBridge, com o tipo em `detail-type` e o envelope do ADR 0032 em `detail`), o `InboxMessages` (leva cada tipo ao caso de uso), o `Dispatches` (o corpo do `task.dispatched.v1` no pedido de abertura) e o `MessageValues` (a leitura dos campos, que recusa a mensagem com campo faltando ou de outro tipo).
- O `commands` trata uma mensagem por vez e devolve em `batchItemFailures` só as que falharam (corpo fora da forma, tipo sem caso de uso, falha do caso de uso), que voltam à fila e, esgotadas as entregas, vão para a DLQ da fila; sem tempo para mais uma mensagem (20 s) dentro do prazo da função, as restantes voltam sem rodar. A mudança é do sistema, com o `eventId` como chave de idempotência, o SHA-256 do envelope como hash e o `correlationId` do envelope como correlação; a reentrega, e a republicação da varredura, acham o recibo da tarefa e não mudam nada. A versão da pausa e da retomada é o `aggregateVersion` do envelope.
- `config/`: a configuração (`ConsumerConfig`, com a tabela, `TASK_TABLE_NAME`, e o ARN do barramento de domínio, `DOMAIN_BUS_ARN`) e a raiz de composição (`UseCases`), que produz o `OutboxSettings`, o `TableName` e o `Clock`, e os casos de uso da fila sobre as tarefas da lib [`task-persistence`](../../../../packages/task-persistence/README.md).
- Os handlers `publisher` (o lote do stream: publica cada item da outbox inserido que espera publicação e o marca como enviado) e `sweep` (agenda `rate(1 minute)`: republica o pendente há mais de 2 minutos) vêm da lib `outbox`, escolhidos por `QUARKUS_LAMBDA_HANDLER`; a aplicação liga a lib ao índice do Quarkus (`quarkus.index-dependency.outbox.*`) e traz o cliente do EventBridge pela extensão `quarkus-amazon-eventbridge`.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Gatilho e recursos

| O quê                                                                                                           | Dono                                                                          |
| --------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Tabela e stream (`task/table/stream-arn` no SSM)                                                                | Terraform                                                                     |
| Funções `stream`, `publisher`, `sweep` e `commands`, os gatilhos do stream e da fila, a regra agendada e a role | este `serverless.yml`                                                         |
| Tabela (`task/table/{name,arn}`) e barramento de domínio (`events/domain-bus/arn`)                              | Terraform                                                                     |
| Fila de entrada e a DLQ dela (`task/inbox-queue/{url,arn}`, `task/inbox-dlq/{url,arn}`)                         | Terraform                                                                     |
| Fila de falhas (`task-consumer-<stage>-failed-batches`)                                                         | este `serverless.yml`; guarda a posição dos lotes que esgotaram as tentativas |

Os dois gatilhos do stream começam em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`. O gatilho da fila de entrada lê lotes de até 10 mensagens, com `ReportBatchItemFailures`; a visibilidade da fila (360 s) é 6 vezes o timeout da função (60 s). A role lê o stream, manda para a fila de falhas, lê e apaga as mensagens da fila de entrada (`ReceiveMessage`, `DeleteMessage` e `GetQueueAttributes` só no ARN dela) e tem na tabela o que a outbox e as tarefas pedem: `GetItem`, `Query` e `PutItem` (a tarefa, as tarefas da execução e a gravação numa `TransactWriteItems` só de `Put` com condição), `UpdateItem` (a marcação do envio), `Scan` só no índice `gsi3` (a chave dele é por workspace) e `events:PutEvents` só no ARN do barramento de domínio.

## Traces

A aplicação usa a lib `tracing` ([ADR 0055](../../../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, a função `publisher` abre o span `publish <tipo>`, e a `commands` um `process <tipo>` por mensagem. Cada span desses é a raiz de um trace próprio, ligado por link ao de quem gravou o fato. A `stream`, que só registra, e a `sweep` abrem um `process <função>` por execução, sem link, porque nenhum fato a causa. Sem o endereço, o SDK nasce desligado.

## Comandos

```bash
pnpm nx test task-consumer
pnpm nx spotlessCheck task-consumer
pnpm nx build task-consumer     # zip JVM, para o Floci
pnpm nx deploy task-consumer    # deploy no Floci, depois do Terraform da tabela e da fila de entrada
pnpm nx remove task-consumer    # tira as funções, os gatilhos e a fila de falhas
```

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :task-consumer:resolveAndLockAll --write-locks
```
