# Revisão independente do pacote 2 (backend, BFF e infraestrutura)

Escopo: `git diff 087c62f49..HEAD` sem `apps/frontend`. Só leitura de código. Nenhum teste, `nx`, `tsc` ou Gradle foi rodado: tudo abaixo vem da leitura.

## Resultado

Nenhum achado grave. Dois médios e cinco baixos. Não achei caminho em que a repetição grave duas vezes, passe sem a permissão atual ou leve o valor conferido para o recibo, o log ou a medida do `task`.

## Provado pela leitura

### M1 (média): criar conjunto de exemplo sob disputa responde `412`, e não o `409` decidido

- **Onde**: `apps/backend/process/.../adapters/out/persistence/DynamoTransactions.java`, `disputedOr` (chamado por `settle`), e `DynamoSampleSets.java:85-97` (`add`) e `205-212` (`refuseCreation`).
- **Cenário**: duas criações simultâneas no mesmo processo mexem no item contador. Quando o DynamoDB cancela a perdedora com `TransactionConflict` (e não `ConditionalCheckFailed`), `ProcessTable.disputed` vale e sai `preconditionFailed` (`412`, "Recarregue e tente de novo"), antes de `refuseCreation`. O `POST` não tem `If-Match`, o contrato (`openapi.yaml`, `POST .../sample-sets`) não declara `412`, e a entrada 74 decidiu `409` "Tente de novo".
- **Teste**: `namesTheDisputeOfTheNameAndOfTheCounter` só usa `CONDITION_FAILED`.
- **Correção**: na criação, traduzir `TransactionConflict` em `conflict(DISPUTED)`; juntar o caso `canceled(NONE, NONE, CONFLICT, NONE)` ao teste.

### M2 (média): os alertas de LCP e INP disparam com uma amostra só

- **Onde**: `infra/terraform/modules/observability-stack/config/grafana-alerts.yaml`, `tela-lenta` e `interacao-lenta`.
- **Cenário**: rota pouco usada, um único LCP de 5 s em 15 min. O p75 é 5 s, fica na janela mais que o `for: 5m` e o alerta dispara. Qualquer pessoa logada também o dispara com um valor inventado (o BFF aceita até 600000).
- **Correção**: exigir um mínimo de amostras por rota (`count_over_time` na mesma seleção, combinado por `and`; a sintaxe não foi conferida no Loki).

### B1 (baixa): o resumo "escondido" da conferência depende de o cliente mandar chave aleatória

- **Onde**: `apps/backend/task/.../rest/Commands.java:32` (`[\x21-\x7E]{1,128}`) e `packages/idempotency/.../ConcealedRequest.java`.
- **Cenário**: cliente de integração usa chave `1`. O recibo fica sob `SHA-256("1")` e guarda `HMAC("1", resumo)`: quem lê a tabela testa chaves curtas e depois CPFs. A premissa do `WHY:` ("a chave, que é aleatória") não é exigida por ninguém.
- **Correção**: nesta rota, exigir tamanho mínimo (ou formato UUID). Não conferi o que o painel manda (fora do escopo).

### B2 (baixa): a reserva fica presa 30 s quando a gravação do veredito falha

- **Onde**: `CheckTaskField.java:123-135`. O `onFailure().call(release)` vem antes do `.call(complete)`.
- **Cenário**: a API externa responde e o `PutItem` do `complete` falha: quem pediu recebe `500`, o veredito se perde, a repetição recebe `409` "em andamento" por 30 s e depois chama a API de novo.
- **Correção**: se o `complete` falhar, devolver o veredito (como já faz quando a reserva venceu) ou liberar a reserva.

### B3 (baixa): `If-Match` não entra no resumo do pedido

- **Onde**: `process/.../rest/IncomingRequest.hash()` (método, caminho e corpo).
- **Cenário**: `PUT` de conjunto com a chave K, outra pessoa muda o conjunto, o mesmo cliente manda K com o mesmo corpo e o `If-Match` novo: recebe `200` com a imagem antiga, e nada é gravado. Só ocorre se o cliente reaproveitar a chave numa intenção nova.
- **Correção**: registrar no ADR 0032 como limite, ou incluir o `If-Match` no resumo.

### B4 (baixa): recibo que a versão não entende vira erro por 24 h, ou é lido errado

- **Onde**: `MigrationReceiptItem.resultOf` (tipo desconhecido cai no ramo `VIEW`, sem `items`: `NullPointerException`); `ReceiptItems.resultOf` (`IllegalStateException`); `DynamoFieldCheckReceipts.toReceipt` (`FieldVerdict.valueOf`).
- **Cenário**: só em rollback ou implantação mista com tipo novo.
- **Correção**: no `run`, tratar `VIEW` pelo nome e falhar de forma explícita no resto.

### B5 (baixa): o CLS usa o teto das durações

- **Onde**: `client_event_report.go`, `describesMeasure`: `*e.Value <= maxClientRequestDurationMs` vale também para o CLS.
- **Cenário**: `{"name":"CLS","value":600000}` é aceito e distorce o p75 do painel.
- **Correção**: teto próprio para o CLS.

