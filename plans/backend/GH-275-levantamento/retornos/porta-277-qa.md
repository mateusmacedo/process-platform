# GH-277: retorno do qa (suíte de contrato da porta, passo P3)

**Nada foi compilado nem rodado.** Nenhum Gradle, `nx`, `javac`, JUnit nem Spotless. Assinaturas e casamento dos roteiros foram conferidos só por leitura. Nenhum arquivo de produção foi editado.

## Arquivos (todos novos, em `packages/inference/src`)

- `testFixtures/java/dev/processplatform/inference/TurnInferenceContract.java`: C1 a C12.
- `test/java/dev/processplatform/inference/DeterministicTurnInferenceContractTest.java`
- `test/java/dev/processplatform/inference/ToolLoopContinuationTest.java`
- `test/java/dev/processplatform/inference/domain/model/TurnContinuationValuesTest.java`

O `java-test-fixtures` já está no `build.gradle` (backend).

## Como o adaptador usa o contrato

Estende `TurnInferenceContract` e monta quatro respondedores: `calling(calls)`, `ending(status)`, `callingAfterReading(texto, chamada)` e `pausingAfter(chamada)`. No último, a pausa entre a chamada e o fim tem de ser menor que 900 ms, para um cancelamento ignorado aparecer. `provider()` é sobrescrito pela OpenAI. O Javadoc de cada método diz o que o cenário entrega.

## Decisões

### 1. Forma do cenário

- **Opções**: (a) quatro métodos abstratos que devolvem um `TurnInference`, com pedidos e asserções no contrato; (b) um método abstrato por caso, doze; (c) a subclasse monta também o pedido.
- **Escolhida**: (a).
- **Porquê**: "a subclasse só monta o cenário" (pedido, item 1). Os parâmetros usam `ScriptedCall`, que já existe em `main`.

### 2. C4: como provar que o resultado chega como dado

- **Opções**: (a) respondedor que só pede a segunda chamada se leu o texto, com o caso negativo; (b) a subclasse expõe o que recebeu.
- **Escolhida**: (a).
- **Porquê**: é comportamento observável pela porta. No determinístico é o `afterReading`; no adaptador, o `FakeProvider` condiciona a resposta ao corpo do pedido. Em (b), o determinístico só devolveria o que o próprio teste passou.

### 3. Visibilidade

- **Opções**: (a) classe e métodos de teste `public`; (b) pacote.
- **Escolhida**: (a).
- **Porquê**: os adaptadores ficam em outro projeto e pacote (`inference-langchain4j`), e método de pacote não é herdado fora dele. Não há outra suíte de contrato no repositório para copiar (busca por `abstract class \w+Contract` sem resultado). Se o Sonar apontar `java:S5786`, não conferido.

### 4. Arquivos novos em vez de acrescentar aos existentes

- **Opções**: (a) `ToolLoopContinuationTest` e `TurnContinuationValuesTest`; (b) acrescentar em `ToolLoopTest` e `InferenceValuesTest`.
- **Escolhida**: (a).
- **Porquê**: assunto próprio, sem tocar teste que já passa.

### 5. "O ajuste vai sem continuação"

- **Opções**: (a) registrar o teste que falta em `assistance/core`; (b) editar o teste lá.
- **Escolhida**: (a).
- **Porquê**: `apps/backend/assistance/core` está fora dos meus arquivos exclusivos. Aqui só se prova que o construtor de um argumento não leva continuação.

## Falta, de outro dono de arquivo

Em `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/AnswerSuggestionTest.java`, no teste que já olha `adjusting.history()` (perto da linha 342):

```java
assertEquals(1, adjusting.history().size());
assertNull(adjusting.history().get(0).continuation());
```

Para provar o descarte, as voltas roteirizadas antes do ajuste precisam terminar com uma continuação não nula (`TurnEnded` de 4 argumentos). Sem isso a asserção passa de qualquer jeito. Sabotagem: não há de uma linha que ponha a continuação ali, porque `LoopOutcome` não a carrega (`SuggestionGeneration.java`, `adjust`).

## Falha esperada antes da implementação e sabotagem

**Contrato (C1 a C12)**: usa só a API antiga, então é caracterização e passaria no determinístico antes da implementação. A falha só existe nos adaptadores, que ainda não foram escritos. Sabotagens em `DeterministicTurnInference.java`:

