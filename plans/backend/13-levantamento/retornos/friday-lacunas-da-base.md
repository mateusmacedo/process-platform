# Retorno: lacunas da base de observabilidade (board, task, access e BFF)

Situação: FINAL

Escrito em 25/12/2026, na branch `feat/GH-238-diagram-lines-and-edge-anchors`, em três rodadas: o código, o registro comum da disputa com a `sweep` e o envio de arquivo, e a documentação. A sessão formatou as duas primeiras e as está validando.

## Quadro

| Lacuna                          | Estado                                                                                                                                                                    |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 2 (`board`)                     | Fechada. O `task` e o `access` não têm o caso (conferido, abaixo)                                                                                                         |
| 4 (BFF)                         | Fechada do lado do BFF                                                                                                                                                    |
| 11 (`task-consumer`)            | Fechada                                                                                                                                                                   |
| 14 (`board`, `task` e `access`) | Fechada, com a `sweep`, que é da lib e fecha também a do `run` e a do `integration`. Fica aberta só na outra frente: o leitor de stream do `run` e as agendas do Temporal |
| 20 (`task` e `board`)           | Fechada, com o registro comum na lib `outbox` e as duas repetições do envio de arquivo do `task`                                                                          |

A outra frente ainda não tinha escrito a 11, a 14 nem a 20 (conferido em `origin/feat/GH-182-bpmn-messages`, no commit `67b141e9`, por `git grep`): a forma é a deste retorno, na seção "Forma para a outra frente copiar".

## Um desvio das regras do pedido

Na primeira rodada, rodei `git fetch --dry-run` uma vez, para ver se a branch remota tinha andado. O pedido proíbe `fetch`. Com `--dry-run` ele não muda referência nenhuma, mas fala com o GitHub. Não repeti.

## Por lacuna

### 2. Span com nome para o fato sem esquema (`board`)

**O que estava errado.** O `StreamBatch` da lib abre o span com `MessageSpan.process(type, origem)`, que só conhece os tipos com esquema. Dos seis fatos que o stream do `board` trata, quatro não têm esquema: `card.archived.v1`, `column.wip-limit-set.v1`, `column.wip-limit-removed.v1` e `card.capacity-wait-retried.v1`.

**O que foi feito.** `TracedFacts` envolve o `OutboxFacts`: o registro passa pelo lote sem tipo, e o span nasce no `board`, com a lista fechada `OutboxFacts.READ`. A forma (abrir o span, esperar dentro dele, marcar a falha e repassá-la) é a do `InboxPoller.traced` e `awaited` do `run-worker`.

**`publish unknown` não acontece no `board`.** Só entra na fila de publicação o tipo que `Messages` publica (`packages/outbox/.../OutboxItem.java:74`), e o `board` usa `Messages.withSchemas()` (`packages/board-persistence/.../CommandRecords.java:72`). Declarar os quatro tipos ali, como o `run` faz, passaria a **publicá-los no barramento**; por isso a lista serve só para o nome do span.

**`task` e `access` não têm o caso.** Os dois usam `Messages.withSchemas()` (`OutboxItem.java:31` e `WorkspaceOutbox.java:37`), os oito tipos da fila do `task` e os cinco da fila do `board` têm esquema, e o `access` só publica `workspace.deleted.v1`, que tem.

**O que se vê.** `process card.archived.v1`, tipo `CONSUMER`, com link para quem gravou o fato e, na falha, status de erro e `error.type`.

**Teste.** `StreamTracingTest` do `board-consumer`: `namesEveryFactTheStreamHandlesEvenWithoutASchema`, `opensNoSpanForTheFactItDoesNotHandle` e `appliesTheFactWithinItsSpanAndMarksTheOneThatFailed`.

### 4. `workspaceId` na linha do BFF

**O que foi feito.** As nove rotas antigas trocaram `{id}` por `{workspaceId}` em `access_routes.go`. O nome do parâmetro só existe no `ServeMux`: o caminho que o painel chama e o que o `access` recebe não mudam.

**Efeito a saber.** O campo `route` da linha, o nome do span e a rota no dashboard **Serviço** passam a dizer `{workspaceId}`. A série antiga, com `{id}`, para nesse ponto.

