# GH-277: retorno do backend (adaptadores, passo P5: assinaturas)

**Nada foi compilado, formatado nem testado.** Peço a quem orquestra: `./gradlew --no-daemon :inference-langchain4j:spotlessApply :inference-langchain4j:compileJava`, e `pnpm format:check` (o `README.md` mudou).

## Arquivos

Em `packages/inference-langchain4j`:

- Novos, em `src/main/java/dev/processplatform/inference/langchain4j/`: `ProviderKey`, `ProviderSettings`, `TokenPrices`, `LangChain4jTurnInference`, `OpenAiTurnInference`, `AnthropicTurnInference`, `ToolSchemas`, `Messages`, `ProviderFailures`, `LangChain4jContinuation`.
- `README.md` atualizado.
- `Greeter.java` e `GreeterTest.java` na lixeira (cópia em `/tmp/claude-backups/20261230_185948/`). `build/` não foi tocado.

## Assinaturas

```java
public interface ProviderKey { Uni<String> value(); void invalidate(); }

public record TokenPrices(long input, long cacheWrite, long cacheRead, long output,
    LongContext longContext) {
  public TokenPrices(long input, long cacheWrite, long cacheRead, long output);
  public long costMicros(long inputTokens, long cacheReadTokens,
      long cacheWriteTokens, long outputTokens);            // pronto
  public long ceilingMicros(long inputTokens, long maxOutputTokens);  // pronto
  public record LongContext(long aboveInputTokens, int inputPercent, int outputPercent) {}
}

public record ProviderSettings(String modelName, URI endpoint, TokenPrices prices,
    String reasoningEffort, boolean strictTools) {           // pronto
  public static final URI OPENAI_ENDPOINT, ANTHROPIC_ENDPOINT;
  public static ProviderSettings openAi(String modelName, TokenPrices prices);
  public static ProviderSettings anthropic(String modelName, TokenPrices prices);
  public ProviderSettings withStrictTools(boolean strict);
}

public final class OpenAiTurnInference extends LangChain4jTurnInference {   // e Anthropic
  public OpenAiTurnInference(ProviderSettings settings, ProviderKey key);
}
```

Só no pacote:

- `abstract class LangChain4jTurnInference implements TurnInference`: `turn` e `maxCostMicros` (`final`, lançam `#277`), `settings()`, `static HttpClientBuilder httpClient()` e os ganchos `StreamingChatModel model(String apiKey)`, `TurnStatus status(ChatResponse)`, `InferenceUsage usage(ChatResponse)`.
- `ToolSchemas.specifications(List<ToolDefinition>, boolean strictTools)`, `element(OutputShape)`, `MAX_STRICT_TOOLS = 20`.
- `Messages.of(TurnRequest)`, `request(TurnRequest, boolean strictTools)`.
- `ProviderFailures.status(InferenceProvider, Throwable)` devolve `Optional<TurnStatus>`; vazio = sem `TurnEnded`.
- `record LangChain4jContinuation(AiMessage message, long outputTokens)`, pronto, com `toString` sem a mensagem.

## Exemplos para o qa

```java
// OpenAI, US$ 2 / 2,50 / 0,10 / 10 por milhão
TokenPrices prices = new TokenPrices(2_000_000, 2_500_000, 100_000, 10_000_000);
ProviderKey key = new ProviderKey() {
  public Uni<String> value() { return Uni.createFrom().item("test-key"); }
  public void invalidate() { }
};
ProviderSettings settings = new ProviderSettings("gpt-6.2-sol",
    URI.create("http://localhost:" + port + "/v1"), prices, "medium", true);
TurnInference inference = new OpenAiTurnInference(settings, key);
```

- H11: `prices.costMicros(1000, 400, 100, 50)` = 500×2 + 400×0,1 + 100×2,5 + 50×10 = **1790**.
- Arredondamento para cima: `prices.costMicros(1, 1, 0, 0)` = **1** (0,1 micro).
- Caminhos que a biblioteca acrescenta ao endereço (`/responses`, `/messages`): **não conferidos**; o `FakeProvider` deve gravar o que receber.
- Todos os métodos com `#277` lançam `UnsupportedOperationException`: é o vermelho esperado.

