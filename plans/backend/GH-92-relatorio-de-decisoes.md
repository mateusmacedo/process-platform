# GH-92: relatório de decisões

Relatório da issue [#92](https://github.com/mateusmacedo/process-platform/issues/92), "Organizar os imports e formatar o código pelos formatadores do repositório", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-92-formatacao-do-codigo.md](./GH-92-formatacao-do-codigo.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                                                   | Escolha                                                                                                                                                                                                                                       |
| ---------------- | --------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir                                               | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto                                                                                                                    |
| 21/12/2026 16:26 | O pedido                                                  | "faça os commits do código que eu fiz, organização e formatação de código"                                                                                                                                                                    |
| 21/12/2026 16:32 | O formato do editor diverge do repositório                | Normalizar pelos formatadores do repositório e commitar o resultado. Opções: 1) normalizar (recomendada); 2) commitar como está, numa branch que o CI reprova; 3) mudar a convenção, com ADR e reformatação geral                             |
| 21/12/2026 16:58 | 14 arquivos Java trocam API depreciada, além do formato   | Separar numa issue própria (a #93), com os equivalentes corretos. Opções: 1) separar (recomendada); 2) corrigir e levar junto na #92; 3) commitar como está, com o `DynamoAutomations` apagando atributos e o `DynamoPeople` em `SCALAR_ONLY` |
| 21/12/2026 19:18 | O force push da branch rebaseada sobre a `main` com a #95 | Autorizar o `git push --force-with-lease` da `chore/GH-92-format-code`. Opções: 1) autorizar (recomendada); 2) fechar o PR #94 e abrir outro com a branch rebaseada                                                                           |

## Escolhidas pelo caminho recomendado

### Backup antes de qualquer `git add` (21/12/2026, 16:29)

- **Questão**: o `pre-commit` grava nos arquivos, e a alteração não commitada não se recupera pelo git.
- **Opções**: 1) guardar o diff binário inteiro antes de tudo; ganha: qualquer passo se desfaz; 2) seguir sem cópia; perde: um erro do hook ou da normalização apagaria o trabalho do mantenedor.
- **Escolhida**: 1, em `/tmp/claude-backups/20261221_162946/` (`git apply --check -R` confere o patch).
- **Por quê**: Com o diff binário inteiro guardado qualquer passo se desfaz, e seguir sem cópia deixaria um erro do hook ou da normalização apagar o trabalho do mantenedor.
- **Fonte**: a rule `deletion-policy` e o `lefthook.yml` (`stage_fixed`).

### Milestone da issue (21/12/2026, 16:33)

- **Questão**: o trabalho não nasceu numa entrega, e a rule `github-tracking` manda o transversal para a milestone do tema.
- **Opções**: 1) `Processo e ferramentas`; ganha: a causa e a correção são de ferramenta (a configuração do editor, o Spotless e o Biome); 2) `Security and Quality`; perde: a milestone reúne alertas de dependência e métricas, e aqui não há achado de qualidade; 3) `Escoteiros`; perde: não é achado do Escoteiro, e sim pedido do mantenedor.
- **Escolhida**: 1.
- **Por quê**: A causa e a correção são de ferramenta (a configuração do editor, o Spotless e o Biome), e a `Security and Quality` reúne alertas e métricas, sem achado de qualidade aqui, enquanto o pedido é do mantenedor e não um achado do Escoteiro.
- **Fonte**: a seção "Labels, milestones e PRs" da rule `github-tracking`.

### Branch no checkout principal, e não worktree (21/12/2026, 16:33)

- **Questão**: as alterações estão no checkout principal, e o trabalho pede uma branch.
- **Opções**: 1) `git switch -c` no checkout principal, que leva a árvore junto; ganha: sem mover o diff nem instalar dependências noutra cópia; perde: o checkout principal fica fora da `main` até o merge; 2) worktree nova com o patch aplicado e o checkout principal restaurado; perde: um `pnpm install` a mais com a memória curta, e um passo que reescreve o trabalho do mantenedor.
- **Escolhida**: 1.
- **Por quê**: A branch no checkout principal leva a árvore junto, sem mover o diff nem instalar dependências noutra cópia, e a rule `worktrees` só pede worktree quando a tarefa pede cópia separada.
- **Fonte**: a rule `worktrees` (worktree quando a tarefa pede cópia separada, e esta não pede) e o `free -m` (2,2 GB disponíveis).

