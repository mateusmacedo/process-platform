# Guia: issues, PRs e Project no GitHub

Como o trabalho é registrado no GitHub e o que confere o registro. A regra é a rule `github-tracking` (`.agents/rules/github-tracking.md`); este guia mostra as peças que a aplicam.

## Criar issue e PR

Issue e PR nascem pelos scripts de `tools/ai/github/`, para pessoas e para qualquer assistente (Claude Code, Codex, Copilot). Eles recusam, sem criar nada, quando falta campo, e aplicam tudo numa execução:

| Script             | O que aplica                                                                                                                                                                                                                                                             |
| ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `issue-create.mjs` | Responsável, label de tipo, labels de área, issue type (pela label de tipo), milestone, issue mãe e item no Project numa mutation só; depois `Status`, `Priority`, `Estimate` e "bloqueada por"                                                                          |
| `pr-create.mjs`    | Cria o PR pelo `gh pr create --assignee @me` com título provisório e, no mesmo comando, aplica o título pedido, a milestone e as labels de tipo e de área da issue e o item no Project com `Status` `In Progress`; confere título, `Closes #<n>` e branch antes de criar |

```bash
node tools/ai/github/issue-create.mjs --help
node tools/ai/github/issue-create.mjs --title "..." --body-file corpo.md --type Feature \
  --area area:board --area area:backoffice --milestone "02 Modelagem e publicação" \
  --priority P1 --estimate 8 --blocked-by 3 --dry-run
node tools/ai/github/pr-create.mjs --issue 21 \
  --title "chore(workspace): [GH-21] add the issue forms" --body-file pr.md --dry-run
```

Os scripts falam com o GitHub pela API GraphQL, com a requisição no stdin do `gh` (`gh api graphql --input -`). O PR nasce pelo `gh pr create --assignee @me`, como manda a regra global do mantenedor, com um título provisório e o corpo num arquivo que o script cria; o título pedido entra logo depois, pelo GraphQL. Assim, nenhum valor recebido (título, corpo, labels, números) vai como argumento de comando. Sem `--dry-run`, os comandos criam de verdade. Os formulários de `.github/ISSUE_TEMPLATE/` e o `.github/pull_request_template.md` dão o formato do corpo.

No Claude Code, o hook `PreToolUse` do projeto (`.claude/settings.json`, script `tools/ai/hooks/bash-guard.mjs`) nega na ferramenta Bash, inclusive dentro de `bash -c`, `zsh -c` e `heavy-run` e em comandos encadeados, e diz o que fazer no lugar:

| Comando negado                                                              | Rule                  | No lugar                                                      |
| --------------------------------------------------------------------------- | --------------------- | ------------------------------------------------------------- |
| `gh issue create`, `gh pr create` e criação de issue ou PR por `gh api`     | `github-tracking`     | Os scripts `issue-create.mjs` e `pr-create.mjs`               |
| Qualquer comando com `--skip-nx-cache`                                      | `agent-orchestration` | O cache do Nx (o Nx Cloud, compartilhado com as worktrees)    |
| `./gradlew` ou `gradle` com tarefa de teste, build, check, Spotless ou lock | `agent-orchestration` | `--no-daemon`, ou `./gradlew --stop` no mesmo comando         |
| Laço `until` ou `while` que espera com `pgrep -f`                           | `agent-orchestration` | A notificação da tarefa ou uma linha no log, com tempo limite |

Os demais assistentes leem as rules pelo `AGENTS.md`, e os workflows abaixo pegam o que escapar no GitHub.

## Workflows

| Workflow                          | Quando roda                                                            | O que faz                                                                                                                                                                                                                                                     |
| --------------------------------- | ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `pr-rules.yml` (check `PR rules`) | Abertura, edição, push, label, milestone, assignee e saída de rascunho | Chama o `pr-labels.yml` e depois confere: título `tipo(scope): [GH-<n>] descrição` no commitlint do repositório, `Closes #<n>` da mesma issue, uma label de tipo, ao menos uma label de área, milestone e assignee. PR aberto por bot (Renovate) fica de fora |
| `pr-labels.yml`                   | Chamado pelo `pr-rules.yml`                                            | Labels de área pelos caminhos (`actions/labeler` com o `.github/labeler.yml`) e, se o PR não tem label de tipo, a do prefixo da branch (`feat` vira `Feature`, `fix` vira `Bug`, `chore` vira `Chore`...)                                                     |
| `issue-rules.yml`                 | Abertura, edição, label, issue type, milestone e responsável           | Confere label de tipo, issue type coerente, label de área, milestone e responsável, e mantém um comentário só na issue com o que falta                                                                                                                        |

