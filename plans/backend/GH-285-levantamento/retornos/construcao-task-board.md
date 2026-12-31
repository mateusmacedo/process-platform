# Construção: serviços task e board (#323, #324, #327 a, b, d)

Situação: `task` e `board` escritos. Nenhum teste Java foi compilado nem rodado, o Spotless não rodou e os OpenAPI foram editados à mão.

## task e task-persistence

### Arquivos

- `apps/backend/task/core`: `TaskError`, `HumanTask.requireRevision`, `ChangeTaskPriority`, `AssignTask`, `ReleaseTask` (`Command` ganhou `Revision read`), `TaskWrites`, `ListChanges`, porta nova `HiddenChanges`, e os testes desses casos de uso.
- `apps/backend/task/src`: `IfMatch` (novo), `ErrorMapper`, `TaskReplies`, `TaskResponse` (`revision`), `TaskPriorityResource`, `TaskAssignmentsResource`, `TaskClaimsResource`, `TasksResource`, `config/UseCases`, testes (`TaskRevisionResourceTest` e `ChangesVisibilityResourceTest` novos), `openapi/openapi.yaml`.
- `packages/task-persistence`: `LoggedHiddenChanges` e o teste dele.

### Reprodução (tmp/repro/task.patch)

- #323: as rotas de prioridade, devolução e reatribuição ignoravam o `If-Match` e respondiam 200 à revisão velha ou ausente (`TaskRevisionResourceTest`, esperado 412/428).
- #324: `ListChanges` só exigia `tasks:read` e devolvia a página inteira (`ChangesVisibilityResourceTest`).

### Decisões

| Questão                                  | Opções                                                                             | Escolhida e porquê                                                                                                                    |
| ---------------------------------------- | ---------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| Onde conferir a revisão                  | antes do laço de retentativa; dentro de cada tentativa                             | dentro: a retentativa relê a tarefa e confere sempre a revisão que a pessoa leu; também recusa o pedido sem mudança com revisão velha |
| Ordem do `If-Match`                      | no recurso, antes; dentro do comando                                               | dentro, depois de permissão e recibo (ADR 0032); fica fora do resumo da chave                                                         |
| Quem tem `tasks:assign` em `ListChanges` | filtrar pelas tarefas existentes; devolver a página inteira                        | inteira, sem ler tarefas: quem distribui vê todas. "Tarefa inexistente não vaza" vale para quem só lê                                 |
| Nome da medida `HiddenChanges`           | método no `MetricLines` (`packages/outbox`, fora da lista); constante no adaptador | constante em `LoggedHiddenChanges`; mover para o `MetricLines` fica com quem orquestra, se o padrão exigir                            |

### Comportamento que muda

- Duplicata simultânea com a mesma chave: a perdedora pode receber 412 (antes, 200 sem mudança); a repetição seguinte recebe a resposta guardada.
- Conflito em log e medida: a `rest-errors` já conta toda recusa em `RequestRefusals` e põe o `code` no MDC.

### O que não se reproduz no `run` e no `board` (#324)

O `ListChanges` dos dois não filtra por registro porque não existe visibilidade por registro: `ViewCard`, `ViewBoard` e `ViewRun` só exigem a permissão do espaço (`boards:read`, `executions:read`), como em `retornos/posse.md` §6. Sem mudança de código.

## board e board-persistence

### Arquivos

- `board/core`: `RemoveComment` (`Command` ganhou `Revision expected`), `RemoveColumn`, `SetCardParent`, `AddCardBlocker`, `CardGraph`, `CardPolicy`, `FinishDelegatedCard`, `MoveCard`, `SwapCardRun`; modelo `Card` (`executing()`), `StepDelegation` (`ended`), `CardDelegating`, `ColumnGuard`, `BoardBindings`, `BindingTerms` (`referencedColumns()`); portas `Cards` (`block`, `reparent` com o caminho), `Columns` (`delete` com a geração), `Bindings` (`generation`); fakes e testes.
- `board/src`: `CardCommentsResource`, `CommentResponse` (`revision`), `CardResponse`, testes (inclusive `FlociCardExtrasTest` e o caso novo do `FlociConcurrencyTest`), `openapi/openapi.yaml`, `README.md`.
- `board-persistence`: `DynamoCards`, `CardLinkWrites`, `DynamoBindings`, `DynamoColumns`, `BoardTable`, `CardItem` (`delegationEnded`), `BindingGenerationItem` (novo) e testes.
- `docs/adr/0037-modelo-de-dominio-do-board.md`: um parágrafo sobre as quatro garantias.

