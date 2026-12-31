# GH-277: retorno do qa (adaptadores, passo P6)

**Nada foi compilado, formatado nem executado.** Peço a quem orquestra, nesta ordem, um por vez:
`./gradlew --no-daemon :inference-langchain4j:spotlessApply`, depois `:inference-langchain4j:testClasses`, depois `:inference-langchain4j:test`.

## Antes de rodar: defeito de produção ou de build (devops)

- `build.gradle` declara `org.jboss.logging:jboss-logging`, mas o `gradle.lockfile` do projeto **não tem** a entrada (`grep -c jboss` = 0). Com lock de dependências, a resolução deve falhar: regravar o lock (`--write-locks`) e conferir o `verification-metadata.xml`.
- O classpath de teste tem `slf4j-api` sem binding: o que a biblioteca registrasse por slf4j **não é visto** pelo H13. A garantia contra isso é não ligar `logRequests`, `logResponses` nem `listeners` e, no consumidor, `dev.langchain4j` em `OFF` (P8). Ligar `logRequests` **não** derruba o H13.

## Arquivos

Todos em `packages/inference-langchain4j/src/test/java/dev/processplatform/inference/langchain4j/`:
`FakeProvider` (HttpServer do JDK), `RawProvider` (ServerSocket do JDK), `CountingKey`, `CapturedLog`, `Sse`, `HttpTurnInferenceContract`, `AnthropicTurnInferenceContractTest`, `OpenAiTurnInferenceContractTest`, `TwoProvidersTest`, `TokenPricesTest`, `ProviderSettingsTest`.

## Falha esperada

- **Vermelho**: tudo o que passa por `turn()` ou `maxCostMicros()` falha com `UnsupportedOperationException: #277` (C1–C12 herdados, H1–H14 e os extras). Nos testes com `AssertSubscriber`, a exceção sai do próprio `turn()`.
- **Nasce verde, por direito**: `TokenPricesTest` (7), `ProviderSettingsTest` (7), `capturesWhatWouldBeLogged` (prova o coletor) e `sendsNothingForAProviderWithoutAdapter` (o roteador já existe).
- Os testes de ausência (redirecionamento, vazamento, outro fornecedor) só passam depois de uma testemunha positiva: o pedido chegou com a chave.

## Formatos de eventos

| Fornecedor | Página oficial                                                             | Conferido nela                                                                                                                                                                  |
| ---------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Anthropic  | `platform.claude.com/docs/en/build-with-claude/streaming`                  | `message_start`, blocos, `thinking_delta`, `signature_delta`, `input_json_delta`, `redacted_thinking` inteiro no `start`, `event: error`                                        |
| Anthropic  | `.../build-with-claude/handling-stop-reasons`                              | `refusal`, `model_context_window_exceeded`                                                                                                                                      |
| OpenAI     | `developers.openai.com/api/reference/resources/responses/streaming-events` | `response.created/completed/incomplete/failed`, `output_item.*`, `function_call_arguments.*`, `refusal.*`, `error`, `cache_write_tokens`, `encrypted_content`, `content_filter` |

Também conferido no `-sources.jar` 1.26.0 (o que a biblioteca de fato lê): `OpenAiResponsesClient` (caminho `/responses`, `Authorization: Bearer`, eventos tratados, só o primeiro item de raciocínio volta) e `DefaultAnthropicClient` (`x-api-key`, `anthropic-version`, nomes de evento). **Não conferido**: se o serviço real manda exatamente estes corpos (rodada paga K2), o corpo de erro HTTP da OpenAI e a ordem real dos campos de uso.

## Sabotagem por teste (uma linha que derruba)

`C` = base comum `HttpTurnInferenceContract` (roda nos dois fornecedores).

