# Retorno do qa: testes da persistência da sugestão (#276, passo 1.6, parte do dado)

**Não compilado, não rodado e sem Spotless.** Nada commitado. Só mudou
`packages/assistance-persistence/src/test`. A conferência foi só por leitura.

## Antes de rodar: o backend entrega as assinaturas

Sem elas o pacote de testes inteiro **não compila**, inclusive os testes antigos.

| Classe existente    | Precisa passar a implementar | Construtor (o mesmo de hoje)       |
| ------------------- | ---------------------------- | ---------------------------------- |
| `DynamoSuggestions` | `SuggestionProgress`         | `(dynamo, table, clock)`           |
| `DynamoSpending`    | `SpendReservations`          | `(dynamo, table, limit, disputes)` |

Depois das assinaturas (sem comportamento), para ver o vermelho:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-persistence:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-persistence:test'
```

## Arquivos

| Situação | Arquivos (em `src/test/java/dev/processplatform/assistance/persistence/`)           |
| -------- | ----------------------------------------------------------------------------------- |
| Novos    | `DynamoSuggestionProgressTest`, `DynamoSpendReservationsTest`, `DynamoItemSizeTest` |
| Apoio    | `SampleParts`, `TableExpressions` (aplica a escrita capturada a um item)            |
| Alterado | `MockedDynamo` (ganhou `pages` e `queries`)                                         |

Não há `src/testFixtures`: o pacote não tem o plugin, e nada daqui é usado por outro projeto.

## Teste, falha esperada e sabotagem

A falha esperada é a de **depois das assinaturas**, supondo que elas devolvam `null` ou lancem
`UnsupportedOperationException`: todos os testes de `append`, `parts`, `renew`, `control`,
`reserve` e `settle` falham por isso. A coluna diz o que o teste cobra.

| Teste                                                   | O que falta hoje                                                | Sabotagem que o derruba                                                |
| ------------------------------------------------------- | --------------------------------------------------------------- | ---------------------------------------------------------------------- |
| `writesEachPartAsItsOwnItemThatMustNotExist`            | item `…#PART#…` com `attribute_not_exists`                      | gravar a lista de partes no item da sugestão, ou tirar a condição      |
| `writesThePartOnlyWhileTheAttemptHolds…`                | `Update` da sugestão na mesma transação                         | gravar a parte sem conferir estado, tentativa ou renovar a posse       |
| `keepsThePartsInTheOrderOfTheSequence`                  | chave ordenável                                                 | `seq` sem zeros à esquerda (2 e 10)                                    |
| `doesNotWriteTheSamePartTwice`                          | condição recusada vira `false`                                  | chave com identificador aleatório; repetir a transação recusada        |
| `writesNothingForWhoeverLostTheLease` (2)               | `false`, sem repetir                                            | engolir a recusa como `true`                                           |
| `triesThePartAgainWhenAnotherWrite…`                    | repetir em `TransactionConflict`                                | tratar o conflito como recusa, ou deixar subir                         |
| `keepsThePartAsLongAsTheSuggestion`                     | `expiresAt` + 1 dia                                             | parte sem `expiresAt` ou com outro prazo                               |
| `readsBackEveryKindOfPartAcrossThePages…`               | os seis tipos em ida e volta, duas páginas, leitura consistente | ignorar `lastEvaluatedKey`; esquecer `replaces`, `reason` ou o exemplo |
| `findsNoPartBeforeTheFirst`                             | lista vazia                                                     | devolver nulo                                                          |
| `renewsTheLease…` e `doesNotRenew…`                     | escrita condicionada                                            | renovar sem condição; devolver sempre `true`                           |
| `saysThatThePendingSuggestionIsRunning`                 | `RUNNING`, leitura consistente                                  | leitura eventual                                                       |
| `saysThatNothingElseIsWritten…` (3) e `…IsGoneHasEnded` | `ENDED`                                                         | olhar só se o item existe                                              |
| `reservesTheCeilingAndRecordsTheCallTogether`           | mês e `CALL` numa transação                                     | duas escritas soltas                                                   |
| `letsTheTableRefuseWhatNoLongerFits…`                   | folga = limite menos teto na condição                           | ler o gasto e decidir em memória                                       |
| `refusesTheSecondOfTwoReservations…` (2)                | recusa vira `false`, sem repetir                                | ignorar a recusa                                                       |
| `refusesACeilingThatNoMonthHolds…`                      | `false` sem escrever                                            | omitir a conferência de folga negativa (o mês vazio passaria)          |
| `triesAgainWhenAnotherAnswerReserves…`                  | repetir e registrar a disputa                                   | sem repetição ou sem `WriteDisputeLines`                               |
| `keepsOneRecordForEachCallOfEachAttempt`                | chave por tentativa e chamada                                   | tirar um dos dois da chave                                             |
| `keepsTheCallAsLongAsTheSuggestion…`                    | `CALL` 1 dia, mês 400 dias                                      | prazo trocado ou ausente                                               |
| `countsAsSpentTheReservationThatWasNeverSettled`        | `of` soma o reservado                                           | `of` lendo só o gasto liquidado                                        |
| `returnsTheDifferenceToTheMonthOfTheReservation`        | mês da reserva, saldo = custo real                              | usar o `at` da liquidação; somar o custo sem devolver o teto           |
| `countsTheSettlementOnlyOnce` (2)                       | `CALL` condicionado a aberto                                    | tirar a condição; deixar a recusa virar erro                           |
| `refusesA…ThatDoesNotFitInAnItem` (3)                   | erro com "400 KB" antes da escrita                              | medir em caracteres, ou deixar o DynamoDB recusar                      |

