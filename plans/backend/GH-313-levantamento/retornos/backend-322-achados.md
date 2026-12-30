# backend: achados do pacote 1 (#322)

Nada foi compilado nem testado: o Gradle e o Spotless são de quem orquestra. A conferência foi só por leitura. Não houve commit.

## Pendente de decisão: a cópia de cartões (M4)

`CardTreeWrites.copy` (`board-persistence`, usada só por `CopyCard`, pela rota `CardCopiesResource`) também cria cartões e **não** recebeu a condição da marca. A transação leva um item por cartão da árvore, mais numeração, colunas, pai, usos de tipo, vínculos, recibo e fatos, e não há teto para o tamanho da árvore no `CardTree` nem no `CopyCard` (busca por `MAX_`/`MOST_`): ela já pode passar de 100. Pela regra do pedido, parei nela. O M4 está feito na criação de execução e nas criações de cartão de `DynamoCards.create` e `DynamoStartOccurrences.create`, e **não** na cópia.

- A) Acrescentar a condição na cópia (+1 item): a árvore que hoje cabe em exatamente 100 passa a falhar.
- B) Deixar a cópia sem a condição (recomendada): é ação de uma pessoa pela API, não é efeito assíncrono, e o cenário do revisor é o dos efeitos.

## Atenção: 3 testes antigos vão falhar por contagem (qa)

A conferência da marca (M4) é um item a mais na transação de criação, sempre o último.

| Teste                                                                                                                                                             | Hoje espera | Passa a ser |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------- | ----------- |
| `packages/run-persistence` `DynamoRunsTest.givesEachEventAnIdFromTheRunTheRevisionAndThePosition` (`puts.size()`; o último elemento é `null`, porque não é `put`) | 8           | 9           |
| `packages/board-persistence` `DynamoCardsTest.createsTheCardTheBoardAndTheColumnInOneTransaction`                                                                 | 6           | 7           |
| `packages/board-persistence` `DynamoCardsTest.createsTheChildWithTheParentAndItsFactsVersions`                                                                    | 10          | 11          |

As posições já conferidas não mudam.

## Correções

| Achado | O que faz                                                                                                                                               | Onde                                                                                                                                                                                                            |
| ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| M2     | Situação perguntada uma vez por espaço em cada rodada; o aviso sai no momento da falha, por ouvinte registrado                                          | `board/core`: `WorkspaceRound` (novo), `RunScheduledAutomations`, `ReconcileCapacityWaits`, `ReconcileWaitingOccurrences`, `OccurrenceAdmission`; `board/consumer`: `ScheduleSweepHandler`, `ReconcilerHandler` |
| M3     | Marca ilegível na admissão vira falha, com log e medida de situação indisponível; a ocorrência fica na fila                                             | `MarkUnreadable` (novo), `OccurrenceAdmission`, `ReconcileWaitingOccurrences`, `AdmitWaitingOccurrences`                                                                                                        |
| M4     | Criação de execução e de cartão (comum e por ocorrência) condicionada à falta da marca, na mesma transação; disputa na marca repete até 3 vezes         | `run-persistence`: `CommandRecords.commitWhileOpen`, `DynamoRuns.create`, `DynamoWorkspaceClosures.key`; `board-persistence`: `DynamoCards.create`, `DynamoStartOccurrences.create`                             |
| M5     | Integração desligada ou credencial apagada num espaço com marca responde com o código de excluído (mesmo 403 e mesma mensagem), e o recurso loga e mede | `integration/core`: `AcceptInboundMessage`, `DeletedWorkspaces.marked`                                                                                                                                          |
| B1     | Esperas de espaço excluído saem antes do corte em 100 (vagas e prazos)                                                                                  | `ReconcileCapacityWaits.firstLive`                                                                                                                                                                              |
| B7     | `saveForShutdown` sem `default`; `InboxCommands` exige o `ShutDownBoardWorkspace`                                                                       | `Automations`, `InboxCommands`                                                                                                                                                                                  |
| B8     | Reentrega de migração já encerrada não conta de novo; a falha da varredura sai numa linha só                                                            | `run`: `MigrationConductor.abandonedByDeletion`, `MigrateRunRoute.advanced`, `RunSwappedRoute`; `board`: `RunScheduledAutomations`, `ScheduleSweepHandler`                                                      |
| M1     | Nada a fazer (testes verdes)                                                                                                                            |                                                                                                                                                                                                                 |

Filha, execução por assinatura e por migração passam pelo mesmo `DynamoRuns.create` (único `Outcome.CREATED` do `run-persistence`).

## Conta das transações (limite de 100 do DynamoDB)

| Gravação                                | Itens                                                                                                                                                                                                                         | Passa de 100? |
| --------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------- |
| `board` `DynamoCards.create`            | item, numeração e coluna (3) + pai (até 2) + vínculo de delegação (até 1) + recibo 1 + 2 por fato (outbox e atividade) + marca 1: cerca de 14                                                                                 | Não           |
| `board` `DynamoStartOccurrences.create` | item, numeração, coluna e saída da fila (até 4) + recibo 1 + 2 por fato + marca 1: cerca de 10                                                                                                                                | Não           |
| `run` `DynamoRuns.create`               | execução (1) + filha (até 1) + recibo 1 + 2 por fato (até 2 fatos: início e, se recusada, encerramento) + marca 1: no máximo 8. Sem incidentes nem assinaturas na criação (`ProcessRun.start`, `startChild`, `startMigrated`) | Não           |

`hold` e `refuse` da ocorrência não criam cartão e não mudaram.

## Decisões

