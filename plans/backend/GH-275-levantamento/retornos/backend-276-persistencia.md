# Retorno do backend: a persistência da sugestão (#276, passo 1.6, parte do dado)

**Estado: escrito e conferido por leitura. Nada foi compilado nem testado** (o Gradle é de quem orquestra).

## Como validar

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:spotlessApply :assistance-persistence:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:test :assistance-persistence:test'
```

Há linhas acima de 80 colunas: o `spotlessApply` é necessário antes do `spotlessCheck`.

## Arquivos

Núcleo (`apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core`):

- Alterados: `AssistanceError` (`too_many_suggestions`, `changes_cursor_expired`), `SuggestionFailure` (`record_too_large`),
  `SuggestionReport` (`overrunMicros`), `AnswerSuggestion`, `SuggestionGeneration`, `SuggestionTurnGate`, `Spending` (Javadoc).
- Novos: `RecordTooLarge`; no modelo, `PartRecord`, `OpenRequests`, `SuggestionChange`, `SuggestionChanges`, `WorkspaceClosure`,
  `StopReport`; portas `SuggestionStops`, `SuggestionPartsAfter`, `OpenRequestStore`, `ChangedSuggestions`, `WorkspaceClosures`,
  `PendingSuggestions`; casos de uso `StopSuggestion`, `ReadSuggestionParts`, `ReserveRequestSlot`, `ReleaseRequestSlot`,
  `ListSuggestionChanges`, `CloseWorkspaceSuggestions`.

Persistência (`packages/assistance-persistence/src/main/java/.../persistence`):

- Alterados: `AssistanceTable`, `SuggestionItems`, `DynamoSuggestions` (andamento, partes, parada, pendentes),
  `DynamoSpending` (reserva e liquidação).
- Novos: `Transactions`, `ItemSize`, `PartItems`, `DynamoOpenRequests`, `DynamoChangedSuggestions`, `DynamoWorkspaceClosures`.

## Decisões

| #   | Questão                              | Opções                                                              | Escolhida                                                                      | Porquê e fonte                                                                                                                 |
| --- | ------------------------------------ | ------------------------------------------------------------------- | ------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ |
| 1   | Portas novas                         | métodos novos nas portas atuais; portas novas                       | portas novas, sem `default`                                                    | não quebrar os fakes de `src/testFixtures`, que são do qa; entradas 81 e 87 do relatório                                       |
| 2   | `Spending.add`                       | remover; manter                                                     | **manter**                                                                     | `InMemoryAssistance` o sobrescreve com `@Override` e `DynamoSpendingTest` tem quatro testes dele. Pendência abaixo             |
| 3   | Atributo do que conta contra o teto  | renomear para `committed`; manter `spentMicros`                     | manter `spentMicros` (com o reservado) e gravar o real em `settledMicros`      | o teste antigo lê um item com `spentMicros`. **Diverge do desenho**, que chama de `committed` e `spent`                        |
| 4   | Registro da chamada                  | só o mês; item por chamada                                          | item `SUGGESTION#<id>#CALL#<tentativa>#<chamada>` com o teto, o mês e o estado | a liquidação é idempotente pela condição `state = open` e volta ao mês da reserva                                              |
| 5   | Forma guardada da parte              | reusar `PartValues`; forma própria                                  | `PartRecord`, sobre `Proposal.toValues`/`ofValues`                             | `PartValues` é a entrada do modelo, sem `sourceExcerpt` e sem volta                                                            |
| 6   | `revision` no desfecho               | `ADD`; instante em ms                                               | `clock.millis()`                                                               | `DynamoSuggestionsTest` só aplica `SET`/`REMOVE`; o instante é maior que a contagem das partes. **Diverge do "+1" do desenho** |
| 7   | 400 KB                               | tratar a recusa do DynamoDB; medir antes                            | medir nomes e valores em UTF-8 antes, `RecordTooLarge` e linha `ERROR`         | os testes pedem falha sem tocar o cliente. No pedido (`create`) o erro só propaga; na resposta vira `record_too_large`         |
| 8   | Custo acima do reservado             | entrypoint calcula; núcleo nota                                     | núcleo soma na porta da volta e devolve em `SuggestionReport.overrunMicros`    | ponto fechado do pedido                                                                                                        |
| 9   | Ligar a vaga aos casos de uso atuais | mudar construtores; casos de uso soltos                             | soltos (`ReserveRequestSlot`, `ReleaseRequestSlot`)                            | os testes constroem `RequestSuggestion.Ports` e `AnswerSuggestion` com a lista atual. Pendência abaixo                         |
| 10  | Marca do espaço excluído             | `pk WS#<ws>`, `sk CLOSED` (desenho 4.1); forma do `run-persistence` | a do `run-persistence` (`pk WS#<ws>#CLOSED`)                                   | o pedido manda a mesma forma dos outros serviços                                                                               |
| 11  | Parada repetida e nova tentativa     | apagar no `claim`; manter                                           | `if_not_exists`, e o `claim` mantém o pedido                                   | quem pediu parar não perde o pedido numa nova tentativa                                                                        |
| 12  | Mudanças                             | cursor próprio; lib `outbox`                                        | `ChangeFeed` da `outbox` sobre o `gsi1`                                        | reusar antes de construir; o `run-persistence` faz igual                                                                       |

