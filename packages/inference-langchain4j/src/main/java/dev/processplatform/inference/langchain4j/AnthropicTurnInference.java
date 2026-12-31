package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.model.anthropic.AnthropicChatResponseMetadata;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.anthropic.AnthropicTokenUsage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import java.util.List;
import java.util.Optional;

/** A volta da Anthropic, pela Messages API. */
public final class AnthropicTurnInference extends LangChain4jTurnInference {

  private static final String REFUSAL = "refusal";
  private static final String FULL_CONTEXT = "model_context_window_exceeded";

  public AnthropicTurnInference(ProviderSettings settings, ProviderKey key) {
    super(InferenceProvider.ANTHROPIC, settings, key);
  }

  @Override
  StreamingChatModel model(String apiKey) {
    return AnthropicStreamingChatModel.builder()
        .httpClientBuilder(httpClient())
        .baseUrl(settings().endpoint().toString())
        .apiKey(apiKey)
        .modelName(settings().modelName())
        .returnThinking(true)
        .sendThinking(true)
        .cacheSystemMessages(true)
        .cacheTools(true)
        .cacheAutomatically(true)
        .build();
  }

  // WHY: a biblioteca junta a recusa e a janela cheia num motivo genérico, e só
  // o stop_reason do evento cru as separa.
  @Override
  TurnStatus status(ChatResponse response) {
    return switch (stopReason(response)) {
      case REFUSAL -> TurnStatus.REFUSED;
      case FULL_CONTEXT -> TurnStatus.TRUNCATED;
      default -> statusOf(response.metadata().finishReason());
    };
  }

  // WHY: a biblioteca preenche zero quando o fornecedor não manda o consumo.
  @Override
  Optional<InferenceUsage> usage(ChatResponse response) {
    if (!(response.metadata()
        .tokenUsage() instanceof AnthropicTokenUsage tokens)) {
      return Optional.empty();
    }
    long cacheRead = orZero(tokens.cacheReadInputTokens());
    long cacheWrite = orZero(tokens.cacheCreationInputTokens());
    long input = orZero(tokens.inputTokenCount()) + cacheRead + cacheWrite;
    long output = orZero(tokens.outputTokenCount());
    return input + output == 0
        ? Optional.empty()
        : Optional.of(priced(response, input, output, cacheRead, cacheWrite));
  }

  private static String stopReason(ChatResponse response) {
    return events(response).stream()
        .map(event -> Json.tree(event.data()))
        .flatMap(Optional::stream)
        .map(data -> data.path("delta").path("stop_reason"))
        .filter(JsonNode::isTextual)
        .map(JsonNode::asText)
        .findFirst()
        .orElse("");
  }

  private static List<ServerSentEvent> events(ChatResponse response) {
    return response
        .metadata() instanceof AnthropicChatResponseMetadata metadata
            ? orEmpty(metadata.rawServerSentEvents())
            : List.of();
  }
}
