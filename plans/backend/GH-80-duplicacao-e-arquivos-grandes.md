# GH-80. Tirar a duplicação e dividir os arquivos grandes apontados pelo Escoteiro

Estado: concluído, PR [#101](https://github.com/mateusmacedo/process-platform/pull/101) mesclado em 22/12/2026 (`914172ecb`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#80](https://github.com/mateusmacedo/process-platform/issues/80) (milestone `Escoteiros`) | Relatório: [GH-80-relatorio-de-decisoes.md](./GH-80-relatorio-de-decisoes.md)

## Objetivo

Remover as cópias de código que o Escoteiro apontou e dividir os 10 arquivos acima de ~300 linhas, sem mudar comportamento, salvo a categoria do log do laço do stream (escopo 3): os testes existentes passam sem alteração de asserção.

## Estado atual (com evidência)

- O texto "Sua sessão expirou. Entre de novo para continuar." está em 10 arquivos de produção: oito constantes `SESSION_EXPIRED` locais em `apps/frontend/backoffice/src/shared/api` (`board-errors.ts:36`, `connection-errors.ts:19`, `inbound-integration-errors.ts:19`, `panel-api.ts:63`, `process-errors.ts:20`, `run-errors.ts:19`, `task-errors.ts:20`, `webhook-errors.ts:18`), o literal de `access-api.ts:146` e o JSX de `layout/default-layout.tsx:103`.
- A ordem por nome normalizado do `access` está em `ListMyWorkspaces`, em `AccessTable.workspaceByName` (que monta a chave `NAME#<normalizado>#<id>`) e nos dois `InMemoryWorkspaces` de teste.
- Os `StreamHandler`, os `Changes` e os `ChangeRecord` de `run-consumer` e `task-consumer` são idênticos fora a linha do `package`; os do `board-consumer` também, com o `integer(String)` a mais no `ChangeRecord`. O do `integration-consumer` é outra variante (sem `LogContext`, outro texto de log).
- `ProcessRun` (`run-core`) monta o record à mão em 3 criações (`start`, `startChild`, `startMigrated`) e em 6 cópias (`markSteps`, `closeMigrated`, `close`, `with`, `withActivations`, `withIncidents`).
- Os `metrics.go` do `backoffice-bff` e do `activity-worker` diferem só no nome do serviço (linha 15).
- Dez arquivos passam de ~300 linhas: `blocks.ts` (528), `draft-fields.ts` (462), `task-contract.ts` (429), `process-run-viewer.tsx` (398), `run-step-panel.tsx` (394), `incident-resolution.ts` do e2e (387), `run-contract.ts` (379), `run-flow.ts` do e2e (352), `shared/process/fields.ts` (342) e `step-forms.ts` do e2e (333). A rule `file-size-limits` manda avisar, propor e alinhar antes de dividir; o mantenedor aprovou o plano em 22/12/2026 (decisão 9 do relatório).

## Escopo

1. Constante única `SESSION_EXPIRED_MESSAGE` em `shared/api/api-result.ts`, usada pelos 10 arquivos.
2. Comparador único da ordem por nome do `access`, no domínio (`Workspace`), usado pelo caso de uso, pela tabela e pelos dois repositórios de teste.
3. Código comum dos `StreamHandler` na lib `packages/outbox`: `StreamRecord`, `StreamChanges` e `StreamBatch`, sem bean, e um `StreamHandler` fino por consumer (`run`, `task` e `board`). A única mudança observável é a categoria do logger do laço, que passa de `dev.processplatform.<serviço>.consumer.adapters.in.stream.StreamHandler` para `dev.processplatform.outbox.StreamBatch`; quem filtra log por essa categoria deixa de casar. Os textos (`Stream batch handled` e `Stream record failed`), o timeout de 20 s, a parada na primeira falha, o `batchItemFailures` e o MDC continuam iguais.
4. Auxiliar de cópia do `ProcessRun`: `withSteps` e `closedAs` no lugar das seis cópias montadas à mão.
5. Divisão dos 10 arquivos, sem barrel, com mão única de import; o spec do catálogo de blocos e o dos leitores do `run` seguem o nome do módulo.
6. `metrics.go`: as duas cópias ficam, com o motivo registrado no relatório (decisão 7 do mantenedor); nenhum arquivo Go muda.

## Fora do escopo

- O `StreamHandler` do `integration-consumer` (decisão 8 do mantenedor): variação de comportamento, fica como achado do Escoteiro.
- `LoggedChanges`, repetido em `run`, `task` e `integration` (o ponto de partida do gerador), e a constante `UNAUTHORIZED = 401`, repetida nos mesmos 10 arquivos do frontend: só reportados.
- Os outros arquivos acima de 300 linhas em `apps/frontend` e o `sanitizeBlockData` (84 linhas): só reportados.

## Validação

Rodada única no fim, pelo `heavy-run`, com os alvos do CI e o e2e a cargo de quem orquestra:

- Biome (`check --write`) nos arquivos alterados e `tsc --noEmit` do `backoffice` e do `backoffice-e2e`, porque as divisões trocam o caminho de import em dezenas de arquivos e o Vitest não confere tipo.
- Vitest dos 47 specs dos arquivos alterados e dos vizinhos deles (605 testes).
- Gradle: `spotlessApply` e os testes do `outbox` (`StreamBatchTest`, `StreamBatchLogContextTest`, `HandlersTest`), dos consumers `run`, `task` e `board`, do `access-core`, do `access` (`AccessTableTest`, `DynamoWorkspacesTest`, `MeResourceTest`) e do `run-core` (`ProcessRun*`, 128 testes), e a compilação dos testes do Floci do `board-consumer`.
- Fica para quem orquestra: `pnpm nx affected` de `lint`, `test` e `build`, o e2e (os três arquivos do simulador não têm spec próprio) e a análise do Sonar do delta.

## Como voltar atrás

Cada projeto Nx tem o seu commit, e a divisão de arquivo é troca de import: reverter o commit do projeto devolve o estado anterior sem migração de dado.
