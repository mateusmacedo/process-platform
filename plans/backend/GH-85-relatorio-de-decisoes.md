# GH-85: relatório de decisões

Relatório da issue [#85](https://github.com/mateusmacedo/process-platform/issues/85), "Atualizar o cross-spawn vulnerável que chega pelo eslint e pelo execa", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-85-cross-spawn.md](./GH-85-cross-spawn.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                   | Escolha                                                                                                                    |
| ---------------- | ------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                                               | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |
| 21/12/2026 13:30 | Como rodar o e2e local de uma branch                                      | Mover o state do env `backoffice` para a worktree, rodar o `dev` e o e2e nela e, depois do merge, devolver o state         |
| 21/12/2026 15:08 | As 616 alterações de imports Java do checkout principal                   | São do mantenedor e ficam; o painel segue montado na worktree da GH-82 até o checkout principal ficar limpo                |
| 21/12/2026 15:25 | A validação parada por memória (2,3 GB livres, o `heavy-run` pede 3,5 GB) | Parar por hoje; a GH-85 fica em commits locais, sem push, e a próxima sessão retoma pela esteira local                     |

## Escolhidas pelo caminho recomendado

### Como atualizar o cross-spawn (21/12/2026, 15:12)

- **Questão**: a cópia `cross-spawn@7.0.6` vem do `eslint@9.39.5` e do `execa@8.0.1`, e a 7.1.1 corrige os três alertas.
- **Opções**: 1) `pnpm update cross-spawn --recursive --depth Infinity`, que sobe a dependência transitiva dentro das faixas dos pais; ganha: o lock muda só nesse pacote; 2) override no `pnpm-workspace.yaml`; perde: fixa uma versão que os pais já aceitam.
- **Escolhida**: 1.
- **Por quê**: A atualização dentro das faixas dos pais muda o lock só nesse pacote, enquanto o override fixaria uma versão que os pais já aceitam.
- **Fonte**: o diff do lock, que troca só `cross-spawn@7.0.6` por `cross-spawn@7.1.2` (5 linhas). Atualização direta, porque o Renovate não age no repositório (relatório da GH-84).

### A retomada depois da #92 (21/12/2026, 20:10)

- **Questão**: a GH-85 ficou parada às 15:25 por memória; entre a pausa e a retomada, a #92 (o formato do código, PR #94), a #95 (o heap do Gradle no CI, PR #96) e a #97 (a corrida do teste de pausa) entraram na `main`.
- **Opções**: 1) rebasear sobre a `origin/main` (`91d4f6ffa`), com a linha da GH-85 no fim do índice dos planos, e rodar a esteira inteira de novo; ganha: o lock novo é validado sobre o código que está na `main`; 2) abrir o PR sobre a base antiga; perde: a validação da máquina não seria a do merge.
- **Escolhida**: 1. O único conflito foi o `plans/backend/README.md` (a tabela, que o Biome realinhou na `main`); o `pnpm-lock.yaml` entrou sem conflito, e a `cross-spawn@7.0.6` segue fora dele.
- **Por quê**: O lock novo é validado sobre o código que está na `main`, enquanto abrir o PR sobre a base antiga faria a validação da máquina divergir da do merge.
- **Fonte**: o `git rebase` e o `grep` no lock.

### O e2e contra o painel da worktree (21/12/2026, 20:10)

- **Questão**: o lock afeta todos os projetos, o `backoffice-e2e` entre eles, e o painel do Floci monta a pasta de quem roda o `apply`, hoje o checkout principal.
- **Opções**: 1) o caminho que o mantenedor escolheu para a GH-82 às 13:30: copiar o state do env `backoffice` para a worktree (com backup), rodar o `pnpm nx dev backoffice` nela e o e2e, e devolver o state e o `dev` ao checkout principal depois do merge; ganha: o e2e roda com as dependências do lock novo; 2) rodar o e2e contra o painel do checkout principal; perde: o painel usaria o lock da `main`.
- **Escolhida**: 1.
- **Por quê**: O e2e roda com as dependências do lock novo, enquanto o painel do checkout principal usaria o lock da `main`.
- **Fonte**: a decisão do mantenedor de 13:30 (tabela acima) e o relatório da GH-82.

### Pós-merge (21/12/2026, 20:54)

- O PR #98 entrou na `main` por rebase às 20:54 (`8d76983e7`), com os 12 checks verdes, e a #85 fechou com o `Target date` de 21/12/2026. Os alertas #33, #36 e #37 do Dependabot estão `fixed`.
- O state do env `backoffice` voltou ao checkout principal, com o `dev` dele; a worktree foi para a lixeira, e a branch local foi apagada.