### Os trechos Go da skill (21/12/2026, 16:33)

- **Questão**: a skill `skill-go-queue-patterns` só mudou espaço em branco: a tabulação dos trechos Go virou espaço.
- **Opções**: 1) devolver a tabulação, o formato do `gofmt`; ganha: o exemplo segue o formatador do Go, como pede a normalização escolhida; o arquivo volta ao da `main`; 2) commitar como está; perde: os exemplos deixam de seguir o `gofmt`.
- **Escolhida**: 1.
- **Por quê**: O exemplo volta a seguir o formatador do Go, como pede a normalização escolhida, e o arquivo volta ao da `main`.
- **Fonte**: `git diff -w` vazio no arquivo, e a rule `services-go` (`gofmt`).

### O `.vscode/settings.json` e o fixture (21/12/2026, 16:33)

- **Questão**: nenhum formatador do repositório decide os dois: o JSON do editor é escolha do mantenedor, e o fixture fica fora do Biome.
- **Opções**: 1) commitar como o mantenedor os deixou e relatar o conflito do `source.organizeImports` com o Biome; ganha: o pedido fica inteiro; perde: o editor segue reorganizando os imports do TypeScript contra o Biome; 2) ajustar o `.vscode/settings.json`; perde: muda a configuração do mantenedor sem pedido.
- **Escolhida**: 1.
- **Por quê**: Nenhum formatador do repositório decide os dois, e ajustar o `.vscode/settings.json` mudaria a configuração do mantenedor sem pedido, então o pedido fica inteiro e o conflito é relatado.
- **Fonte**: o `biome.json` (a pasta `activity-catalog-broken` excluída) e o `ClasspathActivityCatalogTest`, que só espera a `UncheckedIOException`.

### Um commit por projeto Nx (21/12/2026, 16:33)

- **Questão**: como dividir os commits.
- **Opções**: 1) um por projeto Nx, no tipo `style`, com o projeto como scope; ganha: o versionamento por projeto do `nx release` e o histórico por serviço; 2) um commit só; perde: o scope `workspace` esconderia quais serviços mudaram.
- **Escolhida**: 1.
- **Por quê**: Mantém o versionamento por projeto do `nx release` e o histórico por serviço, que o scope `workspace` de um commit só esconderia.
- **Fonte**: o `commitlint.config.mjs` (scope pelo projeto Nx) e a skill `nx-commit`.

### Onde ficam as versões do mantenedor dos 14 arquivos (21/12/2026, 17:03)

- **Questão**: a #92 sai sem os 14 arquivos com troca de API, e as versões do mantenedor precisam de um lugar durável até a #93.
- **Opções**: 1) a worktree da #93 (`.claude/worktrees/GH-93-deprecated-apis`, sobre a `origin/main`), sem commit, e um patch no backup; ganha: o trabalho fica onde a #93 começa, fora da validação da #92; 2) só o patch em `/tmp`; perde: o `/tmp` some no reboot; 3) deixar os 14 alterados no checkout principal; perde: a esteira da #92 validaria código que não vai nos commits.
- **Escolhida**: 1, com o patch e os arquivos em `/tmp/claude-backups/20261221_170313/` e o `diff` da worktree igual ao do checkout principal antes do `git restore`.
- **Por quê**: O trabalho fica onde a #93 começa, fora da validação da #92, enquanto o patch só em `/tmp` some no reboot e deixar os 14 no checkout principal faria a esteira validar código que não vai nos commits.
- **Fonte**: a rule `worktrees`.

### Milestone e prioridade da #93 (21/12/2026, 17:05)