## Portas e assinaturas que faltam (não inventei)

| O quê           | Assinatura que falta                                                                                   | Onde e por quê                                                                                                                                                                              |
| --------------- | ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Parar           | `Uni<Boolean> requestStop(WorkspaceId, SuggestionId)` (nome a decidir)                                 | `SuggestionProgress` ou `Suggestions`: `control` lê `STOP_REQUESTED` e nada o grava. O caso de uso de parar também não existe. **Não há teste de `STOP_REQUESTED`**                         |
| `afterPart`     | `Uni<List<SuggestionPart>> parts(WorkspaceId, SuggestionId, int afterPart)`                            | `SuggestionProgress`: o desenho (3.2) pede a retomada; hoje dá para filtrar no núcleo, sem poupar leitura                                                                                   |
| Pedidos abertos | porta nova, por exemplo reservar e liberar vaga por `(workspace, person, id, deadline)`                | núcleo: `OPEN#<pessoa>`, teto 3, escrita por versão. **Sem teste**                                                                                                                          |
| `gsi1`          | porta de leitura `changes(WorkspaceId, cursor)` e, se o painel usa `revision`, o campo dela e da etapa | núcleo: nem `Suggestion` nem as portas têm `revision` ou `stage`. **Sem teste**                                                                                                             |
| Marca do espaço | porta que grava `CLOSED` e encerra as abertas                                                          | núcleo, consumidor de `workspace.deleted.v1`. **Sem teste**: a forma dos outros serviços não está nesta worktree (o desenho, seção 0, diz que só existe na GH-322), e não li outra worktree |

A projeção do `gsi1` (sem pedido, partes nem texto) é do Terraform, e não deste pacote.

## Decisões

1. **Onde as portas novas entram.** Opções: classes novas, com nome que o backend escolheria;
   estender `DynamoSuggestions` e `DynamoSpending`. **Escolhida**: estender, porque são o mesmo item
   e o mesmo mês, e os construtores já existem. Se o backend separar as classes, muda só o campo
   dos testes. Fonte: desenho 4.1 e 4.4.
2. **Técnica.** Opções: Mockito com asserção de requisição, como a `run-persistence`; dublê que
   avalia condições. **Escolhida**: Mockito, com ida e volta pelos itens capturados.
3. **Nomes de atributo.** Opções: fixar `committed`/`spent` (desenho 4.1); fixar `spentMicros`
   (código de hoje); não fixar. **Escolhida**: não fixar, porque as duas fontes se contradizem. O
   teste fixa só as chaves `pk`/`sk` do desenho, `expiresAt` e os valores.
4. **O que `Spending.of` soma.** Opções: só o liquidado; o reservado também. **Escolhida**: o
   reservado também, por "reserva não desfeita é gasto" (desenho 4.4) e pelo pedido. A porta não
   diz isso: **o javadoc de `Spending` precisa passar a dizer**.
5. **Tipo do erro de 400 KB.** Opções: criar código em `AssistanceError`; reusar
   `context_too_large`; cobrar só `RuntimeException` com "400 KB" na mensagem. **Escolhida**: a
   terceira. **A definir pelo backend ou por quem orquestra**: o código que a pessoa recebe.
6. **Ordem das escritas na transação.** Opções: fixar a posição; aceitar qualquer. **Escolhida**:
   qualquer, com as recusas testadas nas duas posições.
7. **Testes antigos.** Opções: reescrever os de `add` e o `readsWhatTheMonthAlreadySpent`;
   deixar. **Escolhida**: deixar. `Spending.add` ainda está na porta (entrada 87). Quando ele sair,
   os testes de `add` saem, e o que lê `spentMicros` acompanha o nome que o backend adotar.

## O que o mock não prova

- A atomicidade real de duas reservas simultâneas: só a forma da condição e a reação à recusa.
  A prova é no Floci (quem orquestra).
- A validade das expressões no DynamoDB.
- `TableExpressions` só entende `SET a = v`, `ADD a v` e `REMOVE`. Se o backend usar
  `if_not_exists` ou soma no `SET` para o gasto do mês, os três testes que leem o mês de volta
  precisam de ajuste no apoio, e não no código.

## Para quem orquestra e outros papéis

- Falta teste (e dono) para o sinal de custo real acima do reservado (desenho 4.4: medida e log
  `ERROR`): o desenho não diz se é do adaptador ou do núcleo. A linha de disputa da reserva está
  coberta.
- As `regras-comuns.md` citam a worktree GH-322; segui a sua mensagem (GH-276).