O labeler fica dentro do run do `PR rules` porque label posta com o `GITHUB_TOKEN` não dispara outro workflow: num workflow separado, o check ficaria reprovado até a próxima mudança no PR.

### Tornar o `PR rules` obrigatório

O check só vira obrigatório depois que o `pr-rules.yml` estiver na `main`; antes disso, ele bloquearia os PRs abertos. O comando acrescenta o contexto `PR rules` às checagens exigidas do ruleset da `main`:

```bash
gh api repos/mateusmacedo/process-platform/rulesets/28504536 --jq '{name, target, enforcement, conditions, bypass_actors, rules: [.rules[] | if .parameters == null then del(.parameters) else . end | if .type == "required_status_checks" then .parameters.required_status_checks += [{"context": "PR rules"}] else . end]}' \
  | gh api --method PUT repos/mateusmacedo/process-platform/rulesets/28504536 --input -
```

Confira com `gh api repos/mateusmacedo/process-platform/rulesets/28504536 --jq '.rules[] | select(.type == "required_status_checks") | .parameters.required_status_checks'`.

## Project

O Project 6 (de usuário) usa só as automações nativas, sem workflow nem token no repositório. Estas estão ligadas; o valor de `Status` de cada uma fica na configuração do fluxo, no próprio Project:

| Automação nativa               | Efeito padrão do GitHub                                     |
| ------------------------------ | ----------------------------------------------------------- |
| Item added to project          | Põe o `Status` inicial no item novo                         |
| Item closed                    | Põe o item fechado em `Done`                                |
| Pull request merged            | Põe o PR mesclado em `Done`                                 |
| Pull request linked to issue   | Muda o `Status` da issue quando um PR é ligado a ela        |
| Auto-close issue               | Fecha a issue quando o item vai para `Done`                 |
| Auto-add sub-issues to project | Traz para o Project a sub-issue de um item que já está nele |

A API do GitHub não liga automação de Project. O "Auto-add to project", que traz para o Project as issues e PRs novos do repositório, se liga na interface: no Project, menu **...** > **Workflows** > **Auto-add to project** > **Edit**, repositório `process-platform`, filtro `is:issue,pr`, **Save and turn on workflow**. Ele vale para itens criados ou alterados depois de ligado.

Não há token no repositório para sincronizar o Project porque o `GITHUB_TOKEN` dos workflows não acessa Project de usuário, e um token pessoal (PAT) ficaria exposto a todo workflow que rodasse com ele.

### Cronograma e status updates

O cronograma das entregas fica nos campos `Start date` e `Target date` do Project e nos prazos das milestones, revistos quando uma entrega fecha. A cada entrega fechada e a cada mudança de cronograma, o Project recebe um status update (status, início, data-alvo e corpo com "Feito", "Próximos marcos" e "Riscos", citando issues e PRs), publicado pelo script, que recusa sem corpo ou sem uma das seções:

```bash
node tools/ai/github/status-update.mjs --status AT_RISK --start 2026-12-01 \
  --target 2026-12-31 --body-file status.md --dry-run
```

O README do Project descreve o modelo de trabalho e muda junto com a rule `github-tracking`.

As views são `Backlog` (tabela com `Status`, `Priority`, `Estimate`, labels, milestone, PRs ligados e progresso das sub-issues), `Quadro` (colunas por `Status`) e `Roadmap`. Agrupamento e ordenação de view só se configuram na interface.

## Repositório

- `.github/CODEOWNERS`: o mantenedor é dono de tudo.
- "Update branch" ligado: o PR atrasado em relação à `main` é atualizado pelo botão do próprio PR (o merge é só por rebase).
- Segurança (secret scanning com push protection, alertas do Dependabot, reporte privado de vulnerabilidade e CodeQL): rule `security` e [`SECURITY.md`](../../SECURITY.md).
