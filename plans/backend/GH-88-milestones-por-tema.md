# GH-88. Milestones por tema no lugar da Transversal e datas do Project pela execução

Estado: concluído, PR [#89](https://github.com/mateusmacedo/process-platform/pull/89) mesclado em 21/12/2026 (`30e1ff5c4`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#88](https://github.com/mateusmacedo/process-platform/issues/88) (milestone `Processo e ferramentas`) | Relatório: [GH-88-relatorio-de-decisoes.md](./GH-88-relatorio-de-decisoes.md)

## Objetivo

Alinhar as instruções e as ferramentas do repositório ao modelo que o mantenedor definiu em 21/12/2026: o trabalho sem entrega em andamento vai para a milestone do tema, a `Transversal` fica fechada como histórico, e o roadmap do Project mostra a execução realizada.

## Estado atual (com evidência)

- No GitHub, desde 21/12/2026: a `Transversal` (milestone 13) está fechada, com prazo em 21/12; existem a `Escoteiros` (14), a `Security and Quality` (15) e a `Processo e ferramentas` (16); a #38 está na `Security and Quality`; o `Start date` e o `Target date` das 38 issues fechadas do Project 6 são a primeira passagem para `In Progress` e o fechamento.
- A rule `github-tracking` (linhas 38, 42 e 71) diz que a `Transversal` nunca fecha e recebe o trabalho sem entrega, e descreve o cronograma como o planejado.
- A rule `decision-report` (linha 10), o formulário `.github/ISSUE_TEMPLATE/3-cross-cutting.yml` (linha 10), o `docs/guides/github.md` (linhas 74 e 108) e o texto do `--milestone` em `tools/ai/github/issue-create.mjs` (linhas 33 e 67) repetem o modelo antigo.
- O `tools/ai/github/metrics-issue.mjs` cria a issue do relatório na milestone aberta de prazo mais próximo (`nearestMilestone`); sem nenhuma com prazo, na primeira aberta, que hoje pode ser qualquer milestone de tema.

## Escopo

- Rule `github-tracking`: o trabalho sem entrega em andamento na milestone do tema, a `Transversal` como histórico, a Configuração com as milestones de tema e as datas do Project pela execução.
- Rule `decision-report`, o formulário, o guia e o texto do `--milestone`, alinhados à rule.
- `metrics-issue.mjs`: a issue do relatório nasce na `Security and Quality` e, sem ela aberta, a criação é recusada; os testes do `metrics-issue.spec.mjs` e do `engineering-metrics.spec.mjs`.
- Este plano, o relatório de decisões e a linha no índice do programa.
- O prazo das milestones das entregas fechadas no dia do último fechamento real (decisão do mantenedor de 21/12/2026, 11:52), feito no GitHub e descrito na rule e no guia.

## Fora do escopo

- A falha do `issue-create.mjs` quando o Auto-add do Project inclui a issue antes dele (a #83 em 21/12/2026); fica para uma issue à parte.
- O README do Project 6 e o status update, feitos depois do merge, porque descrevem o modelo já em vigor.

## Validação

- `pnpm format:check`, `node tools/ai/check-instructions.mjs`, `node tools/ai/check-floci-only.mjs` e `bash tools/lint-actions.sh` (o formulário fica em `.github/`).
- Os afetados, um alvo por vez: `pnpm nx sync:check`, `-t lint`, `-t typecheck`, `-t test` e `-t build`.
- A análise local do Sonar sobre o delta, com o número do rascunho do PR.

## Como voltar atrás

Reverter o commit devolve as instruções e o `metrics-issue.mjs` ao modelo da `Transversal`; no GitHub, reabrir a milestone 13 e devolver a #38 a ela leva segundos. As datas de antes do Project estão no relatório de decisões.
