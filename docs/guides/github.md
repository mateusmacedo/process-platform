# Guia: issues, PRs e Project no GitHub

Como o trabalho é registrado no GitHub e o que confere o registro. A regra é a rule `github-tracking` (`.agents/rules/github-tracking.md`); este guia mostra as peças que a aplicam.

## Criar issue e PR

Issue e PR nascem pelos scripts de `tools/ai/github/`, para pessoas e para qualquer assistente (Claude Code, Codex, Copilot). Eles recusam, sem criar nada, quando falta campo, e aplicam tudo numa execução:

| Script               | O que aplica                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| -------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `issue-create.mjs`   | Responsável, label de tipo, labels de área, issue type (pela label de tipo), milestone, issue mãe e item no Project numa mutation só; depois `Status`, `Priority`, `Estimate` e "bloqueada por". Recusa a sub-issue em milestone diferente da mãe e a issue numa milestone de entrega (`NN Nome`) enquanto outra entrega tem issue aberta (rule `scope-confirmation`)                                                                                                      |
| `pr-create.mjs`      | Cria o PR pelo `gh pr create --assignee @me` com título provisório e, no mesmo comando, aplica o título pedido, a milestone e as labels de tipo e de área da issue e o item no Project com `Status` `In Progress`; confere título, `Closes #<n>` e branch antes de criar                                                                                                                                                                                                   |
| `issue-progress.mjs` | Põe em andamento cada issue informada e as mães dela, no Status da própria issue e no do Project, e grava o `Start date` que faltar. Não mexe em issue fechada nem em data já gravada. A nota de continuidade (`tools/ai/session-note.mjs`) o chama a cada gravação, com as issues que o bloco declara e as das worktrees. Com `--check`, só compara os dois Status em todas as issues abertas e termina com erro se divergem; a nota faz essa conferência a cada gravação |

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

| Comando negado                                                                    | Rule                  | No lugar                                                      |
| --------------------------------------------------------------------------------- | --------------------- | ------------------------------------------------------------- |
| `gh issue create`, `gh pr create` e criação de issue ou PR por `gh api`           | `github-tracking`     | Os scripts `issue-create.mjs` e `pr-create.mjs`               |
| Qualquer comando com `--skip-nx-cache`                                            | `agent-orchestration` | O cache do Nx (o resultado já validado não roda de novo)      |
| `./gradlew` ou `gradle` com tarefa de teste, build, check, Spotless ou lock       | `agent-orchestration` | `--no-daemon`, ou `./gradlew --stop` no mesmo comando         |
| Laço `until` ou `while` que espera com `pgrep -f`                                 | `agent-orchestration` | A notificação da tarefa ou uma linha no log, com tempo limite |
| `next dev`, `nx serve`, `quarkusDev`, `docker run` sem `--rm` e os demais da rule | `floci-only`          | O caminho do Floci: `nx dev`, `nx deploy` ou `nx docker:run`  |

Os demais assistentes leem as rules pelo `AGENTS.md`, e os workflows abaixo pegam o que escapar no GitHub.

## Workflows

| Workflow                          | Quando roda                                                                | O que faz                                                                                                                                                                                                                                                     |
| --------------------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `pr-rules.yml` (check `PR rules`) | Abertura, edição, push, label, milestone e assignee, inclusive em rascunho | Chama o `pr-labels.yml` e depois confere: título `tipo(scope): [GH-<n>] descrição` no commitlint do repositório, `Closes #<n>` da mesma issue, uma label de tipo, ao menos uma label de área, milestone e assignee. PR aberto por bot (Renovate) fica de fora |
| `pr-labels.yml`                   | Chamado pelo `pr-rules.yml`                                                | Labels de área pelos caminhos (`actions/labeler` com o `.github/labeler.yml`) e, se o PR não tem label de tipo, a do prefixo da branch (`feat` vira `Feature`, `fix` vira `Bug`, `chore` vira `Chore`...)                                                     |
| `issue-rules.yml`                 | Abertura, edição, label, issue type, milestone e responsável               | Confere label de tipo, issue type coerente, label de área, milestone e responsável, e mantém um comentário só na issue com o que falta; issue com a label `survey` e evento de PR (o PR tem o `PR rules`) ficam de fora                                       |

O PR nasce em rascunho, e o `CI`, o `SonarQube`, o `actionlint` e o `PR rules` já rodam nele, a cada push (rule `local-ci-first`). O `gh pr ready` não repete a esteira, porque o commit é o mesmo: ele só sai com todos os checks verdes no último commit. O rascunho não pode ser mesclado, e o ruleset continua exigindo os checks verdes e a branch em dia com a `main`.

O labeler fica dentro do run do `PR rules` porque label posta com o `GITHUB_TOKEN` não dispara outro workflow: num workflow separado, o check ficaria reprovado até a próxima mudança no PR.

