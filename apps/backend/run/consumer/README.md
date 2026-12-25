# run-consumer

Consumidor do DynamoDB Streams do serviço `run`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `run-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Ela publica também a outbox da tabela do `run` no barramento de domínio, pelas funções `publisher` e `sweep` da lib [`outbox`](../../../../packages/outbox/README.md) ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), do mesmo jeito que o [`board-consumer`](../../board/consumer/README.md).

## Estrutura

- `adapters/in/stream/`: o `StreamHandler` (o handler de lote da Lambda, escolhido por `QUARKUS_LAMBDA_HANDLER=stream`), que entrega o lote ao `StreamBatch` da lib `outbox`. O registro (`StreamRecord`) e a porta `StreamChanges`, que traduz cada registro e chama o caso de uso do núcleo, também são da lib. O `LoggedChanges` é o ponto de partida do gerador, que só registra cada mudança.
- O handler para no primeiro registro que falha e o devolve em `batchItemFailures`, e a Lambda entrega de novo o lote a partir dele; quem implementa `StreamChanges` precisa ser idempotente.
- `config/`: a configuração (`ConsumerConfig`, com a tabela, `RUN_TABLE_NAME`, e o ARN do barramento de domínio, `DOMAIN_BUS_ARN`) e a raiz de composição (`UseCases`), que produz o `OutboxSettings` e o `Clock` do publicador e da varredura.
- Os handlers `publisher` (o lote do stream: publica cada item da outbox inserido que espera publicação e o marca como enviado) e `sweep` (agenda `rate(1 minute)`: republica o pendente há mais de 2 minutos) vêm da lib `outbox`, escolhidos por `QUARKUS_LAMBDA_HANDLER`; a aplicação liga a lib ao índice do Quarkus (`quarkus.index-dependency.outbox.*`) e traz o cliente do EventBridge pela extensão `quarkus-amazon-eventbridge`.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Gatilho e recursos

| O quê                                                                                          | Dono                                                                          |
| ---------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Tabela e stream (`run/table/stream-arn` no SSM)                                                | Terraform                                                                     |
| Funções `stream`, `publisher` e `sweep`, os dois gatilhos do stream, a regra agendada e a role | este `serverless.yml`                                                         |
| Tabela (`run/table/{name,arn}`) e barramento de domínio (`events/domain-bus/arn`)              | Terraform                                                                     |
| Fila de falhas (`run-consumer-<stage>-failed-batches`)                                         | este `serverless.yml`; guarda a posição dos lotes que esgotaram as tentativas |

Os dois gatilhos do stream começam em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`. A role lê o stream, manda para a fila de falhas e tem só o que a outbox pede: `UpdateItem` na tabela (a marcação do envio), `Scan` só no índice `gsi3` (a chave dele é por workspace) e `events:PutEvents` só no ARN do barramento de domínio.

## Traces

A aplicação usa a lib `tracing` ([ADR 0055](../../../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, a função `publisher` abre o span `publish <tipo>` por evento publicado; a `stream`, que só registra log, abre um `process stream` por execução, sem link. As chamadas ao DynamoDB e ao EventBridge entram no trace de quem as faz. Cada span desses é a raiz de um trace próprio, e o `publish` se liga por link ao de quem gravou o fato; sem o endereço, o SDK nasce desligado.

## Comandos

```bash
pnpm nx test run-consumer
pnpm nx spotlessCheck run-consumer
pnpm nx build run-consumer     # zip JVM, para o Floci
pnpm nx deploy run-consumer    # deploy no Floci, depois do Terraform da tabela
pnpm nx remove run-consumer    # tira a função, o gatilho e a fila de falhas
```

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :run-consumer:resolveAndLockAll --write-locks
```