- **Questão**: a troca de API depreciada não nasceu numa entrega.
- **Opções**: 1) `Security and Quality`, P2; ganha: é manutenção de qualidade do código, e na `main` não há defeito (o risco só existe nas versões que não entraram); 2) `Processo e ferramentas`; perde: não é ferramenta nem processo; 3) P1; perde: nada na `main` está quebrado.
- **Escolhida**: 1.
- **Por quê**: É manutenção de qualidade do código e nada na `main` está quebrado, então `Security and Quality` com P2, porque a troca não é ferramenta nem processo e o risco só existe nas versões que não entraram.
- **Fonte**: a seção "Labels, milestones e PRs" da rule `github-tracking`.

### O que o Spotless deixou (21/12/2026, 16:45)

- **Questão**: como saber o que sobra da formatação do editor depois do `spotlessApply`.
- **Opções**: 1) comparar cada arquivo com a `HEAD` sem comentários, imports e espaço em branco; ganha: separa formato de código; 2) ler o diff à mão; perde: 1.725 arquivos.
- **Escolhida**: 1. Resultado: 1.725 arquivos Java seguem alterados (os imports organizados, javadocs e anotações requebrados em 80 colunas), e 14 trazem mudança de código.
- **Por quê**: Comparar sem comentários, imports e espaço em branco separa formato de código, enquanto ler o diff à mão seria ler 1.725 arquivos.
- **Fonte**: o `spotlessApply` sem erro em 26 s (54 tarefas) e o script de comparação.

### Memória para o Biome (21/12/2026, 17:15)

- **Questão**: o `heavy-run` esperava 3.500 MB livres e a máquina tinha 2.910 MB.
- **Opções**: 1) parar os serviços ociosos: o daemon do Nx da worktree da GH-85 (440 MB, sem uso desde a pausa) e o Serena compartilhado, cujo JDTLS e o servidor de SCSS seguravam 2,2 GB havia 7 horas, com esta a única sessão do Claude no ar; ganha: a validação anda sem tocar no editor do mantenedor; perde: o Serena recarrega os servidores na próxima consulta; 2) esperar a memória cair; perde: sem prazo, porque o resto é o VS Code e o navegador do mantenedor; 3) pedir ao mantenedor que feche o editor; perde: a interrupção.
- **Escolhida**: 1 (rule `agent-orchestration`: quem orquestra libera daemon ocioso). A reinicialização do Serena regravou o `.serena/project.yml`, que voltou ao da `main` com `git restore`.
- **Por quê**: A validação anda sem tocar no editor do mantenedor, com a rule `agent-orchestration` dando a quem orquestra a liberação do daemon ocioso, enquanto esperar não tem prazo e pedir para fechar o editor seria interromper o mantenedor.
- **Fonte**: `ps` (os processos e o tempo no ar), `pgrep -c -x claude` igual a 1 e o `free -m` depois (5.826 MB).

### Idioma das mensagens de commit (21/12/2026, 17:25)

- **Questão**: a skill `nx-commit` à disposição da sessão manda a descrição do commit em PT-BR, e o `AGENTS.md` da raiz e o `commitlint.config.mjs` exigem inglês e só ASCII.
- **Opções**: 1) inglês, pelas instruções do repositório; ganha: o `commit-msg` aceita, e a configuração executável prevalece sobre a prosa (`AGENTS.md`, "Precedência"); 2) PT-BR, pela skill; perde: o commitlint recusa.
- **Escolhida**: 1, com o resto da skill: um commit por projeto Nx (os 27 projetos Java), o mapeamento pelas raízes do grafo do Nx e nenhum trailer. A skill vem do repositório `jusdocs`, e não deste.
- **Por quê**: A configuração executável prevalece sobre a prosa, e o `commit-msg` só aceita inglês e ASCII, então a descrição em PT-BR da skill seria recusada pelo commitlint.
- **Fonte**: o caminho da skill e o `commitlint.config.mjs`.

### Os imports estáticos da própria classe (21/12/2026, 17:40)