## Suspeitas e limites (não provados)

- Os conjuntos de exemplo podem guardar dado pessoal por 90 dias; não procurei se a exclusão do espaço os apaga antes do TTL.
- O teto de 40 linhas e 120 medidas é por instância do BFF; com várias Lambdas, ele se multiplica (o `WHY:` já diz).
- `workspaceId` do relato do navegador só tem o formato conferido: a pessoa escreve no log o id de um espaço que não é dela.
- Na repetição, a conferência de campo não reconfere se a pessoa ainda é a responsável; há teste que fixa a resposta com a tarefa fechada, e o veredito é do próprio pedido dela.

## O que olhei e não achei defeito

- Volta a uma revisão com dois pedidos iguais juntos: `writeOnce` falha com "já gravado", o documento da perdedora é descartado e o `KeyedCommand` responde pelo recibo.
- Recibo do `process`, `run` e `task` vai na mesma transação do agregado, ou o caso sem mudança grava só o recibo.
- Permissão conferida antes do recibo nos casos de uso lidos.
- Contagem dos conjuntos vivos, contador condicional e TTL `expiresAt` nas tabelas.
- Papéis: `process` ganhou só `s3:DeleteObject` no bucket de rascunhos; `task` e `run` já tinham as ações usadas.
- Medidas do navegador: rotas, ações, motivos e nomes em lista fechada; corpo limitado; 10 eventos por envio.

## Sabotagens para rodar

Cada uma é uma troca de uma linha. "Nenhum" quer dizer que não achei teste pelo nome; li os nomes, e não o corpo, salvo onde indicado.

`P` = `apps/backend/process`, `T` = `apps/backend/task`, `PS` = `P/src/main/java/dev/processplatform/process/adapters/out/persistence`, `PC` = `P/core/src/main/java/dev/processplatform/process/core`.