**O que se vê.** `{"message":"request_completed","method":"PATCH","route":"PATCH /access/workspaces/{workspaceId}","status":200,"workspaceId":"w-1",...}`.

**Teste.** `TestAccessRoutesLevamOEspacoNaLinhaDoPedidoSemMudarOCaminhoDoAccess` percorre todas as rotas de um espaço e confere a rota, o `workspaceId` e o caminho entregue ao `access`.

### 11. Uma linha por mensagem no `task-consumer`

**O que foi feito.** O `InboxMessages.apply` devolve o que a mensagem deixou, e o `CommandsHandler` escreve a linha depois da espera, na thread que tem as chaves. A linha "Completion requested by the child card handled" **saiu**: a mesma mensagem teria duas linhas, e a nova já diz a tarefa e o estado. Ela também saía na continuação do cliente assíncrono, onde as chaves não chegam.

**O que se vê** (nível `INFO`, com `workspaceId`, `operationId`, `cardId`, `runId` e `activationId` no `mdc`, quando a mensagem os traz):

```text
Inbox message handled messageId=m-1 eventId=evt-1 type=task.dispatched.v1 taskId=r-1.token-1 state=open
Inbox message handled messageId=m-3 eventId=evt-2 type=run.resumed.v1 tasks=1
Inbox message handled messageId=m-4 eventId=evt-3 type=run.migrated.v1 migratedTo=r-2
```

`tasks` é quantas tarefas da execução a mensagem alcançou, e não quantas mudaram.

**Teste.** `CommandsHandlerLinesTest`, quatro casos: a tarefa e o estado, a contagem da execução, as chaves e a mensagem que falhou só com o `WARN`.

### 14. Um span por execução

**O que foi feito.**

- `board`: o `reconciler` e o `schedule-sweep` abrem `process reconciler` e `process schedule-sweep`. Os nomes ficam na lista fechada de `FunctionSpans`.
- `task`: o leitor do stream (`LoggedChanges`, que só registra) abre um `process stream` por execução, no `StreamHandler`.
- lib `outbox`: a `sweep` abre `process sweep`, no `SweepHandler`. Vale para o `board`, o `task`, o `access`, o `run` e o `integration`. O `traceparent` do que ela republica não muda: ele sai do item, e não do span em andamento.
- São `CONSUMER`, raiz, sem link e sem atributo novo. A execução que para sai com status de erro e `error.type`.
- O que o `reconciler` e o `schedule-sweep` gravam passa a levar o `traceparent` deles: a publicação e os consumidores seguintes ficam ligados à execução que os causou.

**O que a falha marca.** Só a execução que parou. A espera ou a agenda que falha sozinha não marca o span: ela continua na contagem `failed` da linha do relatório e, na agenda, também no `WARN` próprio.

**Teste.** `StreamTracingTest` do `board-consumer` (quatro casos das duas funções), `StreamTracingTest` do `task-consumer` (dois casos) e `tracesEachRunOfTheSweepAndMarksTheOneThatStopped`, em `TracedBatchesTest` da lib.

### 20. Disputa de gravação

**O que foi feito.** O núcleo ganhou a porta `WriteDisputes`, com `disputeEnded(WriteDispute)`. `WriteAttempts.retrying` e `TaskWrites.retrying` contam as tentativas e avisam uma vez, no fim, só quando houve repetição. São 26 arquivos do `board` e 11 do `task` com pontos de repetição. Vale na API e no consumidor sem mudar a montagem de nenhum dos dois.

**Onde está o registro.** Num lugar só: `WriteDisputeLines`, na lib `outbox`, escreve a linha e a medida. O `LoggedWriteDisputes` de cada lib de persistência ficou como ponte: traduz a disputa do núcleo em valores simples e chama a lib.

**O que se vê:**

```text
INFO  Write disputed by another request attempts=2 gaveUp=false                      (cartão: cardId no mdc)
INFO  Write disputed by another request attempts=2 gaveUp=false boardId=b-1          (quadro, coluna, tipo e vínculo)
WARN  Write disputed by another request attempts=3 gaveUp=true taskId=r-1.token-1    (tarefa)
```

