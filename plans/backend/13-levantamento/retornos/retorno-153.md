# Retorno: issue #153, suíte de conformidade BPMN no interpretador

Worktree: `.claude/worktrees/GH-153`, branch `test/GH-153-bpmn-conformance-suite`. Sem commit, push, PR ou issue.

## Resultado

- 64 casos para 60 dos 64 requisitos atendidos; 4 registrados sem caso, com o motivo. 60 de 761 requisitos do índice têm caso.
- Nada foi compilado nem executado. As APIs usadas foram conferidas lendo as declarações e os testes existentes.
- Conferido por script de texto: todos os ids dos casos existem no `requirements.tsv`; os 64 da lista estão cobertos ou registrados sem caso; não há título repetido; todo método de caso está registrado; chaves e parênteses equilibrados; nenhum import sem uso; linhas com até 80 colunas (fora as de import).

| Parte                       | Com caso | Total |
| --------------------------- | -------: | ----: |
| gateways                    |       20 |    76 |
| lacos-e-multi-instancia     |        7 |    40 |
| fluxos-de-sequencia         |        6 |    39 |
| subprocessos                |        5 |    60 |
| tarefas                     |        5 |    31 |
| eventos-de-fim              |        3 |    22 |
| dados                       |        3 |    73 |
| processo-raias-instancias   |        3 |    25 |
| eventos-intermediarios      |        3 |    17 |
| recursos-e-interacao-humana |        2 |    13 |
| eventos-de-borda            |        1 |    27 |
| chamada-e-globais           |        1 |    12 |
| artefatos-e-notacao         |        1 |     7 |

## Requisitos da lista sem caso

| Requisito                             | Motivo                                             | Citações da lista                                             |
| ------------------------------------- | -------------------------------------------------- | ------------------------------------------------------------- |
| 07:07-146 (ciclo de vida da tarefa)   | Fica no serviço `task`                             | `TaskState.java`, `HumanTask.java`                            |
| 07:07-163 (claim pelo candidato)      | Fica no serviço `task` e no painel                 | `HumanTask.java`, `task-table.tsx`, `TaskClaimsResource.java` |
| 07:07-229 (compensação após concluir) | Quem registra o que desfazer é o workflow do `run` | `InterpreterWorkflow.java`                                    |
| 08:08-188 (aborto presumido)          | Tratado só pelo workflow do `run`                  | `InterpreterWorkflow.java`                                    |

## Arquivos

Alterado:

- `packages/process-graph/README.md` (seção "Conformidade BPMN 2.0")

Novos, em `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/`:

- Estrutura: `ConformanceCase.java`, `ConformanceCases.java`, `ConformanceSuiteTest.java`, `ConformanceRegistryTest.java`, `SpecRequirement.java`, `CoverageReport.java`, `ConformanceFixtures.java`
- Casos: `FlowCases.java` (6), `ExclusiveGatewayCases.java` (10), `InclusiveGatewayCases.java` (6), `ParallelGatewayCases.java` (7), `TaskCases.java` (5), `DataCases.java` (3), `HumanTaskCases.java` (2), `SubprocessCases.java` (5), `MultiInstanceCases.java` (7), `EventCases.java` (7), `ProcessCases.java` (6)

`packages/process-graph/src/test/resources/conformance/requirements.tsv` já existia, sem rastreio pelo git, e não foi alterado. Ele precisa entrar no mesmo commit: a suíte o lê do classpath.

## Decisões

