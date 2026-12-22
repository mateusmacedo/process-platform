# GH-93. As APIs depreciadas do Java pelos equivalentes, sem mudar o comportamento

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#93](https://github.com/mateusmacedo/process-platform/issues/93) (milestone `Security and Quality`) | Relatório: [GH-93-relatorio-de-decisoes.md](./GH-93-relatorio-de-decisoes.md)

## Objetivo

Levar à `main` as trocas de API depreciada que o mantenedor fez em 14 arquivos Java em 21/12/2026, separadas da [#92](https://github.com/mateusmacedo/process-platform/issues/92), com o comportamento de antes.

## Estado atual (com evidência)

- As versões do mantenedor estão nesta worktree sobre a `3a8d4461d`, já formatadas pelo Spotless; o backup está em `/tmp/claude-backups/20261221_170313/`.
- `UpdateItemEnhancedRequest.Builder.ignoreNulls(true)` equivale a `IgnoreNullsMode.MAPS_ONLY` (javadoc do método e do enum, `dynamodb-enhanced` 2.54.13). O `DynamoPeople` foi para `SCALAR_ONLY`, e o `DynamoAutomations` perdeu a opção, caindo no `DEFAULT`, que remove os atributos nulos.
- `WorkflowServiceStubs.healthCheck()` usa o `healthCheckAttemptTimeout` (padrão de 5 s), e não o `healthCheckTimeout`, que só vale para a conexão inicial do `newConnectedServiceStubs` (`ChannelManager.java:335`, `ServiceStubsOptions.java:943`, Temporal 1.42.0). O `setHealthCheckTimeout(2 s)` da `main` não afetava a prontidão.
- O `CardDueRequest` troca o `@Schema(example = ...)` por `examples`.
- Os 10 testes trocam varargs genéricos por chamadas encadeadas ou listas, e o `JsonNode.fields()` por `properties()`.

## Escopo

- `MAPS_ONLY` no `DynamoPeople` e no `DynamoAutomations`.
- O `TemporalConnection` sem o `setHealthCheckTimeout`, com o comportamento igual ao da `main`.
- O `examples` conferido contra o OpenAPI gerado e o contrato do `board`.
- Os testes do mantenedor como estão, se passarem.

## Validação

- A esteira local (`pnpm format:check`, `pnpm nx sync:check` e os afetados `lint`, `typecheck`, `test` e `build`), o e2e se afetado e a análise local do Sonar sobre o delta.

## Como voltar atrás

Reverter os commits devolve as APIs depreciadas.
