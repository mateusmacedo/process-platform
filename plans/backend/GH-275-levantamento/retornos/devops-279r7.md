# Retorno: devops, R7 da GH-279 (observabilidade das regras assistidas)

## Arquivos alterados (`infra/terraform/modules/observability-stack/`)

- `config/grafana-dashboard-assistance.json`: dois gráficos novos, `Pedidos recusados` (id 20) e `Dados não garantidos` (id 21); descrições dos gráficos `Sugestões por desfecho`, `Partes recusadas` e `O que a pessoa fez com a sugestão`.
- `tests/observability_stack.tftest.hcl`: asserção das duas consultas novas e `RequestRefusals` e `unguaranteedData` na lista de medidas do `assistance`.
- `README.md`: o que o painel da operação assistida passa a mostrar.

## Onde cada sinal aparece

| Sinal                                 | Gráfico                                                                    | Fonte                                                                                          |
| ------------------------------------- | -------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| `advanced_expression` (recusa da API) | `Pedidos recusados`, por `code`                                            | `assistance/config/UseCases.java:170-173`, `RequestRefusal.java:19`                            |
| `out_of_dialect`                      | `Sugestões por desfecho` e `Partes recusadas`, que agrupam por valor livre | `SuggestionFailure.java:28`, `ProposalReview.java:327`, `ObservedSuggestionTools.java:157-159` |
| `editDeadline`                        | `O que a pessoa fez com a sugestão`, por `intent` (medida da API)          | `SuggestionsResource.java:323`                                                                 |
| Dado não garantido                    | `Dados não garantidos`                                                     | `SuggestionReporting.java`, linha `Suggestion answered ... unguaranteedData=%d`                |

## Decisões

| Questão                                    | Opções                                                                                | Escolhida                   | Por quê                                                                                                                                                                   |
| ------------------------------------------ | ------------------------------------------------------------------------------------- | --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `out_of_dialect`                           | gráfico próprio; só a descrição dos que já agrupam por motivo                         | só a descrição              | os dois gráficos já o separam, sem consulta nova                                                                                                                          |
| `advanced_expression`                      | gráfico só desse código; recusas da API por código                                    | todas as recusas por código | padrão do vizinho `Recusas da API de execuções` (`grafana-dashboard-runs.json`)                                                                                           |
| `editDeadline`                             | gráfico por `intent=` lido da linha do consumidor; só o gráfico da API                | só o da API                 | ele já separa por intenção; no consumidor a intenção é só campo da linha, e não dimensão                                                                                  |
| Dado não garantido                         | contar respostas com o dado; somar os dados                                           | somar                       | o campo da linha é uma contagem; sem dimensão de pessoa, espaço ou pedido                                                                                                 |
| Alerta                                     | criar; não criar                                                                      | não criar                   | o único alerta de recusa do `assistance` é o `SpendRefusals` (`grafana-alerts.yaml`); recusa de parte e de pedido não têm                                                 |
| `terraform test` sem os módulos instalados | relatar sem rodar; `init` sem backend em `TF_DATA_DIR` fora do repositório versionado | `init`                      | pré-requisito do `test` pedido; convenção `TF_DATA_DIR=<raiz>/tmp/terraform/<projeto>` do `infra/terraform/AGENTS.md`; `-backend=false -lockfile=readonly`, nada aplicado |

## Validação

- Vermelho antes do painel: 30 passaram e 1 falhou, na asserção nova.
- Depois: `terraform fmt -check`, `validate` e `test` do módulo, um por vez: válido, 31 passaram, 0 falharam.

## Não feito e não conferido

- Os gráficos não foram vistos num Grafana no ar: conferir na rodada final no Floci.
- Biome e `pnpm format:check` sobre o JSON e o Markdown: de quem orquestra.
- O `TF_DATA_DIR` ficou em `tmp/terraform/observability-stack` da worktree (ignorado pelo git).

## Fora da minha lista

- READMEs do `assistance` e do consumidor: pôr no quadro de sinais o motivo `out_of_dialect`, o código `advanced_expression`, o campo `unguaranteedData` e os dois gráficos (`apps/backend/assistance/AGENTS.md`, "Sinal novo entra no quadro do README").
