# GH-81. Documentação, comentários e textos de tela alinhados ao código

Estado: concluído, PR [#101](https://github.com/mateusmacedo/process-platform/pull/101) mesclado em 22/12/2026 (`914172ecb`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#81](https://github.com/mateusmacedo/process-platform/issues/81) (milestone `Escoteiros`) | Relatório: [GH-81-relatorio-de-decisoes.md](./GH-81-relatorio-de-decisoes.md)

## Objetivo

Alinhar ao código atual o que os achados do Escoteiro apontaram: documentos, comentários e textos de tela que divergem do que o repositório faz hoje.

## Estado atual (com evidência)

Cada item foi reconferido na árvore desta branch antes de editar:

- O ADR 0021 (linhas 15 e 71) dizia que o painel chama a API pelo navegador e que alcança o BFF só por `/auth/*`; hoje a API passa pelo BFF em `/panel-api/*` (`docs/adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md:22-32` e `apps/frontend/backoffice/next.config.js:35`). A linha 3 do `AGENTS.md` da raiz descrevia o `backoffice-bff` só como o BFF da sessão (`apps/backend/backoffice-bff/README.md:14-16`).
- O `README.md:24` e o `docs/architecture/overview.md:139` diziam 8 módulos e 2 envs de Terraform; o estado é de 16 módulos e 5 envs (`infra/terraform/AGENTS.md:3`).
- O ADR 0018 (linhas 25 e 33) liga a `apps/frontend/backoffice-mock/`, pasta que não existe mais.
- `pnpm nx reset infra-local` roda o comando do Nx que limpa o cache; o alvo do projeto é `reset` (`infra/local/project.json`).
- Os documentos do `process-cel` e do `contracts` dizem que o Vitest do painel roda os casos de conformidade da CEL, mas só o JUnit os roda (`docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md:3` e `:55`).
- O relatório de métricas rodou fora das 9h UTC nas duas execuções agendadas (`.github/workflows/engineering-metrics.yml:8`).
- O WHY do `accessTimeout` dizia que a sessão responde sem as permissões; o código responde 502 `authorization_unavailable` (`apps/backend/backoffice-bff/cmd/backoffice-bff/auth.go:131-134`).
- Três blocos de comentário passavam do limite de 6 linhas do hook de higiene: `RunStartRequested` (`CardFact.java`), o javadoc de `closedSteps` (`InterpreterWorkflow.java`) e o cabeçalho de `tools/sonar/analyze-branch.sh`.
- O histórico do cartão mostra "Mudança registrada." para `run.start-requested.v1` e `card.milestone-applied.v1` (`quadro/model/fact-text.ts`); "Mostrar mais" e "Carregar mais" nomeiam a mesma ação; a tela de Espaços não relê a sessão ao criar um espaço (`espacos/workspaces-screen.tsx`); a tabela de Conexões não mostra as chamadas por minuto nem os domínios (`conexoes/connection-table.tsx`).
- Não há guia da análise local do Sonar em `docs/guides`; o fluxo está na rule `local-ci-first` e em `tools/sonar/analyze-branch.sh`.

As escolhas de cada item estão no relatório de decisões.

## Escopo

Documentação: os ADRs 0021, 0002 e 0018, o `AGENTS.md` da raiz (só a linha 3), o `README.md` e o `docs/architecture/overview.md` (módulos e envs do Terraform), a skill `skill-ddd` e a `skill-go`, o comando `pnpm nx run infra-local:reset`, o que o Vitest do painel não roda de CEL, o guia da análise local do Sonar e o `docs/guides/github.md`.

Comentários: o WHY do `accessTimeout` e os blocos acima do limite do hook de higiene.

Textos de tela: o histórico do cartão, o rótulo único de carregar a próxima página, o seletor de espaço depois de criar um espaço, as colunas da tabela de Conexões e a dica de `string(int(...))` na CEL, com o caso de conformidade que a prova. O item da #79 dos avisos de `act` no `workspaces-screen.spec.tsx` também entra aqui, porque o arquivo é desta issue.

## Fora do escopo

- A observação do "repetir" (decisão do mantenedor de 22/12/2026 00:05): issue própria.
- A conferência visual do `xychart-beta` na issue #38: depende de olhar a página no navegador.
- O e2e, o Sonar e a esteira inteira: são de quem orquestra, no lote final.

## Validação

Duas rodadas pelo `heavy-run`, sob a trava: a primeira com `biome check --write` nos arquivos alterados, o `spotlessApply` de `board-core`, `process-cel` e `run-worker` e o `CelExpressionEngineConformanceTest` (76 casos, os dois novos incluídos); a segunda com os 20 specs do painel que mudaram ou consomem o que mudou (234 testes) e o Biome sem correção. As checagens leves (`check-instructions`, `check-floci-only`, `gofmt -l`, `bash -n`) passaram, e o `AGENTS.md` da raiz ficou com 199 linhas. Não rodaram: o e2e, o lint, o build, o `spotlessCheck` e o Sonar, que são do lote final de quem orquestra.

## Como voltar atrás

Reverter os commits da issue: cada projeto tem o seu.
