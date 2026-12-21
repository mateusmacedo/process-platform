# GH-71. O `Issue rules` não roda em PR

Estado: concluído, PR [#72](https://github.com/mateusmacedo/process-platform/pull/72) mesclado em 21/12/2026 (`bd0eaedae`); registro pós-merge pela [#73](https://github.com/mateusmacedo/process-platform/issues/73) | Issue: [#71](https://github.com/mateusmacedo/process-platform/issues/71) (transversal, milestone `Transversal`) | Depende de: nenhuma | Relatório: [GH-71-relatorio-de-decisoes.md](./GH-71-relatorio-de-decisoes.md)

## Objetivo

Tirar o PR do `Issue rules`: o workflow confere o registro da issue, e o PR já tem o check próprio, o `PR rules`.

## Estado atual (com evidência)

- O `.github/workflows/issue-rules.yml` roda no evento `issues` (abertura, edição, label, milestone, responsável e issue type) e chama `node tools/ai/github/check-issue.mjs --issue <número>`.
- O evento `issues` chega também para PR: os runs do `Issue rules` dos PRs da GH-39, GH-55, GH-58, GH-57, GH-61, GH-63, GH-64 e GH-65 (20 e 21/12/2026) falharam com "Could not resolve to an Issue with the number of <n>", porque o número é de PR.
- O objeto de issue de um PR traz o campo `pull_request` (`gh api repos/mateusmacedo/process-platform/issues/68` devolve `pull_request.url`), e é por esse campo que o GitHub Actions separa PR de issue num job (documentação do GitHub Actions, `github.event.issue.pull_request`).
- O comentário `WHY:` do workflow diz que ele não reprova o run, porque a issue não tem check; no PR, o script para com erro e o run fica vermelho.

## Escopo

- `.github/workflows/issue-rules.yml`: o job só roda quando `github.event.issue.pull_request` não existe, com o porquê num `WHY:` acima do job.
- `docs/guides/github.md`: o quadro dos workflows diz que o PR fica de fora do `Issue rules`.

## Fora do escopo

- O `check-issue.mjs` não muda: com o job fora do PR, ele só recebe número de issue.

## Validação

- `bash tools/lint-actions.sh`, `pnpm format:check`, `pnpm lint` e os afetados (`lint`, `typecheck`, `test` e `build`).
- Depois do merge: o run do `Issue rules` de um evento de PR fica pulado, e o de um evento de issue roda e passa.

## Como voltar atrás

Reverter o commit do workflow: o PR volta a disparar o `Issue rules`, com a falha de antes.