| Teste                                            | Sabotagem de uma linha                                                              |
| ------------------------------------------------ | ----------------------------------------------------------------------------------- |
| `deliversTheWholeCall...` (C1)                   | `call.arguments()` por `Map.of()` no `new ToolCall`                                 |
| `deliversTwoCalls...` (C2)                       | tirar `+ (events.size() + 1)` do `callId`                                           |
| `endsSuccessfullyWithoutCalls` (C3)              | `turn.status()` por `TurnStatus.REFUSED`                                            |
| `givesTheResult...`, `givesTheRefusal...` (C4)   | em `wasRead`, `anyMatch` por `allMatch`                                             |
| `doesNotReact...` (C4)                           | em `wasRead`, `expected.isEmpty()` por `true`                                       |
| `reportsARefusal...` (C5)                        | `turn.usage()` por `NO_COST`                                                        |
| `reportsATruncated...`, `...OutOfShape` (C6, C7) | `turn.status()` por `TurnStatus.COMPLETED`                                          |
| C8, C9, C10                                      | `turn.usage()` por `new InferenceUsage(MODEL_VERSION, 1, 1, 1)`                     |
| `neverChargesMore...` (C11)                      | `maxCostMicros` devolve `0`                                                         |
| `stopsWithoutAnEnd...` (C12)                     | em `paced`, `pause.isZero()` por `true` (prova a pausa; o cancelamento é do Mutiny) |

**Laço e valores**: antes de qualquer assinatura, falham por compilação (`TurnContinuation`, `TurnEnded` de 4 argumentos, `cacheReadTokens`). Com a assinatura e sem comportamento, a falha é a da coluna do meio.

| Teste                                            | Falha sem o comportamento        | Sabotagem de uma linha                                                                                        |
| ------------------------------------------------ | -------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `givesEveryContinuationBack...`                  | `assertSame` com `null`          | `LoopRun.proceed`: `ended.continuation()` por `null`                                                          |
| `goesOnWithATurn...`                             | idem                             | a mesma                                                                                                       |
| `asksTheCeiling...`                              | `NullPointerException` ao somar  | a mesma                                                                                                       |
| `...HandsBackToBeRecorded`                       | passa (guarda)                   | nenhuma de uma linha: `LoopOutcome` não carrega a continuação                                                 |
| `...PassesThroughThePorts`                       | o marcador aparece no `toString` | em `PastTurn.toString` (ou `TurnEnded`), o ternário por `continuation`                                        |
| `...FailureOfALaterTurn`                         | passa (guarda)                   | em `LoopRun.run`, transformar a falha com `history.stream().map(PastTurn::continuation).toList()` na mensagem |
| `addsTheCacheTokens...`                          | cache somado como 0              | `InferenceUsage.plus`: `cacheReadTokens + next.cacheReadTokens` por `next.cacheReadTokens`                    |
| `theEarlierConstructorsCarry...`                 | passa (guarda)                   | nenhuma útil                                                                                                  |
| `aPastTurnSaysOnly...`, `anEndOfTurnSaysOnly...` | marcador no texto                | o ternário do `toString` por `continuation`                                                                   |
| `theEarlierUsageConstructor...`                  | passa (guarda)                   | `0, 0` por `1, 0` no construtor de 4 argumentos                                                               |
| `addingUsageAddsTheCacheTokens`                  | cache 0 na soma                  | a mesma do `plus`                                                                                             |
| `refusesNegativeCacheRead...`                    | não lança                        | tirar `\|\| cacheReadTokens < 0`                                                                              |
| `refusesNegativeCacheWrite...`                   | não lança                        | tirar `\|\| cacheWriteTokens < 0`                                                                             |

## O que não foi provado

- Compilação, formatação, testes e cobertura.
- "Nunca aparece" não se prova por teste: ficaram cobertos o `toString` de `PastTurn`, `TurnEnded`, `TurnRequest`, `LoopOutcome` e `LoopReport` e uma falha de ferramenta em volta posterior. Ficaram de fora log e span de quem consome a porta, falha de um adaptador real e serialização por reflexão.
- O "ajuste sem continuação" (seção acima).
- C11 no determinístico é fraco: o teto é constante. O teto com os tokens das continuações é dos adaptadores (P7); aqui se prova só que o laço pede o teto do pedido que as leva.
- `retryAfter` no `LIMITED` não está no contrato (o desenho não pede em C8).

## Rodar

1. `./gradlew --no-daemon :inference:resolveAndLockAll --write-locks` (configurações novas do `java-test-fixtures`, como no retorno do backend).
2. `./gradlew --no-daemon :inference:spotlessApply`
3. `pnpm nx test inference`
