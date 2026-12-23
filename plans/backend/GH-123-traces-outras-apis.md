# GH-123: traces HTTP nas outras APIs Java

Decisões em [GH-123-relatorio-de-decisoes.md](./GH-123-relatorio-de-decisoes.md). Base: o trabalho da [#122](./GH-122-traces-http-bff-run.md).

## Escopo

1. `access`, `board`, `integration`, `process` e `task` com a lib `packages/tracing` e o endereço opcional do Collector no `serverless.yml`.
2. A entrada externa de eventos do `integration` abre trace novo: a lib ignora o contexto recebido nas rotas configuradas.
3. O webhook de saída sai sem cabeçalho de trace (`TracingPolicy.IGNORE`), com teste que falha se a política sair.
4. A parte comum dos testes de trace vai para as `testFixtures` da lib; cada API testa só o que é dela.
5. Gerador `service-java` do tipo `http` com a mesma configuração.
6. ADR 0052 e guias.

Fora: mensagens, Temporal e métricas.

## Validação

`spotlessApply` e `test` da lib, das seis APIs e do consumidor do `integration`, com cobertura, e o teste do gerador.
