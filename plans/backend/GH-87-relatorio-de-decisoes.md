# GH-87: relatório de decisões

Relatório da issue [#87](https://github.com/mateusmacedo/process-platform/issues/87), "Atualizar o terser vulnerável que chega pelo vite e pelo webpack", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-87-terser.md](./GH-87-terser.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                        | Escolha                                                                                                                                                                                                          |
| ---------------- | ---------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                    | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                                       |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam          | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 1, com #75, #76, #77, #93, #87 e #86                                                         |
| 21/12/2026 23:04 | O `pnpm update` não sobe o `terser` transitivo | Acrescentar `terser@5.51.2: 5.51.4` ao bloco `overrides` aprovado para o `minimatch` (GH-86). Opções: 1) o mesmo bloco `overrides` (recomendada); 2) investigar mais o `pnpm update`, com a #87 indo para o PR 2 |

## Escolhidas pelo caminho recomendado

### Atualizar só o lock (21/12/2026, 20:41)

- **Questão**: a issue manda levar o pacote à versão corrigida pelo Renovate, atualizando a dependência que o puxa.
- **Opções**: 1) re-resolver o `terser` dentro das faixas atuais, só no lock; ganha: nenhum `package.json` muda, porque o `minimizer-webpack-plugin` aceita `^5.51.0`; 2) subir o `vite` ou o `webpack`; perde: mudança maior sem necessidade; 3) esperar o Renovate; perde: ele não age no repositório (relatório da GH-84).
- **Escolhida**: 1.
- **Por quê**: Re-resolver dentro das faixas atuais não muda nenhum `package.json`, porque o `minimizer-webpack-plugin` aceita `^5.51.0`, sem subir o `vite` ou o `webpack` nem esperar um Renovate que não age no repositório.
- **Fonte**: o mapa da issue (`pnpm view terser versions` e as dependências do plugin) e o relatório da GH-84.

### A atualização que não andou (21/12/2026, 20:55)

- **Questão**: `pnpm update terser --recursive --depth Infinity`, com e sem `--lockfile-only`, e `pnpm update 'terser@^5.51.3' --recursive --depth Infinity` terminaram sem erro e sem mudar o lock; o registro tem a 5.51.4 como `latest`, e o `minimizer-webpack-plugin` aceita `^5.51.0`.
- **Opções**: 1) parar depois de três tentativas e levar ao mantenedor o override, que a documentação do pnpm indica para fixar dependência transitiva (`docs/cli/update.md`, "Updating to a specific version"); 2) seguir tentando outras formas do `pnpm update`; perde: tempo sem causa conhecida.
- **Escolhida**: 1; o mantenedor aprovou o override (tabela acima). Depois do `pnpm install`, o `pnpm why -r terser` mostra só a `terser@5.51.4`.
- **Por quê**: Três tentativas terminaram sem mudar o lock e seguir tentando outras formas do `pnpm update` gastaria tempo sem causa conhecida, então o override que a documentação do pnpm indica foi ao mantenedor.
- **Fonte**: a saída dos três `pnpm update` e o `pnpm view terser dist-tags`.

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