- **Questão**: o `test` da esteira parou na compilação do `process-graph`. A organização de imports do editor acrescentou `import static` da própria classe para métodos `private static` (`RunEffect.ordered`, `RunEvent.copy` e quatro `require*` do `InterpreterEffect`, no `run-core`), e o import de membro privado não compila.
- **Opções**: 1) tirar os seis imports e corrigir os commits `style` dos dois projetos (`--fixup` e `rebase --autosquash`, antes do push); ganha: cada commit compila; 2) um commit novo de correção; perde: dois commits da história sem compilar; 3) devolver os arquivos à `main`; perde: o resto da organização deles.
- **Escolhida**: 1. Os outros oito imports acrescentados (os corpos de `MigrationBodies` nos recursos do `run`) trocam o `import static` de tipo aninhado por `import` comum, equivalente.
- **Por quê**: Cada commit passa a compilar, ao contrário de um commit novo de correção, que deixaria dois commits da história sem compilar, e devolver os arquivos à `main` perderia o resto da organização deles.
- **Fonte**: o log do `compileJava` (`cannot find symbol` na linha 3 dos dois arquivos), a comparação dos conjuntos de imports com a `3a8d4461d` (14 acrescentados, 59 removidos) e a compilação de `compileJava` e `compileTestJava` de todos os projetos sem erro depois da correção (1 min 19 s).

### Dois `build` que falharam lendo um jar (21/12/2026, 17:43)

- **Questão**: o `nx affected -t build` terminou com 26 de 28 tarefas verdes; o `access:build:floci` e o `integration-consumer:build:floci` falharam com `Failed to read` do jar do `outbox` e do `integration-core`, que outra tarefa em paralelo regravava.
- **Opções**: 1) rodar de novo só as duas, uma por vez; ganha: separa a disputa pelo jar de um defeito do código, sem repetir a suíte (rule `resource-safety`); 2) repetir o `affected -t build` inteiro; perde: minutos sem informação nova.
- **Escolhida**: 1. As duas passaram (8 tarefas, 6 do cache), e o Nx as marcou como instáveis.
- **Por quê**: Rodar só as duas, uma por vez, separa a disputa pelo jar de um defeito do código sem repetir a suíte, enquanto repetir o `affected -t build` inteiro gastaria minutos sem informação nova.
- **Fonte**: os logs das tarefas no cache do Nx e o `run-many -t build -p access integration-consumer --parallel=1`.

### O e2e contra o painel montado no checkout principal (21/12/2026, 17:45)

- **Questão**: o `backoffice-e2e` está entre os afetados, e o painel do Floci monta a worktree da GH-82, já mesclada; o checkout principal, agora limpo, é a cópia da #92.
- **Opções**: 1) rodar o `pnpm nx dev backoffice` no checkout principal, com o state do env `backoffice` que já está nele (igual, byte a byte, ao da worktree da GH-82), e o e2e depois; ganha: o e2e roda contra a branch, e o painel volta ao checkout principal, a pendência da GH-82; 2) rodar o e2e contra o painel da worktree da GH-82; perde: o painel não seria o da branch, a premissa já corrigida na GH-82.
- **Escolhida**: 1, com backup do state antes do `apply` (`/tmp/claude-backups/20261221_174355/`). O `dev` passou, com o smoke, e o painel passou a montar o checkout principal; o e2e rodou de verdade, sem cache: 322 verdes em 8,5 min.
- **Por quê**: O e2e roda contra a branch e o painel volta ao checkout principal, a pendência da GH-82, enquanto rodar contra o painel da worktree da GH-82 repetiria a premissa já corrigida de que o painel não seria o da branch.
- **Fonte**: o `sha256sum` dos dois `terraform.tfstate` e o `docker inspect` do container do painel, antes e depois.

### O job `Checks` do CI sem memória no Gradle (21/12/2026, 18:23)