| Questão                                            | Opções                                                                                             | Escolhida e porquê                                                                                                                                   | Fonte                                                |
| -------------------------------------------------- | -------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| Como o aviso sai antes do fim da rodada (M2)       | Sobrecarga de `execute` com ouvinte; método `warnUnansweredAt` registrado no construtor do handler | Registro: o `ScheduleSweepHandlerTest` faz mock de `execute(10)`, e uma sobrecarga o quebraria. Sem ouvinte, a falha continua no relatório           | `ScheduleSweepHandlerTest`                           |
| Onde memoizar (M2)                                 | No `DeletedWorkspaces`; num objeto por rodada                                                      | Por rodada: cache no serviço atravessaria rodadas                                                                                                    | `qa-322-achados.md`, sabotagem do M2                 |
| Sinal de marca ilegível (M3)                       | Desfecho "ignorado"; exceção própria                                                               | Exceção `MarkUnreadable`: o reconciliador conta `failed`, e o caminho do stream a volta em desfecho com log e medida                                 | `qa-322-achados.md`, contrato do M3                  |
| Posição da conferência (M4)                        | No começo; no fim                                                                                  | No fim: não desloca as posições que os testes e o tratamento de recusa usam                                                                          | `board-persistence` `CommandRecords.commitWhileOpen` |
| Consulta no caminho recusado (M5)                  | `contains` (marca e `access`); só a marca local                                                    | Só a marca: uma credencial qualquer não deve provocar consulta ao `access`, e o consumo grava a marca ao desligar                                    | `AcceptInboundMessage`, pedido (M5)                  |
| Como saber que a migração já estava encerrada (B8) | Campo novo no retorno do condutor; ler o registro antes de avançar                                 | Ler antes: não muda assinaturas usadas pelo reconciliador. Custo: uma leitura por entrega. Duas entregas simultâneas ainda podem contar duas vezes   | `MigrationConductor`                                 |
| Falha ao ler a marca no caminho recusado (M5)      | Engolir e responder 403; deixar propagar                                                           | Propagar: o núcleo não tem log, e engolir esconderia a falha. Custo: com a tabela falhando, a credencial recusada recebe erro de servidor, e não 403 | `AcceptInboundMessage.refused`                       |
| Aviso de marca ilegível (M3) no reconciliador      | Uma vez por fila; uma vez por espaço                                                               | Uma vez por fila, como a contagem de `failed`: várias colunas do mesmo espaço geram várias linhas na rodada                                          | `ReconcileWaitingOccurrences.passed`                 |

## Sabotagem de cada proteção

| Proteção                    | Sabotagem                                                              | Teste que deve ficar vermelho                                               |
| --------------------------- | ---------------------------------------------------------------------- | --------------------------------------------------------------------------- |
| M2, uma pergunta por rodada | Trocar `computeIfAbsent` por `ask(workspace)`                          | `DeletedWorkspaceReportTest` (M2)                                           |
| M2, aviso na hora           | Em `WorkspaceRound.tell`, sempre guardar na lista                      | `DeletedWorkspaceReportTest` (M2)                                           |
| M3                          | `blocked` devolver `nothing()` para a falha da marca                   | `theReconcilerCountsLogsAndMeasuresAMarkThatCannotBeRead`                   |
| M4                          | Tirar `openWorkspace` ou o `retry`, ou não traduzir a posição da marca | `DynamoRunsTest`, `DynamoCardsTest`, `DynamoStartOccurrencesTest` (4 cada)  |
| M5                          | `refused` devolver sempre `inboundMessageRefused()`                    | `refusesAsDeletedAfterTheShutdownDisabledTheIntegration`                    |
| B1                          | `firstLive` não filtrar os excluídos                                   | `aDeletedWorkspaceDoesNotTakeTheColumnsOfOneRun` e `...TheExpiriesOfOneRun` |
| B7                          | Tirar o `requireNonNull` ou devolver o `default`                       | Nenhum: a proteção é do compilador e da partida                             |
| B8, migração                | Ignorar o `before` em `MigrateRunRoute.advanced`                       | Nenhum hoje (ver abaixo)                                                    |

## Depende de outro papel

- **qa**: ajustar os 3 `assertEquals` do começo; escrever o teste da reentrega de migração já encerrada (B8), que hoje não tem.
- **Quem orquestra**: compilar, `spotlessApply` e testes de `board`, `board-core`, `board-consumer`, `board-persistence`, `run-core`, `run-worker`, `run-persistence`, `integration-core` e `integration`.

## Arquivos alterados por mim (a worktree tem outras mudanças sem commit)

- `apps/backend/board/core/src/main/java/dev/processplatform/board/core/`: `application/service/` (`WorkspaceRound` e `MarkUnreadable`, novos; `ReconcileCapacityWaits`, `ReconcileWaitingOccurrences`, `OccurrenceAdmission`, `AdmitWaitingOccurrences`, `RunScheduledAutomations`) e `domain/port/out/Automations`
- `apps/backend/board/consumer/src/main/java/.../adapters/in/`: `stream/ReconcilerHandler`, `stream/ScheduleSweepHandler`, `queue/InboxCommands`
- `packages/board-persistence/src/main`: `DynamoCards`, `DynamoStartOccurrences`
- `packages/run-persistence/src/main`: `CommandRecords`, `DynamoRuns`, `DynamoWorkspaceClosures`
- `apps/backend/run/core/src/main`: `MigrationConductor`; `apps/backend/run/worker/src/main`: `MigrateRunRoute`, `RunSwappedRoute`
- `apps/backend/integration/core/src/main`: `AcceptInboundMessage`, `DeletedWorkspaces`
