package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiResponsesChatResponseMetadata;
import dev.langchain4j.model.openai.OpenAiResponsesStreamingChatModel;
import dev.langchain4j.model.openai.OpenAiTokenUsage;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import java.util.List;
import java.util.Optional;

/** A volta da OpenAI, pela Responses API. */
public final class OpenAiTurnInference extends LangChain4jTurnInference {

  // WHY: com store=false o serviço só devolve o raciocínio para a volta seguinte
  // quando o pedido o inclui, e a biblioteca não o inclui sozinha.
  private static final List<String> INCLUDE = List
      .of("reasoning.encrypted_content");

  private static final String REFUSAL = "refusal";

  public OpenAiTurnInference(ProviderSettings settings, ProviderKey key) {
    super(InferenceProvider.OPENAI, settings, key);
  }

  @Override
  StreamingChatModel model(String apiKey) {
    OpenAiResponsesStreamingChatModel.Builder builder = OpenAiResponsesStreamingChatModel
        .builder()
        .httpClientBuilder(WatchedHttpClient.builder(httpClient()))
        .baseUrl(settings().endpoint().toString())
        .apiKey(apiKey)
        .modelName(settings().modelName())
        .store(false)
        .include(INCLUDE)
        .parallelToolCalls(true);
    if (!settings().reasoningEffort().isEmpty()) {
      builder.reasoningEffort(settings().reasoningEffort());
    }
    return builder.build();
  }

  // WHY: a recusa chega numa resposta completa, e só os eventos crus a mostram.
  @Override
  TurnStatus status(ChatResponse response) {
    boolean refused = events(response).stream()
        .map(event -> Json.tree(event.data()))
        .flatMap(Optional::stream)
        .anyMatch(OpenAiTurnInference::isRefusal);
    return refused
        ? TurnStatus.REFUSED
        : statusOf(response.metadata().finishReason());
  }

  @Override
  Optional<InferenceUsage> usage(ChatResponse response) {
    if (!(response.metadata()
        .tokenUsage() instanceof OpenAiTokenUsage tokens)
        || tokens.inputTokenCount() == null) {
      return Optional.empty();
    }
    OpenAiTokenUsage.InputTokensDetails details = tokens.inputTokensDetails();
    long cacheRead = details == null ? 0 : orZero(details.cachedTokens());
    long cacheWrite = details == null ? 0 : orZero(details.cacheWriteTokens());
    return Optional.of(priced(response, tokens.inputTokenCount(),
        orZero(tokens.outputTokenCount()), cacheRead, cacheWrite));
  }

  private static List<ServerSentEvent> events(ChatResponse response) {
    return response
        .metadata() instanceof OpenAiResponsesChatResponseMetadata metadata
            ? orEmpty(metadata.rawServerSentEvents())
            : List.of();
  }

  private static boolean isRefusal(JsonNode event) {
    if (event.path("type").asText().startsWith("response.refusal.")) {
      return true;
    }
    for (JsonNode item : event.path("response").path("output")) {
      for (JsonNode content : item.path("content")) {
        if (REFUSAL.equals(content.path("type").asText())) {
          return true;
        }
      }
    }
    return false;
  }
}
