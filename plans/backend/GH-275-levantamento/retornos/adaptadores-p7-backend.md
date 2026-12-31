# GH-277: retorno do backend (adaptadores, passo P7: comportamento)

**Nada foi compilado, formatado nem testado.**

## Teste que me parece errado (não mudei)

`HttpTurnInferenceContract.deliversACallBeforeTheAnswerEnds` **deve falhar só na Anthropic**. Ele começa a segunda chamada com `partialCall(1, "read_step", "{\"id\"")` e a fecha com `closeCall(1, "read_step", "{\"id\":\"c\"}")`, mas o `closeCall` da Anthropic é só o `content_block_stop` e ignora os argumentos. A chamada termina com `{"id"`, que não é JSON, e o adaptador a descarta (é o que `emitsNoCallThatTheTokenLimitCutInHalf` exige). Saem 2 eventos (`ToolRequested` e `TurnEnded` `OUT_OF_SHAPE`), e o teste espera 3. Correção sugerida ao qa: mandar o resto dos argumentos em um `input_json_delta` antes do `stop`. A asserção do que sai antes do fim (1 evento) continua válida.
Peço a quem orquestra, um por vez: `./gradlew --no-daemon :inference-langchain4j:spotlessApply`, depois `:inference-langchain4j:testClasses`, depois `:inference-langchain4j:test`, e `pnpm format:check` (o `README.md` mudou).

## Arquivos alterados

Em `packages/inference-langchain4j`:

- `src/main/java/dev/processplatform/inference/langchain4j/`: `LangChain4jTurnInference`, `OpenAiTurnInference`, `AnthropicTurnInference`, `Messages`, `ToolSchemas`, `ProviderFailures` e o novo `Json`.
- `README.md`.

Cópia anterior em `/tmp/claude-backups/20261230_193052/gh277-p7/`. Nenhum teste mudou. `rg '#277|UnsupportedOperation' src/main` não acha nada.

## Conferência na biblioteca

Por `javap` nos jars do cache do Gradle (`langchain4j` 1.26.0, `mutiny` 3.3.0, `jboss-logging` 3.6.3.Final):

- modelos: `builder()`, `httpClientBuilder`, `baseUrl`, `apiKey`, `modelName`, `strictTools`; OpenAI `store`, `include`, `reasoningEffort`, `parallelToolCalls`; Anthropic `returnThinking`, `sendThinking`, `cacheSystemMessages`, `cacheTools`, `cacheAutomatically`; `build` (nas duas);
- `JdkHttpClient.builder`, `followRedirects(boolean)`; `StreamingChatModel.chat(ChatRequest)`; `HttpException.statusCode`;
- `ChatRequest.Builder` (`messages`, `toolSpecifications`, `maxOutputTokens`); `ToolSpecification.Builder` (`name`, `description`, `parameters`, `strict`); os `Json*Schema.Builder` usados; `SystemMessage.from`, `UserMessage.from`, `ToolExecutionResultMessage.Builder`, `AiMessage.Builder.toolExecutionRequests`, `ToolExecutionRequest.Builder`;
- `ChatResponse.aiMessage` e `metadata`; `modelName`, `tokenUsage`, `finishReason`; `rawServerSentEvents` das duas metadatas; `ServerSentEvent.data`; `OpenAiTokenUsage.inputTokensDetails`, `cachedTokens`, `cacheWriteTokens`; `AnthropicTokenUsage.cache*InputTokens`;
- Mutiny: `publisher(Flow.Publisher)`, `deferred`, `transformToMultiAndConcatenate`, `recoverWithMulti`, `bufferUnconditionally`, `ifNull`, `transformToMulti`; `Logger.getLogger` e `warnf`.

Também por `javap`: `CompleteToolCall` e `CompleteResponse` implementam `ChatModelStreamingEvent` e têm `toolExecutionRequest` e `chatResponse`; `ToolExecutionRequest.id/name/arguments`; `TokenUsage.inputTokenCount/outputTokenCount`; as cinco `Json*Schema` têm `toString` próprio (o teto não varia com o hash).

**Não conferidos por `javap`:** `onCompletion().invoke` e os métodos do Jackson.

O **comportamento** foi lido nos `-sources.jar` 1.26.0 que estavam no scratchpad de outra sessão: marca estrita por ferramenta vencendo a do modelo, `toFinishReason` (literal desconhecido vira `OTHER`), uso da Anthropic (substitui, sem somar o cache), bloco `thinking` vazio preservado, ferramenta com JSON cortado sem lançar, exceção HTTP embrulhada com a causa, 3xx virando `HttpException` no fluxo.