| Teste                                                   | Sabotagem                                                                 |
| ------------------------------------------------------- | ------------------------------------------------------------------------- |
| `TurnInferenceContract` C1–C3                           | emitir `ToolRequested` só no fim da lista, ou repetir o `callId`          |
| C4 (resultado, recusa, "nunca-lido")                    | `Messages.of` sem os `ToolExecutionResultMessage`                         |
| C5 recusa                                               | `status()` sem ler os eventos crus (vira `COMPLETED`)                     |
| C6 cortado                                              | mapear `LENGTH` para `COMPLETED`                                          |
| C7 fora do esquema                                      | aceitar argumentos que não são objeto                                     |
| C8, C9, C10                                             | trocar o estado de 429, 503 ou 401 em `ProviderFailures`                  |
| C11 teto                                                | `maxCostMicros` retornar 0                                                |
| C12 parar                                               | emitir `TurnEnded` no cancelamento                                        |
| C `deliversACallBeforeTheAnswerEnds`                    | juntar os eventos antes de emitir (`collect`)                             |
| C `…ConnectionDropsMidStream`                           | falha de E/S virar `TurnEnded UNAVAILABLE`                                |
| C `…StreamStopsBeforeItsFinalEvent`                     | emitir `COMPLETED` no `onCompletion`                                      |
| C `…ErrorSentAfterTheStreamStarted`                     | tratar toda falha como `UNAVAILABLE`                                      |
| C `closesTheConnectionWhenCancelled…` (antes e no meio) | assinar o `Publisher` sem propagar o cancelamento                         |
| C `…AtTheTimeout`                                       | ignorar o `onTermination` da assinatura                                   |
| C `doesNotRetry…` (429, 500, conexão cortada)           | `.onFailure().retry().atMost(1)`                                          |
| C `…Overloaded`, `…RejectedRequestStatuses`             | tirar 529 ou 402 do mapa                                                  |
| C `…RefusedConnection`                                  | tratar `ConnectException` como falha sem fim                              |
| C `invalidatesTheKey…` / `keepsTheKey…`                 | apagar `key.invalidate()` / chamá-lo sempre                               |
| C `…UnreadableKey`, `…EmptyKey`                         | deixar a falha do `Uni` sair como falha; chamar com chave vazia           |
| C `sendsTheRotatedKey…`                                 | guardar o modelo sem comparar a chave                                     |
| C `postsToTheApi…`                                      | trocar o endereço configurado pelo constante                              |
| C `sendsNoTemperature…`                                 | `.temperature(0.7)`                                                       |
| C `…StrictWithAllFieldsRequired`                        | montar o `JsonObjectSchema` sem `required`                                |
| C `mapsEachShape…`                                      | `Flag` virar `JsonStringSchema`                                           |
| C `…TwentyToolsAsStrict…` / `…WhenTheSettingIsOff`      | marcar todas como estritas / ignorar `strictTools`                        |
| C `sendsARefusedResult…`                                | mandar só o código, sem o objeto `refused`                                |
| C `emitsNoCallThatTheTokenLimitCutInHalf`               | emitir `ToolRequested` sem conferir o JSON                                |
| C `countsTheCachedTokens…`                              | não somar o cache à entrada                                               |
| C `doesNotFollow…Redirect` (302, 307)                   | `followRedirects(true)`                                                   |
| C `logsAProviderFailure…`                               | apagar o `WARN` de `ProviderFailures` ou pôr a mensagem da exceção nele   |
| C `logsNoSecretNorContent…`                             | `log.debug` do pedido ou da resposta                                      |
| C `showsNoKey…`                                         | chave em `toString` do adaptador ou dos `ProviderSettings`                |
| C `keepsTheOutputTokens…`                               | `LangChain4jContinuation` com 0                                           |
| C `addsEachByte…` / `…Utf8Bytes`                        | tarifa de entrada no teto / `length()` no lugar dos bytes                 |
| C `addsTheOutputLimit…`                                 | teto sem `maxOutputTokens`                                                |
| C `addsTheEarlierReasoning…`                            | ignorar `continuation.outputTokens()`                                     |
| C `…HugeRequestAtTheLongContextPrice`                   | `ceilingMicros` sem `longContext`                                         |
| Anthropic `sendsTheOutputLimit…`                        | ligar `thinkingType`                                                      |
| Anthropic `cachesTheSystem…`                            | tirar um de `cacheSystemMessages`, `cacheTools`, `cacheAutomatically`     |
| Anthropic `marksARefusedResultAsAnError`                | `isError(false)`                                                          |
| Anthropic `…FullContextWindow…`                         | não ler o `stop_reason` literal                                           |
| Anthropic `returnsEveryThinkingBlockExactly…`           | `sendThinking(false)`                                                     |
| Anthropic `rebuildsTheHistory…`                         | inventar bloco de raciocínio no histórico reconstruído                    |
| OpenAI `asksForAnUnstoredStream…`                       | tirar `include(List.of("reasoning.encrypted_content"))`                   |
| OpenAI `reportsAFilteredAnswerAsRefused`                | `CONTENT_FILTER` virar `TRUNCATED`                                        |
| OpenAI `returnsTheEncryptedReasoning…`                  | reconstruir a mensagem em vez de usar a da continuação                    |
| OpenAI `rebuildsTheHistory…`                            | perder o `call_id` ou a ordem                                             |
| `TwoProvidersTest.sendsEachRequestOnly…`                | adaptador ignorar o endereço dos `ProviderSettings`                       |
| `TwoProvidersTest.sendsNothing…`                        | roteador cair no primeiro adaptador                                       |
| `TokenPricesTest`                                       | arredondar para baixo, `>=` no limite, ou cache lido na tarifa de entrada |
| `ProviderSettingsTest`                                  | trocar o endereço, o esforço ou o padrão estrito                          |

