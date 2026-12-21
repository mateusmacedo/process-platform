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
- **Escolhida**: 1. **Fonte**: o diff do lock, que troca só `cross-spawn@7.0.6` por `cross-spawn@7.1.2` (5 linhas). Atualização direta, porque o Renovate não age no repositório (relatório da GH-84).