### O `PR rules` no ruleset da `main`

Desde 08/12/2026, o `PR rules` é um dos checks obrigatórios do ruleset da `main`, ao lado de `Checks`, `E2E`, `Format`, `actionlint + pinning + renovate-config` e `Análise` ([ADR 0015](../adr/0015-metas-de-qualidade-e-gate-obrigatorio.md)). O PR aberto por bot, como o do Renovate, passa no check, porque não nasce de uma issue.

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

A API do GitHub não liga automação de Project. O "Auto-add to project", que traz para o Project as issues e PRs novos do repositório, se liga na interface: no Project, menu **...** > **Workflows** > **Auto-add to project** > **Edit**, repositório `process-platform`, filtro `is:issue,pr -label:survey`, **Save and turn on workflow**. Ele vale para itens criados ou alterados depois de ligado. O `-label:survey` mantém a resposta da pesquisa de experiência fora do Project (veja "Pesquisa de experiência"); o filtro só se edita na interface, por quem mantém o Project.

Não há token no repositório para sincronizar o Project porque o `GITHUB_TOKEN` dos workflows não acessa Project de usuário, e um token pessoal (PAT) ficaria exposto a todo workflow que rodasse com ele.

### Cronograma e status updates

O roadmap do Project mostra a execução realizada: o `Start date` da issue é o dia da primeira passagem para `In Progress` (sem ela, o dia da criação) e o `Target date` é o dia do fechamento, no fuso de Brasília. O prazo da milestone da entrega é o planejado enquanto ela está aberta, revisto quando uma entrega fecha; quando a milestone fecha, a da entrega ou a de tema (`Escoteiros`, `Security and Quality` e `Processo e ferramentas`, que recebem o trabalho sem entrega em andamento, e `Observabilidade`, dividida em várias issues), o prazo passa a ser o dia do último fechamento real. A `Transversal`, que reuniu esse trabalho até 21/12/2026, está fechada. A cada entrega fechada e a cada mudança de cronograma, o Project recebe um status update (status, início, data-alvo e corpo com "Feito", "Próximos marcos" e "Riscos", citando issues e PRs), publicado pelo script, que recusa sem corpo ou sem uma das seções:

```bash
node tools/ai/github/status-update.mjs --status AT_RISK --start 2026-12-01 \
  --target 2026-12-31 --body-file status.md --dry-run
```

O README do Project descreve o modelo de trabalho e muda junto com a rule `github-tracking`.

As views são `Backlog` (tabela com `Status`, `Priority`, `Estimate`, labels, milestone, PRs ligados e progresso das sub-issues), `Quadro` (colunas por `Status`) e `Roadmap`. Agrupamento e ordenação de view só se configuram na interface.

## Métricas de engenharia

O repositório mede o próprio fluxo de trabalho com as três referências mais usadas, DORA, DevEx e SPACE, a partir dos dados do GitHub e da API pública do SonarCloud. Não existe deploy na AWS: a **entrega é o merge na `main`** (e a release, quando houver).

### O que cada referência mede aqui

| Referência | O que olha                                                                   | Métricas no relatório                                                                                                                                                              |
| ---------- | ---------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| DORA       | Velocidade e estabilidade com que a mudança chega à `main`                   | Frequência de entrega, lead time de mudança, taxa de falha de mudança e tempo de restauração                                                                                       |
| DevEx      | Quão rápido é o retorno do trabalho e quão leve ele é para quem trabalha     | Duração do CI, tempo até a primeira revisão e a pesquisa de percepção (satisfação, carga cognitiva e fluxo)                                                                        |
| SPACE      | Cinco dimensões: satisfação, desempenho, atividade, comunicação e eficiência | S: pesquisa de percepção. P: taxa de falha, quality gate e cobertura do SonarCloud. A: PRs e issues por semana. C: tempo até a primeira revisão. E: cycle time e WIP (PRs abertos) |

As equivalências com o DORA clássico, sem deploy:

| Métrica DORA              | No DORA                      | Aqui                                                                                                                                                                                                                                           |
| ------------------------- | ---------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Frequência de implantação | Deploys em produção          | Merges na `main` e releases por semana                                                                                                                                                                                                         |
| Lead time para mudanças   | Commit até a produção        | Primeiro commit do PR até o merge na `main`                                                                                                                                                                                                    |
| Taxa de falha de mudança  | Deploys que causam incidente | Merges cujo CI na `main` terminou em falha, ou seguidos, em até 7 dias, de um PR de correção (label `Bug`, branch ou título `fix` ou `revert`) com `area:*` em comum, sem contar `area:docs`; o PR só de documentação (label `Docs`) não conta |
| Tempo de restauração      | Incidente até a restauração  | Issue `Bug` aberta até fechada, e `main` vermelha até a próxima verde                                                                                                                                                                          |

