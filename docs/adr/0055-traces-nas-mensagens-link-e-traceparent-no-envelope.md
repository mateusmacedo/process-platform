# ADR 0055: Traces nas mensagens: link e `traceparent` no envelope

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

A operação da pessoa continua depois da resposta: outbox, DynamoDB Streams, publicador, EventBridge, SQS e consumidores. Os traces HTTP do [ADR 0052](./0052-traces-http-com-opentelemetry-nos-servicos.md) terminam na gravação, e o que acontece depois só se acha pelo `correlationId` no log. Nenhum desses saltos propaga contexto de trace sozinho. O publicador rejeita de vez o evento que o esquema recusa ([ADR 0032](./0032-outbox-eventos-e-idempotencia.md)).

## Decisão

- **Envelope**: `traceparent` opcional em todos os eventos do barramento, texto sem `pattern`. O `integration.webhook-event.v1`, que vai para terceiros, não o tem.
- **Gravação**: o item da outbox guarda o `traceparent` do span em andamento, só quando ele é válido e amostrado. O publicador o repassa sem trocar pelo do próprio span, e a varredura publica o mesmo valor, porque ele sai do item.
- **Link, e não pai**: cada publicador e consumidor abre um trace próprio, com um link sem atributo para o de origem. Todo consumidor aponta para o pedido da pessoa.
- **Trabalho sem span**: o provedor de propagação do `quarkus-opentelemetry` não anexa contexto quando nada foi capturado, e não desfaz o do trecho anterior quando ele já terminou, então o contexto fica na thread do cliente assíncrono e o trabalho seguinte o herdaria. O registro que o consumidor não trata anexa o contexto raiz (`MessageSpan.none()`). Em processo longo e concorrente, como o `run-worker`, o `InboxPoller` trata cada mensagem a partir da raiz: só a entrega corre dentro do `process <tipo>`, e a recusada antes disso (malformada ou sem rota) não herda o contexto de outra. Operação nova sem span nesse processo precisa do mesmo cuidado.
- **Lib**: o código de mensagem fica em `packages/outbox`, só com a `opentelemetry-api`. O SDK, o exportador e a chave de ligar vêm da `packages/tracing`, que cada consumidor acrescenta. Sem ela, nada acontece.
- **Leitura**: só o `traceparent`, pelo propagador W3C. O `tracestate` nunca é lido. Valor inválido vale como ausente.
- **Span**: nome `publish <tipo>` ou `process <tipo>`, com o tipo tirado de uma lista fechada: os contratos e o que o próprio serviço declara, que são os comandos internos dele (hoje, os do `run`, em `InternalCommands`), os fatos sem esquema que o stream dele trata (os do `board`, em `OutboxFacts`) e as funções que rodam sem mensagem. Tipo fora dela sai como `unknown`. Falha marca status de erro e `error.type`, sem `recordException`. Nenhum id de negócio, de evento ou de mensagem e nenhum conteúdo vão para o span ou o link.
- **Descarga**: nenhuma por invocação, como no ADR 0052.
- **Entregas de webhook**: a origem segue no JSON da fila interna; a requisição ao terceiro sai sem span e sem cabeçalho.

Alternativas descartadas:

- **Consumidor como filho do produtor**: as cadeias são longas, e o reprocessamento repetiria o pai.
- **`pattern` no esquema**: um `traceparent` ruim recusaria um fato de negócio.
- **`forceFlush` no fim de cada invocação**: somaria o prazo a cada lote com o Collector parado.

## Consequências

- **Ganhos**: do trace de um pedido chega-se ao dos consumidores dele pela consulta `{ link:traceID = "<id>" }`, escrita no [guia](../guides/observabilidade-local.md); o clique direto só existe na volta.
- **Custos**: os consumidores passam a carregar a extensão do OpenTelemetry e o Vert.x, com pacote e partida a frio maiores.
- **Limites**: a nova tentativa de webhook agendada pela varredura fica ligada ao trace da varredura, e não ao do fato.
- **Função que não trata mensagem**: cada execução abre um `process <função>`, com o nome numa lista fechada e sem link, porque nenhum fato a causa. São a varredura da outbox (`sweep`), em todos os serviços que a têm; o `reconciler` e o `schedule-sweep` do `board`; a varredura das entregas do `integration`; e os leitores de stream que só registram log.
- **Gatilho de revisão**: o primeiro deploy numa conta real, em que a função congela depois da resposta e o envio em lote perde spans.
