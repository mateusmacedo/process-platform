# Guia: desempenho e recursos

A esteira segue uma política: **rápida por padrão, completa só no release**. Este guia explica o que roda em cada momento, os limites de recursos que existem para não saturar a máquina (local e de CI) e como ajustá-los. Tudo aqui foi conferido em `nx.json`, `apps/frontend/backoffice/vitest.config.mts`, `apps/frontend/backoffice-e2e/playwright.config.mts`, `lefthook.yml` e `.github/workflows/`.

## A política em uma tabela

| Momento      | O que roda                                                                                                                                                                                                                                                                                                                                                                                                        | O que fica de fora                                                          |
| ------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| `pre-commit` | `biome check --write --staged --no-errors-on-unmatched` e `gofmt -w` nos `*.go`: só os arquivos do commit                                                                                                                                                                                                                                                                                                         | Java (o Spotless leva 22 a 26 s com a JVM fria) e tudo que não é formatação |
| `pre-push`   | `nx affected -t lint typecheck --base=origin/main --parallel=2`                                                                                                                                                                                                                                                                                                                                                   | Testes, build, e2e e `spotlessCheck`                                        |
| PR (CI)      | Desde o rascunho: job `Format` (`biome ci` nos arquivos alterados), `Checks` (três grupos em paralelo, `java`, `painel` e `demais`, com `nx sync:check` e `nx affected -t lint typecheck test build fmt validate spotlessCheck --parallel=3`, com coverage), `E2E` (contra a imagem do painel) e `Análise` (Sonar, com a cobertura do `Checks`). Na `main`, só a `Análise`: o que o PR verificou não roda de novo | O que não foi afetado; e2e só se afetado e só no Chromium                   |
| Release      | `release.yml`: Biome em tudo, `nx run-many -t lint typecheck test build spotlessCheck` com coverage, e e2e em todos os browsers                                                                                                                                                                                                                                                                                   | Nada                                                                        |

O `release.yml` dispara **só manualmente** (`workflow_dispatch`, com a opção `dry-run`). Os jobs `format`, `checks` e `e2e` rodam primeiro, e o job `release` (`nx release`) só começa se os três passarem. O release de verdade exige a `main`; o `dry-run` vale em qualquer branch. Veja o [guia de release](./release.md).

Os atalhos da raiz reproduzem os dois níveis:

```bash
pnpm check          # nível rápido: lint, typecheck e testes dos afetados
pnpm check:full     # nível completo: biome ci . e todos os projetos (inclui o spotlessCheck do Java), com coverage
pnpm e2e:full       # e2e em Chromium, Firefox e WebKit
```

## Os limites e onde moram

| Limite                               | Valor padrão                  | Onde está                                                                                                                                                                 | Como sobrescrever                                             |
| ------------------------------------ | ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| Tarefas do Nx em paralelo            | `3`                           | `"parallel": 3` no `nx.json`                                                                                                                                              | `NX_PARALLEL=N` ou `--parallel=N`                             |
| Tarefas em paralelo no `pre-push`    | `2`                           | `lefthook.yml` (`--parallel=2`)                                                                                                                                           | Edite o `lefthook.yml` (e o script `check` do `package.json`) |
| Workers do Vitest                    | `2` na máquina, `4` no CI     | `maxWorkers: 2` em `apps/frontend/backoffice/vitest.config.mts`                                                                                                           | `VITEST_MAX_WORKERS=N`                                        |
| Workers do Playwright                | `3` no CI, `1` na máquina     | `workers` em `apps/frontend/backoffice-e2e/playwright.config.mts`                                                                                                         | Edite o `playwright.config.mts`                               |
| Heap do Node no CI                   | `--max-old-space-size=3072`   | `env.NODE_OPTIONS` em `ci.yml` e `release.yml`                                                                                                                            | Edite os workflows                                            |
| Daemon do Nx no CI                   | desligado (`NX_DAEMON=false`) | `env` em `ci.yml` e `release.yml`                                                                                                                                         | Edite os workflows                                            |
| Workers do Gradle                    | `2` na máquina, `4` no CI     | `org.gradle.workers.max` em `gradle.properties`                                                                                                                           | `-Dorg.gradle.workers.max=N` ou edite o arquivo               |
| Heap do daemon do Gradle             | `-Xmx1536m`                   | `org.gradle.jvmargs` em `gradle.properties`                                                                                                                               | Edite o arquivo                                               |
| Heap do daemon do Gradle no CI       | `-Xmx3g`                      | `~/.gradle/gradle.properties` do runner, escrito pela action `.github/actions/setup` quando instala o JDK                                                                 | Edite a action                                                |
| Ociosidade do daemon do Gradle       | 15 min (`900000` ms)          | `org.gradle.daemon.idletimeout` em `gradle.properties`                                                                                                                    | Edite o arquivo; `./gradlew --stop` para na hora              |
| Heap do `native-image`               | `2g`                          | `quarkus.native.native-image-xmx` no `src/main/resources/application.properties` de cada serviço Java (hoje, `access`, `board`, `integration`, `process`, `run` e `task`) | Edite o arquivo                                               |
| Memória do container do build nativo | `--memory=3g`                 | `quarkus.native.container-runtime-options` no mesmo arquivo                                                                                                               | Edite o arquivo                                               |