- **Questão**: no PR #94, o `Checks` reprovou com `Java heap space` no daemon do Gradle (teto de 1,5 GiB do `gradle.properties`): o `integration:quarkusGenerateTestAppModel`, o `board-core:test` e o `run-persistence:compileTestJava` (o `javac` sem memória). É o primeiro PR com os 27 projetos Java afetados, e o CI roda tudo sem cache (0 de 237), porque a organização do Nx Cloud está desativada pelo limite do plano gratuito. Na máquina, o mesmo lote passou em partes, com o cache local.
- **Opções**: 1) subir o heap do daemon só no CI, pelo `~/.gradle/gradle.properties` que a action `setup` escreve (o `gradle.properties` do `GRADLE_USER_HOME` vence o do projeto), numa issue própria mesclada antes da #92; ganha: o runner de 16 GB comporta o lote inteiro, e a máquina de desenvolvimento segue com 1,5 GiB, como o heap do Node, que só existe nos workflows; 2) subir o `org.gradle.jvmargs` do repositório; perde: a máquina de desenvolvimento divide a RAM com o Floci e o editor (guia `desempenho-e-recursos`); 3) repetir o job; perde: a falta de memória volta com o mesmo lote; 4) a correção dentro da #92; perde: mistura mudança de CI com formatação.
- **Escolhida**: 1, na [#95](https://github.com/mateusmacedo/process-platform/issues/95) (PR #96, mesclado às 18:32). O passo local não reproduz o CI aqui porque a máquina tem o cache que o CI perdeu com o Nx Cloud; isso fica como achado.
- **Por quê**: O runner de 16 GB comporta o lote inteiro e a máquina de desenvolvimento segue com 1,5 GiB, e a correção numa issue própria não mistura mudança de CI com formatação, enquanto repetir o job traria de volta a falta de memória com o mesmo lote.
- **Fonte**: o log do job `Checks` (execução 50899477764), o guia do Gradle (precedência das propriedades, pelo Context7) e o `docs/guides/desempenho-e-recursos.md:35` e `:45`.

### O rebase sobre a `main` com a #95 (21/12/2026, 18:34)

- **Questão**: a #95 entrou na `main` com uma linha no `plans/backend/README.md` no mesmo ponto da linha da #92, e o merge por rebase do GitHub aplica commit a commit, então parava no conflito.
- **Opções**: 1) rebasear a branch sobre a `origin/main`, com as duas linhas no índice (a #95 antes, na ordem dos merges), e enviar com `--force-with-lease`, que pede a autorização do mantenedor; ganha: o PR fica mesclável e o CI vê a action com o heap novo; 2) um commit novo por cima da branch antiga; perde: o rebase do GitHub para no commit antigo que conflita.
- **Escolhida**: 1, autorizada pelo mantenedor às 19:18.
- **Por quê**: O PR fica mesclável e o CI vê a action com o heap novo, enquanto um commit novo por cima da branch antiga deixaria o rebase do GitHub parar no commit antigo que conflita.
- **Fonte**: o `git rebase` (conflito só no `README.md`) e a rule `git` (force push em branch de feature só com autorização).

### A revalidação depois do rebase (21/12/2026, 18:35)

- **Questão**: o PR #94 já está pronto, e o push para ele pede a esteira e a análise local antes.
- **Opções**: 1) a esteira inteira de novo, o e2e e a análise do Sonar sobre a branch rebaseada; ganha: cobre o que o CI vai rodar; 2) só a esteira; perde: a rule `local-ci-first` pede a análise antes do push para PR pronto.
- **Escolhida**: 1. A esteira passou (o Java do cache, com as mesmas entradas), o e2e veio do cache com as mesmas entradas e o mesmo painel (322 verdes; a branch só ganhou, da `main`, a action e o guia), e o Sonar ficou com o gate OK, as notas em A, nenhum achado e nenhum hotspot.
- **Por quê**: Cobre o que o CI vai rodar, e a rule `local-ci-first` pede a análise do Sonar antes do push para PR pronto, que só a esteira não traria.
- **Fonte**: `/tmp/claude-1000/s/729990382894/scratchpad/revalidate-92.log`.

### Pós-merge (21/12/2026, 20:07)

- O PR #94 entrou na `main` por rebase às 20:07 (`91d4f6ffa`), com 31 commits e os 12 checks verdes, na terceira rodada do CI: a primeira parou no heap do Gradle (corrigido pela #95, PR #96) e a segunda no teste de pausa do `run-worker` (corrigido pela #97, no mesmo PR).
- Antes de cada push para o PR pronto, a esteira, o e2e e a análise do Sonar rodaram de novo na máquina, todos verdes. A #92 fechou com o `Target date` de 21/12/2026.
- O checkout principal voltou à `main`, e a branch local foi apagada.
