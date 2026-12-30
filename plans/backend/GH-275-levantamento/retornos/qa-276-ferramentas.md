# Retorno do qa: testes que falham das ferramentas de leitura (#276, passo 1.4.5)

**Não compilado nem rodado.** Gradle cabe a quem orquestra. As falhas esperadas abaixo saem da leitura dos corpos mínimos, e não de uma rodada.

Para rodar, na worktree `GH-276`, um de cada vez e pela trava:

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :inference:test'
```

## Arquivos (novos, em `packages/inference/src/test/java/dev/processplatform/inference/`)

| Arquivo                               | Testes                                            |
| ------------------------------------- | ------------------------------------------------- |
| `LoopFakes.java`                      | porta da volta, controle e ferramentas falsas     |
| `ToolLoopTest.java`                   | 21 (ordem, dinheiro, entrega uma a uma)           |
| `ToolLoopRefusalTest.java`            | 15 (casos difíceis, injeção, relatório sem texto) |
| `DeterministicTurnInferenceTest.java` | 11                                                |
| `TurnInferenceByProviderTest.java`    | 4                                                 |
| `domain/model/LoopValuesTest.java`    | 2                                                 |

Total: 53. Nenhum `testFixtures` (a lib não tem o plugin). Os testes antigos não mudaram.

## Devem falhar, e por qual asserção

**Verdes de nascença: nenhum** (por leitura; confirme na rodada: a lista de falhas tem de ter os 53).

| Grupo                                                                                                                                                                                                  | Falha esperada com o corpo mínimo                                                                                                                |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| `ToolLoopTest`, testes que emitem à mão (`deliversEach…`, `runsOne…`, `letsTheFailure…`, os dois `keepsTheReservation…`, `cancels…` (2), `runsNoQueued…`, `stopsWithoutRunning…`)                      | "a volta não foi pedida ao modelo"                                                                                                               |
| `ToolLoopTest`, negação, reserva e relatório (`sendsNothing…` (3), `reserves…`, `reports…`, `offers…`, `numbers…`, `onlyReserves…`, `stopsWithoutANewTurn…`, `keepsWhatWasDelivered…`, `settles…` (2)) | diário, voltas ou chamadas vazios; `FINISHED` onde se espera `GATE`/`PROVIDER`; `awaitFailure` recebe item                                       |
| `ToolLoopRefusalTest`                                                                                                                                                                                  | `calls` vazio ou `FINISHED` onde se espera outro fim; `refusesTwoTools…`: nada é lançado                                                         |
| `DeterministicTurnInferenceTest`                                                                                                                                                                       | volta vazia ("a volta saiu vazia" ou contagem); teto `0` em vez de `900`; a pausa longa termina na hora; "o laço não está ouvindo a interrupção" |
| `TurnInferenceByProviderTest`                                                                                                                                                                          | lista vazia e "a volta não foi pedida ao modelo"                                                                                                 |
| `LoopValuesTest`                                                                                                                                                                                       | nada é lançado                                                                                                                                   |

`LoopValuesTest.refusesLimitsOutOfRange` para na primeira linha: as demais só são provadas no verde.

## Sabotagem que prova cada proteção (no código verde)

| Sabotagem                                                                            | Teste que fica vermelho                                                  |
| ------------------------------------------------------------------------------------ | ------------------------------------------------------------------------ |
| Chamar `turn` sem esperar o `admitTurn`                                              | `sendsNothingToTheProviderBeforeTheReservationIsDone`                    |
| Coletar a volta inteira antes de rodar as ferramentas                                | `deliversEachPartAsItArrivesAndNotAtTheEnd`                              |
| `merge` no lugar de concatenar as chamadas                                           | `runsOneCallAtATime…`                                                    |
| Liquidar antes de as ferramentas terminarem                                          | `runsOneCallAtATime…`, `reservesCallsDelivers…`                          |
| Não esperar a liquidação                                                             | `onlyReservesTheNextTurn…`, `stopsWithoutANewTurnWhenTheSettlementFails` |
| Liquidar com `NONE` quando a volta não tem fim, quebra, é interrompida ou abandonada | os dois `keepsTheReservation…`, `cancelsTheTurn…` (2)                    |
| Virar falha de ferramenta em recusa ao modelo                                        | `letsTheFailureOfAToolThrough…`                                          |
| Interrupção sem cancelar a assinatura                                                | `cancelsTheTurnAndKeepsTheReservationWhenInterrupted`                    |
| Não chamar `admitCall`                                                               | `stopsWithoutRunningTheCall…`, `keepsReadContentOutOfTheInstructions…`   |
| Concatenar resultado nas instruções ou na entrada                                    | `keepsReadContentOutOfTheInstructions…`                                  |
| Pôr o nome pedido, o `callId` ou o caminho do campo no relatório                     | `reportsNoText…`, `refusesAnUnknownTool…`                                |
| Aceitar campo a mais                                                                 | `keepsReadContent…` (`workspaceId`)                                      |
| Não contar recusa no limite                                                          | `countsARefusedReadInTheLimit`, `countsAnUnknownToolAsARead`             |
| Contar `call_limit_reached` como recusa seguida                                      | `doesNotCountTheCallLimit…`                                              |
| Não zerar a conta após atendida                                                      | `startsCountingAgain…`                                                   |
| Roteador sem prazo, ou que inventa `TurnEnded` no prazo                              | `cutsTheTurnAtItsTimeout…`                                               |

## Decisões

| Questão                                               | Opções                                              | Escolhida e porquê                                                                                                                                                                             |
| ----------------------------------------------------- | --------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Tempo                                                 | agendador falso global; espera real                 | nenhuma das duas: eventos emitidos à mão; prazo só contra o que nunca responde (leitura 50 ms, volta 500 ms), então a carga não muda o resultado. O agendador global afetaria os outros testes |
| Falsos                                                | `testFixtures`; `src/test`                          | `src/test`: o `build.gradle` não aplica `java-test-fixtures` e está fora do meu escopo                                                                                                         |
| Transmissão que falha (`Multi` com erro)              | exigir `PROVIDER`; exigir falha; aceitar as duas    | aceitar as duas: o contrato não diz. Exigido: não liquidar, não abrir volta, parte entregue fica. **Quem orquestra decide**                                                                    |
| `PART_LIMIT` e `REPEATED_REFUSALS`: liquidar a volta? | exigir; proibir; não afirmar                        | não afirmar: o contrato não diz, e as duas formas preservam o teto                                                                                                                             |
| Faixa dos limites                                     | exigir `reads`/`parts` > 0; aceitar 0; só negativos | só negativos em `reads`/`parts` (e 0 em voltas, recusas e prazo): ver contradição abaixo                                                                                                       |
| `reads`/`parts` do relatório com recusas              | afirmar; não afirmar                                | não afirmar: o contrato não diz se a recusada entra na contagem                                                                                                                                |

## Para quem orquestra

1. **Contradição** (retorno do backend): "o passo verde valida limites positivos" contra "a entrega seguinte chama `execute` com os limites que sobraram". Sobrando 0 leituras ou 0 partes, o construtor lançaria. Recomendo aceitar 0 em `reads` e `parts`.
2. **Exigência nova dos testes** sobre o contrato: nenhuma chamada enfileirada roda depois da interrupção (`runsNoQueuedCallAfterTheInterruption`); vem do desenho 2.1 ("não grava mais partes").
3. O relatório de decisões fica por sua conta (fora do meu escopo).

## Não coberto

- "Chegam uma a uma" é provado no laço com emissão à mão; o determinístico com pausa curta entre eventos não é medido, só a retenção (pausa de 1 h).
- Prazo do roteador como prazo da volta inteira, e não por item: um prazo por item também passaria.
- Ferramenta `PART` sem prazo de leitura.
- Cancelamento no fornecedor (`StreamingHandle`): adaptadores são da #277.
- `intent`, `selection.nodeId` e a falta de diferença de maiúsculas no `when` do roteiro de voltas.
- Cobertura não medida.
- Gravação condicional da parte, posse, reserva na tabela e o ajuste no fim (decisão 82): são do `assistance-core`.
- Observabilidade: a lib não tem logger; o que sai em log e medida se prova no serviço.