- No `mdc`: `workspaceId`, `operationId` e, conforme o recurso, `cardId` ou `runId`.
- Sem `operationId`: a admissão de esperas por vaga (`AdmitCapacityWaits` e `CapacityAdmission`), que não recebe a correlação, e o envio de arquivo, abaixo.
- `gaveUp=false` quer dizer que o comando não esgotou as tentativas; ele pode ter terminado em outra recusa depois de reler (`task_closed`, por exemplo). O status está na `request_completed`.
- Medida `WriteDisputes`, `Count`, valor 1, dimensão `Service`, propriedades `attempts` e `gaveUp`.

**As duas repetições do envio de arquivo do `task`.** Usam o mesmo `WriteDisputeLines`; a forma coube sem mudança:

```text
INFO  Write disputed by another request attempts=2 gaveUp=false fileId=f-1 taskId=r.t                 (DynamoTaskFiles: o registro do arquivo na tabela)
WARN  Write disputed by another request attempts=3 gaveUp=true bucket=files fileId=f-1 taskId=r.t     (S3TaskFileContents: o conteúdo no bucket)
```

- **Trazem**: o `workspaceId` no `mdc`, a tarefa, o arquivo, as tentativas, se desistiu e, no S3, o `bucket`, que distingue o conteúdo do registro na tabela.
- **Não trazem**: o `operationId`, porque nem o `TaskFile` nem o `FileLocation` têm a correlação; quem enviou; e o nome do arquivo, que é dado da pessoa.
- No S3, `gaveUp=false` cobre também o 412 depois do 409: o objeto já estava lá e vale como gravado.

**Dois avisos no consumidor.** Quando a mensagem esgota as tentativas, saem a linha da disputa e a que já existia ("Inbox message failed" ou "Capacity admission disputed"). Uma diz por que a gravação falhou; a outra, o que será feito com a mensagem.

**Teste.**

- `WriteDisputeLinesTest`, na lib: a linha, o nível, as chaves, os ids no texto, o MDC devolvido e a medida.
- `LoggedWriteDisputesTest`, em cada lib de persistência: o que a ponte passa.
- `WriteAttemptsTest` e `TaskWritesTest`: quando conta e quando não.
- `WriteDisputeSubjectsTest`: de que recurso e de que operação, em seis comandos.
- `tellsTheConcurrentWriteItRepeatedAndTheOneItGaveUp` (`DynamoTaskFilesTest`) e `tellsThePutItRepeatedAndTheOneItGaveUp` (`S3TaskFileContentsTest`).

## Forma para a outra frente copiar

### O arquivo comum da 20

`packages/outbox/src/main/java/dev/processplatform/outbox/WriteDisputeLines.java`:

```java
public final class WriteDisputeLines {

  public WriteDisputeLines(MetricLines metrics)

  public static WriteDisputeLines ofThisApplication()

  public void ended(Map<String, String> ids, int attempts, boolean gaveUp)
}
```

- `ids`: nome e valor de cada id. O que tem nome de chave do `LogContext` vai para o `mdc`; os outros vão para o texto, em ordem alfabética, como ` taskId=t-1`. Valor nulo não entra no mapa. Quando a 18 puser `taskId` ou `boardId` na lista do `LogContext`, eles passam sozinhos do texto para o `mdc`.
- `attempts`: as tentativas feitas, com a primeira. Com 1, nada é registrado.
- `gaveUp`: verdadeiro só quando a última tentativa também perdeu a disputa. `WARN` se verdadeiro, `INFO` se não.
- A constante da medida é `MetricLines.WRITE_DISPUTES`, num bloco separado no fim da lista.

No `run`, a ponte é esta, com `Runs extends WriteDisputes`:

```java
lines.ended(Map.of(LogContext.WORKSPACE_ID, subject.workspace().value(),
    LogContext.OPERATION_ID, subject.correlationId(),
    LogContext.RUN_ID, subject.id()), dispute.attempts(), dispute.gaveUp());
```

O modelo inteiro é o `LoggedWriteDisputes` da `task-persistence`; o da contagem, o `TaskWrites.retrying`.

