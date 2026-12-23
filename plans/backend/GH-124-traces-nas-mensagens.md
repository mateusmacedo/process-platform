# GH-124: traces nas mensagens

Decisões: [relatório](./GH-124-relatorio-de-decisoes.md). Base: [ADR 0052](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md).

## Objetivo

A operação da pessoa continua depois da resposta: outbox, DynamoDB Streams, publicador, EventBridge, SQS e consumidores. O `traceparent` passa a ir junto com o fato, e cada publicador e consumidor abre um trace próprio, ligado por link ao de origem.

## Passos, um commit cada

1. Contratos (`traceparent` opcional), exemplos, ADR 0055 e nota no ADR 0032.
2. A `outbox` grava o `traceparent` no item e o põe na mensagem publicada.
3. `MessageSpan`, o publicador e o `StreamBatch`.
4. `board-consumer`.
5. `task-consumer`, por último, por causa da #115.
6. `integration-consumer`: o `Vertx`, o webhook sem cabeçalho e as entregas.
7. `run-consumer` e `access-consumer`, só o publicador.
8. Guia; a prova no Floci é de quem orquestra.

## Critérios de aceite

- No Floci, do trace de um cartão movido chega-se, pelo link, ao do consumidor que rodou a automação (depende da #123).
- Mensagem sem `traceparent`, ou com valor inválido, é processada igual, com teste.
- O contrato dos eventos continua compatível com os consumidores em versão anterior.
- O corpo do evento e ids de negócio não vão para o span.

## Fora

Temporal, o `InboxPoller` do `run-worker` (#125), resumo de lote e as varreduras por minuto.
