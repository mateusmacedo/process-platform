# process-graph

Lib Java compartilhada com o grafo do processo e o interpretador, no pacote `dev.processplatform.process.graph`. Ela tem o grafo (`Graph`, `Node`, `Edge`, `Lane`, `Branch`), os 20 tipos de nó e o catálogo deles (`NodeKind`, `NodeTypes`, `NodeField`, `Ports`), o plano da execução (`RunLevel`, montado pelo compilador `RunCompiler` a partir do grafo e das versões publicadas que os subprocessos chamam), o interpretador puro (`Interpreter`, com o estado `RunState`, que conta as passagens de cada Laço e guarda os itens de cada "para cada" em curso (`RunCollection`), os acontecimentos `RunEvent`, os efeitos `RunEffect` e as recusas `RunRefusal`), a projeção do estado para a tela (`RunOpenSteps` e `RunOpenStep`, as etapas abertas com o formulário de cada uma, `RunStepStates`, o estado de cada etapa no diagrama, e `RunProgress`, o andamento de cada Laço e de cada "para cada" em curso), os campos de um formulário que aparecem com as respostas dadas (`FormVisibility`, pela regra de cada campo, [ADR 0019](../../docs/adr/0019-dados-entre-etapas-e-expressoes-em-cel.md)), a porta `ExpressionEngine`, a linguagem das expressões que o domínio declara e um adaptador implementa (hoje, o [`process-cel`](../process-cel/README.md)), e o que a tarefa automatizada e o envio de mensagem executam a partir da semântica 3 ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)): a versão de atividade do catálogo (`ActivityType`, `ActivityRef`, `ActivityField`, `ActivityCategory`), a porta `ActivityTypes`, que o `process` e o `run-worker` implementam a partir de `packages/contracts`, os campos do resultado que vêm da saída da atividade (`ActivityBlocks`) e as regras que a publicação confere no bloco (`ActivityRules`, que devolve `ActivityProblem` e as conexões usadas, `ConnectionUse`, para quem tem as conexões conferir cada uma).

A lib existe para dois serviços usarem o mesmo interpretador: o `process` o usa na simulação, e o `run` no workflow, com atividades e sinais reais (o teste de equivalência entre os dois fica no `run-worker`) ([ADR 0039](../../docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md)). O que é só da modelagem fica no `process-core` (rascunho, revisões, publicação, simulação, validação do desenho e o erro `ProcessError`).

É Java puro e não tem dependência de produção: nenhum framework, nenhum SDK e nenhuma biblioteca de terceiros entram no classpath, e o compilador barra o import. O interpretador é uma função pura (sem I/O, sem relógio e sem número aleatório), para rodar igual na simulação e no workflow. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Pacotes

Os mesmos da rule `services-java` de `apps/backend`, sob `dev.processplatform.process.graph`:

- `domain/model`: o grafo, os tipos de nó, o plano e o interpretador, com as classes `Run*` que ele usa;
- `domain/port/out`: as portas `ExpressionEngine` e `ActivityTypes`.

## Atividades do catálogo (semântica 3)

A partir da semântica 3 (`Semantics.CURRENT`), a tarefa automatizada e o envio de mensagem executam uma atividade do catálogo no worker de atividades, em vez de abrir uma etapa para uma pessoa; a versão publicada antes guarda a semântica dela, e as etapas continuam concluídas por pessoa ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)). A lib não lê arquivo nem esquema: quem a usa traduz `packages/contracts/activities` para a porta `ActivityTypes` (`find(ActivityRef)`, `none()` e `of(...)`, que recusa versão repetida), e prazo, heartbeat e tentativa ficam fora dela, com o `run-worker`.

- **Catálogo de nós, versão 5**: os dois tipos ganham `activityType` (`<nome>.v<versão>`), `connectionId` e `inputMappings`, uma expressão por campo da entrada (`{ id, key, expression }`, o mesmo formato dos dados de entrada do subprocesso). `fields` continua opcional nos dois, porque as versões das semânticas 1 e 2 ainda abrem o formulário.
- **`ActivityBlocks.runsActivity(node, semantics)`**: a regra única de quem executa a atividade (semântica 3, tipo `automated-task` ou `send-message` e `activityType` preenchido). O desvio do workflow, os campos do resultado e as ações `reopen` e `skip` da etapa usam o mesmo predicado, para não divergirem.
- **`ActivityBlocks.activityResult(node, semantics, activities)`**: os campos do resultado do bloco que executa a atividade, uma propriedade da saída por campo; é também o que as etapas seguintes leem em `etapas.<bloco>.<propriedade>`. `OfferedStep.of(graph, semantics, activities)` e `RunLevel.of(..., activities)` (e `withChildRuns`) levam esse catálogo à validação das expressões e ao formulário da etapa; as assinaturas sem o catálogo delegam com `ActivityTypes.none()`.
- **`ActivityBlocks.inputOf(plan, state, ref, expressions)`**: calcula a entrada da atividade de uma etapa (`ActivityInput`: `values` pelo nome do campo, e `problems` com o campo e o motivo do que não se calcula). A expressão em branco não entra, e o endereço que não é de um bloco de atividade dá `ActivityInput.EMPTY`.
- **`ActivityRules.of(level, activities)`**: as regras que a validação e a publicação conferem no bloco (atividade escrita, no catálogo e, no envio de mensagem, de mensagem; conexão escrita; um campo obrigatório da entrada sem expressão; campo que a atividade não tem; campo repetido). Devolve `ActivityProblem`, com o código, o bloco, o campo da entrada em `itemId` e o campo do bloco em `field`; o serviço o traduz para o problema dele.
- **`ActivityRules.connectionUses(graph, activities)`**: as conexões que os blocos usam, também nos canvas internos, em `ConnectionUse`. Quem tem as conexões do workspace chama `use.check(tipoNoWorkspace)` para conferir a existência e o tipo, e a mesma lista dá o índice de uso gravado na publicação.

## Uso

No `build.gradle` do projeto que usa a lib:

```groovy
dependencies {
  implementation project(':process-graph')
  testImplementation testFixtures(project(':process-graph'))
}
```

Os test fixtures têm os montadores de grafo (`TestGraphs`, `RunGraphs`), o condutor de execução (`RunDriver`), o falso da linguagem de expressão (`ScriptedExpressions`) e as duas atividades iniciais do catálogo com os blocos que as executam (`TestActivities`), que os testes do `process-core` e do `run` reaproveitam.

## Comandos

```bash
pnpm nx test process-graph
pnpm nx spotlessCheck process-graph
./gradlew -Pcoverage :process-graph:test :process-graph:jacocoTestCoverageVerification
```