### Os nomes

| Lacuna | O que                  | Nome exato                                                                                                                                                                  |
| ------ | ---------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 11     | Linha, `INFO`          | `Inbox message handled messageId=%s eventId=%s type=%s <o que ficou, em chave=valor>`. É a do `board`, que usa `result=%s detail=%s` no fim                                 |
| 14     | Span                   | `process <nome da função>`, o mesmo valor do `QUARKUS_LAMBDA_HANDLER`: `MessageSpan.process(FUNCTION, Optional.empty(), Messages.withSchemasAndCommands(Set.of(FUNCTION)))` |
| 14     | Leitor que só registra | `process stream`, um por execução do lote, no `StreamHandler` da aplicação (copiar o do `task-consumer`)                                                                    |
| 14     | Falha                  | `span.failed(failure)`: status de erro e `error.type`                                                                                                                       |
| 20     | Porta do núcleo        | `WriteDisputes.disputeEnded(WriteDispute)`; o repositório do agregado a estende                                                                                             |
| 20     | Tipos do núcleo        | `WriteDispute(WriteSubject subject, int attempts, boolean gaveUp)` e `WriteSubject(workspace, kind, id, correlationId)`                                                     |

## Mudanças necessárias fora da minha lista

Nenhuma bloqueia as lacunas.

1. **`LogContext.during`** (cabe junto da 18, da outra frente): se ele devolver as chaves que estavam no MDC, o `WriteDisputeLines` deixa de guardá-las e devolvê-las.
2. **`StreamBatch`** com um terceiro parâmetro `Messages`: o `TracedFacts` do `board` some, e o `StreamHandler` passa a lista de nomes.
3. **Painel**: a medida `WriteDisputes` não tem dashboard. Ele é de `infra/**`, da outra frente.
4. **README e ADR 0055**: aplicados, na seção "Documentação aplicada".

## Documentação aplicada

As frases do guia, dos README e do ADR já estão nos arquivos.

**Arquivos**

- `docs/guides/observabilidade-de-recurso-novo.md`
- `docs/guides/backoffice-api.md` (linhas 26 e 105)
- `docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md` (os itens "Span" e "Limites")
- `packages/outbox/README.md`
- `apps/backend/board/consumer/README.md`, `apps/backend/task/consumer/README.md` e `apps/backend/access/consumer/README.md`
- `apps/backend/backoffice-bff/README.md` (cinco linhas da tabela de rotas)

**Lacunas da base, no guia**

- 2: saiu. A numeração pula do 1 para o 3, porque a renumeração fica para a junção. **Confira se o `biome format` não renumera a lista.**
- 4: saiu a frase do BFF. Ficou a do `integration`, que ainda é verdade nesta branch.
- 11, 14 e 20: só com o que falta no `run` e nas agendas do Temporal.

**Tabelas e listas, no guia**

- Medidas de negócio: a `WriteDisputes`, sem mexer na largura das outras linhas, para a junção.
- Traces: a varredura, as outras funções por minuto e o leitor que só registra. O item do link diz quando não há link.
- Resumo, caso de uso novo, consumidor novo, função por minuto, `process unknown` e atraso da outbox.

**Citações**

Conferi por programa as 323 citações do guia, uma a uma, contra os arquivos de agora: linha e trecho batem em todas. As do `process` já batiam. Acertei estas:

| Arquivo                         | Antes          | Agora          |
| ------------------------------- | -------------- | -------------- |
| `MetricLines.java`              | 125, 146 e 149 | 129, 150 e 153 |
| `SweepHandler.java`             | 61 e 64        | 79 e 82        |
| `DynamoTasks.java`              | 230            | 241            |
| `CommandsHandler.java` (`task`) | 146            | 148            |
| `ReconcilerHandler.java`        | 61, 70 e 77    | 70, 78 e 85    |
| `OutboxFacts.java`              | 97             | 98             |

