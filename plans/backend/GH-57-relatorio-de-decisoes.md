# GH-57: relatório de decisões

Relatório da issue transversal [#57](https://github.com/mateusmacedo/process-platform/issues/57), "Análise local do Sonar só sobre o delta da entrega", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-57-sonar-local-delta.md](./GH-57-sonar-local-delta.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                          | Escolha                                                                                                          |
| ---------------- | -------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 20/12/2026 19:53 | Escopo da análise local do Sonar | Só o delta da entrega, nunca o repositório inteiro                                                               |
| 20/12/2026 20:29 | Aprovação do plano da #57        | Aprovar e implementar                                                                                            |
| 20/12/2026 21:00 | Como seguir com a #57 e a #53    | Seguir até as duas entrarem na `main`, pelos caminhos recomendados, registrando tudo pela rule `decision-report` |

- **Definição do escopo da análise local** (20/12/2026, 19:53, mensagem do mantenedor, sem menu): "análise do sonar deve rodar apenas sobre o delta da entrega nunca sobre tudo quando local". Opções não apresentadas. A análise completa do PR #56, em andamento, foi parada, e o modo de delta virou a #57 ([relatório da GH-39](./GH-39-relatorio-de-decisoes.md), "Análise local do Sonar do PR #56").
- **Aprovação do plano** (20/12/2026, 20:29, pelo menu): escolhida "aprovar e implementar". Opções apresentadas: 1) aprovar e implementar; 2) só gravar a rule; 3) esperar. Os ganhos e as perdas de cada opção não ficaram na fonte: a pergunta foi feita na sessão anterior, e a nota de continuidade só guardou as opções e a escolha.
- **Seguir até a `main` pelos caminhos recomendados** (20/12/2026, 21:00, mensagem do mantenedor, sem menu): "seguir até finalizar a entrega ambas na main adotando os caminhos recomendados registrando tudo como manda a regra do projeto". Opções não apresentadas. Leitura: as escolhas de implementação da #57 e da #53 passam a ser do assistente, registradas abaixo no momento de cada uma; o pedido autoriza o commit, o push, o PR e o merge das duas na `main`. Não cobre force push nem mudar limites do `heavy-run`.

## Escolhidas pelo assistente, pelo caminho recomendado

Cada entrada traz a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte.

### Worktree e branch (20/12/2026, 20:50)

- **Questão**: a worktree `.claude/worktrees/GH-57-sonar-local-delta`, com a branch `chore/GH-57-sonar-local-delta`, já existia, limpa, na `origin/main` (`312d5bffd`), criada às 20:45.
- **Opções**: 1) usar a que existe; ganha: o nome segue a rule `github-tracking` (`chore`, porque a label é `Tooling`) e a base é a `main` atual; perde: nada. 2) criar outra; perde: duas cópias do mesmo trabalho.
- **Escolhida**: 1.
- **Fonte**: `git worktree list`; `git -C .claude/worktrees/GH-57-sonar-local-delta status --short` vazio; `git rev-parse --short origin/main`.

### Delta como único modo local (20/12/2026, 21:02)

- **Questão**: o modo de delta substitui a análise completa local ou entra ao lado dela, com uma opção `--full`.
- **Opções**: 1) delta como único modo; ganha: cumpre a definição ao pé da letra ("nunca sobre tudo quando local"); perde: quem quiser a análise completa usa o CI. 2) delta como padrão e `--full` como opção; ganha: a análise completa à mão; perde: abre o caminho que a definição fecha.
- **Escolhida**: 1.
- **Fonte**: definição do mantenedor (19:53); escopo da issue #57.

### Como limitar a análise aos arquivos do delta (20/12/2026, 21:02)

- **Questão**: a issue cita `sonar.inclusions` e `sonar.test.inclusions`; a documentação do SonarQube Cloud aceita também a lista de arquivos em `sonar.sources` e `sonar.tests`.
- **Opções**: 1) `-Dsonar.sources` e `-Dsonar.tests` com os arquivos do delta; ganha: o `sonar.exclusions` e o `sonar.test.inclusions` do `sonar-project.properties` seguem separando fonte de teste, sem copiar os padrões para o script; o caminho é literal (rota do Next com `[id]` ou `(grupo)`); perde: o `sonar.tests` vazio, quando o delta só tem `infra/`, depende de o scanner ler o valor vazio como nenhuma pasta. 2) `-Dsonar.inclusions` e `-Dsonar.test.inclusions`; perde: o `sonar.test.inclusions` com um arquivo que não é teste o indexa duas vezes (as pastas de fonte e de teste se sobrepõem), então o script teria de classificar cada arquivo pelos padrões de teste, e um valor vazio quer dizer "sem restrição", o que analisaria tudo.
- **Escolhida**: 1. O caso do `sonar.tests` vazio entra na validação, com uma sonda só de `infra/`.
- **Fonte**: documentação do SonarQube Cloud, "Setting the initial scope" ("A directory in the list means that all analyzable files and directories recursively below it are included. An individual file in the list means that the file is included."); `sonar-project.properties`, linhas 12 a 20.

