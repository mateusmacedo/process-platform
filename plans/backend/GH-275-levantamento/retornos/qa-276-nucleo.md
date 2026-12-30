# Retorno do qa: testes do núcleo da sugestão sobre o laço (#276, passo 1.4.5)

**Não compilado, não rodado e sem Spotless.** Nada commitado. Só mudou
`apps/backend/assistance/core/src/test`.

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:test'
```

O `jacocoTestCoverageVerification` não serve de critério nesta rodada (vermelho).

## Arquivos

| Situação       | Arquivos (em `core/src/test/java/dev/processplatform/assistance/core/`)                                                                                                    |
| -------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Testes novos   | `application/service/`: `SuggestionTurnGateTest`, `DeliverPartTest`, `ReadToolsTest`; `domain/model/SuggestionPartsReviewTest`                                             |
| Dublês novos   | `application/service/`: `ScriptedTurns`, `InMemoryProgress`, `InMemoryReservations`, `FakePermissions`, `FakeTools`, `AnswerBench`, `AnswerFixtures`; `domain/model/Parts` |
| Reescrito      | `application/service/AnswerSuggestionTest`                                                                                                                                 |
| Ajustados      | `domain/model/SharedDesignTest`, `domain/model/ProposalTest`                                                                                                               |
| Para a lixeira | `application/service/ScriptedAnswers` (só servia à porta antiga)                                                                                                           |

## O que deve dar hoje

**Verde (guardas antes do `claim`, que já funcionam):** em `AnswerSuggestionTest`,
`leavesAloneTheSuggestion...`, `givesUpTheAttempt...`, `doesNotAskWhenTheSwitch...`,
`doesNotAskWhenTheMonthlyLimit...`, `endsASuggestionPastItsDeadline...`,
`endsTheSuggestionWhoseLastAttempt...`, `changesNothingInASuggestion...`,
`reportsNothing...`. Em `SharedDesignTest`, os testes antigos e os casos `DESCRIBE_PROCESS` e
`EDIT_BRANCH` de `sendsOnlyTheSketchInAnyRequest`. Em `ProposalTest`, os antigos.

**Vermelho na asserção, e por quê:**

| Testes                                                                 | Hoje                                                                                                     |
| ---------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| Demais de `AnswerSuggestionTest`                                       | `not_implemented`: nada é chamado, reservado nem gravado                                                 |
| `SuggestionTurnGateTest`                                               | a porta admite tudo, não reserva, não liquida e `interrupted` nunca termina (o teste espera 2 s e falha) |
| `DeliverPartTest`                                                      | devolve mapa vazio, sem `seq`, sem recusar e sem gravar                                                  |
| `ReadToolsTest`, `SharedDesignTest.readsNothingOfWhatIsOutsideTheList` | mapa vazio: falta o campo permitido                                                                      |
| `sendsOnlyTheSketch...` nos 3 casos `EDIT_FIELD`                       | o pedido ainda leva a regra do campo                                                                     |
| `AnswerSuggestionTest.sendsTheSketch...`                               | nenhum pedido                                                                                            |
| `SuggestionPartsReviewTest`                                            | `reviewParts` recusa tudo com `out_of_contract`                                                          |
| `ProposalTest.stillSaysItIsPartial...`                                 | `asPartial` devolve a própria proposta                                                                   |

## Troca de código que derruba cada proteção

| Proteção                                              | Troca                                                                        | Teste que cai                                                                          |
| ----------------------------------------------------- | ---------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| Reserva antes e liquidação depois                     | não chamar `reserve` ou `settle`                                             | `reservesBeforeEachTurn...`, `settlesWhatTheTurnReallyCost`                            |
| Numeração própria da reserva (decisão 4)              | usar o `turn` da lib                                                         | `numbersItsOwnReservations...`, `sendsTheRefusalAndTheWholeHistory...`                 |
| Sem liquidar volta quebrada                           | liquidar com zero                                                            | `keepsCountingTheReservation...`                                                       |
| Continuar das partes gravadas                         | não ler `parts`, ou recomeçar o `seq`                                        | `continuesFromTheParts...`, `repeatsAfterTheFailure...`                                |
| Posse                                                 | ignorar `renew` ou `append` falsos                                           | `leavesTheOutcomeToTheOwner...`, `refusesWhenTheAttemptNoLongerOwns...`                |
| Permissão antes da volta, da ferramenta e do desfecho | tirar uma das três consultas; aceitar sem `processes:read`                   | `asksForPermission...`, `stopsTheParts...`, `asksForPermissionAgain...`, `deniesACall` |
| Histórico no ajuste (entradas 82 e 87)                | mandar só as partes, ou reconstruir pelas chamadas admitidas                 | `sendsTheRefusalAndTheWholeHistory...` (chamada a ferramenta desconhecida)             |
| Uma só correção                                       | rodar até aceitar                                                            | `failsWhenTheSetIsRefusedAgain`                                                        |
| Limites que sobraram                                  | limites cheios na segunda execução                                           | `correctsOnlyWithinTheLimitsThatAreLeft`                                               |
| Contexto com os resultados                            | medir só o `input`                                                           | `countsWhatTheReadingsReturned...`                                                     |
| Parada e cancelamento                                 | ignorar `control`; gerar de novo depois de parar; gravar depois de cancelada | os testes `...Stops...` e `writesNothingAfterTheCancellation...`                       |
| Lista de campos                                       | ler o desenho sem o recorte, ou mandar o desenho inteiro                     | `readsNothing...`, `sendsOnlyTheSketch...`                                             |
| Sem corte na leitura                                  | truncar                                                                      | `refusesAReadingThatIsTooLong...`                                                      |
| Relatório sem texto                                   | pôr parte ou pedido no relatório                                             | `countsWhatTheLoopDidAndCarriesNobodysText`                                            |

## Defeitos e lacunas do contrato

1. **Conferência por parte e `insertStep` (provável defeito).** O desenho (3.2) pede a ordem
   "criar, ligar, ..., ramos", mas `insertStep` de uma decisão cita a porta de um ramo que ainda
   não existe (`ProposedDesign.insertStep`). Conferida parte a parte, seria recusada. Os testes não
   fixam a regra (o caso do desvio de aprovação semeia as partes). Falta decidir.
2. **Parar antes de qualquer parte:** o conjunto vazio é recusado (`saysNothing`), então daria
   falha `out_of_contract`, e não `cancelled`. Não testado.
3. **`retryAfter` que não cabe no prazo:** "retryAfter se maior e couber no prazo" não diz se não
   repete ou se repete com a pausa curta. Não testado.
4. **Código da recusa por `sourceExcerpt`:** não definido; o teste só exige a recusa.
5. **Esboço:** se o backend reduzir o próprio `ModelInput.of` (e não só o `turnRequest`), caem os
   testes antigos `sharesEveryInstruction...` e `sharesOnlyWhatComes...` do `SharedDesignTest`, que
   leem o `ModelInput` direto. Precisariam passar a ler pelas ferramentas.
6. **Convenção:** o `build.gradle` do `core` manda os dublês para `src/testFixtures`, e o pedido
   limitou a `src/test`. Os novos ficaram em `src/test`; `InMemoryAssistance` não mudou. Quando a
   persistência e o consumidor precisarem deles, devem ser movidos (`InMemoryProgress`,
   `InMemoryReservations`, `FakePermissions`).

## Não coberto

- Decoradores das ferramentas, nomes reais e tradução de argumentos (consumidor). `FakeTools` usa
  `read_step` e `deliver_part` sobre `ReadStepDetail` e `DeliverPart`.
- Log, medida e trace (consumidor, passo 1.6).
- Concorrência real do teto entre sugestões (é do adaptador da persistência).
- O retorno de `ToolLoop.execute`: o laço é exercido só por `AnswerSuggestion.execute`.
- Ligação para bloco ainda inexistente e tipo de parte pela seleção de bloco, além dos casos de
  `DeliverPartTest`.

## Decisões

1. **Dublês.** a) estender `InMemoryAssistance` em `testFixtures`: fora do limite; b) classes novas
   em `src/test` que consultam o estado dele. Escolhida: b.
2. **Pedido ao modelo sem traço nenhum.** O teste antigo exigia a regra do próprio campo no pedido;
   pelo desenho 2.2, regras saem só pelas leituras. a) manter; b) pedido sem traço, e a regra
   exigida nas leituras. Escolhida: b.
3. **Recusa do ajuste.** a) `input.refusal` contém o motivo; b) é igual ao código
   (`unknown_data`). Escolhida: b; se o backend quiser outra forma, ajusto.
4. **Conjunto recusado no teste do ajuste.** a) só entendimento (`out_of_contract`); b) parte ruim
   semeada (`unknown_data`), que o esqueleto não devolve por acaso. Escolhida: b.
5. **Nova tentativa do fornecedor.** Mantive `attempts` = 2 e `retriedAfter` com o motivo, como o
   teste antigo. No ajuste, não afirmo `attempts` nem `retriedAfter`, que o contrato não define.
6. **`input.parts`.** Afirmo só o tamanho da lista, porque o formato não está definido.