### Por que existem

- **Nx e Vitest**: sem limite, o Vitest usa todos os núcleos. Com 3 tarefas do Nx em paralelo isso satura a máquina. Por isso o Vitest fica em 2 workers.
- **Playwright**: o preset usa 1 worker no CI e todos os núcleos localmente. O valor atual (2 no runner de 4 vCPU, metade dos núcleos local) deixa espaço para o servidor do Next, que roda junto.
- **Heap do Node**: o runner tem 4 vCPU e 16 GB, e o `tsc` e o Next estouram o heap padrão do Node quando o monorepo cresce. A variável fica só nos workflows, **nunca no repositório**, para não limitar o uso local.
- **Gradle**: a máquina de desenvolvimento divide a RAM com o Floci, o Next.js e o build nativo. Dois workers e 1,5 GiB de heap bastam para os projetos Java. Cada `gradlew` e cada servidor de linguagem Java do editor sobem o **próprio daemon**; com o padrão de 3 h de ociosidade eles se acumulam e esgotam a memória, por isso o limite de 15 minutos. No CI, o `@nx/gradle` roda o lote inteiro num daemon só e sem cache (o workspace não tem cache remoto), e o PR que afeta todos os projetos Java estourou 1,5 GiB (PR #94); a action `setup` sobe o heap só no runner, de 16 GB, pelo `gradle.properties` do `GRADLE_USER_HOME`, que vence o do projeto.
- **Build nativo**: sem teto, o `native-image` se dimensiona pela RAM da máquina e disputa memória com o Floci e o editor. O `-Xmx2g` limita o heap e o `--memory=3g` limita o container inteiro, que também cobre o que não é heap.

## Variáveis de controle

| Variável             | Efeito                                                                                            | Quem usa                   |
| -------------------- | ------------------------------------------------------------------------------------------------- | -------------------------- |
| `NX_PARALLEL`        | Número de tarefas do Nx em paralelo. Vale mais que o `nx.json`.                                   | Você, localmente           |
| `VITEST_MAX_WORKERS` | Número de workers do Vitest. Vale mais que o `maxWorkers` da config.                              | Você, localmente           |
| `VITEST_COVERAGE=1`  | Liga a cobertura nos testes (`coverage.enabled`). Também se liga com `nx test <proj> --coverage`. | `pnpm check:full`, release |
| `E2E_ALL_BROWSERS=1` | Liga Firefox e WebKit além do Chromium.                                                           | `pnpm e2e:full`, release   |
| `NX_DAEMON=false`    | Desliga o daemon do Nx. Já está desligado nos workflows.                                          | CI, scripts                |

`VITEST_COVERAGE` e `E2E_ALL_BROWSERS` entram no **hash do Nx** (`targetDefaults.test`, na entrada do `@nx/vitest`, e `targetDefaults.e2e`). Efeito prático: uma execução com coverage, ou com todos os browsers, **não reaproveita o cache** da execução sem eles. É o comportamento desejado: resultados diferentes não podem compartilhar cache.

## Como ajustar

Máquina travando durante o `nx run-many` ou o `nx affected`:

```bash
NX_PARALLEL=1 pnpm nx run-many -t test
VITEST_MAX_WORKERS=1 pnpm nx test backoffice
```

O `pnpm check` já passa `--parallel=2` no script; para outro valor, rode o `nx affected` direto, com a flag que quiser.

Máquina folgada e você quer mais velocidade:

```bash
NX_PARALLEL=6 pnpm nx run-many -t lint typecheck test
```

Erro de memória (`heap out of memory`) em `tsc` ou `next build` local:

```bash
NODE_OPTIONS=--max-old-space-size=4096 pnpm nx build backoffice
```

Rodar com coverage só para um projeto:

```bash
pnpm nx test backoffice --coverage
```

Rodar o e2e em todos os browsers:

```bash
pnpm exec playwright install chromium firefox webkit   # uma vez
pnpm e2e:full
```

## Build nativo do Quarkus

O build nativo (configurations `dev`, `homolog` e `prod` de um serviço Java, como o `access`, ou `-Dquarkus.native.enabled=true`) é a tarefa mais pesada do repositório. Medido numa máquina de 8 CPUs, com o serviço Quarkus de exemplo do template, já removido:

| Medida                                  | Valor                                           |
| --------------------------------------- | ----------------------------------------------- |
| Duração do build                        | cerca de 8 min 5 s (6 min só no `native-image`) |
| Pico de memória no container do builder | 2,71 GB                                         |
| Pico de memória no Gradle               | 1,6 GB                                          |

Por isso:

- **Rode um build nativo por vez.** Dois em paralelo, ou um build nativo com o Floci e o editor já em uso, esgotam a memória de uma máquina de desenvolvimento.
- **Pare o daemon depois**: `./gradlew --stop`. O daemon do Gradle fica em memória até o `idletimeout`.
- O build nativo exige **Docker**, porque o Mandrel roda em container.
- No dia a dia local use a configuration `floci` (build JVM), que é rápida e leve. O nativo é para os stages da AWS.
- **Nenhum workflow roda o build nativo.** O `ci.yml` e o `release.yml` chamam o `build` sem `-c`, então o `build` do Quarkus usa a configuration padrão (`floci`, JVM). O nativo só roda quando você o pede (`-c prod`, por exemplo).
- **O `spotlessCheck` roda no `Checks` do PR**, nos projetos Java afetados, e no nível completo (`release.yml` e `pnpm check:full`); custa de 26 a 52 s sem cache do Nx. O Nx o pula nos projetos que não são Java, e não dá para mapeá-lo para o target `lint`, porque o `targetDefaults` do Nx não cria targets. O `pre-commit` e o `pre-push` não o rodam (2 a 8 s com o daemon quente, 22 a 26 s com a JVM fria): antes do push, corrija com `./gradlew spotlessApply`.

## Custo do Java na esteira

Medido **sem cache do Nx**, na máquina de desenvolvimento, com o serviço Quarkus de exemplo do template (já removido, sem domínio nem I/O). Meça de novo com o `access` antes de usar os números como referência:

| Tarefa                                              | Duração                 |
| --------------------------------------------------- | ----------------------- |
| `<serviço>-core:test`                               | 21 a 30 s               |
| `<serviço>:test`                                    | 48 a 56 s               |
| `spotlessCheck`                                     | 26 a 52 s               |
| `<serviço>-core:test` com cache do Nx               | cerca de 6 s            |
| Primeira carga do grafo do Nx (chama o `./gradlew`) | cerca de 27 s           |
| Cargas seguintes do grafo                           | cerca de 3 s, com cache |

Por isso os testes Java ficam na esteira do PR, e não no `pre-push`. O `nx affected -t test` roda os testes Java e Go: o `^build` do `targetDefaults.test` vale só para os testes do `@nx/vitest`, e não faz o `affected` ignorá-los.

**O que o `nx affected` roda para Java**: os projetos Gradle entram no `affected` quando há mudança em Java ou nos arquivos de build do Gradle (`build.gradle`, `settings.gradle`, `gradle.properties`). Uma mudança só em documentação ou README afeta apenas o projeto `process-platform`, que não tem targets úteis, e **não roda nada** de Java.

**Execução completa de referência**: `nx run-many -t lint typecheck test build` com 7 projetos rodou **17 tarefas em 2 min 29 s, sem cache**. A RAM livre ficou em cerca de 6,7 GiB antes e 6,9 GiB depois, com o `gradle.properties` limitando o Gradle a 2 workers e 1,5 GiB de heap.

## O e2e só roda se for afetado

No PR, o job `E2E` pergunta ao Nx se algum projeto com target `e2e` foi afetado:

```bash
pnpm exec nx show projects --affected --withTarget=e2e --json
```

Se a lista vem vazia, o job termina sem instalar o Chromium (custa cerca de 1 minuto) e sem rodar teste. Se há projeto afetado, instala só o Chromium e roda `nx affected -t e2e`. O `backoffice-e2e` depende do `backoffice` (`implicitDependencies`), então uma mudança no painel afeta o e2e.

## Cache e custo

- **Divisão entre máquinas sem o Nx Cloud** (29/12/2026, issue #283): a distribuição automática de tarefas é do Nx Cloud, que o workspace não usa. No lugar dela, o job `verify` do `ci.yml` separa os projetos em três grupos fixos por matriz do GitHub Actions, com `--exclude`. Aumentar só o `--parallel` não serve: o "Recoverable time" que o Nx imprime supõe máquinas sobrando, e o runner tem 4 CPUs. Se um grupo passar a ser o mais lento por boa margem, divida-o na matriz.
- **Dependências do Go e do Gradle** (29/12/2026, issue #295): os jobs só leem o cache, com a chave tirada dos arquivos de trava (`tools/ci/dependency-cache.sh`). O grupo que baixa uma dependência nova a separa num artefato, e o job `Guardar as dependências` da `main` a grava, sem baixar nem compilar. O cache gravado num PR só serviria ao próprio PR.
- **CodeQL**: o `codeql.yml` só lê o cache no PR e no merge, e o grava na rodada semanal da `main`; a análise incremental, que guardava 450 MB por merge, fica desligada. Com a configuração padrão do GitHub, cada PR e cada merge gravavam o seu, e o repositório passou do limite de 10 GB.
- **Grafo do Nx**: a action `setup` o monta com `tools/ci/project-graph.sh`, que desiste em 3 minutos e tenta de novo, até três vezes. O `nxProjectGraph` do Gradle às vezes trava, e o plugin só desiste depois de 10 minutos. Quando trava, o log do passo leva as threads do Gradle.
- O cache de tarefas é o **local** (`.nx/cache`); o workspace não usa o Nx Cloud. O CI não guarda `.nx/cache` entre execuções: transportar o diretório local custa cota e o Nx recusa artefatos gerados em outra máquina. Cada execução roda inteiras as tarefas dos projetos afetados.
- O que passa de uma execução a outra são os resultados dos testes, em artefatos com o nome da árvore do git ([ADR 0015](../adr/0015-metas-de-qualidade-e-gate-obrigatorio.md)): `tests-<árvore>-<grupo>` (cobertura dos afetados, bytecode e bibliotecas do Java, 14 dias) e `coverage-<árvore>` (cobertura do projeto inteiro, só da `main`, 90 dias).
- O `nx affected` compara com o último CI verde (SHAs do `nx-set-shas`), então um PR pequeno roda pouco.
- Os jobs têm `timeout-minutes` (10 no Format, 45 no Checks e 20 no E2E, no PR; 10, 45 e 40 nos jobs de validação do release, mais 30 no job `release`) e o workflow cancela execuções antigas da mesma branch (`concurrency` com `cancel-in-progress`; o release não cancela).

## Medidas da operação no Floci

Os serviços escrevem as medidas como linhas EMF (formato de métricas embutidas da CloudWatch) no stdout, com namespace `ProcessPlatform` e dois conjuntos de dimensões, `Service` (o serviço dono) e `Service` com `Application` (a API, o consumidor ou o worker que a escreveu) ([ADR 0045](../adr/0045-tempo-real-do-painel-por-sse-no-bff.md) e P31): nos serviços Java, pelo `MetricLines` da lib `outbox` e um handler de log próprio (`emf`); no BFF e no `activity-worker`, pelo `metrics.go` de cada um. Na AWS, a CloudWatch extrai as métricas dessas linhas; no Floci, elas ficam só no log (`aws logs filter-log-events --filter-pattern '"CloudWatchMetrics"'`). Os dashboards da pilha local de observabilidade leem essas linhas no Loki ([ADR 0051](../adr/0051-pilha-local-de-observabilidade.md)); os alarmes da CloudWatch esperam o gatilho do [ADR 0011](../adr/0011-estrutura-profissional-do-terraform.md).

| Medida                                                                                                                             | Quem escreve                                        | O que mede                                                                   |
| ---------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------- | ---------------------------------------------------------------------------- |
| `CardMoveLatency`                                                                                                                  | API do `board`                                      | Duração do comando de mover cartão, em ms                                    |
| `MilestoneToCardDelay`                                                                                                             | `board-consumer`                                    | Do fato do marco no `run` até o cartão andar, em ms                          |
| `MessageAge`                                                                                                                       | Consumidores do `board`, do `task` e o `run-worker` | Do fato até o consumo da mensagem, em ms                                     |
| `OutboxPending`                                                                                                                    | Varredura da outbox                                 | Itens da outbox vencidos (mais de 2 min sem publicar) achados na rodada      |
| `HumanWaitTime`                                                                                                                    | `task`                                              | Da abertura à decisão da tarefa, em ms                                       |
| `UnassignedTasks`                                                                                                                  | `task`                                              | Tarefa criada: 1 na que ninguém pode assumir, 0 nas outras                   |
| `RunTransitions`                                                                                                                   | `run-worker`                                        | Revisões gravadas da execução até o encerramento                             |
| `RepetitionInstances`                                                                                                              | `run-worker`                                        | Instâncias que a origem deu à etapa que se repete, na chegada, por modo      |
| `ConnectorCallDuration`, `ConnectorFailures`                                                                                       | `activity-worker`                                   | Duração e falha da chamada de cada conector (`http`, `email`)                |
| `RealtimeConnectionsOpened`, `RealtimeOpenConnections`, `RealtimeConnectionDuration`, `RealtimeOwnerQueries`, `RealtimeEventsSent` | BFF (canal de tempo real)                           | Conexões, duração, consultas aos registros de mudanças e eventos por conexão |

### Medição de 15/12/2026

Execução no Floci 2.6.0, nesta máquina (8 CPUs, 14 GB), com os smokes do `board`, do `run`, do `task`, do BFF e do `run-worker`, a jornada do `run` e a conferência pela tela do tempo real. O Floci não é a AWS: os números servem para comparar versões entre si, e não como meta.

| Medida                                   | Amostras | p50  | p95   | Máximo |
| ---------------------------------------- | -------- | ---- | ----- | ------ |
| `CardMoveLatency` (ms)                   | 23       | 71   | 158   | 159    |
| `MilestoneToCardDelay` (ms)              | 4        | 1969 | 2187  | 2187   |
| `MessageAge` (ms)                        | 196      | 1530 | 64152 | 163704 |
| `RunTransitions` (revisões por execução) | 20       | 5    | 11    | 11     |
| `OutboxPending` (itens por rodada)       | 150      | 0    | 0     | 0      |
| `ConnectorCallDuration` (ms)             | 2        | 5    | 14    | 14     |

- **Atraso entre o marco e o cartão**: cerca de 2 s, quase todo de barramento e fila.
- **Idade da mensagem**: o p50 de 1,5 s é o caminho normal (publicador, barramento, fila); a cauda (p95 de 64 s) vem da parada do `run-worker` durante a medição e das mensagens que a varredura republicou depois de 2 minutos.
- **Escritas por cartão**: um cartão criado, renomeado três vezes e movido gerou 5 fatos, ou seja, 5 transações do DynamoDB, cada uma com o item do cartão, o item da outbox (que é também o registro de mudanças, sem escrita a mais), o histórico, o recibo e, na criação e no movimento, os contadores do quadro e da coluna.
- **Custo do canal de tempo real**: o BFF consulta cada dono a cada 2 s; uma conexão de 55 s acompanhando um quadro fez 27 consultas ao registro do `board`, cerca de 30 por minuto por dono acompanhado (até 90 por minuto com `board`, `run` e `task`). A tela com o quadro aberto viu a mudança feita em outro navegador em até cerca de 10 s (margem de 1 s do registro, ciclo de 2 s e a releitura).

## Os testes com cobertura do Sonar, no CI e na máquina

Os passos de teste com cobertura do Sonar existem em dois lugares: o job `Checks` do `.github/workflows/ci.yml` (a esteira) e o `tools/sonar/analyze-branch.sh` (a máquina, para investigar um achado; rule `local-ci-first`). Os dois **não se unificam** (decisão do mantenedor, 22/12/2026, [issue #78](https://github.com/mateusmacedo/process-platform/issues/78)), e as diferenças ficam documentadas aqui. O job `Análise` roda a análise completa com a action do scanner fixada por SHA, e o script só faz o modo delta, no `heavy-run`. Cada lado mantém os próprios passos, e quem muda um confere o outro.

O que é igual: os testes com cobertura (JaCoCo, `go test -race -coverprofile` com a meta de mais de 90% sobre os statements e o lcov do Vitest) e o ajuste dos caminhos do lcov. O que difere:

| Aspecto                  | CI (`ci.yml`)                                                                                                             | Máquina (`analyze-branch.sh`)                                                                                                                                                        |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Escopo da análise        | O projeto inteiro pelo `sonar-project.properties`; na `main`, na agenda e no disparo manual, a análise completa           | Só o delta desde o merge-base com a `origin/main`: o `sonar.sources` e o `sonar.tests` vêm do delta. Sem arquivo lido pela análise, diz por quê e sai com sucesso, sem pedir o token |
| Projetos testados        | No PR, os afetados desde a base do `nx-set-shas`; na `main`, nenhum que o PR já testou                                    | Os afetados entre o merge-base e o `HEAD`                                                                                                                                            |
| Compilação do Java       | `./gradlew --no-daemon classes testClasses` sempre, porque a análise do Java lê o bytecode de todos os módulos            | Só o `test` dos projetos afetados, que compila o projeto e as dependências; sem projeto Java afetado, nada do Gradle roda                                                            |
| Ajuste do lcov           | Reescreve os relatórios do Vitest sem o prefixo                                                                           | Só os gravados na execução (os outros podem já ter o prefixo); `--analysis-only` pula os testes e reaproveita os relatórios                                                          |
| Scanner                  | `SonarSource/sonarqube-scan-action`, fixada por SHA                                                                       | `sonar-scanner` do PATH, com 1 GB de heap na JVM e 2 GB no Node, dentro do teto do `heavy-run` (6 GB, só para esta análise)                                                          |
| `tsconfig` do TypeScript | Não passa `sonar.typescript.tsconfigPaths`: o checkout do runner não tem worktrees nem restos em `tmp/`                   | Passa só os `tsconfig.json` versionados, porque as worktrees de `.claude/worktrees` e os restos em `tmp/` estouram a memória                                                         |
| PR analisado             | O do evento, inclusive em rascunho; PR de fork é pulado, porque não recebe o `SONAR_TOKEN`                                | O de `--pull-request` ou o da branch (`gh pr view`); o PR precisa existir, porque o plano gratuito só lê análise da `main` e de PR                                                   |
| Token                    | O secret `SONAR_TOKEN`                                                                                                    | `SONAR_TOKEN` ou o arquivo `~/.config/sonar/token` (permissão 600), fora do repositório                                                                                              |
| Conferência das metas    | No PR, o `sonar.qualitygate.wait` e o `check-pull-request.sh <pr> <sha>`; fora dele, o `check-quality-gate.sh main <sha>` | `check-pull-request.sh <pr> <sha>` no fim, sempre                                                                                                                                    |
| Árvore de trabalho       | O commit do evento                                                                                                        | Exige a árvore sem alteração, porque a análise precisa refletir o commit analisado                                                                                                   |
| Duplicação               | A análise de PR reaproveita os tokens dos arquivos que o PR não muda                                                      | Não indexa os arquivos fora do delta: a duplicação entre o código novo e um arquivo fora do delta só aparece no CI                                                                   |
| Tempo e memória          | `timeout-minutes: 45` e `NODE_OPTIONS` com 3 GB                                                                           | Pelo `heavy-run` com `HEAVY_RUN_MEM=6G`                                                                                                                                              |

## Checklist ao mexer na esteira

- Mexeu nos passos de teste com cobertura do `ci.yml` ou do `tools/sonar/analyze-branch.sh`: confira o outro lado e a tabela de diferenças acima.
- Um novo limite entra **no arquivo que o aplica**, com um comentário `WHY:` dizendo o porquê, e depois nesta tabela.
- Variável que muda o resultado de uma tarefa precisa entrar nos `inputs` do target, no `nx.json`, para o cache não misturar execuções diferentes.
- Variáveis de limite de memória ficam nos workflows, e não no `package.json` nem no `nx.json`.
