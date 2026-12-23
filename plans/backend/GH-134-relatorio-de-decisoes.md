# GH-134: relatório de decisões

Plano: [GH-134-cache-dos-testes-quarkus.md](./GH-134-cache-dos-testes-quarkus.md).

## O que o mantenedor decidiu

- Corrigir o cache do Nx faz parte do pacote para encurtar as validações (23/12/2026, 11:01; [relatório da #133](./GH-133-relatorio-de-decisoes.md)).

### Código primeiro, verificação uma vez no fim (23/12/2026, 13:38 e 13:45)

- "colocar todo o codigo na main e fazer as verificações apenas no final corrigindo de uma unica vez".
- "alinha com o friday atualização nas instruções do assistente sobre manter esse modo de trabalho de agora em diante".

## O que foi escolhido pelo caminho recomendado

### Como tirar o caminho absoluto do hash (23/12/2026, 11:47)

- **Questão**: o modelo do Quarkus leva o caminho da pasta, e o hash dos testes depende dele.
- **Opções**: 1) as duas tarefas do modelo com `cache: false` e `outputs: []`: o arquivo nasce sempre na própria pasta; perde: uma chamada curta ao Gradle mesmo com tudo em cache; 2) só `outputs: []`, com cache: ganha: nenhuma chamada ao Gradle; perde: o cache daria a tarefa por feita sem gerar o arquivo, e `test`, `flociTest`, `testNative` e `quarkusIntTest` falhariam numa pasta nova, salvo com uma exceção em cada um; 3) reescrever o arquivo depois de gerado, sem o caminho: perde: mexe num formato interno do Quarkus.
- **Escolhida**: 1. **Por quê**: um arquivo com caminho local não é resultado que se compartilhe, e a regra fica num lugar só. **Fonte**: comparação do arquivo em cinco worktrees; `task-orchestrator.js` do Nx 24.1.1.

### Quanto validar na máquina (23/12/2026, 11:48)

- **Questão**: o critério da issue fala na segunda rodada de `nx affected -t test`, e o `nx.json` afeta todos os projetos.
- **Opções**: 1) duas rodadas da suíte Java inteira; perde: mais de 20 minutos de trava; 2) dois consumidores Quarkus com núcleos diferentes, em cinco rodadas, e a suíte inteira só na esteira do PR.
- **Escolhida**: 2. **Por quê**: a causa e a correção são iguais nos serviços, e a rule `local-ci-first` deixa a suíte com o GitHub. **Fonte**: rules `local-ci-first` e `agent-orchestration`.

### Como o modo de trabalho novo entra nas instruções (23/12/2026, 13:48)

- **Questão**: as palavras do mantenedor não dizem se os checks da `main` continuam obrigatórios, nem quantos PRs sair. O texto foi combinado entre as duas frentes.
- **Opções**: 1) um PR por frente, com os checks verdes como única porta da `main`, e a conferência no Floci no fim: ganha: uma esteira e uma rodada de correções, sem código quebrado na `main`; perde: a entrada espera a esteira, de 14 a 18 minutos; 2) mesclar sem os checks e corrigir depois: ganha: entrada imediata; perde: exige mudar a proteção da `main` e o ADR 0015, que o mantenedor não citou, e uma `main` quebrada para as duas frentes.
- **Escolhida**: 1. É leitura nossa, e não palavra do mantenedor.
- **O que mudou**: `local-ci-first` (seção nova, e os testes saem da máquina), `agent-orchestration` (o agente não roda testes), `process-enforcement`, `frontend-delivery` (a conferência pela tela é a do fim), `github-tracking` (um PR com várias issues) e o `AGENTS.md` da raiz.
- **Escolha própria**: compilar também o código de teste antes do push, porque um teste que não compila gasta uma esteira inteira.
- **Ajustes da revisão pela outra frente (13:50)**: o que está pronto sai sem esperar o que ainda vai ser escrito; saiu o mínimo de 5 GB livres, combinado entre as frentes e em contradição com o `heavy-run`; e o teste leve continua permitido enquanto se escreve.

### Resultado das cinco rodadas (23/12/2026, das 16:48 às 17:05)

Alvo `test` de `integration-consumer` e `task-consumer`, 68 tarefas com as dependências, no commit `a02ddeb1d`:

| Rodada                       | Do cache | Tempo | Testes executados    |
| ---------------------------- | -------- | ----- | -------------------- |
| Primeira                     | 0        | 142 s | os dois              |
| Segunda, mesma worktree      | 64       | 53 s  | nenhum               |
| Mesmo commit, outra worktree | 64       | 156 s | nenhum               |
| Classe nova no `task-core`   | 48       | 95 s  | só o `task-consumer` |
| Classe retirada              | 64       | 55 s  | nenhum               |

- As 4 tarefas que sempre rodam são os `quarkusGenerateAppModel` e `quarkusGenerateTestAppModel` dos dois, fora do cache por decisão desta issue.
- O tempo que sobra nas rodadas sem teste é o do grafo do Gradle.
- **Limite**: medi dois serviços. A regra está no `nx.json` e vale para todo projeto Gradle, mas a suíte inteira não foi repetida em duas rodadas.
