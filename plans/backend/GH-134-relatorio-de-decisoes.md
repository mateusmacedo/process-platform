# GH-134: relatório de decisões

Plano: [GH-134-cache-dos-testes-quarkus.md](./GH-134-cache-dos-testes-quarkus.md).

## O que o mantenedor decidiu

- Corrigir o cache do Nx faz parte do pacote para encurtar as validações (23/12/2026, 11:01; [relatório da #133](./GH-133-relatorio-de-decisoes.md)).

## O que foi escolhido pelo caminho recomendado

### Como tirar o caminho absoluto do hash (23/12/2026, 11:47)

- **Questão**: o modelo do Quarkus leva o caminho da pasta, e o hash dos testes depende dele.
- **Opções**: 1) as duas tarefas do modelo com `cache: false` e `outputs: []`: o arquivo nasce sempre na própria pasta; perde: uma chamada curta ao Gradle mesmo com tudo em cache; 2) só `outputs: []`, com cache: ganha: nenhuma chamada ao Gradle; perde: o cache daria a tarefa por feita sem gerar o arquivo, e `test`, `flociTest`, `testNative` e `quarkusIntTest` falhariam numa pasta nova, salvo com uma exceção em cada um; 3) reescrever o arquivo depois de gerado, sem o caminho: perde: mexe num formato interno do Quarkus.
- **Escolhida**: 1. **Por quê**: um arquivo com caminho local não é resultado que se compartilhe, e a regra fica num lugar só. **Fonte**: comparação do arquivo em cinco worktrees; `task-orchestrator.js` do Nx 24.1.1.

### Quanto validar na máquina (23/12/2026, 11:48)

- **Questão**: o critério da issue fala na segunda rodada de `nx affected -t test`, e o `nx.json` afeta todos os projetos.
- **Opções**: 1) duas rodadas da suíte Java inteira; perde: mais de 20 minutos de trava; 2) dois consumidores Quarkus com núcleos diferentes, em cinco rodadas, e a suíte inteira só na esteira do PR.
- **Escolhida**: 2. **Por quê**: a causa e a correção são iguais nos serviços, e a rule `local-ci-first` deixa a suíte com o GitHub. **Fonte**: rules `local-ci-first` e `agent-orchestration`.
