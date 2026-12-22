# GH-86: relatório de decisões

Relatório da issue [#86](https://github.com/mateusmacedo/process-platform/issues/86), "Atualizar as cópias vulneráveis do minimatch", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-86-minimatch.md](./GH-86-minimatch.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                                      | Escolha                                                                                                                                                                                                                                                                              |
| ---------------- | ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 21/12/2026 11:54 | Como seguir                                                                  | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                                                                                                           |
| 21/12/2026 20:35 | Como fechar os alertas do minimatch sem versão corrigida do nx e do @swc/cli | Override por versão no pnpm-workspace.yaml: minimatch@11.0.8 e minimatch@9.0.9 para 11.0.10, com WORKAROUND(GH-86) acima; sai quando o nx e o @swc/cli corrigirem. Opções: 1) override por versão (recomendada); 2) override do nx e tirar o @swc/cli; 3) esperar versões corrigidas |
| 21/12/2026 20:40 | Quantos PRs para as issues que restam                                        | Dois PRs no total (pedido do mantenedor: um PR por issue, com o CI completo, não é aceitável). Esta issue vai no PR 1, com #75, #76, #77, #93, #87 e #86                                                                                                                             |

## Escolhidas pelo caminho recomendado

### A cópia 10.2.6 (21/12/2026, 20:41)

- **Questão**: a `10.2.6` vem do `typescript-estree@8.72.2`, dentro da faixa `^8.58.0` do `typescript-eslint`.
- **Opções**: 1) atualizar o `typescript-eslint` e os `@typescript-eslint/*` só no lock; ganha: a cópia sai sem override; 2) cobrir também com o override; perde: um seletor a mais sem necessidade.
- **Escolhida**: 1.
- **Por quê**: A cópia sai pela atualização só no lock, sem override, e cobri-la também com o override seria um seletor a mais sem necessidade.
- **Fonte**: o mapa da issue (cópia de teste: a 8.76.0 com a `minimatch@11.0.10`).

### A forma do override (21/12/2026, 20:41)

- **Questão**: o seletor e o valor do bloco que o mantenedor aprovou.
- **Opções**: 1) por versão declarada, com valor exato: `minimatch@11.0.8` e `minimatch@9.0.9` para `11.0.10`; ganha: uma linha por cópia e uma única 11.x no lock; 2) por pai (`nx>minimatch` e outros quatro); perde: uma linha a cada pacote do `nx` que fixar a 11.0.8; 3) valor em faixa; perde: o lock pode andar sozinho.
- **Escolhida**: 1, conferida depois com `pnpm why -r minimatch`; se outra aresta mudar, troca para o seletor por pai.
- **Por quê**: Uma linha por cópia deixa uma única 11.x no lock, enquanto o seletor por pai exigiria uma linha a cada pacote do `nx` que fixar a 11.0.8 e o valor em faixa deixaria o lock andar sozinho.
- **Fonte**: o mapa da issue (cópia de teste) e a opção aprovada pelo mantenedor.

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
