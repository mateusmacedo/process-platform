package dev.processplatform.inference.langchain4j;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.jdk.JdkHttpClient;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatModelStreamingEvent;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.CompleteResponse;
import dev.langchain4j.model.chat.response.CompleteToolCall;
import dev.langchain4j.model.output.FinishReason;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * O comum aos fornecedores: chave, pedido, assinatura, eventos e fim.
 *
 * <p>
 * NOTE: nenhum tipo da biblioteca aparece fora do pacote, porque ela entra no
 * build como {@code implementation}.
 */
abstract class LangChain4jTurnInference implements TurnInference {

  // WHY: folga para o que o fornecedor acrescenta ao pedido e não dá para medir
  // daqui, como a moldura das mensagens.
  private static final long CEILING_MARGIN_TOKENS = 1000;

  private final InferenceProvider provider;
  private final ProviderSettings settings;
  private final ProviderKey key;
  private final AtomicReference<KeyedModel> cached = new AtomicReference<>();

  LangChain4jTurnInference(InferenceProvider provider,
      ProviderSettings settings, ProviderKey key) {
    this.provider = Objects.requireNonNull(provider, "provider");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.key = Objects.requireNonNull(key, "key");
  }

  @Override
  public final Multi<InferenceEvent> turn(TurnRequest request) {
    return Uni.createFrom()
        .deferred(key::value)
        .onItem()
        .ifNull()
        .continueWith("")
        .onItem()
        .transformToMulti(apiKey -> apiKey.isBlank()
            ? misconfigured("no key")
            : call(apiKey, request))
        .onFailure()
        .recoverWithMulti(failure -> misconfigured(
            "key " + failure.getClass().getSimpleName()));
  }

  /**
   * Um token por byte UTF-8 do que vai no pedido, mais o raciocínio das voltas
   * anteriores, é sempre mais do que o fornecedor conta.
   */
  @Override
  public final long maxCostMicros(TurnRequest request) {
    long tokens = CEILING_MARGIN_TOKENS + bytes(request.instructions())
        + bytes(Json.write(request.input()));
    for (ToolDefinition tool : request.tools()) {
      tokens += bytes(tool.name()) + bytes(tool.description())
          + bytes(ToolSchemas.element(tool.input()).toString());
    }
    for (PastTurn turn : request.history()) {
      tokens += tokensOf(turn);
    }
    return settings.prices()
        .ceilingMicros(tokens, request.maxOutputTokens());
  }

  final ProviderSettings settings() {
    return settings;
  }

  /** O cliente HTTP do JDK, sem seguir redirecionamento. */
  static HttpClientBuilder httpClient() {
    return JdkHttpClient.builder().followRedirects(false);
  }

  /** O modelo do fornecedor para a chave lida. */
  abstract StreamingChatModel model(String apiKey);

  /** O estado de uma resposta que chegou ao fim. */
  abstract TurnStatus status(ChatResponse response);

  /**
   * O consumo, com o cache somado à entrada e o custo pela tabela. Vazio quando
   * a resposta não diz o que consumiu.
   */
  abstract Optional<InferenceUsage> usage(ChatResponse response);

  final InferenceUsage priced(ChatResponse response, long input, long output,
      long cacheRead, long cacheWrite) {
    String version = Objects.requireNonNullElse(
        response.metadata().modelName(), settings.modelName());
    long cost = settings.prices()
        .costMicros(input, cacheRead, cacheWrite, output);
    return new InferenceUsage(version, input, output, cost, cacheRead,
        cacheWrite);
  }

  // WHY: motivo que a porta não conhece fica como resposta inutilizável, com o
  // consumo, em vez de passar por sucesso.
  static TurnStatus statusOf(FinishReason reason) {
    if (reason == null) {
      return TurnStatus.OUT_OF_SHAPE;
    }
    return switch (reason) {
      case STOP, TOOL_EXECUTION -> TurnStatus.COMPLETED;
      case LENGTH -> TurnStatus.TRUNCATED;
      case CONTENT_FILTER -> TurnStatus.REFUSED;
      default -> TurnStatus.OUT_OF_SHAPE;
    };
  }

  static long orZero(Integer tokens) {
    return tokens == null ? 0 : tokens;
  }

  static List<ServerSentEvent> orEmpty(List<ServerSentEvent> events) {
    return events == null ? List.of() : events;
  }

  private static long bytes(String text) {
    return text == null ? 0 : text.getBytes(StandardCharsets.UTF_8).length;
  }

