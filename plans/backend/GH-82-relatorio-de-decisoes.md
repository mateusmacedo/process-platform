# GH-82: relatório de decisões

Relatório da issue [#82](https://github.com/mateusmacedo/process-platform/issues/82), "Tirar o nx 24.0.0 que o nx-serverless resolve, com o undici e o semver vulneráveis", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-82-nx-serverless-catalog.md](./GH-82-nx-serverless-catalog.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Como o plugin passa a usar o nx do catálogo (21/12/2026, 12:46)

- **Questão**: o `tools/serverless/package.json` declara `nx` só como `peerDependencies` (`>=24.0.0`), sem `autoInstallPeers` configurado no `pnpm-workspace.yaml`; o pnpm instala para o projeto a versão mais baixa da faixa, a 24.0.0, que traz o `undici@7.29.0` e o `semver@7.8.5`.
- **Opções**: 1) manter o peer e declarar `nx` com `catalog:` em `devDependencies`, o padrão de peer com devDependency; ganha: o projeto usa a 24.1.1 da raiz, e quem consome o plugin continua com a faixa do peer; 2) estreitar a faixa do peer para `>=24.1.1`; perde: a faixa vira cópia da versão do catálogo e diverge a cada atualização do Nx; 3) override no `pnpm-workspace.yaml`; perde: esconde a causa.
- **Escolhida**: 1. **Fonte**: o `pnpm-lock.yaml` (`tools/serverless`: `nx` `>=24.0.0` resolvido para a 24.0.0) e o catálogo (`nx: 24.1.1`).
- **Atualização direta**: pelo mesmo motivo da GH-84, o Renovate não age no repositório.

### Esteira local (21/12/2026, 12:46 a 13:18)

- **Afetados**: todos os 42 projetos, porque o `pnpm-lock.yaml` mudou. `pnpm format:check`, `pnpm nx sync:check` e os afetados (`lint`, `typecheck`, `test` e `build`), um por vez, pela trava e pelo `heavy-run`: verdes (o `test` levou 12 minutos e o `build`, 10). O lock perdeu o `nx@24.0.0`, o `undici@7.29.0`, o `semver@7.8.5` e o `minimatch@10.2.5`.
- **E2E**: `pnpm nx e2e backoffice-e2e`, verde em 10 minutos. **Limite aceito**: o painel do Floci monta o checkout principal (ADR 0050), e não a worktree; como a mudança só toca o lock e o `package.json` do plugin, que o painel não usa em execução, o e2e da `main` vale para esta branch, e o CI do PR roda o e2e da própria branch.
