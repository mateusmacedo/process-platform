# access-consumer

Publicador da outbox, no DynamoDB Streams do serviço `access`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `access-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Ela publica a outbox da tabela do `access` no barramento de domínio, pelas funções `publisher` e `sweep` da lib [`outbox`](../../../../packages/outbox/README.md) ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), do mesmo jeito que o [`run-consumer`](../../run/consumer/README.md). Hoje a outbox do `access` tem um tipo só, o [`workspace.deleted.v1`](../../../../packages/contracts/schemas/workspace.deleted.v1.json), gravado na transação da exclusão do workspace e entregue pela regra do barramento na fila de entrada do `run` ([ADR 0046](../../../../docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md)).

## Estrutura

- `config/`: a configuração (`ConsumerConfig`, com a tabela, `ACCESS_TABLE_NAME`, e o ARN do barramento de domínio, `DOMAIN_BUS_ARN`) e a raiz de composição (`UseCases`), que produz o `OutboxSettings` e o `Clock` do publicador e da varredura.
- Só há as funções da lib `outbox`, sem uma função `stream` própria: o `access` não tem o que fazer com cada registro do stream além de publicar a outbox.
- Os handlers `publisher` (o lote do stream: publica cada item da outbox inserido que espera publicação e o marca como enviado) e `sweep` (agenda `rate(1 minute)`: republica o pendente há mais de 2 minutos) vêm da lib `outbox`, escolhidos por `QUARKUS_LAMBDA_HANDLER`; a aplicação liga a lib ao índice do Quarkus (`quarkus.index-dependency.outbox.*`) e traz o cliente do EventBridge pela extensão `quarkus-amazon-eventbridge`.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Gatilho e recursos

| O quê                                                                                | Dono                                                                          |
| ------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------- |
| Tabela e stream (`access/table/stream-arn` no SSM)                                   | Terraform                                                                     |
| Funções `publisher` e `sweep`, o gatilho do stream, a regra agendada e a role        | este `serverless.yml`                                                         |
| Tabela (`access/table/{name,arn}`) e barramento de domínio (`events/domain-bus/arn`) | Terraform                                                                     |
| Fila de falhas (`access-consumer-<stage>-failed-batches`)                            | este `serverless.yml`; guarda a posição dos lotes que esgotaram as tentativas |

O gatilho do stream começa em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`. A role lê o stream, manda para a fila de falhas e tem só o que a outbox pede: `UpdateItem` na tabela (a marcação do envio), `Scan` só no índice `gsi3` (a chave dele é por workspace) e `events:PutEvents` só no ARN do barramento de domínio.

## Traces

A aplicação usa a lib `tracing` ([ADR 0055](../../../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, a função `publisher` abre o span `publish <tipo>` por evento publicado. Cada span desses é a raiz de um trace próprio, ligado por link ao de quem gravou o fato. A `sweep` abre um `process sweep` por execução, sem link, porque nenhum fato a causa. Sem o endereço, o SDK nasce desligado.

## Comandos

```bash
pnpm nx test access-consumer
pnpm nx spotlessCheck access-consumer
pnpm nx build access-consumer     # zip JVM, para o Floci
pnpm nx deploy access-consumer    # deploy no Floci, depois do Terraform da tabela
pnpm nx remove access-consumer    # tira a função, o gatilho e a fila de falhas
```

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :access-consumer:resolveAndLockAll --write-locks
```