### Base do delta e dos projetos afetados (20/12/2026, 21:02)

- **Questão**: contra o que comparar a branch.
- **Opções**: 1) o merge-base com a `origin/main`, depois do `git fetch`, para os arquivos e para o `nx show projects --affected --base --head`; ganha: o mesmo critério do `sonar.yml` no PR (`nrwl/nx-set-shas`) e do código novo do Sonar; perde: nada. 2) a `main` local; perde: desatualizada, conta como delta o que já entrou na `main`.
- **Escolhida**: 1, com o `git diff --diff-filter=d` (arquivo apagado não entra na lista de análise).
- **Fonte**: `.github/workflows/sonar.yml` (passos "Definir SHAs base e head" e "Projetos a testar"); `pnpm nx show projects --help` (`--base`, `--head`).

### Ordem do script (20/12/2026, 21:02)

- **Questão**: em que ponto conferir o escopo.
- **Opções**: 1) logo depois do `git fetch`, antes do token, dos testes e do número do PR; ganha: um PR só de documentação sai na hora, sem token, sem testes e sem a mensagem "Sem PR"; perde: nada. 2) depois dos testes, como o `refresh_main` hoje; perde: roda os testes à toa e exige PR para dizer que não há o que analisar.
- **Escolhida**: 1.
- **Fonte**: `tools/sonar/analyze-branch.sh`, função `main`.

### Compilação Java (20/12/2026, 21:02)

- **Questão**: o script compila todo o Java (`./gradlew classes testClasses`) antes dos testes.
- **Opções**: 1) sem projeto Java afetado, nada do Gradle; com projeto Java afetado, só o `-Pcoverage :<projeto>:test` deles, que compila o projeto e as dependências; ganha: o bytecode que a análise dos arquivos do delta precisa, sem compilar o resto; perde: nada, porque todo projeto Java tem o target `test`. 2) manter a compilação de tudo; perde: minutos num delta sem Java.
- **Escolhida**: 1.
- **Fonte**: `nx show projects -p tag:stack:java` e `--withTarget test` (as duas listas iguais, 27 projetos).

### Ajuste de caminho do lcov (20/12/2026, 21:02)

- **Questão**: o `anchor_lcov_paths` prefixa os caminhos de todo `lcov.info` achado; com o delta, os relatórios dos projetos que não rodaram ficam de execuções antigas e ganhariam o prefixo de novo.
- **Opções**: 1) ajustar só os relatórios gravados na execução (`find -newermt`); ganha: o ajuste continua de uma vez só por relatório; perde: nada. 2) tornar o `sed` idempotente; perde: expressão mais difícil de ler. 3) deixar como está; perde: relatórios antigos com caminhos errados e avisos na análise.
- **Escolhida**: 1.
- **Fonte**: `tools/sonar/analyze-branch.sh`, função `anchor_lcov_paths`.

### Limite do delta na duplicação (20/12/2026, 21:02)

- **Questão**: a análise de PR normal reaproveita os tokens de duplicação dos arquivos não alterados, guardados na análise da `main`; com o delta, esses arquivos não são indexados, e a duplicação entre o código novo e um arquivo fora do delta só aparece no CI. Isso contraria a definição de 15/12/2026 ("garantia de 100% de que a esteira passa de primeira").
- **Opções**: 1) seguir a definição de 19:53 e escrever o limite na rule, com a análise completa do CI como garantia; ganha: cumpre a definição mais nova, que é a mais específica; perde: um PR pode voltar do CI por duplicação com código antigo (o caso do PR #40). 2) incluir na análise todos os arquivos dos projetos afetados; perde: contraria o escopo aprovado ("os arquivos alterados contra a `origin/main` limitam a análise") e ainda deixa de fora a duplicação entre projetos. 3) parar e perguntar; perde: o mantenedor pediu para seguir pelos caminhos recomendados.
- **Escolhida**: 1. A rule passa a dizer que a garantia vale no escopo do delta, e o limite vai ao mantenedor no relato final.
- **Fonte**: documentação do SonarQube Cloud, "Incremental analysis mechanisms" ("During a pull request analysis, the analyzer re-uses the CPD tokens cached during the last target branch analysis for files that have not changed compared to the target branch"); rule `local-ci-first`.

### Como validar (20/12/2026, 21:02)

- **Questão**: o delta deste PR é um script de shell, que não mostra os testes só dos afetados nem os sensores de Java e TypeScript, e o próprio script está no delta, então este PR não mostra o caso só de documentação.
- **Opções**: 1) três provas além do HEAD real: uma worktree de rascunho a partir da `origin/main`, com um commit só em `docs/`, rodando o script novo pelo caminho absoluto; uma sonda local, não enviada, com uma fonte e um teste TypeScript e uma classe Java, analisada com o número do PR #57; e uma sonda só de `infra/`, para o `sonar.tests` vazio; depois, o HEAD real, analisado por último, para o `check-pull-request.sh`; ganha: cada critério de aceite com evidência, inclusive a contagem de arquivos indexados; perde: duas análises a mais no SonarQube Cloud, substituídas pela do HEAD real. 2) só o HEAD real; perde: os critérios de aceite sem prova.
- **Escolhida**: 1.
- **Fonte**: critérios de aceite da issue #57.