### Critérios e provas (reprodução em tmp/repro/board.patch)

| Item             | Causa na main                                                                                                      | Teste que prova                                                                                                                                                                             |
| ---------------- | ------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #323 comentário  | a rota não lia `If-Match`                                                                                          | `CardCommentsResourceTest.refusesTheRemovalOfACommentReadInAnotherRevision` e `...WithoutTheRevisionThatWasRead`                                                                            |
| #327 a, bloqueio | `AddCardBlocker` gravava só o próprio cartão sobre a revisão                                                       | `CardBlockerCommandsTest.refusesTheSecondOfTwoCrossedBlockers...`                                                                                                                           |
| #327 a, pai      | `SetCardParent` não conferia os ancestrais lidos                                                                   | `CardParentCommandsTest.refusesTheSecondOfTwoNestings...`                                                                                                                                   |
| #327 b           | `DynamoBindings.written` sem condição sobre a coluna citada, e `DynamoColumns.delete` sem condição sobre o vínculo | `DynamoBindingsTest.writesTheBindingOnlyWhileTheColumnItCitesExists`; `DynamoColumnsTest.refusesTheRemovalWhenABindingWasActivatedAfterTheRead` (só depois da correção: a assinatura mudou) |
| #327 d           | `endWithRun` apagava o elo, e a decisão atrasada era ignorada (`FinishDelegatedCard`, `holds`)                     | `FinishDelegatedCardTest.movesTheChildToDoneWhenTheRunClosedBeforeTheDecisionArrived`                                                                                                       |

### Decisões

| Questão                              | Opções                                                                                                             | Escolhida e porquê                                                                                                                                                   |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Comentário: condição do `DELETE`     | condicionar a revisão; manter `attribute_exists`                                                                   | manter: o comentário nunca é editado, a única disputa é a remoção, que segue 404; a revisão lida é conferida no caso de uso                                          |
| Condição do ciclo                    | atributo lido (`parentId`, `blockedBy`); revisão do cartão                                                         | revisão, o mesmo que o movimento já faz com os bloqueadores (`CardActions.unchanged`); o custo é uma nova tentativa quando o cartão do caminho muda por outro motivo |
| Caminho maior que a transação        | conferir em parte; recusar                                                                                         | recusar com 409 acima de 80 cartões (`CardGraph.PATH_MAX`)                                                                                                           |
| Vínculo x remoção de coluna          | só conferir a coluna na ativação; subir a revisão da coluna; conferir os vínculos lidos; item de geração no quadro | coluna conferida na ativação e geração na remoção: cobre as duas ordens e o vínculo de chave nova, sem mudar a revisão que as pessoas leem                           |
| `run.closed` antes de `task.decided` | pular o `run.closed` concluído; campo novo no `Card`; marcar o elo como encerrado                                  | marcar o elo (`StepDelegation.ended`): telas e regras usam `executing()`, e só a decisão atrasada o enxerga                                                          |

### Comportamento que muda

- `DELETE` do comentário sem `If-Match` passa a 400, no formato do `board`. O painel precisa mandar o cabeçalho.
- Remover coluna com ativação feita no meio responde 412, mesmo que o vínculo novo não a cite.
- O elo encerrado fica no item do cartão até a decisão, o arquivamento ou para sempre, sem efeito na tela. Cartões que já perderam o elo antes desta mudança não se recuperam.
- Observabilidade: as recusas saem em `RequestRefusals` e as disputas em `WriteDisputes`, sem medida nova; a conclusão atrasada usa a linha de log que o consumidor já escreve.

## Fora da minha lista (para quem orquestra)

- Painel: enviar `If-Match` ao remover comentário e ao mudar prioridade, devolver e reatribuir tarefa (`board-api`, `task-api`, `comments-section`), com os simuladores do e2e e o `revision` novo nas respostas.
- BFF e roteiros `scripts/` (smoke): conferir o repasse do `If-Match` e do `ETag` nessas rotas.
- A checagem da esteira "toda rota que altera exige revisão ou `x-revision-exempt`": as demais rotas que alteram registro no `task` e no `board` (POST de claims, decisões, movimentos e afins) não foram tocadas.

## Não rodado

Nada de Java foi compilado nem testado, o Spotless não rodou (há linhas longas nos testes), o Biome não formatou o README e os OpenAPI foram editados à mão. Nenhum `go test` ou Vitest se aplica.