- **Saíram**, com o texto que as usava: `OutboxFacts.java:49`, `access_routes.go:20`, `InboxMessages.java:123`, `CommandsHandler.java:85` (`task`), `MessageSpanTest.java:79`, `TaskWrites.java:32`, `WriteAttempts.java:34` e uma das menções a `InternalCommands.java:14`.
- **Entraram**: `WriteDisputeLines.java:50` e `:57`, `SweepHandler.java:70`, `FunctionSpans.java:26`, `StreamHandler.java:49` (`task`), `WriteAttempts.java:36`, `TaskWrites.java:35`, `DynamoTaskFiles.java:91`, `TracedFacts.java:31`, `ReconcilerHandler.java:52` e, na lacuna 11, mais uma menção a `InboxPoller.java:332`.
- **Trocou de trecho**: a do ADR 0055, na linha 32.

As do `MetricLines.java` e as do `SweepHandler.java` mudam de novo se a junção com a outra frente acrescentar linhas a esses arquivos.

**Não mexi**: a linha 7 do guia diz que as citações foram conferidas em 24/12/2026. Vale trocar a data na junção, depois de conferir as da outra frente.

## Decisões

1. **Onde dar nome ao fato sem esquema (2).** Opções: (a) parâmetro novo no `StreamBatch`, a mudança mais limpa, mas numa lib que não posso editar; (b) abrir o span no `board`, que repete cerca de 20 linhas do lote; (c) criar esquema para os quatro fatos, que os publicaria no barramento. **Escolhida: (b).** Fecha a lacuna agora e já tem precedente no `InboxPoller.java:257-278`. A (a) fica como simplificação.
2. **A `sweep` (14).** Opções: (a) um handler próprio em cada serviço, com cinco cópias e troca no `serverless.yml`; (b) o span na lib. **Escolhida: (b)**, aplicada depois que a sessão liberou o arquivo: uma mudança só para cinco serviços.
3. **O que é uma execução do leitor (14).** Opções: (a) um span por fato, com link, que deixaria sem trace o lote sem fato e daria `unknown` a 12 dos 13 tipos do `task`; (b) um por lote, sem link. **Escolhida: (b).** O pedido fala em "cada execução", e o leitor não faz nada com o fato.
4. **Nome do span da função (14).** Opções: (a) nome por extenso, como o `process webhook delivery`; (b) o nome da função. **Escolhida: (b).** É o nome que quem opera vê no `serverless.yml` e no grupo de log.
5. **Por onde a disputa sai do núcleo (20).** Opções: (a) a porta como parâmetro de cada caso de uso, mais explícita, mas `CreateCard`, `MoveCard`, `DelegateTask` e `AutomationActions` já têm 7 parâmetros, o limite da regra do Sonar, e dezenas de montagens de teste mudariam; (b) `Boards`, `Cards` e `Tasks` estenderem a porta. **Escolhida: (b).** Cada comando que repete já recebe uma das três. O custo é o repositório ganhar um método que não é de dados. **Precisa do mantenedor**, se ele preferir a porta à parte.
6. **O que a linha diz do fim (20).** Opções: (a) três desfechos (gravou, recusou, desistiu); (b) tentativas e se desistiu. **Escolhida: (b)**, que é o pedido. O status do pedido já diz o resto.
7. **A linha da conclusão pelo cartão filho (11).** Opções: (a) manter as duas linhas; (b) juntar na linha nova. **Escolhida: (b)**, pela regra de uma linha por mensagem. Quem busca pelo texto antigo não o acha mais; o tipo `task.completion-requested.v1` o substitui.
8. **As rotas antigas do BFF (4).** Opções: (a) `correlationOf` ler também `{id}`, que gravaria como workspace qualquer `{id}` futuro; (b) renomear o parâmetro. **Escolhida: (b)**, como as rotas do diretório.
9. **Onde fica o registro da disputa (20).** Opções: (a) um adaptador completo por lib de persistência, com o código repetido; (b) o registro na lib `outbox`, com uma ponte por serviço. **Escolhida: (b)**, por determinação da sessão. A causa da repetição era o mesmo código em dois lugares, e o `run` teria o terceiro.
10. **Como a lib recebe os ids (20).** Opções: (a) parâmetros separados para as chaves e para o texto; (b) um mapa só, e a lib decide pela lista do `LogContext`. **Escolhida: (b).** Quem chama não precisa saber o que é chave do log, e a 18 muda a linha sem mudar ninguém.
11. **O que identifica o envio de arquivo (20).** Opções: (a) só o workspace e a tarefa; (b) também o `fileId` e, no S3, o `bucket`. **Escolhida: (b).** Sem eles, as linhas da tabela, do bucket e da própria tarefa seriam iguais.