### Onde rodar a prova só de documentação (20/12/2026, 21:06)

- **Questão**: a worktree de rascunho, prevista em "Como validar", não tem `node_modules`, e o `pre-commit` (`pnpm exec biome check --staged`, `lefthook.yml`) precisa dele para o commit de documentação da prova.
- **Opções**: 1) uma branch local temporária a partir da `origin/main` na própria worktree da #57, com o script novo copiado para o scratchpad da sessão e rodado de lá; ganha: o commit passa pelos hooks, sem instalar dependências; perde: a worktree troca de branch durante a prova (a árvore está limpa e commitada). 2) instalar as dependências na worktree de rascunho; perde: uma instalação inteira para um commit de uma linha. 3) commit sem os hooks; perde: contorna o hook, o que o `AGENTS.md` proíbe.
- **Escolhida**: 1. A branch temporária é apagada depois da prova, com o SHA anotado aqui.
- **Fonte**: `lefthook.yml` (`pre-commit`); `git status --short` vazio na worktree da #57.

### Arquivos da sonda de código (20/12/2026, 21:13)

- **Questão**: que fonte e que teste usar na sonda local, para a prova mostrar os testes só dos afetados e os sensores de Java e TypeScript sem rodar metade do repositório.
- **Opções**: 1) `apps/backend/access/consumer/.../ConsumerConfig.java` (afeta só o `access-consumer`) e o par `tools/serverless/src/core/plugin-options.ts` e `plugin-options.spec.ts` (afeta só o `nx-serverless`), com uma linha de comentário em cada um, numa branch local `test/GH-57-probe-code`, analisada com o número do PR #60; ganha: um projeto de cada linguagem, com testes curtos; perde: nada. 2) uma lib usada por muitos (`outbox`, 16 afetados); perde: a prova vira uma rodada longa de testes sem informação nova.
- **Escolhida**: 1. A análise do HEAD real do PR #60 vem por último e substitui a da sonda no SonarQube Cloud.
- **Fonte**: `nx show projects --affected --files=<arquivo> --withTarget test` para cada candidato.

### Onde rodar a sonda só de infra (20/12/2026, 21:33)

- **Questão**: a branch da #57 tem o `analyze-branch.sh` no delta, dentro das pastas de teste (`tools`), então não mostra o `sonar.tests` vazio.
- **Opções**: 1) branch local temporária a partir da `origin/main`, com um comentário num `.tf` de `infra/terraform` e o script novo rodado da cópia no scratchpad, como na prova só de documentação, com `--pull-request 60`; ganha: o delta só em `infra/`; perde: mais uma análise no SonarQube Cloud, substituída pela do HEAD real. 2) não provar o caso; perde: o `sonar.tests` vazio sem evidência.
- **Escolhida**: 1.
- **Fonte**: `sonar-project.properties` (`sonar.tests=apps,packages,tools`).

### Achados da revisão do script (20/12/2026, 21:45)

