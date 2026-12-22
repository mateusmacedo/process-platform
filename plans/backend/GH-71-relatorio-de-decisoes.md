# GH-71: relatório de decisões

Relatório da issue transversal [#71](https://github.com/mateusmacedo/process-platform/issues/71), "Issue rules roda em PR e falha", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-71-issue-rules-sem-pr.md](./GH-71-issue-rules-sem-pr.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                       | Escolha                                                                                                          |
| ---------------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 20/12/2026 21:00 | Como seguir com a #57 e a #53 | Seguir até as duas entrarem na `main`, pelos caminhos recomendados, registrando tudo pela rule `decision-report` |

- **Origem da #71** (21/12/2026, 05:02): depois do merge da #69, a conferência do fim da sessão cobrou que a falha do `Issue rules` nos PRs da #53 fosse resolvida, e não só reportada, para o "registrando tudo como manda a regra do projeto" do mantenedor valer.

## Escolhidas pelo caminho recomendado

### Corrigir ou só reportar (21/12/2026, 05:02)

- **Questão**: a falha é anterior à #53 (o run do PR da GH-39 já falhava), e a rule global de comportamento do mantenedor manda reportar falha anterior e só corrigir a pedido; a rule `github-tracking` manda corrigir na causa todo achado das verificações do PR, e o `AGENTS.md` da raiz dá precedência ao arquivo mais específico.
- **Opções**: 1) corrigir agora, numa issue transversal própria; ganha: os PRs deixam de ter um run vermelho, e a regra do projeto se cumpre; perde: mais uma volta pela esteira; 2) só reportar; perde: todo PR segue com o run vermelho, e o achado fica sem correção. Escolhida: 1, pela rule do projeto e pela cobrança da conferência.

### Onde cortar o PR (21/12/2026, 05:05)

- **Questão**: o PR pode sair no workflow ou no script.
- **Opções**: 1) `if` no job do `issue-rules.yml` pelo `github.event.issue.pull_request`; ganha: o run do PR nem começa, como a documentação do GitHub Actions mostra para o `issue_comment`; perde: nada; 2) o `check-issue.mjs` reconhecer o PR e sair com sucesso; perde: um runner a cada evento de PR, só para sair, e código a mais no script. Escolhida: 1 (fonte: `gh api repos/mateusmacedo/process-platform/issues/68`, com `pull_request.url`).

### Esteira local (21/12/2026, 05:05 a 05:08)

- Afetado só o projeto `process-platform` (a raiz). `bash tools/lint-actions.sh`, `pnpm format:check`, `pnpm nx sync:check`, `pnpm lint` e os afetados (`typecheck`, `test` e `build`, sem tarefa): verdes, um por vez, pela trava e pelo `heavy-run`. A análise local do Sonar não tem escopo: o PR muda só `.github/`, `docs/` e `plans/`.
- **O run do próprio PR**: o evento `issues` usa o workflow da `main`, então o `milestoned` do PR desta correção ainda roda o `Issue rules` antigo e falha uma vez; a prova da correção fica para depois do merge, num evento de PR e num de issue.

### Entrega e prova depois do merge (21/12/2026, 05:08 a 05:17)

- **PR #72**: push às 05:08 (`4677da27e`) e `ready` às 05:10, depois das execuções do push; os 12 checks verdes (`Análise` em 4m18s, `Checks` em 1m7s, `E2E` em 1m1s); merge por rebase às 05:15 (`bd0eaedae`). A #71 fechou, e a issue e o PR foram a `Done`. Como previsto, o run do `Issue rules` do `milestoned` do PR #72, às 05:09, ainda usou o workflow da `main` de antes e falhou.
- **Prova**: a milestone `Transversal` foi tirada e devolvida no PR #72 e na issue #71, e o estado final ficou igual ao de antes. Os dois runs do PR, no `bd0eaedae`, ficaram pulados (`skipped`); o da issue passou (`success`), e o outro run da issue foi cancelado pelo grupo de concorrência, que é o esperado. Às 05:17, a abertura da #73 rodou o workflow novo na issue.
- **Questão**: como provar sem esperar o próximo PR. Opções: 1) tirar e devolver a milestone; ganha: a prova sai na hora, com o estado final igual; perde: quatro eventos no histórico das duas; 2) esperar o próximo PR; perde: a #71 fecharia sem prova. Escolhida: 1.
- **Worktree**: `.claude/worktrees/GH-71-issue-rules-skip-pull-requests` foi para a lixeira (sem alteração local, e os commits na `origin/main` pelo `git cherry`), com `git worktree prune`. A branch local `fix/GH-71-issue-rules-skip-pull-requests` foi apagada (`4677da27e`).
- **Registro em issue própria** (05:17): o plano ainda dizia "em andamento", e o relatório parava antes do merge. Escolhida a issue de registro #73, como a #61 da #57 e a #69 da #53.
