Situação: PARCIAL

# Retorno: observabilidade do pacote 1 da entrega 13 (#179, #180, #181)

Nada foi compilado, formatado nem testado (proibição do pedido). Nenhum commit.

## Feito até aqui (código)

- Difusão: `BroadcastSignal.execute` devolve `Reach` (receberam e já encerradas); `SignalDelivery.deliver` devolve booleano; as duas rotas logam inscritas, entregues e encerradas (zero também) e medem `SignalBroadcastReach` (`SignalReach.java` novo).
- Workflow: descarte de sinal e de escalação com linha e medida, mãe encerrada com contagem e códigos, escalação recusada, incidente `unhandled-error` e `fail` sem captura com WARN (`InterpreterWorkflow.java`, `WorkflowMeasures.java` novo).
- Fatos: `EventMeasures.java` novo na `run-persistence`, ligado ao `DynamoRuns.save`; constantes em `MetricLines`.
- M2: `MessageSpan` aceita `Messages`; `OutboxSettings` leva as mensagens; `InternalCommands` no `run-core`; ADR 0055 linha 18 revisada.
- Testes escritos: `BroadcastSignalTest`, `SignalDeliveryTest`, `SignalBroadcastRoutesTest`, `DynamoRunsMetricTest`, `MessageSpanTest`, `TracedBatchesTest`, `InboxPollerTracingTest`, `OutboxWiringTest` (run).

## Falta

Testes do workflow e do replay com trace; exemplos `with-traceparent`; runbook; auditoria da integração; painel M1; READMEs e ADR 0057; tabela final.
