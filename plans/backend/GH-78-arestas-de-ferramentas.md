# GH-78. As arestas de ferramentas, esteira e configuração apontadas pelo Escoteiro

Estado: concluído, PR [#101](https://github.com/mateusmacedo/process-platform/pull/101) mesclado em 22/12/2026 (`914172ecb`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#78](https://github.com/mateusmacedo/process-platform/issues/78) (milestone `Escoteiros`) | Relatório: [GH-78-relatorio-de-decisoes.md](./GH-78-relatorio-de-decisoes.md)

## Objetivo

Corrigir, na causa, cada aresta de ferramenta, de esteira e de configuração que o Escoteiro apontou em várias entregas, ou registrar na issue a decisão de não corrigir.

## Estado atual (com evidência)

Conferido na `main` de 22/12/2026. A issue citava a `016dab294`; o mapeamento da issue foi feito só lendo o código.

1. `tools/go-fmt-check.sh:15`: o `git ls-files --cached` lista o arquivo apagado do disco e ainda no índice, e o `gofmt -l` aborta com `lstat ...: no such file or directory`. Quem chama: `ci.yml`, `release.yml` e o alvo `lint` dos serviços Go.
2. `tools/ai/hooks/bash-guard.mjs`: o corpo de um heredoc com delimitador entre aspas (`<<'EOF'`) é separado em linhas e lido como comando, e um texto que só cita `next dev` entre crases é negado. Não há nenhum teste de heredoc em `bash-guard.spec.mjs`.
3. `.github/workflows/sonar.yml` e `tools/sonar/analyze-branch.sh` repetem os passos de testes com cobertura (Java, Go, TypeScript e a âncora do lcov) e já divergem em escopo, em scanner e em alguns passos.
4. `apps/frontend/backoffice/next.config.js:27` lê `BFF_URL` no build (o Next executa os `rewrites` no build), e o `nx.json:192-193` não a lista nos inputs do filtro `@nx/next/plugin`: dois builds com `BFF_URL` diferente compartilham o cache.
5. O projeto não tem a config de `ephemeral-refs`; o hook de higiene lê `.claude/rules/ephemeral-refs.yml`, e `.claude/rules` é um link simbólico para `.agents/rules`.
6. O passo `Verificar sync` do `ci.yml:101` herda só o `timeout-minutes` do job (30 min). A medição de 120 execuções do CI deu mediana de cerca de 17 s e máximo de 415 s; o travamento de 10 minutos da issue não aparece nos dados, porque o passo cancelado não tem `completed_at`.
7. `tools/ai/github/metrics-calculate.mjs` (`failedMerges`): o PR mesclado conta como falha quando o seguinte na ordem de merge é uma correção em até `FOLLOW_UP_HOURS`, sem nenhuma relação entre os dois. O #70 (`docs`, só `plans/`) contou pelo #72 (`fix`, outra área); os dois têm `area:docs`.
8. 13 linhas `%dev` em 12 `application.properties` dos serviços Java (a issue dizia 10): doze `%dev.quarkus.log.console.json.enabled=false`, uma `%dev.run-worker.temporal.namespace` e o comentário obsoleto do worker. O perfil `dev` só liga por `quarkusDev`, `quarkusRun` e `quarkusRemoteDev` ou por `quarkus dev`, que o ADR 0050 e a rule `floci-only` proíbem. As linhas voltam a nascer pelos 3 templates do gerador `service-java` e pela skill `skill-error-handling`.
9. `apps/backend/backoffice-bff/serverless.yml` declara `/auth/*` e `/panel-api/v1/workspaces/{proxy+}`, mas não as rotas `/access` que o BFF registra (`access_routes.go`); o NOTE diz "só no modo HTTP local".
10. Reconferências: (a) o `allowedDevOrigins` com `127.0.0.1` (`next.config.js`) não é usado pelo e2e, mas o ADR 0006 manda declará-lo; (b) o 500 do `board` depois do logout não foi reproduzido, porque o mapeamento só leu código; (c) o container sem `--rm` do esboço de fitness functions é a exceção `dockerRun` do `check-floci-only.mjs`.

## Escopo

- **Item 1**: o `go-fmt-check.sh` passa a ignorar os caminhos que não existem no disco, e um spec pequeno por `spawnSync` em repositório temporário cobre o caso.
- **Item 2**: o `bash-guard` trata o corpo do heredoc de delimitador entre aspas como texto, com casos de teste para o que continua negado.
- **Item 3**: não unificar (decisão do mantenedor); as diferenças ficam numa seção nova de `docs/guides/desempenho-e-recursos.md`, com um item no checklist da esteira. O `analyze-branch.sh` não muda.
- **Item 4**: `BFF_URL` nos inputs de env do `build` no `nx.json`.
- **Item 5**: `.agents/rules/ephemeral-refs.yml` com a allowlist mínima (`.agents/rules/**`, `**/AGENTS.md` e `tools/ai/**/*.spec.mjs`), e uma frase no `.agents/README.md` sobre o arquivo.
- **Item 6**: `timeout-minutes: 10` no passo `Verificar sync` do `ci.yml`.
- **Item 7**: o antecessor só de documentação (label `Docs`) deixa de contar, e os dois PRs precisam de `area:*` em comum, sem contar `area:docs`; a função, o teste, o texto do relatório (`metrics-render.mjs`) e a linha da métrica em `docs/guides/github.md` mudam juntos.
- **Item 8**: sai o `%dev` dos 12 `application.properties`, dos 3 templates do gerador e da skill `skill-error-handling`.
- **Item 9**: só o NOTE do `serverless.yml` (as rotas `/access` não entram no API Gateway).
- **Item 10a**: só o WHY do `next.config.js`. **10b**: reconferência no Floci, pendente. **10c**: decisão de não corrigir, registrada na issue.

## Fora do escopo (reportado)

- `NEXT_PUBLIC_INTEGRATION_EVENTS_ORIGIN`, também lida no build e ausente dos inputs do `nx.json`.
- O `timeout-minutes` do passo `Verificar sync` do `release.yml:77`.
- O mesmo falso positivo de corpo de heredoc multilinha no `check-floci-only.mjs`, em scripts e blocos de Markdown.
- O padrão `\bplans/` do plugin de higiene, que casa `migration-plans/` (config global, fora do repositório).

## Validação

- Um `heavy-run` só, com os specs de `ai-instructions` que mudaram (`bash-guard`, `go-fmt-check`, `metrics-calculate`, `metrics-render`), os specs do gerador `service-java` do `nx-serverless` e o `biome check --write` dos arquivos TypeScript, JavaScript, JSON e Markdown alterados.
- `bash tools/lint-actions.sh`, `node tools/ai/check-instructions.mjs` e `node tools/ai/check-floci-only.mjs`.
- `git grep -n '%dev'` sem sobra, e a reprodução do `go-fmt-check.sh` (antes 123, depois 0).
- Nenhum arquivo Java muda, então o `spotlessApply` e os testes de Gradle não rodam. O `nx.json` deixa todos os projetos como afetados; o `affected`, a suíte completa e o e2e ficam com quem orquestra, uma vez por lote.

## Resultado da validação

- `biome check --write` dos arquivos alterados; 11 specs de `ai-instructions` (387 testes: `bash-guard`, `go-fmt-check`, as métricas e `check-floci-only`) e os 3 specs do gerador `service-java` (39 testes) passaram, num só `heavy-run`. Depois da correção do `bash-guard` (o corpo do heredoc fica quando há um shell em qualquer palavra da linha), `hooks/bash-guard` e `check-floci-only` rodaram de novo (279 testes) e passaram.
- `bash tools/lint-actions.sh`, `node tools/ai/check-instructions.mjs` e `node tools/ai/check-floci-only.mjs` passaram; `bash tools/go-fmt-check.sh apps/backend/backoffice-bff` saiu com 0; `git grep -n '%dev'` não acha nada fora de `plans/`.
- Correção da revisão do trabalho: `biome check --write` dos seis arquivos que mudaram (sem correções), `hooks/bash-guard` e `check-floci-only` (289 testes, 165 e 124) e `node tools/ai/check-floci-only.mjs` (306 arquivos) passaram, num só `heavy-run`. O guarda passa a ler a linha lógica do heredoc (linhas ligadas por `\`) e a negar também `ksh`, `fish`, `csh`, `tcsh` e `su`; o `sudo -s`, o `sudo -i`, o `exec $SHELL`, o `ssh` e um `<<'X'` dentro de uma string com a linha de fechamento adiante seguem como risco aceito.
- Ficam para a esteira de quem orquestra: o `nx affected` (o `nx.json` marca todos os projetos), o `spotlessCheck` dos projetos Java (nenhum `.java` mudou) e o e2e.

## Pendências

- **10b**: reconferir no Floci o 500 do `board` depois do logout (login, logout, `GET` dos quadros e um pedido em voo no logout); se der 500 pelo mapeamento do `AccessGrants`, abrir issue própria.
- **Issue #78**: registrar nela as decisões de não corrigir (itens 3, 9, 10a e 10c) e o que ficou como achado do Escoteiro.

## Como voltar atrás

Cada item é um commit por projeto; reverter o commit devolve o estado anterior. A mudança de definição da métrica (item 7) muda a série histórica das métricas a partir da próxima geração do relatório.
