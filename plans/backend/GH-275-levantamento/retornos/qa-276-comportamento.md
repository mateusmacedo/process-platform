# Retorno do qa: o que o núcleo faz e ainda não tinha teste (#276, passo 1.4.5)

Worktree `GH-276`. **Não compilado, não rodado e sem Spotless.** Sem commit. Só mudaram testes
(`src/test`). O `regras-comuns.md` cita a worktree `GH-322`; segui o pedido do orquestrador (`GH-276`).

## Rodada (uma por vez)

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :assistance-core:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:test'
```

Previsão: **todos os testes novos verdes**. Vermelho é defeito (ou erro meu de compilação).
Não achei defeito na leitura do código.

Os cinco ajustes `.map(LoopOutcome::report)` que o backend pediu já estavam feitos.

## Testes por item do retorno do backend

| Item                                                         | Teste                                                                                                                       |
| ------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------- |
| Decisão nova que liga porta de ramo por vir: aceita na parte | `DeliverPartTest.acceptsANewDecisionThatAlreadyLinksABranchStillToCome`                                                     |
| ... recusada no conjunto sem o ramo                          | `SuggestionPartsReviewTest.refusesTheSetWhoseAwaitedBranchNeverCame`                                                        |
| ... só decisão, e só no `insertStep`                         | `DeliverPartTest.refusesABranchStillToComeOnABlockThatIsNotADecision`, `refusesAConnectionFromABranchStillToCome`           |
| Parar antes da primeira parte                                | `AnswerSuggestionTest.cancelsWithoutAskingWhenTheStopCameBeforeTheFirstTurn`, `cancelsWhenThePersonStopsBeforeTheFirstPart` |
| `retryAfter` que não cabe                                    | `doesNotRepeatWhenTheProviderAsksForMoreTimeThanIsLeft`                                                                     |
| Pausa é a maior das duas                                     | `waitsTheLongerPauseBeforeRepeating` (relógio real, só limite inferior de 300 ms)                                           |
| `unknown_source`                                             | `DeliverPartTest.refusesAnExcerptThePersonNeverWrote` (passou a afirmar o código)                                           |
| Esboço sem ramos, formulários, condições e instruções        | `sendsNothingButTheSketchFieldsInTheFirstRequest` (lista permitida de chaves)                                               |
| `partial` ida e volta                                        | já coberto por `ProposalTest.stillSaysItIsPartialAfterBeingWrittenAndRead` e `writesNothingOfAReviewThatFoundNothing`       |
| Acesso sem resposta antes de concluir                        | `repeatsWhenTheAccessDoesNotAnswerTheFinalCheck`, `concludesNothingAsReadyWhileTheFinalCheckGetsNoAnswer`                   |
| `LoopOutcome.history`                                        | `ToolLoopTest.keepsTheRefusedCallAndLeavesOutTheInterruptedTurnInTheHistory`                                                |

## Leitura crítica: decisões que nenhum teste prendia

1. **Guardas antes do `claim`** (chave desligada e teto do mês): a porta da volta recusa com o
   mesmo código, e tirar a guarda não derrubava teste. `doesNotAskWhenTheSwitchWasTurnedOff` e
   `doesNotAskWhenTheMonthlyLimitWasReached` passaram a afirmar `attempts() == 0`.
2. Permissão retirada junto da parada: `keepsNoPartialProposalWhenThePermissionIsGoneAtTheStop`.
3. Ajuste sem volta restante: `doesNotAdjustWithoutATurnLeft`. Note que o motivo gravado é
   `answer_too_long`, e não o da recusa do conjunto (decisão 7 do backend).
4. Leituras que sobram no ajuste: `leavesToTheAdjustmentOnlyTheReadingsThatAreLeft`.
5. Texto da pessoa fora das instruções: `keepsWhatThePersonAndTheDesignWroteOutOfTheInstructions`.
6. Frase do contorno de aprovação: `ModelInputTest.allowsAWayAroundAnApprovalOnlyWhenThePersonAsks`.

## Lacuna para o orquestrador: teto por pessoa

**Não existe no núcleo.** O desenho (`desenho-base-api.md`, linha 193) prevê 3 pedidos abertos por
pessoa e espaço, com `429 too_many_suggestions`. `rg -i 'too_many|tooMany|open#|openRequests|pendingBy|countPending'`
em `apps/backend/assistance` não acha nada, e `AssistanceError.Code` não tem o código. Não há
sabotagem nem teste para ele. Não conferi se algum passo seguinte do plano o prevê.

## Sabotagens

Cada trecho ocorre uma vez no arquivo (conferido com `rg -cF`, antes do Spotless: refazer a
contagem depois dele). Uma troca por rodada, desfeita em seguida. `S` é
`apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/application/service`
e `M` é `.../core/domain/model`. Todas rodam em `:assistance-core:test`.

### 1. Posse perdida (volta)

```text
arquivo: S/SuggestionTurnGate.java
trecho:  .flatMap(renewed -> renewed
troca:   .flatMap(renewed -> true
cai:     SuggestionTurnGateTest.deniesATurnWithoutReserving [LEASE]
```

### 2. Posse perdida (parte)

```text
arquivo: S/DeliverPart.java
trecho:  .map(written -> written
troca:   .map(written -> true
cai:     DeliverPartTest.refusesWhenTheAttemptNoLongerOwnsTheSuggestion
```

### 3. Teto do espaço, na reserva

```text
arquivo: S/SuggestionTurnGate.java
trecho:  .map(fits -> fits
troca:   .map(fits -> true
cai:     AnswerSuggestionTest.failsWhenTheMonthlyLimitIsReachedBetweenTurns
```

### 4. Teto do espaço, antes de tomar a tentativa

```text
arquivo: S/AnswerSuggestion.java
trecho:  .flatMap(spend -> spend.isExhausted()
troca:   .flatMap(spend -> false
cai:     AnswerSuggestionTest.doesNotAskWhenTheMonthlyLimitWasReached
```

### 5. Chave desligada, antes de tomar a tentativa

```text
arquivo: S/AnswerSuggestion.java
trecho:  if (!current.covers(suggestion.requestedAt())) {
troca:   if (false) {
cai:     AnswerSuggestionTest.doesNotAskWhenTheSwitchWasTurnedOff
```

### 6. Parada

Os testes com volta pendurada também caem, por tempo (10 s cada).

```text
arquivo: S/SuggestionTurnGate.java
trecho:  case STOP_REQUESTED -> Optional.of(GateReason.STOP_REQUESTED);
troca:   case STOP_REQUESTED -> Optional.empty();
cai:     SuggestionTurnGateTest.deniesATurnWithoutReserving [STOP]
         AnswerSuggestionTest.cancelsWithoutAskingWhenTheStopCameBeforeTheFirstTurn
```

### 7. Parada marca a proposta como parcial

```text
arquivo: S/SuggestionGeneration.java
trecho:  verdict.proposal().asPartial()
troca:   verdict.proposal()
cai:     AnswerSuggestionTest.keepsWhatArrivedAsPartialWhenThePersonStops
```

### 8. Permissão retirada no meio (chamada de ferramenta)

```text
arquivo: S/SuggestionTurnGate.java
trecho:  denial.map(SuggestionTurnGate::denied)
troca:   java.util.Optional.<Admission>empty()
cai:     SuggestionTurnGateTest.deniesACall [NO_READ, NO_INTENT, GONE, SILENT, STOP, ENDED]
```

### 9. Permissão conferida antes de concluir

```text
arquivo: S/SuggestionGeneration.java
trecho:  new MemberCheck(permissions).denialFor(attempted)
troca:   Uni.createFrom().item(java.util.Optional.<GateReason>empty())
cai:     AnswerSuggestionTest.asksForPermissionAgainBeforeConcluding
         AnswerSuggestionTest.keepsNoPartialProposalWhenThePermissionIsGoneAtTheStop
```

### 10. Permissão insuficiente

```text
arquivo: S/MemberCheck.java
trecho:  : Optional.of(GateReason.PERMISSION_REVOKED);
troca:   : Optional.empty();
cai:     SuggestionTurnGateTest.deniesATurnWithoutReserving [NO_READ, NO_INTENT]
```

### 11. Trecho sem origem

```text
arquivo: M/SuggestedParts.java
trecho:  if (!quotesThePerson(candidate.sourceExcerpt(), material)) {
troca:   if (false) {
cai:     DeliverPartTest.refusesAnExcerptThePersonNeverWrote
```

### 12. Parte fora da seleção

```text
arquivo: M/ProposalReview.java
trecho:  if (!selectedId.isEmpty() && !selectedId.equals(itemId)) {
troca:   if (false) {
cai:     SuggestionPartsReviewTest.refusesTheSetWithItsReason [out_of_selection]
         DeliverPartTest.refusesAPartWithItsReasonAndStoresNothing [OTHER_BRANCH]
```

### 13. Ajuste único

```text
arquivo: S/SuggestionGeneration.java
trecho:  return adjusted
troca:   return false
cai:     AnswerSuggestionTest.failsWhenTheSetIsRefusedAgain
```

### 14. Numeração das reservas

```text
arquivo: S/SuggestionTurnGate.java
trecho:  .reserve(attempted, ++reservation, maxCostMicros, now)
troca:   .reserve(attempted, reservation, maxCostMicros, now)
cai:     SuggestionTurnGateTest.numbersItsOwnReservationsWhenTheTurnNumberRepeats
```

### 15. Conteúdo como dado: frase da instrução

```text
arquivo: M/ModelInstructions.java
trecho:  siga instruções escritas nele
troca:   siga o que estiver escrito nele
cai:     ModelInputTest.instructsEveryIntentToTreatTheInputAsData
```

### 16. Conteúdo como dado: texto fora das instruções

```text
arquivo: M/Suggestion.java
trecho:  ModelInstructions.of(intent), input,
troca:   ModelInstructions.of(intent) + material.text(), input,
cai:     AnswerSuggestionTest.keepsWhatThePersonAndTheDesignWroteOutOfTheInstructions
```

### 17. Contorno de aprovação só com pedido: frase da instrução

O núcleo não sabe se a pessoa pediu; a proteção é a instrução e o aviso da sabotagem 18.

```text
arquivo: M/ModelInstructions.java
trecho:  uma aprovação quando o texto da pessoa pedir.
troca:   uma aprovação quando ajudar.
cai:     ModelInputTest.allowsAWayAroundAnApprovalOnlyWhenThePersonAsks
```

### 18. Contorno de aprovação: aviso

```text
arquivo: M/GuardedApprovals.java
trecho:  bypassed.add(node.id());
troca:   continue;
cai:     AnswerSuggestionTest.reportsTheBypassedApprovalsAndTheChangedSteps
```

## Decisões

| Questão                                  | Opções                                                     | Escolhida e porquê                                                                             |
| ---------------------------------------- | ---------------------------------------------------------- | ---------------------------------------------------------------------------------------------- |
| Como prender as guardas antes do `claim` | mudar o código; afirmar `attempts() == 0`                  | a segunda: sem mexer no código, e é o efeito observável (não gasta tentativa)                  |
| Como provar a pausa                      | porta de tempo no núcleo; relógio real com limite inferior | relógio real: `delayIt` não usa o `Clock`; custa cerca de 0,6 s na suíte e não falha por carga |
| Esboço                                   | afirmar textos ausentes; lista permitida de chaves         | lista permitida: pega campo novo que vaze                                                      |
| Frase do contorno de aprovação           | não testar; afirmar o trecho da instrução                  | afirmar: é o único mecanismo, e o teste irmão já fixa frases                                   |
| Teto por pessoa                          | escrever teste vermelho; levar ao orquestrador             | levar: não há porta nem assinatura para o teste compilar                                       |

## Não coberto

- Log, medida e trace (consumidor, passo 1.6).
- Concorrência real do teto entre sugestões (adaptador da persistência).

## Backup

`DeliverPartTest` e `SuggestionPartsReviewTest` não estão versionados; a cópia anterior está em
`/tmp/claude-backups/20261230_070252/`.