## Leituras

`services-errors.md` e, de `services-java.md`, só as linhas obrigatórias; a seção 6 do desenho; `CountingKey`, `RawProvider` e `TwoProvidersTest`. Não li inteiros: o resto de `services-java.md`, `services-bff.md`, `services-go.md` e as seções 5, 7 e 8 do desenho depois do começo da 5.

## Decisões

1. **Método do fluxo.** `chat(ChatRequest)` ou `doChat`. **`chat`**: funde o pedido com os padrões do modelo; o `doChat` faz cast direto para o tipo do fornecedor.
2. **Buffer.** Buffer limitado da biblioteca ou `onOverflow().bufferUnconditionally()` depois do filtro. **Sem limite**: uma ferramenta lenta estouraria o da biblioteca, e o limite de saída do pedido já limita o volume. Sem teste próprio.
3. **3xx.** `MISCONFIGURED` (definição do pedido).
4. **Outros estados HTTP.** O desenho cita 400 a 404. Opções para o resto do 4xx: `MISCONFIGURED`, ou sem fim. **`MISCONFIGURED`**, menos o **408**, que vira `UNAVAILABLE` (o fornecedor não recebeu o pedido inteiro; repetir resolve). 1xx e 2xx com erro: sem fim.
5. **Falha de conexão.** `UNAVAILABLE` para `ConnectException`, `HttpConnectTimeoutException`, `UnknownHostException` e `UnresolvedAddressException`. Outro `IOException`: sem fim (teste da conexão cortada). Falha de TLS também fica sem fim, por não ter sido conferida.
6. **Motivo de parada desconhecido ou ausente.** `COMPLETED`, sem fim, ou `OUT_OF_SHAPE`. **`OUT_OF_SHAPE`**, com o consumo: não passa por sucesso e não perde o que foi cobrado.
7. **Continuação.** Em todo fim, ou só em `COMPLETED`. **Só em `COMPLETED`**: os demais encerram o laço.
8. **Recusa da OpenAI.** Evento `response.refusal.*` ou item `refusal` em `response.output`. **Os dois.**
9. **Teto.** Um token por byte UTF-8 de instruções, entrada, ferramentas (nome, descrição e o `toString` do esquema da biblioteca, que sobra) e trocas, mais a saída das continuações e 1.000 de folga.
10. **Uso ausente na Anthropic.** A biblioteca preenche zero; entrada e saída zeradas contam como sem uso (sem `TurnEnded`).
11. **`WARN` sem fim.** Além das falhas com estado, há uma linha com `status=UNKNOWN` para fluxo encerrado antes do fim e resposta sem uso.
12. **408 e TLS** (itens 4 e 5) são lacunas do desenho: se quem orquestra preferir outro estado, é uma linha em `ProviderFailures`.
13. **Resultado recusado.** A porta guarda `{"code": ...}`; o modelo recebe `{"refused": "<código>"}`, como o desenho (2.2) e o teste pedem.
14. **Campos do `WARN`.** `provider`, `status`, `httpStatus` e `cause`: o pedido pede fornecedor e estado, e a seção 6 do desenho, `httpStatus` e classe da falha. Os quatro.
15. **Construtor de pacote.** A base recebe o `InferenceProvider`, para o log. Os construtores públicos não mudaram.

## Riscos para a rodada

- Código escrito sem compilador: espero no máximo ajustes de formatação (há linhas acima de 80 colunas, que o Spotless quebra) e, se houver, de inferência de tipos.
- Se o `-Xlint` do build virar erro por uso de API `@Experimental` ou descontinuada, não conferi.
- `neverChargesMoreThanTheCeiling` e os testes de raciocínio dependem do comportamento real da biblioteca, lido e não executado.

## Depende de outro papel

- **devops:** declarar `implementation 'com.fasterxml.jackson.core:jackson-databind'` (o `Json` o usa; hoje vem transitivo). O `jboss-logging` já está no `gradle.lockfile`, ao contrário do que o P6 viu.
- **consumidor (P8):** `quarkus.log.category."dev.langchain4j".level=OFF`.
- **P11 (nativo):** o `Json` usa Jackson só com `JsonNode` e `LinkedHashMap`; não deve pedir reflexão, não conferido.

## Não testado

Tudo. Nenhuma chamada a fornecedor foi feita.
