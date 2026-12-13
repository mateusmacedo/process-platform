# process-graph

Lib Java compartilhada com o grafo do processo e o interpretador, no pacote `dev.playground.process.graph`. Ela tem o grafo (`Graph`, `Node`, `Edge`, `Lane`, `Branch`), os 20 tipos de nó e o catálogo deles (`NodeKind`, `NodeTypes`, `NodeField`, `Ports`), o plano da execução (`RunLevel`, montado pelo compilador `RunCompiler` a partir do grafo e das versões publicadas que os subprocessos chamam), o interpretador puro (`Interpreter`, com o estado `RunState`, que conta as passagens de cada Laço e guarda os itens de cada "para cada" em curso (`RunCollection`), os acontecimentos `RunEvent`, os efeitos `RunEffect` e as recusas `RunRefusal`), a projeção do estado para a tela (`RunOpenSteps` e `RunOpenStep`, as etapas abertas com o formulário de cada uma, `RunStepStates`, o estado de cada etapa no diagrama, e `RunProgress`, o andamento de cada Laço e de cada "para cada" em curso) e a porta `ExpressionEngine`, a linguagem das expressões que o domínio declara e um adaptador implementa (hoje, o [`process-cel`](../process-cel/README.md)).

A lib existe para dois serviços usarem o mesmo interpretador: o `process` o usa na simulação, e o `run` no workflow, com atividades e sinais reais (o teste de equivalência entre os dois fica no `run-worker`) ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O que é só da modelagem fica no `process-core` (rascunho, revisões, publicação, simulação, validação do desenho e o erro `ProcessError`).

É Java puro e não tem dependência de produção: nenhum framework, nenhum SDK e nenhuma biblioteca de terceiros entram no classpath, e o compilador barra o import. O interpretador é uma função pura (sem I/O, sem relógio e sem número aleatório), para rodar igual na simulação e no workflow. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Pacotes

Os mesmos da rule `services-java` de `apps/backend`, sob `dev.playground.process.graph`:

- `domain/model`: o grafo, os tipos de nó, o plano e o interpretador, com as classes `Run*` que ele usa;
- `domain/port/out`: a porta `ExpressionEngine`.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-graph')
  testImplementation testFixtures(project(':process-graph'))
}
```

Os test fixtures têm os montadores de grafo (`TestGraphs`, `RunGraphs`), o condutor de execução (`RunDriver`) e o falso da linguagem de expressão (`ScriptedExpressions`), que os testes do `process-core` e do `run` reaproveitam.

## Comandos

```bash
pnpm nx test process-graph
pnpm nx spotlessCheck process-graph
./gradlew -Pcoverage :process-graph:test :process-graph:jacocoTestCoverageVerification
```