## Testes que já existiam e mudaram

- `CommandsHandlerOrderTest` (`task-consumer`): só a assinatura do `apply` sobrescrito, de `Uni<Void>` para `Uni<String>`, para compilar.
- `access_directory_test.go`: só o comentário, que dizia que o BFF escrevia `{workspaceId}` apenas nas rotas do diretório.
- `DynamoTaskFilesTest`, `S3TaskFileContentsTest` e `TracedBatchesTest`: ganharam casos novos; os que existiam não mudaram.
- `InMemoryBoards`, `InMemoryCards` e `InMemoryTasks` (substitutos): guardam as disputas, porque a porta ganhou o método.

Nenhuma asserção mudou.

## Arquivos

**`backoffice-bff`** (`cmd/backoffice-bff/`): `access_routes.go`, `access_routes_test.go`, `access_directory_test.go`.

**`board-consumer`**

- Alterados: `OutboxFacts`, `ReconcilerHandler`, `ScheduleSweepHandler`, `StreamHandler`.
- Criados: `FunctionSpans`, `TracedFacts`, `StreamTracingTest`.

**`board-core`**

- Alterados: `WriteAttempts`, `Boards`, `Cards`, `BoardTarget`, `CardTarget`, `ColumnTarget`, `InMemoryBoards`, `InMemoryCards` e os 26 pontos de repetição: `ActivateBinding`, `AdmitCapacityWaits`, `ApplyMilestone`, `AttachmentWrites`, `AutomationActions`, `BoardPolicy`, `CapacityAdmission`, `CardPolicy`, `CardTreeShifts`, `ChangeCardType`, `ClearCardType`, `CloseCardRun`, `ColumnPolicy`, `ConvertChecklistItem`, `CopyCard`, `CreateCard`, `DefineCardTypeFields`, `DelegateTask`, `FinishDelegatedCard`, `MoveCard`, `ReconcileCapacityWaits`, `ReleaseDelegatedSteps`, `RemoveBinding`, `RetryCapacityWait`, `StartCardRun`, `SwapCardRun`.
- Criados: `WriteDispute`, `WriteSubject`, `WriteDisputes`, `WriteAttemptsTest`, `WriteDisputeSubjectsTest`.

**`board-persistence`**

- Alterados: `DynamoBoards`, `DynamoCards`.
- Criados: `LoggedWriteDisputes`, `LoggedWriteDisputesTest`.

**`task-consumer`**

- Alterados: `CommandsHandler`, `InboxMessages`, `StreamHandler`, `CommandsHandlerOrderTest`.
- Criados: `CapturedLog` (teste), `CommandsHandlerLinesTest`, `StreamTracingTest`.

**`task-core`**

- Alterados: `TaskWrites`, `Tasks`, `TaskTarget`, `InMemoryTasks` e os 11 pontos de repetição: `ApplyDecisionRejection`, `AssignTask`, `ChangeTaskPriority`, `ClaimTask`, `CompleteDelegatedTask`, `DecideTask`, `OpenTask`, `ReleaseTask`, `RunTasksUpdate`, `SupersedeMigratedTasks`, `WithdrawTask`. O `RunTasksUpdate` serve à pausa, à retomada, ao encerramento e à migração.
- Criados: `WriteDispute`, `WriteSubject`, `WriteDisputes`, `TaskWritesTest`.

**`task-persistence`**

- Alterados: `DynamoTasks`, `DynamoTaskFiles`, `DynamoTaskFilesTest`.
- Criados: `LoggedWriteDisputes`, `LoggedWriteDisputesTest`.

**`task`** (a API): `S3TaskFileContents`, `S3TaskFileContentsTest`.

**`outbox`**