## LangChain4j 1.26.0: conferido no jar (`javap`)

**Existem como o desenho cita:** `doChat(ChatRequest)` com `Flow.Publisher<ChatModelStreamingEvent>` nos dois modelos; `CompleteToolCall`, `CompleteResponse`, `RawStreamingEvent`; `rawServerSentEvents()` em `OpenAiResponsesChatResponseMetadata` e em `AnthropicChatResponseMetadata` (não está na base `ChatResponseMetadata`: o P7 precisa do cast); `AnthropicTokenUsage` (cache criado e lido) e `OpenAiTokenUsage.InputTokensDetails` (`cachedTokens`, `cacheWriteTokens`); `FinishReason.CONTENT_FILTER`; `CONTENT_BLOCKS_KEY`; `ToolSpecification.Builder.strict`; `strictTools`, `store`, `reasoningEffort`, `parallelToolCalls`, `returnThinking`, `sendThinking`, `cacheSystemMessages`, `cacheTools`, `cacheAutomatically`; `HttpException.statusCode()`; `RetriableException`; os `Json*Schema`; `StreamingHandle`; `onCompleteToolCall`; `ToolSpecificationUtils` (a classe existe; o comportamento não foi lido); `SystemMessage`, `UserMessage`, `ToolExecutionResultMessage.isError`, `JsonObjectSchema.Builder.required` e `additionalProperties`; `BackpressuredHttpStreamingEventPublisher`, `finishReasonFromStatus`, `buildStreamingEventListener`, `extractReasoningEncryptedContent`, `InternalStreamingChatResponseHandlerUtils`; `thinkingType`, `userId`, `previousResponseId`, `safetyIdentifier`, `logRequests`, `logResponses`, `listeners`. Os dois builders de fluxo não têm `maxRetries`, como o desenho diz.

**Diferente ou novo:**

1. **`reasoning.encrypted_content` não aparece em nenhuma classe** de `core` nem de `open-ai`. A biblioteca não o pede sozinha; o `Builder` da Responses tem `include(List<String>)`. P7: passar `include(List.of("reasoning.encrypted_content"))`, senão o H8 da OpenAI tende a falhar. A configuração fixa da seção 2.2 não o lista. Se o serviço devolve o item sem `include` com `store:false`: não conferido.
2. **O `Builder` da Responses não tem `timeout`** (o da Anthropic tem). Alternativa: `connectTimeout` e `readTimeout` do `JdkHttpClientBuilder`; o corte por volta já é do `TurnInferenceByProvider`.
3. **`followRedirects` recebe `boolean`**: é `followRedirects(false)`, e não `followRedirects(NEVER)`.
4. **`AnthropicStreamingException`** está em `model.anthropic.internal.api`, herda de `LangChain4jException` e tem `type()`. Não é `HttpException` nem `RetriableException`: a regra da seção 2.3 vale, sem importar o pacote interno.
5. **O Publisher da OpenAI** (antes "não conferido") usa o mesmo ouvinte (`ResponsesEventSink` cria um `ResponsesApiEventListener`), que junta `rawServerSentEvents` e chama `onUnmappedRawEvent`. Busca por bytes: `refusal` não aparece em `OpenAiResponsesClient` nem no ouvinte (só em `OpenAiUtils`, `AssistantMessage` e `DecisionMapper`), e em nenhuma classe de `anthropic`: a recusa sai dos eventos crus. O comportamento em execução continua para C5 e K2.
6. `StreamingChatModel` tem também `chat(ChatRequest)`, o método público que devolve o `Publisher`; `doChat` é o gancho. Recomendo ao P7 usar `chat(ChatRequest)`.
7. `AiMessage.attributes()` existe; o `AnthropicMapper.toFinishReason(String)` é o mapeamento do `stop_reason`. A cadeia `model_context_window_exceeded` não aparece em nenhum dos 6 jars: não é tratada por nome; o P7 a lê do evento cru (em que `FinishReason` vira: não conferido).
8. `DefaultAnthropicClient.onClose`: o `javap -p` não lista esse nome na classe (é de um ouvinte anônimo ou de outra); não conferido.
9. `StreamingChatModel` carrega marcas `@Experimental` (`javap -v`); não conferi em quais membros.

