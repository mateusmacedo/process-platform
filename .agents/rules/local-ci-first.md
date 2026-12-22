# A esteira roda na máquina antes do PR, e o Sonar fica em A sempre

Definição do mantenedor (15/12/2026): antes de abrir o PR, todo processo que o CI executa roda localmente, e a esteira passa a ser só o protocolo de garantia. Ao pé da letra do [ADR 0015](../../docs/adr/0015-metas-de-qualidade-e-gate-obrigatorio.md): **todos os indicadores do Sonar ficam em nível A em todos os estados, momentos e situações**.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## Sonar em A, sempre

- **OBRIGATÓRIO**: em qualquer momento e em qualquer lugar (a branch local, cada push para um PR, o PR, a `main` e o release), o Sonar mostra:
  - quality gate `OK`;
  - as quatro notas em A: segurança, confiabilidade, manutenibilidade e revisão de hotspots, no código novo e no projeto inteiro;
  - cobertura de linhas e de ramos acima de 90% e duplicação de no máximo 3%, no código novo e no projeto inteiro;
  - nenhum achado aberto e nenhum hotspot a revisar.
- **OBRIGATÓRIO**: a `main` fora disso é a prioridade da sessão: o trabalho em andamento para até a correção (na causa, nunca marcando ou suprimindo, rule `ci-quality`) entrar na `main`. Ao começar uma sessão, confira a `main` (`get_project_quality_gate_status` e `search_sonar_issues_in_projects` com `branch: main`, ou `bash tools/sonar/check-quality-gate.sh main`).

## A esteira inteira antes do PR

- **OBRIGATÓRIO**: antes de abrir o PR, e antes de cada push para um PR aberto, rode localmente o equivalente de cada job do CI, um alvo por vez, pela trava e pelo `heavy-run` (rule `agent-orchestration`):