| #   | Arquivo                                                  | Antes                                                                 | Depois                                                   | Teste esperado                                                                                      |
| --- | -------------------------------------------------------- | --------------------------------------------------------------------- | -------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| 1   | `ConcealedRequest.java`                                  | `keyedHash(key, requestHash));`                                       | `requestHash);`                                          | `whatIsKeptDoesNotLetAGuessedBodyBeConfirmed`                                                       |
| 2   | `ConcealedRequest.java`                                  | `new IdempotencyKey(digest(key)),`                                    | `key,`                                                   | `neitherTheKeyNorTheHashOfTheBodyIsKept`                                                            |
| 3   | `CheckTaskField.java`                                    | `granted.require(REQUIRED);`                                          | (apagar)                                                 | `asksForThePermissionBeforeAnsweringARepetition`                                                    |
| 4   | `CheckTaskField.java`                                    | `.onFailure().call(() -> receipts.release(scope, key.requestHash()))` | (apagar)                                                 | `asksAgainAfterTheCallFailed`                                                                       |
| 5   | `CheckTaskField.java`                                    | `== FieldVerdict.UNAVAILABLE`                                         | `== FieldVerdict.REFUSED`                                | `asksAgainAfterACheckWithoutAnswer`                                                                 |
| 6   | `CheckTaskField.java`                                    | `: taken(scope, key));`                                               | `: call(command, field, granted.person(), scope, key));` | `asksOnceWhenTwoRequestsWithTheSameKeyArriveTogether`                                               |
| 7   | `CheckTaskField.java`                                    | `+ "/" + granted.person().value(),`                                   | `+ "/" + target.task().value(),`                         | **Nenhum** no núcleo (sem caso de outra pessoa com a mesma chave)                                   |
| 8   | `DynamoFieldCheckReceipts.java:70`                       | `.conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)`           | (apagar)                                                 | `reservesOnlyWhenTheKeyIsAbsentOrExpired` (corpo lido em parte)                                     |
| 9   | `DynamoFieldCheckReceipts.java:107`                      | `"requestHash = :hash AND #outcome = :reserved"`                      | `"requestHash = :hash"`                                  | `releasesOnlyTheReservationOfTheSameRequest` (corpo lido em parte)                                  |
| 10  | `PC/application/service/KeyedCommand.java`, em `execute` | `: answer(stored, found)));`                                          | `: Uni.createFrom().<T>failure(failure)));`              | `ConcurrentCommandsTest`                                                                            |
| 11  | `KeyedCommand.java`                                      | `&& found.requestHash().equals(context.pathHash())`                   | `&& false`                                               | `answersTheReceiptSavedBeforeTheBodyWasPartOfTheHash`                                               |
| 12  | `PS/DynamoReceipts.java`                                 | `&& !ReceiptItems.expired(response.item(), clock.instant())`          | (apagar)                                                 | `ignoresAReceiptThatAlreadyExpired`                                                                 |
| 13  | `PS/DynamoTransactions.java`                             | `throw ProcessError.idempotencyKeyReused(KEY_REUSED);`                | `return found;`                                          | `refusesTheKeyOfAnotherRequest` (corpo lido)                                                        |
| 14  | `PS/DynamoTransactions.java`                             | `ProcessTable.disputedAt(canceled, receiptAction)`                    | `false`                                                  | `DynamoDefinitionsTest`, caso `canceled(NONE, NONE, NONE, CONFLICT)`                                |
| 15  | `PS/DynamoSampleSets.java`                               | `changes.require(COUNTER, Attributes.number(read));`                  | (apagar)                                                 | `requiresTheCounterItReadWhenTheProcessAlreadyHasOne`                                               |
| 16  | `PS/DynamoSampleSets.java`                               | `found.size() >= SampleSet.MAX_PER_PROCESS`                           | `found.size() > SampleSet.MAX_PER_PROCESS`               | `refusesTheSetAboveTheMaximumWithoutWriting`                                                        |
| 17  | `PS/DynamoSampleSets.java`                               | `items.stream().filter(this::current)`                                | `items.stream()`                                         | `doesNotCountTheExpiredSets`                                                                        |
| 18  | `PS/DynamoSampleSets.java`, `reserve`                    | `+ " OR #expiresAt <= :now OR #id = :id")`                            | `+ " OR #expiresAt <= :now")`                            | **Nenhum** pelo nome                                                                                |
| 19  | `PS/DynamoSampleSets.java`, `remove`                     | `List.of(set, release(read))`                                         | `List.of(set)`                                           | `removesTheSetAtItsRevisionAndReleasesTheName`                                                      |
| 20  | `PC/.../ReplaceSampleSet.java`                           | `if (read.revision() != command.expected()) {`                        | `if (false) {`                                           | `SampleSetsResourceTest` linha 142 (`412`). É a única guarda: o adaptador condiciona à revisão lida |
| 21  | `PC/.../RemoveSampleSet.java`                            | `if (read.revision() != command.expected()) {`                        | `if (false) {`                                           | `SampleSetsResourceTest` linha 150                                                                  |
| 22  | `PC/.../RestoreRevision.java`                            | `if (!read.draftRevision().id().equals(command.expected())) {`        | `if (false) {`                                           | `requiresTheCurrentRevisionToRestore`                                                               |
| 23  | `PC/.../RestoreRevision.java`                            | `ProcessPermission.UPDATE`                                            | `ProcessPermission.READ`                                 | `letsOnlyWhoUpdatesRestore`                                                                         |
| 24  | `PC/.../ReadSampleSet.java`                              | `ProcessPermission.UPDATE`                                            | `ProcessPermission.READ`                                 | `asksForTheUpdatePermissionEvenToRead` (corpo lido)                                                 |
| 25  | `PC/domain/model/SampleSet.java`                         | `Duration.ofDays(90)`                                                 | `Duration.ofDays(91)`                                    | `expiresNinetyDaysAfterTheLastWrite`                                                                |
| 26  | `PC/domain/model/SampleData.java`                        | `> MAX_BYTES)`                                                        | `> MAX_BYTES * 2)`                                       | `refusesASetLargerThanTheLimit`                                                                     |
| 27  | `apps/backend/run/core/.../KeyedMigration.java`          | `return isConflict(interrupted.failure())`                            | `return true`                                            | `doesNotCountAsAReplayTheFirstRequestThatRecoversByItself`                                          |
| 28  | `packages/run-persistence/.../MigrationWrites.java`      | `.conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)`           | (apagar)                                                 | `DynamoMigrationReceiptsTest` linha 204                                                             |
| 29  | `backoffice-bff/.../client_event_report.go`              | `return clientMeasuredRoutes[e.Route] && !e.hasErrorFields()`         | `return !e.hasErrorFields()`                             | `TestClientEventsRecusaOAvisoForaDaListaOuDosLimites`                                               |
| 30  | `backoffice-bff/.../client_event_routes.go`              | `h.measures.take(person, len(observations))`                          | `len(observations)`                                      | `TestClientEventsDaUmaCotaPropriaAsMedidas`                                                         |
| 31  | `backoffice-bff/.../client_event_report.go`              | `*e.Value <= maxClientRequestDurationMs &&`                           | (apagar)                                                 | **Nenhum** achado (só há casos de `-1` e de valor ausente)                                          |

As trocas 8 e 28 deixam nomes de expressão sem uso, o que o DynamoDB real recusaria; o teste com simulação é que deve falhar.

## O que não li

Contratos OpenAPI gerados, roteiros de `smoke`, `integration` e `board`, `check-idempotency.mjs`, o corpo de `SampleSetsResource`, `CreateSampleSet` e `PageRevisions` (o `limit` tem `@Max` no recurso), os adendos dos ADRs 0032 e 0039 (a saída veio cortada), o `tftest` e os alertas além do trecho novo.

## Desvios de restrição

- O gancho do zsh recusou um `grep --include=*.tf` sem aspas; segui com outro comando, já no formato aceito.
- Além deste retorno, gravei uma lista auxiliar no scratchpad da sessão (`prod.txt`), fora do repositório, embora o pedido dissesse para escrever só o retorno.