## Jackson 2.21.8 contra 2.23.1

- Método: para os 6 jars `langchain4j-*` 1.26.0, cada referência de método e campo a `com.fasterxml.jackson` e `mutiny.zero` foi resolvida (com herança) nos jars 2.21.8 (`annotations` 2.21) e `mutiny-zero` 1.2.1, e cada descritor de tipo conferido. **165 referências de membro, nenhuma ausente.**
- **Não cobre:** elementos de anotação, constantes de enum em anotação, uso por reflexão e mudança de comportamento. O jar 2.23.1 não está no cache, então não houve comparação direta das APIs.
- A suíte de contrato continua sendo a prova.

## O que depende de outro papel

- **devops** (`build.gradle`, locks, verificação): para o log do `ProviderFailures` (P7) falta uma dependência de logger. Proponho `implementation 'org.jboss.logging:jboss-logging'` (versão do BOM do Quarkus; é o logger das outras libs). Não importei nada dela. Conferir o `gradle.lockfile`.
- `jackson-databind` entra no classpath de compilação pelo escopo `compile` dos POMs de `open-ai` e `anthropic`; se o P7 o usar direto, vale declarar.
- **quem orquestra**: o `pedidos/regras-comuns.md` lido é o da GH-313 (worktree GH-322); segui a worktree GH-277 e a lista do pedido P5.

## Decisões

1. **Unidade do preço.** Opções: (a) `long` em micros por milhão de tokens; (b) `BigDecimal` em micros por token. **(a)**: 0,1 micro por token não cabe em inteiro por token, e `long` é exato e comparável.
2. **Arredondamento do custo real.** Opções: (a) para cima, como o teto; (b) para o mais próximo. **(a)**: o gasto nunca é subestimado.
3. **Tarifa acima de 272 mil tokens.** Opções: (a) `LongContext` opcional nos preços; (b) constante no adaptador da OpenAI. **(a)**: preço é configuração do modelo (seção 2.4). O percentual de entrada vale também para o cache lido e escrito (o desenho não diz; escolhi o lado que não subestima).
4. **Endereço.** Opções: (a) componente do record, com fábricas de endereço constante; (b) construtor de pacote no adaptador. **(a)**: a tabela 2.5 põe o endereço em `ProviderSettings`, e o construtor aceita o do teste.
5. **Esforço da Anthropic.** Opções: (a) vazio, não enviar; (b) mandar por `customParameters`. **(a)**: a configuração fixa da 2.2 não o define, e o padrão do fornecedor é `medium` (seção 1.2).
6. **Gancho `status(ChatResponse)`.** Opções: (a) um gancho que devolve o `TurnStatus`; (b) só `refused(...)`, com o resto na base. **(a)**: recusa e `model_context_window_exceeded` dependem de cada fornecedor. `OUT_OF_SHAPE` e a falha ficam na base.
7. **Tipos da biblioteca fora da API pública.** Opções: (a) base e ganchos no pacote; (b) base pública, com `api` no build. **(a)**: o `build.gradle` os declara como `implementation`. **Não conferido** no consumidor: a classe pública herda de uma base com tipos da biblioteca nas assinaturas; o `compileJava` do P9 mostra. Se falhar, o devops expõe os módulos como `api`.

`TokenPrices` usa `Math.ceilDiv` (Java 18+); o projeto compila com 21 (`build.gradle:54`).
8. **ADR no README.** O link aponta para o ADR 0065; a emenda é do P11.