| Job do CI                            | Equivalente local                                                                                                                                                      |
| ------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Format`                             | `pnpm format:check` e `gofmt -l` nas pastas dos serviços Go                                                                                                            |
| `Checks`                             | `pnpm nx sync:check`; depois `pnpm nx affected -t lint`, `-t typecheck`, `-t test` e `-t build`, um por chamada                                                        |
| `E2E`                                | `pnpm nx e2e backoffice-e2e`, contra o painel do Floci (`pnpm nx dev backoffice`, ADR 0050), quando algum projeto de e2e é afetado; os afetados são conferidos no último commit, antes do `ready`, e não só no começo da esteira |
| `actionlint + pinning + renovate-config` | `bash tools/lint-actions.sh`, quando mexeu em `.github/` ou no `renovate.json`                                                                                     |
| `Análise` (SonarQube Cloud)          | `bash tools/sonar/analyze-branch.sh`, pelo `heavy-run` com `HEAVY_RUN_MEM=6G` (a única exceção ao padrão de 4 GB, autorizada pelo mantenedor em 16/12/2026, porque o scanner roda a JVM e o Node juntos): só sobre o delta da entrega (seção abaixo), os testes com cobertura dos projetos afetados, a análise dos arquivos alterados como PR no SonarQube Cloud e a conferência das metas acima no commit analisado |
| `PR rules`                           | `node tools/ai/github/pr-create.mjs --dry-run` com os mesmos argumentos do PR                                                                                          |
| Instruções de IA, Floci e nome do projeto (no `pnpm lint`) | `node tools/ai/check-instructions.mjs`, `node tools/ai/check-floci-only.mjs` e `node tools/ai/check-legacy-name.mjs`                                                                                     |

- **OBRIGATÓRIO** (definição do mantenedor, 15/12/2026): antes do PR há garantia de 100% de que a esteira passa de primeira. A execução local espelha cada job do CI, com os mesmos comandos, o mesmo escopo e as mesmas metas, exceto o escopo da análise do Sonar, que é o delta da entrega (definição de 20/12/2026, seção abaixo); o que o CI cobra e a máquina não reproduz entra neste quadro antes do PR, e não depois dele.
- **OBRIGATÓRIO**: a esteira que reprova um PR é falha de processo. A correção vai em dois lugares: a causa no código e o passo local que deixou o problema passar (este quadro, o `analyze-branch.sh` ou o hook), para a mesma falha não chegar de novo ao CI; os dois entram no relatório de decisões da entrega.
- **OBRIGATÓRIO** (definição do mantenedor, 16/12/2026): o PR nasce **em rascunho** (`node tools/ai/github/pr-create.mjs ... --draft`), e os workflows de PR (`ci.yml`, `sonar.yml`, `actionlint.yml` e o check `PR rules`) não rodam em rascunho. Com o rascunho aberto, a análise local do Sonar roda com o número dele (`--pull-request <n>`), porque o SonarQube Cloud só analisa PR que existe no GitHub e o plano gratuito não lê análise de branch. Com todos os itens acima verdes no último commit e o `check-pull-request.sh` sem problema (gate, notas, cobertura, duplicação, nenhum achado e nenhum hotspot), `gh pr ready <n>` dispara a esteira, que passa de primeira. Antes do `gh pr ready`, as execuções do último push para o rascunho terminam (`gh run list --branch <branch>` sem nenhuma em andamento). Push para PR já pronto segue o mesmo quadro, com a análise local antes do push.
- [PROIBIÇÃO]: marcar o PR como pronto, ou enviar push para um PR pronto, com um item vermelho ou que não rodou. A análise local sem escopo, anunciada pelo `analyze-branch.sh`, conta como item cumprido.
- **MOTIVO**: em 15/12/2026, no PR #40, a duplicação do código novo (3,87%) e 32 achados só apareceram na análise do CI, e cada volta pela esteira custou horas; na mesma conferência, a `main` estava com o gate vermelho e a nota B em segurança havia uma semana, por um achado de log injection em `tools/ai/github/cli.mjs`. Em 20/12/2026, no PR #56, o push para o rascunho e o `gh pr ready` saíram no mesmo segundo, e o grupo de concorrência dos workflows cancelou a execução do `ready_for_review` em favor da do push, que pulou por ser rascunho, e os checks do PR ficaram pulados.

## A análise local do Sonar só sobre o delta

- **OBRIGATÓRIO** (definição do mantenedor, 20/12/2026): a análise local do Sonar roda só sobre o delta da entrega, e nunca sobre o repositório inteiro. O delta são os arquivos alterados desde que a branch saiu da `origin/main` (o merge-base), dentro das pastas do `sonar.sources`; só os projetos afetados rodam os testes com cobertura. A análise completa fica com o CI (a cada push na `main`) e com o release.
- O `tools/sonar/analyze-branch.sh` só tem esse modo. Sem arquivo do delta que a análise leia (fonte nas pastas do `sonar.sources` fora do `sonar.exclusions`, ou teste do `sonar.test.inclusions`; um PR só de documentação, por exemplo), ele diz por quê e sai com sucesso, sem pedir o token: o item `Análise` do quadro está cumprido, e a análise do CI segue completa no `ready_for_review`.
- A garantia de 15/12/2026 vale, na análise do Sonar, no escopo do delta: a análise de PR do CI reaproveita os tokens de duplicação dos arquivos que o PR não muda, e a local não os indexa, então a duplicação entre o código novo e um arquivo fora do delta só aparece no CI. O PR que volta do CI por isso segue a regra da falha de processo acima.
- **MOTIVO**: a análise completa levava de 20 a 25 minutos (1476 s no PR #54) mesmo para uma mudança pequena, e o PR só de documentação esperava por uma análise sem nada a analisar.

## O token do SonarQube Cloud

- O `tools/sonar/analyze-branch.sh` lê o token do arquivo `~/.config/sonar/token` (permissão `600`, fora do repositório) ou da variável `SONAR_TOKEN`. O token nunca entra em arquivo versionado, em log nem na linha de comando.
- Sem o token, a análise não roda e o PR não abre: peça ao mantenedor que crie o arquivo.
