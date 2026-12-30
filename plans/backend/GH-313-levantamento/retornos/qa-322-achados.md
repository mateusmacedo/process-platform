# qa: testes dos achados do pacote 1 (#322)

Nada foi compilado nem rodado (o pedido proíbe o Gradle). "Verde" e "vermelho" abaixo são a expectativa pela leitura do código.

## Seção 1: adaptações

- `board/consumer`: os 11 testes que passavam `null` como `ShutDownBoardWorkspace` usam `ShutDownStub.none()` (arquivo novo), um `ShutDownBoardWorkspace` de verdade sobre os substitutos em memória. O backend já pode exigir o argumento com `requireNonNull` em `InboxCommands`.
- `run/worker`: `WorkspaceDeletedRouteTest` manda `origin: access`; `FlociWorkspaceDeletionTest` passa `origin` e `aggregateVersion` no `InboxMessage`.
- `InboxCommandsWorkspaceDeletedTest.countsWhatWasShutDownBeforeTheDeliveryFailed` (verde): a linha `Workspace shutdown progressed` diz `disabled=2` quando a terceira gravação falha. Sabotagem: tirar o `incrementAndGet` de `ShutDownBoardWorkspace.disabledIn`, ou trocar o `onTermination` de `InboxCommands` por `onItem`.

## Seção 2

### A3, ligação de produção (verdes)

Arquivos novos `config/DeletedWorkspaceWiringTest.java` em `board/consumer` (6 testes), `integration/consumer` (1) e `run/worker` (4).

- Cada teste monta o caso de uso por `UseCases` e exige que o workspace excluído não gere efeito.
- Sabotagem: no método de `UseCases`, passar um `DeletedWorkspaces` que sempre responde "não excluído" (marca vazia e situação falsa); o teste daquele caso de uso fica vermelho.

### M1, relatório do núcleo até log e medida (verdes)

`board/consumer/.../adapters/in/stream/DeletedWorkspaceReportTest.java` (novo): quatro testes `the{Reconciler,Sweep}LogsAndMeasuresThe{DeletedWorkspace,UnansweredStatus}`, com o núcleo real e o handler.

- Sabotagem: devolver lista vazia em `Closures.found()` ou `unanswered()` do reconciliador; devolver `Optional.empty()` em `closed` ou `unansweredBy` de `RunScheduledAutomations`.

### M2, agenda (vermelhos), no mesmo arquivo

| Teste                                                               | Vermelho esperado                                              |
| ------------------------------------------------------------------- | -------------------------------------------------------------- |
| `theSweepAsksTheStatusOnceForEachWorkspaceOfEachRound`              | duas perguntas na primeira rodada, em vez de uma               |
| `theSweepWarnsAboutTheUnansweredStatusBeforeAskingTheNextWorkspace` | o aviso só sai no fim da rodada, e a segunda pergunta não o vê |

Sabotagem depois de verde: memoizar fora da rodada (o primeiro espera 2 na segunda rodada); voltar o aviso para o fim.

### M3, marca ilegível na admissão (vermelho), no mesmo arquivo

`theReconcilerCountsLogsAndMeasuresAMarkThatCannotBeRead`: hoje `occurrences.failed` é 0, sem linha nem medida. **Contrato escolhido por mim**: `failed` = 1, a linha `Workspace status unavailable effect=card workspaceId=w-1`, a medida `WorkspaceStatusUnavailable` e nenhum `drop` nem `create`. Sabotagem: voltar o `recoverWithItem(Optional.empty())` sem contar.

### M4, gravação condicionada à marca (vermelhos)

Quatro testes em cada um de `DynamoRunsTest`, `DynamoCardsTest` e `DynamoStartOccurrencesTest`: confere a marca; marcado antes da gravação recusa com `WORKSPACE_DELETED`; disputa repetida duas vezes grava (3 transações); disputa permanente desiste depois de 4 transações.

- Os dois `MockedDynamo` ganharam `answersTheMarkCheck`, `markCheckOf` e `sent`.
- Hoje os 12 falham: a transação não leva a conferência.
- Sabotagem: tirar a conferência; tirar o `retry`; não traduzir a posição da marca.
- Criação por início, filha, assinatura e migração passa só por `DynamoRuns.create` (único uso de `RunItem.of`), por isso um conjunto cobre os quatro.
- Testes existentes que contam ações ou posições da transação de criação podem precisar de ajuste depois da mudança.

### M5, evento depois do consumo da exclusão (vermelho)

`AcceptInboundMessageDeletedWorkspaceTest.refusesAsDeletedAfterTheShutdownDisabledTheIntegration`: hoje o código é `FORBIDDEN`, porque a integração desligada cai antes da conferência do workspace, e o recurso não loga nem mede. O log e a medida já saem quando o código é `WORKSPACE_DELETED`. Sabotagem: conferir a marca depois do filtro da integração ativa.

### B1, tetos do reconciliador (vermelhos)

O achado é do reconciliador de vagas do `board` (revisor, B1). Em `ReconcileCapacityWaitsTest`: `aDeletedWorkspaceDoesNotTakeTheColumnsOfOneRun` e `aDeletedWorkspaceDoesNotTakeTheExpiriesOfOneRun`. Hoje a espera ativa fica em `deferred`. Sabotagem: cortar antes de filtrar.

## Decisões

| Questão                      | Opções                                                   | Escolhida e porquê                                                                                        |
| ---------------------------- | -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------- |
| Substituto do `null`         | mock; caso de uso real sobre os substitutos              | real, como o pedido diz (`ShutDownStub`)                                                                  |
| Sinal do M3                  | `WorkspaceStatusUnavailable`; medida nova; só a contagem | a medida que já existe para "não foi possível saber a situação"; o desenho não diz qual usar para a marca |
| Alcance do M5                | teste HTTP; teste do núcleo                              | núcleo: o recurso já loga e mede pelo código, coberto pelos testes dele                                   |
| Conferência do M4 nos testes | posição fixa; achar o item pela chave                    | pela chave `WS#w-1#CLOSED`, para não prender a ordem das ações                                            |

## O que depende de outro papel

- backend: M2, M3, M4, M5 e B1. Se preferir outro sinal no M3, o teste muda junto.
- quem orquestra: compilar e rodar; `spotlessApply` (a ordem dos imports dos testes novos foi feita à mão).
- Nenhum teste pede assinatura nova.
