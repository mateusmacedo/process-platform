# Retorno: conferência numa lib só e marca de "não conferido" no incidente (passo D2b), #352

## Estado

Código dos três itens escrito. **Nada de Java foi compilado, formatado ou testado**: importações, pacotes e assinaturas foram conferidos só por leitura e busca de texto. Nenhuma rodada de Go (nada de Go mudou).

## Atenção do orquestrador

1. **Um teste não compila e não é meu**: `packages/task-persistence/src/test/java/dev/processplatform/task/persistence/DynamoFieldCheckReceiptsTest.java`. Trocar `import dev.processplatform.task.core.domain.model.FieldVerdict;` por `import dev.processplatform.process.graph.domain.model.FieldVerdict;` (qa). O pedido só liberava os testes de `task` e `run`.
2. **Fora da lista exclusiva**: troquei essa mesma importação em `packages/task-persistence/src/main/.../DynamoFieldCheckReceipts.java`, sem o que o `task` não compila.
3. **Muda também a decisão da tarefa**: a célula sem conferência passa a aparecer no dado da etapa, o que antes se perdia. O `UncheckedFieldsWorkflowTest` não foi rodado.
4. **Teste removido**: o `GreeterTest` do gerador, em diretório de teste.

## Continua duplicado entre `task` e `run`

`FieldChecks` (porta, prazo de 8 s e erro de domínio), `FieldVerdicts` (o que faz com o recusado; o `run` tem exceção), `PendingCheck` (campos diferentes) e o `HttpFieldChecker` fino (porta e erro de cada serviço). O `FieldChecker` de cada núcleo é a porta dele.

## Arquivos

`packages/process-graph` (`domain/model`), novos: `FieldVerdict`, `PendingQuestion`, `DistinctChecks`.

`packages/field-check-client`: `build.gradle`, `README.md`, `META-INF/beans.xml` e, em `dev.processplatform.field.check.client`, `ActivityWorkerClient`, `FieldCheckCalls`, `FieldCheckLimited`. O `Greeter` e o `GreeterTest` do gerador foram para a lixeira (cópia em `/tmp/claude-backups/`); a lib fica sem teste.

`apps/backend/task`: `build.gradle`; `core`: `PendingCheck`, `FieldChecks`, importações em `DecideTask`, `CheckTaskField`, `HumanTask`, `FieldVerdicts`, `FieldChecker`; `adapters/out/rest/HttpFieldChecker`. Removidos: `FieldVerdict` e `ActivityWorkerClient`.

`apps/backend/run`: `build.gradle`; `core`: `PendingCheck`, `FieldChecks`, `Resolution`, importações em `ResolutionChecks`, `FieldVerdicts`, `FieldChecker`; `adapters/out/rest/HttpFieldChecker`; `worker`: `IncidentResolutionRequestedRoute`, `TemporalExecutionEngine`, `ResolutionInput`, `RunActivityCalls`, `InterpreterWorkflow`, `UncheckedMarks`. Removidos: `FieldVerdict` e `ActivityWorkerClient`.

`packages/run-persistence`: nada mudou (o fato já grava `notChecked` e `override`).

Testes do `task`, só importações (mudança de pacote): `FieldCheckUseCasesTest`, `GroupDecisionUseCasesTest`, `FieldVerdictsTest`, `FakeFieldChecker`, `TaskFieldChecksResourceTest`, `TaskGroupResourceTest`, `HttpFieldCheckerTest`. Parte deles já tinha alteração do qa sem commit, que ficou como estava. Nenhum teste do `run` mudou.

`packages/task-persistence`: uma importação em `DynamoFieldCheckReceipts`.

## Assinaturas novas

- `process.graph.domain.model`: `enum FieldVerdict`; `interface PendingQuestion { String address(); FieldCheck check(); String value(); }`; `DistinctChecks<Q>`: `MAX_VALUES`, `of(List<Q>)`, `size()`, `tooMany()`, `sent()`, `unanswered()`, `byAddress(List<FieldVerdict>)`.
- `field.check.client`: `new FieldCheckCalls(ActivityWorkerClient, org.jboss.logging.Logger, String subjectKey)`; `FieldCheckCalls.Caller(workspaceId, subjectId, personId)`; `Uni<FieldVerdict> one(Caller, String fieldId, PendingQuestion, String purpose)`; `Uni<List<FieldVerdict>> batch(Caller, List<? extends PendingQuestion>, int cells)`; `FieldCheckLimited extends RuntimeException`.
- `run`: `Resolution(incident, activation, request, List<String> uncheckedFields)` (a de 3 segue); `ResolutionInput(..., note, List<String> uncheckedFields)` (a de 9 segue); `RunActivityCalls.keepUnchecked(ResolutionInput, RunOpenStep, RunState)`; `UncheckedMarks.confirmed(ResolutionInput, RunOpenStep, RunState)`.
- `task`: `PendingCheck implements PendingQuestion` (`address()` é o `fieldId`).