  private static long tokensOf(PastTurn turn) {
    long tokens = turn.continuation() == null
        ? 0
        : turn.continuation().outputTokens();
    for (ToolExchange exchange : turn.exchanges()) {
      tokens += bytes(exchange.call().callId()) + bytes(exchange.call().name())
          + bytes(Json.write(exchange.call().arguments()))
          + bytes(Json.write(exchange.result().value()));
    }
    return tokens;
  }

  private Multi<InferenceEvent> misconfigured(String cause) {
    ProviderFailures.warn(provider, TurnStatus.MISCONFIGURED.name(),
        ProviderFailures.NO_HTTP_STATUS, cause);
    return Multi.createFrom().item(unbilled(TurnStatus.MISCONFIGURED));
  }

  // WHY: o publisher da biblioteca tem um buffer limitado, e uma ferramenta
  // lenta do outro lado o estouraria; o limite de saída do pedido já limita o
  // que se acumula aqui.
  private Multi<InferenceEvent> call(String apiKey, TurnRequest request) {
    Answer answer = new Answer();
    return Multi.createFrom()
        .deferred(() -> Multi.createFrom()
            .publisher(modelFor(apiKey)
                .chat(Messages.request(request, settings.strictTools()))))
        .onItem()
        .transformToMultiAndConcatenate(answer::translate)
        .onFailure()
        .recoverWithMulti(answer::fail)
        .onCompletion()
        .invoke(answer::reportIfUnfinished)
        .onOverflow()
        .bufferUnconditionally();
  }

  private StreamingChatModel modelFor(String apiKey) {
    KeyedModel current = cached.get();
    if (current == null || !current.apiKey().equals(apiKey)) {
      current = new KeyedModel(apiKey, model(apiKey));
      cached.set(current);
    }
    return current.model();
  }

  private static TurnEnded unbilled(TurnStatus status) {
    return new TurnEnded(status, InferenceUsage.NONE, Duration.ZERO);
  }

  // WHY: classe, e não registro, cujo texto padrão mostraria a chave.
  private static final class KeyedModel {

    private final String apiKey;
    private final StreamingChatModel model;

    KeyedModel(String apiKey, StreamingChatModel model) {
      this.apiKey = apiKey;
      this.model = model;
    }

    String apiKey() {
      return apiKey;
    }

    StreamingChatModel model() {
      return model;
    }
  }

  /** O que uma volta já viu da resposta. */
  private final class Answer {

    private boolean invalidCall;
    private boolean finished;

    Multi<InferenceEvent> translate(ChatModelStreamingEvent event) {
      if (event instanceof CompleteToolCall complete) {
        return requested(complete.toolExecutionRequest());
      }
      if (event instanceof CompleteResponse complete) {
        return end(complete.chatResponse());
      }
      return Multi.createFrom().empty();
    }

    Multi<InferenceEvent> fail(Throwable failure) {
      finished = true;
      ProviderFailures.httpStatus(failure)
          .stream()
          .filter(ProviderFailures::rejectsTheKey)
          .forEach(rejected -> key.invalidate());
      Optional<TurnStatus> status = ProviderFailures.status(provider, failure);
      return status.isPresent()
          ? Multi.createFrom().item(unbilled(status.get()))
          : Multi.createFrom().empty();
    }

    void reportIfUnfinished() {
      if (!finished) {
        ProviderFailures.warn(provider, ProviderFailures.UNKNOWN,
            ProviderFailures.NO_HTTP_STATUS, "stream ended early");
      }
    }

    private Multi<InferenceEvent> requested(ToolExecutionRequest request) {
      Optional<ToolCall> call = Json.object(request.arguments())
          .map(arguments -> new ToolCall(request.id(), request.name(),
              arguments));
      if (call.isEmpty()) {
        invalidCall = true;
        return Multi.createFrom().empty();
      }
      return Multi.createFrom().item(new ToolRequested(call.get()));
    }

    private Multi<InferenceEvent> end(ChatResponse response) {
      finished = true;
      Optional<InferenceUsage> usage = usage(response);
      if (usage.isEmpty()) {
        ProviderFailures.warn(provider, ProviderFailures.UNKNOWN,
            ProviderFailures.NO_HTTP_STATUS, "answer without usage");
        return Multi.createFrom().empty();
      }
      TurnStatus status = status(response);
      if (status == TurnStatus.COMPLETED && invalidCall) {
        status = TurnStatus.OUT_OF_SHAPE;
      }
      LangChain4jContinuation continuation = status == TurnStatus.COMPLETED
          ? new LangChain4jContinuation(response.aiMessage(),
              usage.get().outputTokens())
          : null;
      return Multi.createFrom()
          .item(new TurnEnded(status, usage.get(), Duration.ZERO,
              continuation));
    }
  }
}