- **Questão**: a revisão de leitura do diff (agente `mmda-flow:review`, sem rodar nada) não achou bug certo, mas apontou quatro riscos e três detalhes; a rule `github-tracking` manda corrigir na causa todo achado de revisão antes do merge.
- **Link simbólico no delta**: o `git diff --name-only` lista o link como arquivo, e há links versionados em `apps/**/.claude/` que mudam quando uma rule ou skill nasce em `.agents/`. Opções: 1) tirar os links do delta (`[[ -L ]]`, com a árvore igual ao commit); ganha: o scanner só recebe arquivo de verdade; perde: nada, o alvo do link fica fora das pastas ou já está no delta pelo caminho real. 2) uma sonda com link; perde: prova um caso que a opção 1 elimina. Escolhida: 1.
- **Arquivos em pastas ocultas** (`apps/**/.agents/`): a documentação consultada não diz se a varredura de pastas da análise completa os indexa. Opções: 1) mantê-los no delta; ganha: a análise local nunca lê menos que a do CI; perde: um achado de ruído local que o CI talvez não tenha. 2) tirá-los; perde: o risco de o CI achar o que a máquina não leu. Escolhida: 1.
- **Delta grande na linha de comando**: o Linux limita cada argumento a 128 KiB, cerca de 1.500 caminhos. Opções: 1) gravar as listas num arquivo de configuração em `.scannerwork/` (ignorado pelo git), cópia do `sonar-project.properties` com o `sonar.sources` e o `sonar.tests` do delta no fim, passado em `-Dproject.settings`; ganha: sem limite de tamanho, com as demais propriedades iguais; perde: depende de a última ocorrência da chave valer, conferido na análise do HEAD. 2) deixar como está; perde: a entrega grande falha na análise local. Escolhida: 1. Fonte: documentação do SonarQube Cloud ("The property `project.settings` can be used to specify the path to the project configuration file. In this case, any `sonar-project.properties` located at the root of the project base directory is ignored"; o caminho vale a partir da pasta em que o scanner roda).
- **Delta só com arquivos excluídos** (por exemplo, só os templates de `tools/serverless/src/generators/*/files/`): o script pedia o token, rodava os testes e analisava zero arquivo. Opções: 1) decidir o "sem escopo" pelo que a análise lê: as fontes fora do `sonar.exclusions` e os testes do `sonar.test.inclusions`, pelos mesmos padrões em pathspec `glob` do git; as listas do scanner seguem pelas pastas, e ele aplica os padrões; ganha: sem análise vazia; perde: duas consultas a mais ao git. 2) deixar como está; perde: minutos à toa nesse caso. Escolhida: 1.
- **Detalhes**: o script recusa seguir quando o `sonar-project.properties` não tem `sonar.sources` ou `sonar.tests` (sem pastas, o `git diff` olharia o repositório inteiro); o comentário do ajuste do lcov diz "dos projetos que não rodaram" e que eles podem já ter o prefixo; a linha do delta diz "projetos afetados com teste", que vale também no `--analysis-only`. Escolhida: corrigir os três.
- **Fonte**: retorno do revisor; `git ls-files -s` (links com modo `120000` em `apps/**/.claude/`); `.gitignore` (`.scannerwork/`).

## Resultado das provas