## Caminho da marca

Fato `IncidentResolutionRequested` (`notChecked`, `override.fields`) → corpo da mensagem (`EventBodies`, sem mudança) → `IncidentResolutionRequestedRoute` (união sem repetição; a justificativa não segue) → `Resolution` → `ResolutionInput` → `InterpreterWorkflow.resolveTask`, só no `confirm` que conclui a etapa → `UncheckedMarks` → `StepStatesView`.

Replay, por leitura: nenhum comando, atividade ou efeito novo; o campo ausente vira lista vazia; vazio não é serializado (`NON_EMPTY`). Muda só o conteúdo dos argumentos da projeção.

## Observabilidade

Sem sinal novo. `field_check`, `field_check_batch` e `field_check_failed` mantêm nomes, campos e a categoria de log (o logger do `HttpFieldChecker` de cada serviço vai para a lib). A marca aparece no dado da etapa (`uncheckedFields`); a exceção já tinha log e medida.

## Decisões

| Questão                                   | Opções                                             | Escolhida e porquê                                                                                                                                                               |
| ----------------------------------------- | -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ResolutionInput` com o construtor antigo | manter o de 9; mudar os testes                     | manter: o `DecisionInput` já é entrada do Temporal com construtor secundário (`DecisionInput.java:25`), e os testes seguem como estão                                            |
| Pergunta pendente comum                   | record único; interface                            | interface: o `task` guarda `label` e `cell`, o record único os perderia ou levaria ao `run`, e os construtores que os testes usam continuam                                      |
| Onde fica o `Uni`                         | `process-graph` com Mutiny; serviço                | serviço: a junção é Java puro e o `process-graph` não declara Mutiny; prazo, erro e recusa ficam no serviço, como o pedido diz                                                   |
| Logger da lib                             | categoria da lib; a do chamador                    | a do chamador: o log não muda, e o `HttpFieldCheckerTest` prende o handler nela                                                                                                  |
| Limite (`429`)                            | a lib recebe o erro do serviço; sinal próprio      | `FieldCheckLimited`, traduzido no adaptador                                                                                                                                      |
| Rota e linha da conferência unitária      | ficar no `task`; ir à lib                          | lib: o pedido fala das rotas de conferência, e a tradução é a mesma                                                                                                              |
| Célula na marca (`UncheckedMarks.keysOf`) | manter o filtro por id do topo; aceitar o endereço | aceitar: o filtro descartava `grupo/linha/subcampo`. Vale também para a decisão da tarefa, onde a célula sumia; o painel já lê esse formato (`process-data.ts`, `uncheckedMark`) |
| Chave da célula                           | id do grupo; chave do grupo                        | chave do grupo, como o campo do topo; o painel aceita as duas                                                                                                                    |

Contrato HTTP e códigos de erro não mudaram.

A chave da etapa é a mesma nos dois caminhos: a decisão cria o acontecimento com `decision.step()` (`Decisions.java:37-41`), e o incidente, com `step.step()` (`Incidents.java:467-469`).

## Para o qa (casos a provar)

- `DistinctChecks`: valor repetido perguntado uma vez, 50 passa e 51 é `tooMany`, veredito em todos os endereços, lote sem resposta.
- `FieldCheckCalls`: recusado, indisponível, desconhecido, tamanho errado, `429`, cancelamento, linhas sem valor. A lib ficou sem teste, e a cobertura dela precisa deles.
- Rota: `notChecked` e `override.fields` unidos sem repetir; mensagem sem os dois.
- `ResolutionInput`: ida e volta pelo conversor do Temporal (record com dois construtores), com e sem o campo; histórico antigo.
- Workflow: `confirm` marca campo do topo e célula; no "para cada" e no Laço, une as voltas; `skip`, `retry` e erro sem captura não marcam.
- Decisão da tarefa com célula sem conferência: agora aparece no dado.
- Partida do `task` e do `run` com o cliente REST vindo da lib (índice pelo `beans.xml`).

## Fora do meu escopo

- Docs: ADR 0054 (e o 0034, se listar as libs) citando a lib `field-check-client`; dono: arquiteto. Nenhum README ou doc fora da lib cita `ActivityWorkerClient` nem `HttpFieldChecker` (busca em `docs/` e nos READMEs).

## O que rodar

```bash
./gradlew resolveAndLockAll --write-locks
./gradlew -Pruntime=container :task:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :run:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 classes testClasses
./gradlew spotlessApply
./gradlew :task:quarkusBuild :run:quarkusBuild
./gradlew :process-graph:test :task-persistence:test :field-check-client:test :task-core:test :task:test :run-core:test :run:test :run-worker:test
```
