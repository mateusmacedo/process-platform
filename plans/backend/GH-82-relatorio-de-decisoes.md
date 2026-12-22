# GH-82: relatório de decisões

Relatório da issue [#82](https://github.com/mateusmacedo/process-platform/issues/82), "Tirar o nx 24.0.0 que o nx-serverless resolve, com o undici e o semver vulneráveis", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-82-nx-serverless-catalog.md](./GH-82-nx-serverless-catalog.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                              | Escolha                                                                                                                                                                        |
| ---------------- | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 21/12/2026 11:54 | Como seguir                          | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                     |
| 21/12/2026 13:30 | Como rodar o e2e local de uma branch | Mover o state do env `backoffice` do checkout principal para a worktree, rodar o `dev` e o e2e nela e, depois do merge, devolver o state e rodar o `dev` do checkout principal |

## Escolhidas pelo caminho recomendado

### Como o plugin passa a usar o nx do catálogo (21/12/2026, 12:46)

- **Questão**: o `tools/serverless/package.json` declara `nx` só como `peerDependencies` (`>=24.0.0`), sem `autoInstallPeers` configurado no `pnpm-workspace.yaml`; o pnpm instala para o projeto a versão mais baixa da faixa, a 24.0.0, que traz o `undici@7.29.0` e o `semver@7.8.5`.
- **Opções**: 1) manter o peer e declarar `nx` com `catalog:` em `devDependencies`, o padrão de peer com devDependency; ganha: o projeto usa a 24.1.1 da raiz, e quem consome o plugin continua com a faixa do peer; 2) estreitar a faixa do peer para `>=24.1.1`; perde: a faixa vira cópia da versão do catálogo e diverge a cada atualização do Nx; 3) override no `pnpm-workspace.yaml`; perde: esconde a causa.
- **Escolhida**: 1.
- **Por quê**: O projeto passa a usar a 24.1.1 da raiz e quem consome o plugin continua com a faixa do peer, enquanto estreitar a faixa a transformaria em cópia da versão do catálogo e o override esconderia a causa.
- **Fonte**: o `pnpm-lock.yaml` (`tools/serverless`: `nx` `>=24.0.0` resolvido para a 24.0.0) e o catálogo (`nx: 24.1.1`).
- **Atualização direta**: pelo mesmo motivo da GH-84, o Renovate não age no repositório.

### Esteira local (21/12/2026, 12:46 a 13:18)

- **Afetados**: todos os 42 projetos, porque o `pnpm-lock.yaml` mudou. `pnpm format:check`, `pnpm nx sync:check` e os afetados (`lint`, `typecheck`, `test` e `build`), um por vez, pela trava e pelo `heavy-run`: verdes (o `test` levou 12 minutos e o `build`, 10). O lock perdeu o `nx@24.0.0`, o `undici@7.29.0`, o `semver@7.8.5` e o `minimatch@10.2.5`.
- **E2E da primeira rodada**: `pnpm nx e2e backoffice-e2e`, verde em 10 minutos, mas contra o painel montado no checkout principal, isto é, o código da `main`. Essa rodada não vale como e2e da branch (entrada seguinte).

### Correção: o painel monta a pasta de quem roda o `apply` (21/12/2026, 13:23 a 13:30)

- **Premissa errada**: registrei que o painel do Floci "monta o checkout principal, e não a worktree" e aceitei o e2e da `main` como limite. O mantenedor pediu a conferência do env, do alvo `dev` e do ADR 0050.
- **O que vale**: o alvo `dev` do painel roda o `infra-local-backoffice:apply` com `TF_VAR_workspace_root="$(git rev-parse --show-toplevel)"`, e o módulo `panel` monta essa pasta (`infra/terraform/envs/local/backoffice/variables.tf:30`, "o alvo apply do Nx passa o da worktree em uso"; ADR 0050, linha 24). Quem escuta na 3000 é o container do Floci (`127.0.0.1:3000->3000`), no listener HTTPS do ALB que leva à tarefa do painel; a tarefa montava o checkout principal porque o último `apply` rodou lá (`docker inspect`).
- **Tentativa e falha**: `pnpm nx dev backoffice` e depois o `apply` direto na worktree falharam: o state do env é local, na pasta do env (ignorado pelo git), e a worktree começou sem ele, então o Terraform tentou criar as 16 peças, e as 8 primeiras foram recusadas como já existentes. Nada foi criado (nenhum "Creation complete") e nenhum state ficou na worktree. **Fonte**: `apply-82.log` da sessão.
- **Decisão do mantenedor** (13:30): mover o state. **Como**: backup do state do checkout principal, cópia para a worktree, `pnpm nx dev backoffice` e o e2e na worktree; depois do merge, o state volta ao checkout principal e o `dev` roda de lá, antes de a worktree ir para a lixeira.
- **Achado**: o env `backoffice` não funciona em worktree sem mover o state, embora a variável diga que o `apply` passa a worktree em uso.

### O e2e da branch e o cache do Nx (21/12/2026, 13:31)

- **Questão**: com o painel montado na worktree (o `pnpm nx dev backoffice` da worktree passou, e o `docker inspect` mostrou a tarefa nova montando `.claude/worktrees/GH-82-nx-serverless-catalog`), o `pnpm nx e2e backoffice-e2e` voltou do cache em 201 ms, com o resultado da rodada das 13:08, que testou o código da `main`: os inputs da tarefa não incluem o painel que ela testa.
- **Opções**: 1) mandar para a lixeira só a entrada de cache dessa tarefa (`~/.nx/b82a07c55126485a/cache/4530219874141500926` e a saída dela) e rodar de novo; ganha: o e2e roda contra a branch, sem mexer no resto do cache; 2) pular o cache do Nx na chamada; perde: a rule `agent-orchestration` proíbe; 3) `pnpm nx reset`; perde: apaga o cache de todos os projetos e encarece as próximas validações.
- **Escolhida**: 1.
- **Por quê**: Só a entrada de cache dessa tarefa vai para a lixeira, então o e2e roda contra a branch sem mexer no resto do cache, ao contrário de pular o cache, que a rule `agent-orchestration` proíbe, e do `pnpm nx reset`, que encarece as próximas validações.
- **Fonte**: a saída "existing outputs match the cache" e a busca pela saída do e2e criada depois das 13h no cache.
- **Achado**: o alvo `e2e` com cache não percebe a troca do código servido pelo painel; vale levar ao mantenedor.

### E2E da branch (21/12/2026, 13:33 a 13:42)

- `pnpm nx e2e backoffice-e2e` contra o painel montado na worktree: 322 testes verdes em 9,3 minutos, sem cache (`Cache: 0/1 hit`). **Fonte**: `e2e-82c.log` da sessão.

### Pós-merge (21/12/2026, 14:31)

- O e2e da branch rodou de novo com o painel do Floci montado na worktree (state movido, decisão do mantenedor de 13:30): 322 verdes. A análise do Sonar no `d4aaa7036` ficou com o gate OK e nenhum achado; o `ready` saiu às 14:13, e os 12 checks passaram.
- O merge por rebase entrou às 14:31 (`3a8d4461d`), e a #82 fechou com o `Target date` de 21/12/2026. Os alertas do `undici` (#9 a #18 e #24 a #31) e do `semver` (#39) estão `fixed`.
- O state do env `backoffice` voltou ao checkout principal às 17:44, com o `dev` da #92, e a worktree foi para a lixeira às 17:58.