## Decisões

1. **Servidor**: só `HttpServer`; `HttpServer` mais `ServerSocket`. **Os dois**: o `HttpServer` não mostra a conexão fechada antes da resposta sem escrever, e o soquete mostra o EOF e o corpo cortado. Os dois são do JDK.
2. **"Sem fim" é conclusão ou falha do `Multi`?** Aceitar as duas; exigir conclusão. **Exigir conclusão**: a porta diz que o erro do fornecedor não chega como falha do `Multi` (NOTE de `TurnInference`). O desenho 2.3 não diz; se o backend discordar, muda o teste com o motivo.
3. **Estado de um 3xx**: o desenho não define. O teste só exige que o segundo servidor não receba nada. **Lacuna para o P7.**
4. **Redirecionamento**: 302; 302 e 307. **Os dois**: o 307 repete o `POST` com o corpo.
5. **Log do H13**: dependência de teste nova; `java.util.logging` com canário. **JUL**: sem dependência nova. Supõe que o `jboss-logging` caia no JDK sem logback (**não conferido**).
6. **Jackson no teste**: parser próprio; o `jackson-databind` transitivo (está no `testCompileClasspath` do lock). **Jackson**. Se o devops quiser, declara como `testImplementation`.
7. **Valores do H11**: `costMicros(1000, 400, 100, 50)` = 1790 (retorno do P5). Na Anthropic o fluxo manda 500 + 100 + 400 e espera entrada 1000.
8. **Exigências além do texto do desenho**: `include` do raciocínio cifrado (retorno do P5, item 1); `WARN` com `provider` e estado HTTP (desenho, seção 6); `cache_control` em sistema, última ferramenta e topo (seção 2.2).
9. **Esperas**: os testes de ausência (retentativa, redirecionamento) esperam 500 ms por um sinal que não deve vir; a pausa do C12 é um `await` de 300 ms. Sem `sleep`.
10. **`disjuntor`**: é do consumidor (P8), fora deste passo.

## Não coberto

- Resolução de nome que falha (`UNAVAILABLE`): só a conexão recusada.
- Resposta final sem campo de uso (desenho 2.3: sem `TurnEnded`): o caso "fim sem evento final" não a cobre.
- `ProviderFailures` por classe de exceção, isolado: coberto só pelo transporte.