- Alterados: `SweepHandler`, `MetricLines` (o bloco no fim da lista), `TracedBatchesTest`.
- Criados: `WriteDisputeLines`, `WriteDisputeLinesTest`.

**Documentação**: a lista está em "Documentação aplicada".

**`access`**: nenhum arquivo.

## O que não foi testado

- Não rodei nada: a compilação, os testes e a formatação são da sessão. Na documentação, falta o `biome format` e as três checagens.
- Conferi com `javap` as assinaturas do Mutiny 3.3.0, do JBoss Logging 3.6.3 e do `ExtLogRecord` 3.2.2 que uso.
- Os pontos com mais chance de surpresa:
  - o `@Inject` novo em `DynamoCards`, `DynamoBoards`, `DynamoTaskFiles` e `S3TaskFileContents`, que agora têm dois construtores, como o `DynamoTasks`;
  - o `StreamTracingTest` do `board-consumer`, que simula classes `final` num `@QuarkusTest` só com o `mockito-core` (o `MessageTracingTest` do `integration-consumer` faz o mesmo);
  - o `StreamTracingTest` do `task-consumer`, com um perfil próprio, que reinicia o Quarkus uma vez.
- A disputa real com o DynamoDB e com o S3 não tem teste novo; os casos simulam a recusa.

## O que não foi conferido

- Os spans, as linhas e a medida na pilha local (Tempo, Loki): o ambiente está parado.
- Em qual thread a linha da disputa sai na API. Escrevi para valer nas duas situações: a linha leva as próprias chaves, e as que estavam na thread voltam.
- A duplicação que o Sonar vai medir. O registro está num lugar só, mas **sobra repetição nos dois núcleos**: `WriteDispute` e `WriteDisputes` são iguais no `board-core` e no `task-core`, e a contagem de `WriteAttempts` e de `TaskWrites` é quase igual. O núcleo não pode usar a lib `outbox`, e cada serviço é dono das próprias portas; juntar isso pede uma lib de núcleo nova, que é decisão de arquitetura. O `run` terá a terceira cópia.
- O volume a mais de traces: uma execução por minuto da `sweep` em cada um dos cinco serviços, mais duas por minuto no `board`, e uma por lote do stream no `task`.

## Comandos de validação, um por vez

```bash
gofmt -l apps/backend/backoffice-bff
~/.claude/bin/heavy-run 'cd apps/backend/backoffice-bff && go vet ./... && go test -p 2 ./cmd/backoffice-bff/...'
~/.claude/bin/heavy-run './gradlew --no-daemon :outbox:spotlessApply :board-persistence:spotlessApply :task-persistence:spotlessApply :task:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :outbox:testClasses'
~/.claude/bin/heavy-run './gradlew --no-daemon :board-core:testClasses :board-persistence:testClasses :board-consumer:testClasses :board:testClasses'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-core:testClasses :task-persistence:testClasses :task-consumer:testClasses :task:testClasses'
~/.claude/bin/heavy-run './gradlew --no-daemon :access-consumer:testClasses :run-consumer:testClasses :integration-consumer:testClasses'
pnpm format:check
node tools/ai/check-instructions.mjs
node tools/ai/check-floci-only.mjs
node tools/ai/check-legacy-name.mjs
```

Os testes rodam na esteira. Para investigar uma falha dela na máquina, por classe:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :outbox:test --tests "*WriteDisputeLinesTest" --tests "*TracedBatchesTest" --tests "*HandlersTest" --tests "*MetricLinesTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :board-core:test --tests "*WriteAttemptsTest" --tests "*WriteDisputeSubjectsTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :board-persistence:test --tests "*LoggedWriteDisputesTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :board-consumer:test --tests "*StreamTracingTest" --tests "*MessageTracingTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-core:test --tests "*TaskWritesTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-persistence:test --tests "*LoggedWriteDisputesTest" --tests "*DynamoTaskFilesTest" --tests "*DynamoTasksMetricTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :task:test --tests "*S3TaskFileContentsTest"'
~/.claude/bin/heavy-run './gradlew --no-daemon :task-consumer:test --tests "*CommandsHandlerLinesTest" --tests "*StreamTracingTest" --tests "*CommandsHandlerOrderTest"'
```
