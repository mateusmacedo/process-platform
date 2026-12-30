# GH-277: retorno do backend (porta de inferência, passos P1 e P4)

**Nada foi compilado nem testado.** Nenhum Gradle, `nx`, `javac`, JUnit nem Spotless rodou. Importações e assinaturas foram conferidas por leitura.

**Item 3 entregue em parte**: os tokens de cache são somados e saem na linha da sugestão. Não saem em medida, porque não existe medida de tokens de entrada nem de saída (decisão 4). A medida fica para o P9.

## Assinaturas novas (`dev.processplatform.inference.domain.model`)

```java
public interface TurnContinuation {
  long outputTokens();
}

public record PastTurn(List<ToolExchange> exchanges, TurnContinuation continuation) {
  public PastTurn(List<ToolExchange> exchanges);
}

record TurnEnded(TurnStatus status, InferenceUsage usage, Duration retryAfter,
    TurnContinuation continuation) implements InferenceEvent {
  public TurnEnded(TurnStatus status, InferenceUsage usage, Duration retryAfter);
}

public record InferenceUsage(String modelVersion, long inputTokens, long outputTokens,
    long costMicros, long cacheReadTokens, long cacheWriteTokens) {
  public InferenceUsage(String modelVersion, long inputTokens, long outputTokens,
      long costMicros);
}
```

## Arquivos alterados

`packages/inference`:

- `src/main/java/dev/processplatform/inference/domain/model/TurnContinuation.java` (novo)
- `src/main/java/dev/processplatform/inference/domain/model/PastTurn.java`
- `src/main/java/dev/processplatform/inference/domain/model/InferenceEvent.java`
- `src/main/java/dev/processplatform/inference/domain/model/InferenceUsage.java`
- `src/main/java/dev/processplatform/inference/LoopRun.java` (`proceed` guarda a continuação)
- `build.gradle` (`java-test-fixtures`, no padrão de `packages/process-graph/build.gradle`)
- `README.md`

`apps/backend/assistance/consumer`:

- `src/main/java/.../adapters/in/queue/SuggestionReporting.java` (`cacheReadTokens` e `cacheWriteTokens` na linha da sugestão)

`packages/assistance-persistence` não mudou: não lê nem grava consumo (busca em `src/main` sem ocorrência).

## Decisões

### 1. Ordem dos componentes de `InferenceUsage`

- **Opções**: (a) os dois de cache no fim; o construtor de 4 argumentos fica como prefixo. (b) logo depois de `inputTokens`; fica mais perto do total, mas muda a posição de `outputTokens` e `costMicros`.
- **Escolhida**: (a).
- **Porquê**: é o padrão do `TurnEnded` da seção 2.1 do desenho, que acrescenta no fim. O desenho não fixa a ordem, e o qa precisa dela.

### 2. `toString` sem o conteúdo da continuação

- **Opções**: (a) só o contrato no Javadoc de `TurnContinuation`, cada adaptador cumpre; (b) `PastTurn` e `TurnEnded` também sobrescrevem `toString` e mostram só `present` ou `absent`.
- **Escolhida**: (b), junto do contrato.
- **Porquê**: a garantia deixa de depender do adaptador (seção 2.1). Muda o texto do `toString` desses dois records; nenhum código de produção lido depende dele.

### 3. `inputTokens >= cacheRead + cacheWrite`

- **Opções**: (a) exigir no construtor; (b) só documentar e recusar negativo.
- **Escolhida**: (b).
- **Porquê**: o desenho não pede essa recusa, e um número estranho do fornecedor derrubaria a volta já paga. Quem prova o total é o caso H11 do adaptador.

### 4. Medidas de tokens de cache

- **Opções**: (a) criar agora `ProviderTokens` em `ObservedTurnInference`; (b) só a linha da sugestão.
- **Escolhida**: (b).
- **Porquê**: hoje não existe medida de tokens de entrada nem de saída. A busca por `metrics\.|MetricLines|usage\(\)|costMicros` nas quatro árvores `src/main` (`assistance`, `core`, `consumer` e `assistance-persistence`) mostra o consumo só na linha da sugestão (`SuggestionReporting.java:80-82`) e no gasto (`SuggestionTurnGate.java:80`, `DynamoSpending.java:97-133`); as medidas próximas são `SpendOverrun` e o percentual do orçamento (`Answering.java:90`). `ProviderTokens` e `Kind` são da seção 6, com teste vermelho antes. O P9 precisa incluir leitura e escrita de cache em `Kind`.

### 5. `testFixtures`

- **Opções**: (a) só o plugin; (b) o plugin, com `enforcedPlatform` e `junit-jupiter-api` em `testFixturesImplementation`.
- **Escolhida**: (b).
- **Porquê**: é o que `packages/process-graph/build.gradle` faz, e a suíte de contrato usa as asserções do JUnit. O `junit-jupiter-api` já é dependência do repositório. O Mutiny chega pelo `api` do projeto principal (comportamento do plugin, não conferido aqui por build).

## Onde a continuação passa (conferido por leitura)

- `LoopRun.java:237` guarda no `PastTurn`; o `LoopOutcome` só leva as trocas (`LoopRun.java:244-246`).
- O pedido com o histórico entra em `SuggestionTurnGate.admitTurn` (`SuggestionTurnGate.java:54-66`), que só o usa em `fitsContext` (`:134`). O `AnswerLimits.java:47-51` lê apenas as trocas. A reserva grava só o teto (`:141-142`) e a liquidação, só o custo (`:80-82`).
- O ajuste fora do contrato não precisou de mudança: `SuggestionGeneration.java:173-175` usa o construtor de um argumento.
- `ObservedTurnInference` repassa o pedido ao adaptador e não o registra.

## Quem orquestra precisa rodar

1. `./gradlew --no-daemon :inference:resolveAndLockAll --write-locks`: o `java-test-fixtures` cria configurações novas, e o `packages/inference/gradle.lockfile` é gerado, não editado à mão. Depois, conferir o `gradle/verification-metadata.xml` (rule `services-java`) e se o lock de quem consome `:inference` muda.
2. `./gradlew --no-daemon :inference:spotlessApply :assistance-consumer:spotlessApply` (quebras de linha escritas à mão).
3. `./gradlew --no-daemon :inference:testClasses :assistance-core:testClasses :assistance-consumer:testClasses`.
4. `pnpm nx test inference`, e depois os testes de `assistance-core` e `assistance-consumer`.

## O que não foi provado

- Compilação, formatação e testes, novos e antigos.
- Que a continuação volta na volta seguinte, na ordem (teste do qa, P3).
- A linha da sugestão com os dois campos novos (teste do consumidor, P8). O `SuggestionsFunctionTest.java:287-293` só confere que cada trecho existe, sem ordem, e por leitura continua valendo.
- O teto (`maxCostMicros`) com os tokens das continuações: é dos adaptadores (P7).

## Depende de outro papel

- **qa**: usar a ordem da decisão 1. Ramos novos a cobrir, pela meta de 90%: cache negativo recusado, `present` e `absent` nos dois `toString` e o `plus` somando o cache.
- **quem orquestra**: as decisões acima entram no `GH-275-relatorio-de-decisoes.md`.
