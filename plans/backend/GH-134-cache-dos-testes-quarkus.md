# GH-134: cache dos testes dos serviços Quarkus

Issue [#134](https://github.com/mateusmacedo/process-platform/issues/134), milestone `Processo e ferramentas`. Decisões: [relatório da #134](./GH-134-relatorio-de-decisoes.md).

## Objetivo

O Nx reaproveita o resultado dos testes Java quando nada que eles leem mudou, na mesma worktree e entre worktrees, e continua a refazê-los quando o código, uma dependência ou a configuração muda.

## Causa

1. O `quarkus-app-model.dat` guarda o caminho absoluto da pasta do projeto. Comparado entre cinco worktrees, ele é igual byte a byte quando se troca esse caminho por um nome fixo.
2. O hash do `quarkusGenerateAppModel` não vê o caminho. O cache, comum às worktrees, devolve a uma o modelo gerado em outra; o Gradle o refaz, e o hash de quem lê essas saídas (`quarkusGenerateCode`, `compileJava`, `compileTestJava` e `test`) alterna sem mudança de código.
3. No lote do `@nx/gradle`, a tarefa que lê saídas e tem uma dependência fora do cache roda sem consultar o próprio cache (`applyBatchCachedResults`, em `task-orchestrator.js` do Nx 24.1.1). Um hash trocado no começo da cadeia refaz todos os testes do serviço.

Os `jar` não são a causa: o Gradle 9 os gera de forma reprodutível, e o da `process-cel` é igual em três worktrees.

## Passos

1. `nx.json`: as duas tarefas do modelo sem cache e sem saídas declaradas.
2. Guia de tarefas do Nx com a causa e a correção.
3. Rule `agent-orchestration`: `nx` que monta o grafo conta como Gradle.

## Validação

- `integration-consumer` e `task-consumer`: a segunda rodada e a rodada em outra worktree do mesmo commit não executam testes; uma classe nova no `task-core` refaz só o que depende dele; desfeita a mudança, tudo volta do cache.
- A esteira do PR.