- **Só documentação** (20/12/2026, 21:07): branch temporária `docs/GH-57-probe-docs-only` (`bbe10e015`, apagada depois), um commit em `docs/README.md` sobre a `origin/main`, e o script novo rodado de uma cópia no scratchpad: saiu com 0 e "Sem escopo para a análise local: nenhum arquivo alterado desde 312d5bffd está em apps infra packages tools (sonar.sources)". No trace (`bash -x`), rodaram o `require_committed_tree`, o `refresh_main` e o `git diff --name-only --diff-filter=d <merge-base> HEAD -- apps infra packages tools`, e nenhuma chamada ao `load_token`, ao `pnpm`, ao `sonar-scanner` nem ao `gh`.
- **Esteira local antes do push** (20/12/2026, 21:07 a 21:09, um alvo por vez, pela trava e pelo `heavy-run`): `pnpm format:check`, `pnpm nx sync:check`, `pnpm nx affected -t lint`, `-t typecheck`, `-t test` e `-t build` com saída 0; `gofmt -l` sem arquivo; `node tools/ai/check-instructions.mjs` ok; `pr-create.mjs --dry-run` ok (labels `Tooling`, `area:tooling` e `area:ci`, milestone `Transversal`).
- **Sonda de código** (20/12/2026, 21:14 a 21:31): branch local `test/GH-57-probe-code` (`7f6cb6728`, apagada depois), com uma linha de comentário no `ConsumerConfig.java` do `access-consumer` e no par `plugin-options.ts` e `plugin-options.spec.ts` do `nx-serverless`, analisada com `--pull-request 60` pelo `heavy-run` com 6 GB: saída 0 em 1014 s. O scanner indexou só o delta ("4 files indexed": os três arquivos e o `analyze-branch.sh`); quality gate `OK`, notas novas em A, duplicação nova de 0%, nenhum achado aberto e nenhum hotspot. Os testes rodaram em 11 projetos Java, no `backoffice-bff` e no `nx-serverless`, e quase todo o tempo foi deles.
- **Achado da sonda** (20/12/2026, 21:33): com `-p`, o `nx show projects --affected` marca também os projetos cujos alvos o plugin local `nx-serverless` gera (os serviços serverless Java e o `backoffice-bff`) quando o plugin muda; sem `-p`, só o `nx-serverless` e o `access-consumer`. O script usa o mesmo comando do `sonar.yml` no PR, então a lista local é a do CI. Mudança no `nx-serverless` custa os testes dos serviços serverless, como no CI.
- **Sonda só de infra** (20/12/2026, 21:35 a 21:37): branch local `test/GH-57-probe-infra` (`c6e3d134c`, apagada depois), um comentário em `infra/terraform/envs/local/platform/variables.tf` sobre a `origin/main`, e o script novo rodado da cópia no scratchpad com `--pull-request 60`: saída 0 em 140 s, `-Dsonar.sources=infra/terraform/envs/local/platform/variables.tf` e `-Dsonar.tests=` vazio ("1 file indexed"; o scanner registra "The property sonar.tests is not set"), nenhum teste (os projetos de infra têm a tag `scope:infra`, fora dos testes TypeScript, como no `sonar.yml`), quality gate `OK` e metas atendidas.
- **Prova das correções da revisão** (20/12/2026, 21:47, as funções do script carregadas sem o `main`): na faixa `6247877cb..HEAD` (3395 arquivos nas pastas), 3374 são lidos pela análise; dos 23 templates de `generators/*/files/`, só os 2 de `src/test/` ficam, como testes (o `sonar.exclusions` não vale para teste), e os 329 `*.spec.*` entram como teste, sem arquivo nas duas listas. No commit `d94db9e8d`, que mudou 11 links de `apps/**/.claude/`, o `git diff` lista os 11 e o `delta_files` nenhum. O `--no-renames` tira a detecção de renomeação (o caminho novo entra como adicionado), que o git pulava com aviso nesse commit.
- **Provas repetidas com o script corrigido** (20/12/2026, 21:47 a 21:50): só documentação (`7bb96cfc7`, apagada depois): saída 0 com o motivo novo ("nenhum arquivo alterado desde 312d5bffd é lido pela análise") e nenhuma chamada ao `load_token`, ao `pnpm`, ao `sonar-scanner` nem ao `gh`; só infra (`697c441fc`, apagada depois), com as listas no `-Dproject.settings`: saída 0 em 93 s, "1 file indexed", quality gate `OK` e metas atendidas. O arquivo de configuração some depois da análise, porque o scanner limpa a própria pasta de trabalho (`.scannerwork/`) ao começar, já com ele lido.

## Entrega e pós-merge

- **Push e `ready`** (20/12/2026, 21:53 a 21:54): o push de `d71fd403d` para o rascunho disparou o `CI`, o `SonarQube` e o `actionlint` (pulados por ser rascunho) e o `PR rules` (verde); com nenhuma execução em andamento (`gh run list --branch chore/GH-57-sonar-local-delta`), o `gh pr ready 60` saiu às 21:54:39, e as quatro execuções do `ready_for_review` começaram juntas, sem cancelamento: o passo novo da rule `local-ci-first` funcionou no próprio PR que o criou.
- **Checks do PR #60**: os 12 verdes, com a `Análise` do SonarQube em 4m49s (no PR, o CI testa só os afetados e analisa tudo).
- **Merge** (20/12/2026, 21:59, por rebase): `9dcdf5590` na `main`; a issue #57 fechou pelo `Closes #57`, e a issue e o PR foram a `Done` no Project. A worktree `.claude/worktrees/GH-57-sonar-local-delta` foi para a lixeira, com `git worktree prune`, e a branch local `chore/GH-57-sonar-local-delta` foi apagada (era `d71fd403d`, com os 10 commits na `origin/main` pelo `git cherry`).
- **Esteira da `main` em `9dcdf5590`**: `CI` e `CodeQL` verdes; a análise completa do `SonarQube` terminou às 22:18, e o `check-quality-gate.sh main 9dcdf5590` confirmou as metas: gate `OK`, notas em A, cobertura de linhas de 98% e de ramos de 94%, duplicação de 1,3%.
- **Registro pós-merge**: este trecho, a frase do "sem escopo" alinhada ao script (a rule, o guia e o plano diziam "nenhum arquivo nas pastas do `sonar.sources`", e o script decide pelo que a análise lê) e o plano em "concluído" foram pela issue [#61](https://github.com/mateusmacedo/process-platform/issues/61), por serem só documentação.
