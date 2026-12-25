# integration-consumer

Consumidor do DynamoDB Streams e das filas do serviço `integration`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `integration-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## Estrutura

- `adapters/in/stream/`: o `StreamHandler` (função `stream`, o handler de lote da Lambda, escolhido por `QUARKUS_LAMBDA_HANDLER=stream`), o `ChangeRecord` (um registro do stream) e a porta `Changes`, que traduz cada registro e chama o caso de uso do núcleo. O `LoggedChanges` é o ponto de partida do gerador, que só registra cada mudança. O `DeliverySweepHandler` é a função `delivery-sweep`, que republica as tentativas vencidas.
- `adapters/in/queue/`: o `InboxHandler` (função `inbox`) leva cada evento do barramento ao fan-out, e o `DeliveriesHandler` (função `deliveries`) faz uma tentativa de envio por mensagem. O `BusEvent` lê o envelope do barramento, e o `BatchResponse` monta a resposta com `batchItemFailures`.
- `adapters/out/queue/`: o `SqsDeliveryQueue` publica as tentativas na `integration-deliveries`, e o `DeliveryMessages` é o formato da mensagem, o mesmo para quem publica e para quem consome.
- `adapters/out/http/`: a proteção de destino (`DestinationGuard`, com as faixas reservadas em `ReservedRanges`, portadas do `safeurl` do `activity-worker`), a resolução de nomes pelo Vert.x (`VertxAddressLookup`) e o envio (`VertxWebhookSender`), que conecta ao IP conferido, com o nome original no `Host` e no SNI, sem seguir redirecionamento.
- `config/UseCases` é a raiz de composição; a persistência (DynamoDB e Secrets Manager) vem da lib `integration-persistence`.
- O handler para no primeiro registro que falha e o devolve em `batchItemFailures`, e a Lambda entrega de novo o lote a partir dele; quem implementa `Changes` precisa ser idempotente.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Gatilho e recursos

| O quê                                                          | Dono                                                                          |
| -------------------------------------------------------------- | ----------------------------------------------------------------------------- |
| Tabela e stream (`integration/table/stream-arn` no SSM)        | Terraform                                                                     |
| Função, gatilho do stream e role                               | este `serverless.yml`                                                         |
| Fila de falhas (`integration-consumer-<stage>-failed-batches`) | este `serverless.yml`; guarda a posição dos lotes que esgotaram as tentativas |
| Função `inbox` (fila `integration/inbox-queue/arn`)            | este `serverless.yml`; lotes de 5, com 10 s por mensagem                      |
| Função `deliveries` (fila `integration/deliveries-queue/arn`)  | este `serverless.yml`; lotes de 2, com 25 s por tentativa                     |
| Função `delivery-sweep` (regra a cada minuto)                  | este `serverless.yml`; reserva e republica as entregas vencidas               |

O gatilho do stream começa em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`. As três funções de entrega têm timeout de 60 s e as filas são do Terraform (com a DLQ e a visibilidade de 360 s).

A publicação da outbox (ADR 0040) tem duas funções da lib `outbox`: `publisher`, com gatilho próprio no mesmo stream (`LATEST`, lotes de até 100, `ReportBatchItemFailures`), e `sweep`, com regra `rate(1 minute)`. Publicam no barramento de domínio (`DOMAIN_BUS_ARN`, lido do SSM `events/domain-bus/arn`) as mensagens gravadas pela rota de eventos: `card.create-requested.v1`, `run.external-signal-requested.v1`, `run.signal-publication-requested.v1` e `run.message-publication-requested.v1`. A role tem `UpdateItem` na tabela, `Scan` no `gsi3` e `events:PutEvents` no barramento, e nada mais.

O envio segue o ADR 0048: o corpo é o envelope público `integration.webhook-event.v1` (o tipo do evento vai em `event`), assinado com HMAC-SHA256 na forma da Standard Webhooks (`webhook-id`, `webhook-timestamp` em segundos e `webhook-signature`). A retentativa tem oito tentativas no total, com atraso de um minuto a um dia e jitter de 20%. O destino é checado antes da conexão: porta 80 ou 443, esquema conferido, cada IP resolvido contra as faixas reservadas e redirecionamento desligado. Só a etapa `local` libera destino fora dessa checagem, pela lista `WEBHOOK_LOCAL_ALLOWLIST` (vem do ambiente no deploy: `WEBHOOK_LOCAL_ALLOWLIST=<gateway>:18080 pnpm nx deploy integration-consumer`, com o gateway da rede `process-platform-floci`, que o `docker network inspect process-platform-floci` mostra).

## Traces

A aplicação usa a lib `tracing` ([ADR 0055](../../../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, a função `publisher` abre o span `publish <tipo>`, a `inbox` um `process <tipo>` por mensagem, a `deliveries` um `process webhook delivery` por entrega, e a `stream` e a `delivery-sweep` um `process <função>` por execução, sem link; a requisição ao destino do webhook sai sem span e sem cabeçalho de trace. Cada span desses é a raiz de um trace próprio, e os que tratam mensagem se ligam por link ao de quem gravou o fato; a entrega republicada pela varredura se liga ao da varredura. As chamadas ao DynamoDB, ao Secrets Manager, ao SQS e ao EventBridge entram no trace de quem as faz; sem o endereço, o SDK nasce desligado.

## Comandos

```bash
pnpm nx test integration-consumer
pnpm nx spotlessCheck integration-consumer
pnpm nx build integration-consumer     # zip JVM, para o Floci
pnpm nx deploy integration-consumer    # deploy no Floci, depois do Terraform da tabela
pnpm nx remove integration-consumer    # tira a função, o gatilho e a fila de falhas
./gradlew :integration-consumer:flociTest   # entrega contra o Floci; com os mapeamentos de fila ligados, a função implantada consome as mensagens do teste
```

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :integration-consumer:resolveAndLockAll --write-locks
```
