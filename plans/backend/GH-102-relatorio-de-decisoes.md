# GH-102: relatório de decisões

Relatório da issue [#102](https://github.com/mateusmacedo/process-platform/issues/102), "Atualizar o grpc-gateway vulnerável do activity-worker", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-102-grpc-gateway.md](./GH-102-grpc-gateway.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                | Escolha                                                                                                                             |
| ---------------- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                            | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto          |
| 22/12/2026 09:13 | Aprovações manuais e espera pela decisão do mantenedor | Nenhuma pergunta nem espera por aprovação até a entrega de todas as issues abertas: seguir sempre o caminho recomendado e registrar |

## Escolhidas pelo caminho recomendado

### Abrir a issue e levá-la no PR final (22/12/2026, 09:20)

- **Questão**: o alerta #40 nasceu durante a entrega (21/12/2026, 19:23 UTC), fora das issues abertas.
- **Opções**: 1) abrir a issue na `Security and Quality` e levá-la no PR do registro pós-merge (#103); ganha: o alerta crítico fecha sem um ciclo de CI a mais; 2) um PR próprio; perde: mais um ciclo de CI, contra o pedido do mantenedor de menos PRs; 3) deixar para depois; perde: um alerta crítico aberto.
- **Escolhida**: 1.
- **Por quê**: o alerta é crítico e a correção é uma linha; o PR final já existe para o registro.
- **Fonte**: `gh api .../dependabot/alerts/40` e a decisão do mantenedor de 21/12/2026, 20:40 (dois PRs no total), nos relatórios do lote.

### Como atualizar (22/12/2026, 09:21)

- **Questão**: a dependência é indireta, puxada pelo SDK do Temporal.
- **Opções**: 1) `go get` da versão corrigida e `go mod tidy`; ganha: só ela muda; 2) subir o SDK do Temporal; perde: mudança maior, sem garantia de puxar a 2.29.0.
- **Escolhida**: 1.
- **Por quê**: o diff ficou em três linhas, só do `grpc-gateway`.
- **Fonte**: o `git diff --stat` (`go.mod` 1 linha, `go.sum` 2) e o `go list -m -versions`.
