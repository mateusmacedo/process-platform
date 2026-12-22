# GH-103: relatório de decisões

Relatório da issue [#103](https://github.com/mateusmacedo/process-platform/issues/103), "Registrar o pós-merge das entregas de 21 e 22/12/2026", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-103-registro-pos-merge.md](./GH-103-registro-pos-merge.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                | Escolha                                                                                                                             |
| ---------------- | ------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                            | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto          |
| 22/12/2026 09:13 | Aprovações manuais e espera pela decisão do mantenedor | Nenhuma pergunta nem espera por aprovação até a entrega de todas as issues abertas: seguir sempre o caminho recomendado e registrar |

## Escolhidas pelo caminho recomendado

### Um registro só, no fim (22/12/2026, 09:20)

- **Questão**: o pós-merge de cada PR só cabe num PR seguinte.
- **Opções**: 1) uma issue de registro no fim, com o pós-merge de todas as issues da sessão, no PR que leva também a #102; ganha: um ciclo de CI para todos os registros; 2) um registro por merge; perde: um ciclo de CI para cada um.
- **Escolhida**: 1.
- **Por quê**: segue a decisão do relatório da GH-84 (registro em lote) e o pedido do mantenedor de menos PRs.
- **Fonte**: o relatório da GH-84 ("Registro pós-merge em lote") e a decisão do mantenedor de 21/12/2026, 20:40, nos relatórios do lote.

### O campo Por quê que faltava (22/12/2026, 09:40)

- **Questão**: a rule `decision-report` manda cada entrada ter Opções, Escolhida e Por quê; 79 entradas desta sessão traziam o porquê só dentro das opções, e os revisores apontaram a falta.
- **Opções**: 1) acrescentar a linha **Por quê** tirada só do texto da própria entrada, sem fato novo; ganha: o formato da rule, sem reescrever decisões; 2) deixar como está; perde: os relatórios ficam fora do formato.
- **Escolhida**: 1, feito por um agente só de Markdown e conferido por script (as Escolhidas e as Fontes ficaram iguais, só em linhas separadas).
- **Por quê**: corrige o formato sem mudar nenhuma decisão registrada.
- **Fonte**: o retorno do agente e o diff dos 12 relatórios.

### O estado dos planos (22/12/2026, 11:00)

- **Questão**: os planos das 18 issues entregues ainda diziam "em andamento", e os planos fechados de antes (GH-54, GH-57, GH-71) dizem "concluído", com o PR, a data, o commit do merge e a issue do registro.
- **Opções**: 1) o mesmo formato nos 18 planos; ganha: o índice mostra o estado real; 2) deixar o cabeçalho; perde: o plano contradiz a issue fechada.
- **Escolhida**: 1.
- **Por quê**: segue o formato que o repositório já usa para plano concluído.
- **Fonte**: o cabeçalho de `GH-57-sonar-local-delta.md` e os merges dos PRs #89, #90, #91, #94, #96, #98, #99 e #101.

### A #38 no fim da entrega (22/12/2026, 12:07)

- **Questão**: com todas as issues de trabalho na `main`, a #38 (o relatório de métricas de engenharia, fixado no repositório) seguia aberta, e o mantenedor pediu a entrega de todas as issues abertas.
- **Opções**: 1) fechá-la como concluída, com um comentário que explica que o relatório continua vivo; ganha: nenhuma issue aberta, e o workflow `engineering-metrics.yml` segue reescrevendo o corpo dela, porque o `findReportIssue` acha a issue pelo título sem filtrar por estado; 2) mantê-la aberta como relatório vivo; perde: a lista de issues abertas não reflete o fim da entrega.
- **Escolhida**: 1.
- **Por quê**: fechar não muda o relatório nem a fixação, e o `Status` dela no Project já era `Done`.
- **Fonte**: `tools/ai/github/metrics-issue.mjs` (`findReportIssue`), a consulta `pinnedIssues` depois do fechamento (a #38 segue fixada) e o pedido do mantenedor de 22/12/2026, 09:13.

### O pós-merge da #100 (22/12/2026, 12:08)

- **Questão**: a #100 entrou na `main` depois do PR deste registro (#104), e o pós-merge dela ficou de fora.
- **Opções**: 1) registrar agora, num PR só de documentação, pela [#106](https://github.com/mateusmacedo/process-platform/issues/106) (o `pr-create` recusa ligar um PR à #100, já fechada), com o fechamento da #38; ganha: a entrega termina com tudo registrado; 2) deixar para um registro futuro; perde: contra a regra de registrar tudo na própria entrega.
- **Escolhida**: 1.
- **Por quê**: a regra pede o registro na entrega, e o PR só de documentação passa rápido pela esteira.
- **Fonte**: a rule `decision-report` e o relatório da GH-100.