Limite da decisão 11: `StopReport.stoppedBy` é quem fez **este** pedido; se já havia parada gravada, a primeira pessoa não é devolvida.

## Sabotagem que prova cada proteção

Nenhuma foi executada. Cada linha diz o que tirar e o que deve ficar vermelho; "sem teste" é o que o qa precisa escrever.

| Proteção                   | Tirar                                                             | Teste                                |
| -------------------------- | ----------------------------------------------------------------- | ------------------------------------ |
| parte duplicada            | `attribute_not_exists(pk)` no `Put` de `append`                   | `DynamoSuggestionProgressTest`       |
| posse da tentativa         | `#attempts = :attempt` em `advanced` ou em `renew`                | idem                                 |
| ordem das partes           | o `%09d` de `partSort` (usar o número puro)                       | idem (2 antes de 10)                 |
| paginação das partes       | o laço de `pages`                                                 | idem (duas páginas)                  |
| 400 KB                     | a chamada de `ItemSize.require` em `create`, `append`, `conclude` | `DynamoItemSizeTest`                 |
| teto do mês                | a condição `#spent <= :room`                                      | `DynamoSpendReservationsTest`        |
| teto maior que o mês       | o `if (ceilingMicros > limit.micros())`                           | idem                                 |
| liquidar uma vez só        | a condição `#state = :open` em `close`                            | idem (`countsTheSettlementOnlyOnce`) |
| mês da reserva             | usar o mês de `at` na liquidação                                  | idem (dezembro e janeiro)            |
| parada só em andamento     | a condição de `requestStop`                                       | sem teste                            |
| 3 pedidos e vencidos       | `LIMIT` ou o `removeIf` de `openAt`                               | sem teste                            |
| corrida da vaga            | a condição de versão em `DynamoOpenRequests.save`                 | sem teste                            |
| quem vê a mudança          | o filtro de `ListSuggestionChanges`                               | sem teste                            |
| marca repetida             | a condição de `markClosed`                                        | sem teste                            |
| registro grande vira falha | o `onFailure(RecordTooLarge.class)` de `AnswerSuggestion.ask`     | sem teste                            |

## O que o qa precisa cobrir (sem teste hoje)

- `requestStop`, `control` com parada, e `StopSuggestion` (dono, outra pessoa com e sem `suggestions:manage`, encerrada, chave desligada).
- `partsAfter` e `ReadSuggestionParts` (negativo, além da última, expirada).
- `OpenRequests`, `ReserveRequestSlot`, `ReleaseRequestSlot`, `DynamoOpenRequests`.
- `DynamoChangedSuggestions` (cursor inválido e vencido, item igual ao cursor, página cheia) e `ListSuggestionChanges`.
- `DynamoWorkspaceClosures`, `pendingIn` e `CloseWorkspaceSuggestions` (entrega repetida).
- `record_too_large` e `overrunMicros` pelo `AnswerBench`.
- `PartRecord`: ida e volta de cada tipo, com opcionais ausentes (o `DynamoSuggestionProgressTest` cobre seis tipos; é o ponto de maior risco).
- `create` grava `revision`, `gsi1pk` e `gsi1sk`; `append` e `conclude` os avançam.

## O que o entrypoint precisa registrar (não há aplicação ainda)

- Parada e cancelamento por outra pessoa: uma linha com quem parou (`StopReport.stoppedByAnotherPerson`).
- `overrunMicros > 0`: linha `ERROR` e medida.
- `record_too_large`: o adaptador já grava `suggestion_record_too_large`; falta a medida do desfecho.
- Vaga recusada, cursor vencido e sugestões encerradas por exclusão do espaço (o caso de uso devolve a contagem): linha e medida.
- Vaga que perde a corrida cinco vezes na liberação é deixada para o prazo, **sem registro**: falta decidir onde registrar.

## Pendências

1. **qa**: trocar `add` por reserva e liquidação em `InMemoryAssistance` e nos quatro testes de `DynamoSpendingTest`; depois o
   backend remove `Spending.add` e a marca de cobrança.
2. **Próximo passo do backend**: ligar `ReserveRequestSlot` a `RequestSuggestion` e `ReleaseRequestSlot` ao cancelamento e ao
   desfecho. Muda `RequestSuggestionTest` (`Ports`), `AnswerBench` e os testes de cancelamento.
3. **Marca na mesma transação**: `create` e a gravação das configurações **não** exigem a marca ausente; os testes atuais fixam
   `PutItem`. Precisa de teste novo do qa. Até lá, `isClosed` não é chamado por ninguém.
4. **DevOps**: a tabela do `assistance` não existe no Terraform. O `gsi1` é `gsi1pk`/`gsi1sk`, projeção `INCLUDE` de
   `personId`, `intent`, `revision`; TTL em `expiresAt`.
5. Sem raiz de composição: os casos de uso novos não são produzidos por `UseCases` (fora dos meus arquivos).
6. Os campos de estágio (`stage`, `stageTool`) não estavam no pedido e não foram feitos.