### Relatório semanal

O workflow `engineering-metrics.yml` está agendado para toda segunda-feira, às 9h UTC (`0 9 * * 1`), e roda também sob demanda (`workflow_dispatch`, com as entradas `weeks` e `dry_run`). O GitHub pode atrasar o disparo agendado em horário de carga alta, e o início de cada hora é um deles: as duas execuções agendadas até 21/12/2026 saíram na terça, 15/12, às 6h22 UTC, e na segunda, 21/12, às 18h44 UTC, cerca de 21 h e de 9 h45 depois do horário, e a execução pode até ser descartada. Se a semana ficar sem relatório, dispare o `workflow_dispatch`. Usa só o `GITHUB_TOKEN` (`contents: read`, `issues: write`, `pull-requests: read`, `checks: read` e `actions: read`) e grava o relatório no corpo da issue fixada **Métricas de engenharia**, sempre a mesma; cada execução substitui o texto. Na primeira execução o script cria a issue completa: responsável, labels `Docs` e `area:ci`, issue type `Task` e a milestone de tema `Security and Quality`; sem ela aberta, recusa criar.

Como ler o relatório:

- **Resumo**: um número por indicador na janela (12 semanas por padrão; a última semana é parcial, e a semana vai de segunda a domingo, em UTC).
- **DORA, DevEx e SPACE**: cada métrica traz a **fonte** (campo e consulta do GitHub) e a **fórmula**, um gráfico e os números da janela. O mesmo cálculo está em `tools/ai/github/metrics-calculate.mjs`.
- **Dados por semana**: a tabela com os mesmos valores dos gráficos. Semana sem ocorrência aparece como `-` na tabela e como 0 no gráfico.
- **Limites**: o que o relatório não cobre.

Rode o cálculo na máquina, sem gravar nada, com o `gh` autenticado:

```bash
node tools/ai/github/engineering-metrics.mjs --dry-run
node tools/ai/github/engineering-metrics.mjs --weeks 4 --dry-run
```

Pontos de atenção:

- O `GITHUB_TOKEN` não acessa o Project de usuário: o relatório não traz `Status`, `Priority` nem `Estimate`. A issue criada pelo workflow entra no Project pelo "Auto-add", e `Priority` e `Estimate` são preenchidos uma vez, à mão.
- A issue é fixada pela API (`pinIssue`). Se o token do workflow não tiver essa permissão, o log do run avisa e a issue se fixa pela interface (menu da issue, **Pin issue**).
- Um workflow novo só aceita `workflow_dispatch` depois de estar na `main`. O agendamento também só vale para a branch padrão.
- A pesquisa de percepção entra no relatório quando existem respostas na janela (veja abaixo). O relatório da issue fixada tem no máximo 60 mil caracteres; acima disso o script recusa e pede uma janela menor.

#### Gráficos do relatório

