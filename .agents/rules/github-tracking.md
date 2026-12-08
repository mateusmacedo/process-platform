# Trabalho rastreado nas Issues e no Project do GitHub

Definição do mantenedor (01/12/2026): o repositório usa as Issues e o Project do GitHub para registrar o trabalho, e esse registro é uma fonte do estado do projeto ao longo do tempo e entre sessões.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: todo trabalho que vira branch nasce de uma issue em `mateusmacedo/process-platform`, com responsável, ao menos uma label de tipo (`Feature`, `Bug`, `Improvement`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Chore` ou `Spike`) e descrição com contexto, escopo e critérios de aceite.
- **OBRIGATÓRIO**: a issue entra no Project do repositório com `Priority`, `Estimate` e `Status` preenchidos. O `Status` acompanha o trabalho: `In Progress` ao começar e `Done` quando o PR entra na `main`.
- **OBRIGATÓRIO**: a chave da issue é `GH-<n>`. A branch é `tipo/GH-<n>-descricao-curta`; o título do PR é `tipo(scope): [GH-<n>] descrição`; o corpo do PR traz `Closes #<n>`, porque o GitHub não liga `GH-<n>` à issue.
- **MOTIVO**: sem um registro fora da conversa, o estado do trabalho se perde entre sessões e só sobra o que o git mostra.
- **OBRIGATÓRIO** (definição do mantenedor, 06/12/2026): a worktree de um trabalho concluído (o PR entrou na `main`, ou a issue foi fechada sem PR) é removida sempre, assim que isso se confirma. Antes, confira que ela não tem alteração local (`git -C <worktree> status --short` vazio) e que os commits da branch estão na `main` remota (`git cherry -v origin/main <branch>` só com `-`). A pasta vai para a lixeira com `trash` e o registro sai com `git worktree prune`; o `git worktree remove` não serve, porque apaga a pasta sem passar pela lixeira. A branch local do trabalho também é apagada, com `git branch -D <branch>` (o merge por rebase muda os SHAs, e o `-d` a recusaria), anotando o SHA que o comando mostra.
- **MOTIVO**: a worktree concluída fica para trás com cópias das skills e dos agentes, e o `node tools/ai/check-instructions.mjs` (no `pnpm lint`) passa a falhar no checkout principal; em 06/12/2026, a da GH-17, já mesclada, gerou 35 problemas.

- **OBRIGATÓRIO** (definição do mantenedor, 07/12/2026): revisão de PR: só do mantenedor. O repositório não tem bot de revisão (CodeRabbit ou outro), e o acompanhamento de revisão automática fica desligado, inclusive o vigia de revisão da skill de entrega do plugin global. A entrega termina com o PR aberto e o link dele no relato.
- **MOTIVO**: em 07/12/2026, depois de abrir o PR #20, o assistente ofereceu acompanhar a revisão do CodeRabbit e armou um vigia que esperaria uma revisão que nunca viria, com uma pasta de estado criada só para ele. O mantenedor precisou apontar.
- **OBRIGATÓRIO** (definição do mantenedor, 07/12/2026): todo achado das verificações do PR (quality gate e issues do SonarCloud, verificação mecânica de convenções, revisão) é corrigido na causa raiz antes do merge, qualquer que seja o esforço ou o tamanho da mudança. Quando a correção pede uma decisão de arquitetura, ela vai ao mantenedor com a recomendação, e o achado espera a decisão.
- [PROIBIÇÃO]: deixar achado como pendência no PR ou trocá-lo por um contorno que só cala a ferramenta. Para o SonarCloud, a proibição de marcar ou suprimir achado está na rule `ci-quality`.
- **MOTIVO**: em 07/12/2026, no PR #20, 15 dos 162 issues do SonarCloud ficaram sem correção porque ela mudaria comportamento, e o assistente ofereceu marcá-los como aceitos. O mantenedor definiu que nada é aceito sem a correção da causa.

## Como aplicar

1. **Início de sessão**: antes de propor trabalho, consulte as issues abertas e o `Status` no Project (`gh issue list -R mateusmacedo/process-platform`, `gh project item-list 6 --owner mateusmacedo`) e confira com o `git status` e os planos.
2. **Trabalho novo**: abra a issue antes da branch.
3. **Fim do trabalho**: relate na issue o que foi entregue e a validação que passou, quando o PR não disser, e remova a worktree e a branch local do trabalho (regra acima).

## Configuração

Lida pela skill de sincronização com o GitHub do plugin global:

## GitHub

| Parâmetro               | Valor                                                                        |
| ----------------------- | ---------------------------------------------------------------------------- |
| `github.owner`          | `mateusmacedo`                                                               |
| `github.owner_type`     | `user`                                                                       |
| `github.repo`           | `process-platform`                                                           |
| `github.project`        | `6` (Process Platform, escala Fibonacci estendida)                           |
| `github.status_field`   | `Status`                                                                     |
| `github.status_value`   | `In Progress`                                                                |
| `github.estimate_field` | `Estimate`                                                                   |
| `github.priority_field` | `Priority` (`P0`, `P1`, `P2`)                                                |
| `github.type_labels`    | `Feature`, `Bug`, `Improvement`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Chore`, `Spike` |
