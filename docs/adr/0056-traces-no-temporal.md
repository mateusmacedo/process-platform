# ADR 0056: Traces no Temporal

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

A execução de um processo passa pelo Temporal: o `run-worker` (Java) conduz o workflow e o `activity-worker` (Go) executa as atividades automáticas. Com os traces do [ADR 0052](./0052-traces-http-com-opentelemetry-nos-servicos.md), o trace para na entrada do `run-worker`.

O Temporal repete o histórico de um workflow para refazer o estado (reinício, despejo do cache). No `temporal-opentracing` 1.42.0, usado por baixo do `temporal-opentelemetry`, a guarda contra o replay existe só na saída do workflow: a entrada abre `RunWorkflow`, `HandleSignal` e `HandleUpdate` de novo a cada replay. O módulo também grava o id do workflow, da execução e da atividade em atributos, e a mensagem e a pilha do erro num evento.

## Decisão

- **Java**: os interceptors oficiais do `temporal-opentracing`, com a ponte `opentelemetry-opentracing-shim` do BOM do Quarkus e um provedor de spans do `run-worker`.
- **Go**: o interceptor oficial do contrib `opentelemetry`, registrado só no worker.
- **Workflow sem span**: ele só repassa o contexto de quem o iniciou. As atividades são filhas do `StartWorkflow`, antes e depois do replay.
- **Recomeço do histórico** (`continueAsNew`, [ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)): o contexto do início vai no cabeçalho do histórico novo, e as atividades dele ficam no mesmo trace. Cada recomeço emite um span `StartContinueAsNewWorkflow:RunWorkflow`, sem atributo, uma vez e fora do replay.
- **Duração da execução**: a atividade que grava o encerramento emite um span `run completed`, `run failed` ou `run cancelled`, do início ao fim da execução, sem atributo. Ele nasce na atividade, e não no workflow, para o replay não o repetir.
- **Spans sem dado**: nos dois lados, saem só o nome, o pai e o resultado. Atributo, evento, link e descrição do status são descartados.
- **Cabeçalho**: o `_tracer-data` do Temporal, com `traceparent` e sem `baggage`.
- **Raiz**: no `run-worker`, só o consumo de uma mensagem e a rodada de uma agenda (`process run-reconciler`, `process run-migration-reconciler` e `process run-message-expiry`) começam um trace; o `activity-worker` nunca começa. O `InboxPoller` abre o `process <tipo>` do [ADR 0055](./0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md) em volta da entrega, e o início do workflow fica dentro dele. O processo é longo e concorrente: o que não é entrega passa pela raiz (`MessageSpan.none()`), para não herdar o contexto da mensagem anterior.
- **Desligado por padrão**: sem `observability/otlp/endpoint` no SSM, nenhum interceptor de trace é registrado.
- **Chaves do log**: um interceptor à parte (`CorrelatedLines`), registrado sempre, põe no `mdc` das linhas do workflow e das atividades o workspace, a execução e a operação, lidos da entrada. Ele não abre span, não gera comando e não muda o histórico.
- **Descarga**: os spans pendentes saem no desligamento, depois de o worker drenar: no Java pela descarga do próprio Quarkus (até 2 s) e no Go em até 3 s.

Alternativas que ficaram de fora:

- `temporal-opentelemetry` com `configureTracing`: repete spans no replay e grava ids, sem gancho para mudar o provedor de spans.
- Interceptor próprio na API do OpenTelemetry: dispensa a ponte, mas exige manter o protocolo do cabeçalho.

## Consequências

- **Ganhos**: a mensagem, o `run-worker`, a atividade Java e a atividade Go aparecem num trace só; o replay não repete span, conferido no Floci parando o `run-worker` com a execução aberta.
- **Custos e riscos**: a execução que encerra fora do workflow (cancelada antes de começar, migrada ou corrigida pelo reconciliador) não tem o span da duração, e a atividade do encerramento repetida depois de gravar o emite de novo. Numa execução longa, todas as atividades ficam no trace do início, mesmo as que vêm depois de um sinal ou de um recomeço do histórico. A tarefa de workflow que falha é refeita pelo Temporal, e o `StartActivity` dela aparece outra vez, embora a atividade rode uma só. As agendas abrem um trace por rodada, também quando ela não acha nada: o reconciliador de migrações roda a cada 15 s, o vencimento das mensagens a cada minuto e o reconciliador das execuções a cada 5. O Início por tempo é um workflow que vive enquanto o vínculo está ativo: o agendamento fica no trace da ativação, mesmo depois de recomeçar o histórico, e cada disparo abre o trace dele, para um vínculo de meses não juntar todas as execuções num trace só. A ponte OpenTracing foi depreciada no OpenTelemetry 1.63.0.
- **Gatilho de revisão**: a remoção da ponte OpenTracing, ou o `temporal-opentelemetry` passar a ignorar o replay na entrada do workflow.