1. **Onde ficam as classes.** Opções: (a) pacote novo `conformance`, só com a API pública; (b) dentro de `domain.model`, para enxergar o que é package-private. Escolhida: (a). Por quê: a tarefa pede o pacote novo, e tudo o que os casos usam é público. Fonte: declarações do modelo e dos test fixtures.
2. **Divisão dos casos.** Opções: (a) um arquivo com os 64; (b) um grupo por assunto e um registro único. Escolhida: (b). Por quê: um conceito por arquivo. Fonte: `.agents/rules/file-organization.md`.
3. **Nome do tipo do índice.** Opções: `Requirement`; `SpecRequirement`. Escolhida: `SpecRequirement`. Por quê: o modelo já tem uma classe `Requirement`.
4. **Leitura do índice.** Opções: biblioteca de CSV; `split` por tabulação com a biblioteca padrão. Escolhida: a biblioteca padrão. Por quê: sem dependência nova, e as seis colunas não têm tabulação interna. Fonte: a tarefa e a conferência do arquivo.
5. **Momento do relatório.** Opções: (a) `@AfterAll` da suíte; (b) tarefa ou saída declarada no `build.gradle`. Escolhida: (a). Por quê: o `build.gradle` está fora da lista. Consequências: o relatório conta os casos registrados, passem ou não; como não é saída declarada de `test`, um resultado vindo do cache não o recria.
6. **Onde registrar o que fica sem caso.** Opções: (a) só neste retorno ou no README; (b) `ConformanceCases.withoutCase()`, com teste de integridade e seção no relatório. Escolhida: (b). Por quê: não se confunde com requisito esquecido.
7. **Comentários.** Opções: (a) Javadoc descritivo, como o restante do `process-graph` usa; (b) só `WHY:` e `NOTE:` acima de declarações. Escolhida: (b). Por quê: a tarefa e o `AGENTS.md` da raiz. Ficou uma contradição entre a regra e a prática do código existente (por exemplo, `InterpreterForEachTest.overItems`), que o mantenedor pode querer decidir.
8. **Mais de um caso por requisito.** Opções: um caso com todas as afirmações; um por comportamento. Escolhida: um por comportamento. Vale para 12:12-042 (WCP-4, 5 e 8), 12:12-074 (WCP-2 e 3) e 04:04-160 (caminho e papel). Fonte: a tarefa.
9. **04:04-160 (raias).** A lista cita só o painel (`lanes-editor.tsx`, `document.ts`). Opções: sem caso; caso pelo equivalente em Java (`RunCompiler.roleOf`, o nome da raia vira o papel). Escolhida: com caso, porque o comportamento está no plano do interpretador.
10. **Citação que atravessa serviços.** Opções: sem caso; caso só da parte do interpretador. Escolhida: a parte do interpretador. Vale para 07:07-239 (leva o responsável; não exercita a distribuição), 07:07-091, 231 e 234 (espera a atividade, monta a entrada e conclui com o resultado; não envia nem invoca), 04:04-121 (espera a execução filha; não a inicia), 10:10-195 e 320 (consome o acontecimento; não entrega o sinal).
11. **07:07-205 (sem restrição de tempo).** Opções: sem caso; provar por determinismo. Escolhida: determinismo, porque `Interpreter.apply` não recebe relógio. É uma prova fraca.
12. **07:07-146 e 163.** Opções: caso aproximado pelo `StepOpened`; sem caso. Escolhida: sem caso, porque o interpretador não registra quem assume nem os estados da tarefa.
13. **07:07-229 e 08:08-188.** Opções: caso sobre o texto de compensação do bloco; sem caso. Escolhida: sem caso, porque o comportamento citado é do workflow.
14. **Desenhos de teste.** Opções: todos num arquivo comum; comuns em `ConformanceFixtures` e os de um grupo só no próprio grupo. Escolhida: a segunda. Fonte: colocalização em `.agents/rules/file-organization.md`.
15. **12:12-073 (gateway paralelo sem exceção).** Opções: sem caso; recusa do disparo na junção em espera. Escolhida: a recusa, porque a junção é o único momento em que o gateway paralelo segura ficha. A recusa vem da regra geral de ficha em junção (`RunActions.raise`).

Outra prova fraca: em 10:10-025, o `MessageReceived` não tem campo de conteúdo, então o caso só mostra que a etapa fica sem dados.

## Não testado

- Compilação (`javac`) dos 18 arquivos.
- Execução dos 64 casos e dos 3 testes de integridade.
- Geração do `coverage.md`.
- Spotless: a formatação foi feita à mão e pode pedir `spotlessApply`.
- `pnpm format:check` sobre o README, e a análise do Sonar.

Sugestão de ordem para quem orquestra: `./gradlew --no-daemon :process-graph:spotlessApply`, depois `:process-graph:testClasses`, depois os testes do pacote `dev.processplatform.process.graph.conformance`.

## Para avaliar, fora da minha lista

- Declarar `build/reports/conformance` como saída da tarefa `test` no `build.gradle`, se o relatório precisar sobreviver ao cache.