Os gráficos são `xychart-beta` do Mermaid (barras e linhas), em blocos `mermaid` do próprio corpo da issue. A sintaxe vem da [documentação do Mermaid](https://mermaid.js.org/syntax/xyChart.html), onde `xychart-beta` é o nome usado nos exemplos. A [documentação do GitHub sobre diagramas](https://docs.github.com/en/get-started/writing-on-github/working-with-advanced-formatting/creating-diagrams) diz que o GitHub renderiza Mermaid em issues, mas não lista os tipos de diagrama: manda conferir a versão em uso com um bloco `mermaid` contendo só a palavra `info`. Conferido em 22/12/2026 na issue #38: os gráficos `xychart-beta` renderizam, com as barras e a linha. Se um dia deixarem de renderizar, a tabela "Dados por semana" tem os mesmos números, e o tipo de gráfico muda em `tools/ai/github/metrics-markdown.mjs`, num lugar só.

### Campos numéricos do Project

O script local grava, nos itens de **issue** do Project 6 (a resposta da pesquisa, com a label `survey`, não é trabalho e fica de fora), três campos numéricos que o `GITHUB_TOKEN` do workflow não alcança. Os valores vêm do próprio GitHub (a issue e o PR que a fechou) e entram em horas, com uma casa:

| Campo                     | Intervalo                                                                                                 |
| ------------------------- | --------------------------------------------------------------------------------------------------------- |
| `Cycle time (h)`          | Do primeiro commit do PR que fechou a issue (ou da criação da issue, se ela veio depois) até o fechamento |
| `Lead time (h)`           | Da criação da issue até o fechamento                                                                      |
| `Tempo até a revisão (h)` | Da criação do PR que fechou a issue até a primeira revisão (de conta que não seja bot)                    |

O campo só recebe valor quando o fim do intervalo já existe: issue aberta fica em branco, e issue sem revisão fica sem o terceiro campo. O script cria os campos que faltarem (tipo número), só grava o que mudou e roda quantas vezes for preciso sem alterar o que já está certo:

```bash
node tools/ai/github/project-metrics.mjs --dry-run
node tools/ai/github/project-metrics.mjs
```

Ele usa o `gh` autenticado de quem mantém o Project, com o escopo `project` (`gh auth refresh -s project`); não há token no repositório. Rode depois de fechar uma entrega, antes de olhar os Insights.

### Gráficos dos Insights

Os gráficos do Project só se criam pela interface, e só agregam campos dos itens: contagem de itens e soma, média, mínimo ou máximo de um campo numérico. Eles não calculam duração, e por isso o script acima grava as durações em campos. Para cada gráfico, abra o Project, clique em **Insights** (ícone de gráfico no canto superior direito), em **New chart**, dê o nome, aplique o filtro, clique em **Configure** e ajuste **Layout**, **X-axis**, **Group by** (só gráficos atuais) e **Y-axis**; ao fim, **Save changes** ([Creating charts](https://docs.github.com/en/issues/planning-and-tracking-with-projects/viewing-insights-from-your-project/creating-charts) e [Configuring charts](https://docs.github.com/en/issues/planning-and-tracking-with-projects/viewing-insights-from-your-project/configuring-charts)).

| Gráfico                            | Layout              | X-axis      | Y-axis                               | Filtro               |
| ---------------------------------- | ------------------- | ----------- | ------------------------------------ | -------------------- |
| Cycle time médio por milestone     | Column              | `Milestone` | Average de `Cycle time (h)`          | `is:issue is:closed` |
| Lead time médio por tipo           | Column              | `Labels`    | Average de `Lead time (h)`           | `is:issue is:closed` |
| Soma de Estimate por milestone     | Column (ou Stacked) | `Milestone` | Sum de `Estimate`                    | `is:issue`           |
| Itens por Status ao longo do tempo | Stacked area        | `Time`      | Contagem de itens, Group by `Status` | `is:issue`           |

Notas sobre os gráficos:

- Tipo: a issue tem uma label de tipo (`Feature`, `Bug`, `Chore`...). Se o seletor de X-axis do seu Project não oferecer `Labels`, adicione ao Project o campo `Type` (issue type) e use-o.
- Status ao longo do tempo: um gráfico histórico usa `Time` no X-axis. A documentação diz que o **Group by** é para gráficos atuais; relatos da comunidade ([discussão 153922](https://github.com/orgs/community/discussions/153922)) dizem que `Group by` com `Status` aparece nos layouts empilhados (Stacked area ou Stacked bar) e não no `Burn up`. Teste os dois: com `Group by` em `Status`, o gráfico mostra Todo, In Progress e Done ao longo do tempo; sem ele, o `Burn up` mostra itens abertos e concluídos. Para a foto de hoje, um gráfico atual com X-axis `Status` conta os itens por coluna.
- Cycle time e lead time só têm valor nas issues concluídas, e a média ignora itens sem valor.

### Pesquisa de experiência

O formulário **Pesquisa de experiência** (`.github/ISSUE_TEMPLATE/4-pesquisa-experiencia.yml`) abre uma issue `Task` com a label `survey` e três notas de 1 a 5: satisfação, carga cognitiva (aqui, menos é melhor) e fluxo (foco sem interrupções), mais um comentário livre. Sugestão de ritmo: uma a cada entrega fechada.

A resposta **não é trabalho**, e a label `survey` a tira de tudo o que mede ou cobra trabalho:

- **Sem milestone e fora do Project**: o formulário não põe a issue no Project, e o filtro do Auto-add leva `-label:survey` (veja a seção "Project"; a edição é feita na interface, por quem mantém o Project).
- **Fora do `Issue rules`**: o check de `tools/ai/github/check-issue.mjs` registra no log que a issue é uma resposta da pesquisa e não comenta nada nela.
- **Fora das contas de trabalho**: atividade, lead time do pedido, cycle time, restauração e os campos numéricos do Project ignoram a issue.
- **Dentro do relatório só como pesquisa**: o relatório busca as issues com a label `survey` da janela e mostra a média de cada pergunta e os comentários mais recentes (resumidos em uma linha e sem marcação).

## Repositório

- `.github/CODEOWNERS`: o mantenedor é dono de tudo.
- "Update branch" ligado: o PR atrasado em relação à `main` é atualizado pelo botão do próprio PR (o merge é só por rebase).
- Segurança (secret scanning com push protection, alertas do Dependabot, reporte privado de vulnerabilidade e CodeQL): rule `security` e [`SECURITY.md`](../../SECURITY.md).
