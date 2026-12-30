# Trabalho rastreado nas Issues e no Project do GitHub

Definição do mantenedor (01/12/2026): o repositório usa as Issues e o Project do GitHub para registrar o trabalho, e esse registro é uma fonte do estado do projeto ao longo do tempo e entre sessões.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: todo trabalho que vira branch nasce de uma issue em `mateusmacedo/process-platform`, com responsável, ao menos uma label de tipo (`Feature`, `Bug`, `Improvement`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Chore` ou `Spike`) e descrição com contexto, escopo e critérios de aceite.
- **OBRIGATÓRIO**: a issue entra no Project do repositório com `Priority`, `Estimate` e `Status` preenchidos. O `Status` acompanha o trabalho: `In Progress` ao começar e `Done` quando o PR entra na `main`.
- **OBRIGATÓRIO**: a chave da issue é `GH-<n>`. A branch é `tipo/GH-<n>-descricao-curta`; o título do PR é `tipo(scope): [GH-<n>] descrição`; o corpo do PR traz `Closes #<n>`, porque o GitHub não liga `GH-<n>` à issue. O PR que junta várias issues da mesma frente (rule `local-ci-first`) leva na branch e no título a chave da principal, e no corpo um `Closes #<n>` por issue; a milestone é a da principal.
- **MOTIVO**: sem um registro fora da conversa, o estado do trabalho se perde entre sessões e só sobra o que o git mostra.
- **OBRIGATÓRIO** (definição do mantenedor, 30/12/2026): o trabalho começa no primeiro passo sobre a issue, inclusive levantamento, desenho ou decisão registrada, e não na criação da branch. Nesse momento ela e as mães dela passam para `In Progress`, com o `Start date`. Quem marca é o programa: a nota de continuidade declara as issues (rule [`session-continuity`](./session-continuity.md)) e as põe em andamento a cada gravação; fora da nota, `node tools/ai/github/issue-progress.mjs --issue <n>`. O Status fica em **dois lugares**, na própria issue e no Project, e nenhuma automação do GitHub leva um ao outro enquanto a issue está aberta: o programa grava os dois, e a nota termina com erro quando divergem em qualquer issue aberta. Para conferir à mão: `node tools/ai/github/issue-progress.mjs --check`. Só se diz que o Status está em dia depois dessa conferência. **MOTIVO**: em 30/12/2026, o assistente disse que as issues estavam corrigidas olhando só o Project, e a própria issue seguia em `Todo`.
- [PROIBIÇÃO]: deixar a marcação para depois ou depender de lembrar dela.
- **MOTIVO**: em 30/12/2026, a #325 e a #326 já tinham desenho e decisões, e a #320 tinha a #365 em código, e as três seguiam em `Todo`. O mantenedor precisou apontar, e não era a primeira vez.
- **OBRIGATÓRIO** (definição do mantenedor, 06/12/2026): a worktree de um trabalho concluído (o PR entrou na `main`, ou a issue foi fechada sem PR) é removida sempre, assim que isso se confirma. Antes, confira que ela não tem alteração local (`git -C <worktree> status --short` vazio) e que os commits da branch estão na `main` remota (`git cherry -v origin/main <branch>` só com `-`). Se o painel do Floci subiu por ela, suba-o antes pelo checkout principal, com `pnpm nx dev backoffice`: a tarefa do painel monta a pasta de onde subiu, e sem ela cai em laço a cada partida do Floci (definição do mantenedor, 28/12/2026: isso não pode se repetir). A pasta vai para a lixeira com `trash` e o registro sai com `git worktree prune`; o `git worktree remove` não serve, porque apaga a pasta sem passar pela lixeira. A branch local do trabalho também é apagada, com `git branch -D <branch>` (o merge por rebase muda os SHAs, e o `-d` a recusaria), anotando o SHA que o comando mostra.
- **MOTIVO**: a worktree concluída fica para trás com cópias das skills e dos agentes, ocupa disco e confunde quem procura o trabalho em andamento; em 06/12/2026, antes de o `node tools/ai/check-instructions.mjs` ignorar o que o git ignora, a da GH-17, já mesclada, gerou 35 problemas nele.

- **OBRIGATÓRIO** (definição do mantenedor, 07/12/2026): revisão de PR: só do mantenedor. O repositório não tem bot de revisão (CodeRabbit ou outro), e o acompanhamento de revisão automática fica desligado, inclusive o vigia de revisão da skill de entrega do plugin global. A entrega termina com o PR aberto e o link dele no relato.
- **MOTIVO**: em 07/12/2026, depois de abrir o PR #20, o assistente ofereceu acompanhar a revisão do CodeRabbit e armou um vigia que esperaria uma revisão que nunca viria, com uma pasta de estado criada só para ele. O mantenedor precisou apontar.
- **OBRIGATÓRIO** (definição do mantenedor, 07/12/2026): todo achado das verificações do PR (quality gate e issues do SonarCloud, verificação mecânica de convenções, revisão) é corrigido na causa raiz antes do merge, qualquer que seja o esforço ou o tamanho da mudança. Quando a correção pede uma decisão de arquitetura, ela vai ao mantenedor com a recomendação, e o achado espera a decisão.
- [PROIBIÇÃO]: deixar achado como pendência no PR ou trocá-lo por um contorno que só cala a ferramenta. Para o SonarCloud, a proibição de marcar ou suprimir achado está na rule `ci-quality`.
- **MOTIVO**: em 07/12/2026, no PR #20, 15 dos 162 issues do SonarCloud ficaram sem correção porque ela mudaria comportamento, e o assistente ofereceu marcá-los como aceitos. O mantenedor definiu que nada é aceito sem a correção da causa.
- **OBRIGATÓRIO** (definição do mantenedor, 08/12/2026): o PR tem no máximo 100 commits, o limite do merge por rebase do GitHub. Quando a fase de correção do PR leva a branch além disso, os commits dessa fase são agrupados por tema, com a mesma árvore final (`git diff` vazio contra a ponta anterior) e os assuntos dos commits originais no corpo de cada commit novo; a reescrita segue a autorização de force push da branch do próprio PR (rule `local-ci-first`). Trabalho que passa de 100 commits antes da fase de correção é dividido em PRs menores.
- **MOTIVO**: em 08/12/2026, o PR #20 chegou a 139 commits, e o GitHub recusou o merge com "This branch can't be rebased", sem conflito nenhum; os 44 commits da fase de correção viraram 5, com a mesma árvore, para o merge passar.

## Como aplicar

1. **Início de sessão**: antes de propor trabalho, consulte as issues abertas e o `Status` no Project (`gh issue list -R mateusmacedo/process-platform`, `gh project item-list 6 --owner mateusmacedo`) e confira com o `git status` e os planos.
2. **Trabalho novo**: abra a issue antes da branch.
3. **Fim do trabalho**: relate na issue o que foi entregue e a validação que passou, quando o PR não disser, e remova a worktree e a branch local do trabalho (regra acima).

## Labels, milestones e PRs

Definição do mantenedor (07/12/2026): issues e PRs usam labels de tipo e de área, issue types, milestones por entrega, relações entre issues e o Project, para o trabalho ser filtrado por parte do sistema e por entrega, e o registro vale para qualquer assistente (Claude Code, Codex, Copilot) e pessoa.

- **OBRIGATÓRIO**: issue e PR nascem pelos scripts `node tools/ai/github/issue-create.mjs` e `node tools/ai/github/pr-create.mjs` (veja `--help`; `--dry-run` confere sem criar). Eles aplicam tudo o que esta seção exige e recusam, sem criar nada, quando falta campo. Issue aberta pela interface usa os formulários de `.github/ISSUE_TEMPLATE/`, e PR aberto pela interface segue o `.github/pull_request_template.md`.
- **PROIBIDO**: criar issue ou PR por `gh issue create`, `gh pr create`, `gh api` ou pelo MCP do GitHub. No Claude Code, o hook do projeto (`tools/ai/hooks/bash-guard.mjs`) nega esses comandos.
- **OBRIGATÓRIO**: issue e PR levam uma label de tipo e ao menos uma label de área (`area:<área>`, lista na Configuração). Na issue, a área vem do escopo; no PR, das áreas da issue (o `pr-create` herda) e dos caminhos alterados (o labeler acrescenta).
- **OBRIGATÓRIO**: a issue leva também o issue type do GitHub, pela label de tipo: `Feature` vira `Feature`, `Bug` vira `Bug`, e as demais (`Chore`, `Refactor`, `Tests`, `CI`, `Tooling`, `Docs`, `Improvement` e `Spike`) viram `Task`.
- **OBRIGATÓRIO**: a milestone da issue é a entrega do roadmap em que o trabalho nasceu, com título `NN Nome`. Trabalho transversal entra na milestone da entrega em andamento quando a issue é aberta e, sem entrega em andamento, na milestone do tema (definição do mantenedor, 21/12/2026): os achados do Escoteiro na `Escoteiros`; segurança, qualidade e métricas na `Security and Quality`; o processo de trabalho e as ferramentas na `Processo e ferramentas`. Tema novo ganha milestone própria, que fecha quando o tema termina. O tema dividido em várias issues tem milestone própria mesmo com entrega em andamento (definição do mantenedor, 22/12/2026), como a `Observabilidade`: as issues dele não fecham com a entrega. A milestone da entrega fecha quando a issue da entrega fecha, e as issues transversais que ela ainda tem abertas passam para a milestone da próxima entrega ou, não havendo, para a do tema. A `Transversal`, que reuniu o trabalho sem entrega até 21/12/2026, está fechada e fica como histórico.
- **OBRIGATÓRIO**: as relações entre issues seguem o roadmap. A dependência entre entregas vira "bloqueada por" (`--blocked-by`), tirada do "Depende de" do plano da entrega e mantida em dia quando o plano muda. A issue de uma entrega futura nasce quando a entrega em andamento não tem mais issue aberta (o `issue-create.mjs` recusa antes disso, rule `scope-confirmation`), e o "bloqueada por" é gravado nesse momento. O trabalho que faz parte do escopo de uma entrega vira sub-issue dela (`--parent`). O trabalho transversal fica só com a milestone, sem issue mãe.
- **OBRIGATÓRIO**: o PR leva a label de tipo e a milestone da issue que fecha, e entra no Project com o `Status` acompanhando o estado: `In Progress` aberto, `Done` mesclado (automação nativa do Project).
- **OBRIGATÓRIO**: a cada entrega fechada e a cada mudança de cronograma, um status update no Project, publicado com `node tools/ai/github/status-update.mjs`: status (`ON_TRACK`, `AT_RISK`, `OFF_TRACK`, `COMPLETE` ou `INACTIVE`), início em `2026-12-01` (o começo do roadmap), data-alvo e corpo com as seções "Feito", "Próximos marcos" e "Riscos", citando os números das issues e dos PRs.
- **OBRIGATÓRIO**: o roadmap do Project mostra a execução realizada (pedido do mantenedor, 21/12/2026). O `Start date` da issue é o dia da primeira passagem para `In Progress` (sem ela, o dia da criação) e o `Target date` é o dia do fechamento, no fuso de Brasília, gravados quando a issue começa e quando fecha. O prazo da milestone da entrega é o planejado enquanto ela está aberta, revisto quando uma entrega fecha; quando a milestone fecha, a da entrega ou a de tema, o prazo passa a ser o dia do último fechamento real. O README do Project acompanha o modelo de trabalho: muda junto quando esta seção muda.
- **MOTIVO**: até 21/12/2026, as datas do Project eram o cronograma planejado, e as entregas terminaram antes dele (a 08 tinha 26/12 a 28/12 e foi feita de 15/12 a 16/12), e as 16 issues da `Transversal` estavam sem datas.
- **PROIBIDO**: label de prioridade (`P0`, `P1`, `P2`) e label fora das listas da Configuração. A prioridade fica só no campo `Priority` do Project; label nova entra primeiro na tabela da Configuração e no `.github/labeler.yml`.
- **MOTIVO**: em 07/12/2026, as issues e os PRs não tinham área nem milestone, as issues não tinham issue type nem relações, os PRs ficavam fora do Project e a prioridade aparecia ora em label, ora no campo e o Project não dizia se o cronograma estava em dia; não dava para ver o trabalho por parte do sistema nem por entrega, e cada assistente criava issue e PR de um jeito.

No GitHub, o check `PR rules` confere título, `Closes #<n>`, labels, milestone e assignee do PR; o labeler põe as áreas pelos caminhos e, se falta, o tipo pelo prefixo da branch; o workflow `Issue rules` comenta na issue o que falta. O que cada um faz e as automações nativas do Project estão em `docs/guides/github.md`.

A resposta da pesquisa de experiência (label `survey`, aberta pelo formulário `.github/ISSUE_TEMPLATE/4-pesquisa-experiencia.yml`) não é trabalho: fica fora das regras desta seção (sem milestone, fora do Project) e o `Issue rules` e as métricas de engenharia a ignoram.

O mapa das áreas por caminho é o `.github/labeler.yml`.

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
| `github.issue_types`    | `Feature` (label `Feature`), `Bug` (label `Bug`), `Task` (as demais labels de tipo) |
| `github.area_labels`    | `area:board`, `area:process`, `area:run`, `area:task`, `area:integration`, `area:assistance`, `area:access`, `area:backoffice-bff`, `area:activity-worker`, `area:backoffice`, `area:e2e`, `area:shared`, `area:infra`, `area:tooling`, `area:ci`, `area:docs` |
| `github.milestones`     | Uma por entrega do roadmap, título `NN Nome` (ex.: `01 Quadro e cartões`), fechada quando a entrega termina; uma por tema do trabalho sem entrega em andamento: `Escoteiros`, `Security and Quality` e `Processo e ferramentas`; e uma por tema dividido em várias issues: `Observabilidade`. A do tema fecha quando ele termina. A `Transversal` está fechada desde 21/12/2026 |
| `github.other_labels`   | `survey`: resposta da pesquisa de experiência; fora do Project, sem milestone, ignorada pelo `Issue rules` e pelas métricas |
