package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(60)
class TwoProvidersTest {

  private static final TokenPrices PRICES = new TokenPrices(2_000_000,
      2_500_000, 100_000, 10_000_000);

  private final FakeProvider anthropic = silent();
  private final FakeProvider openai = silent();

  private static FakeProvider silent() {
    return new FakeProvider(request -> FakeProvider.status(429, "{}"));
  }

  @AfterEach
  void close() {
    anthropic.close();
    openai.close();
  }

  private static TurnRequest request(InferenceProvider provider) {
    return new TurnRequest(provider, "Monte.", Map.of("text", "a"), List.of(),
        List.of(), 100, Duration.ofSeconds(10));
  }

  private TurnStatus run(TurnInferenceByProvider router,
      InferenceProvider provider) {
    return router.turn(request(provider))
        .collect()
        .last()
        .map(end -> ((TurnEnded) end).status())
        .await()
        .atMost(Duration.ofSeconds(10));
  }

  private AnthropicTurnInference anthropicAdapter() {
    return new AnthropicTurnInference(new ProviderSettings("claude-sonnet-5-6",
        anthropic.endpoint(), PRICES, "", true), new CountingKey());
  }

  private OpenAiTurnInference openAiAdapter() {
    return new OpenAiTurnInference(new ProviderSettings("gpt-6.2-sol",
        openai.endpoint(), PRICES, "medium", true), new CountingKey());
  }

  @Test
  void sendsEachRequestOnlyToItsProvider() {
    TurnInferenceByProvider router = new TurnInferenceByProvider(
        Map.of(InferenceProvider.ANTHROPIC, anthropicAdapter(),
            InferenceProvider.OPENAI, openAiAdapter()));

    run(router, InferenceProvider.OPENAI);

    assertEquals(1, openai.received().size());
    assertEquals(0, anthropic.received().size());
  }

  @Test
  void sendsNothingForAProviderWithoutAdapter() {
    TurnInferenceByProvider router = new TurnInferenceByProvider(
        Map.of(InferenceProvider.ANTHROPIC, anthropicAdapter()));

    TurnStatus status = run(router, InferenceProvider.OPENAI);

    assertEquals(TurnStatus.UNAVAILABLE, status);
    assertEquals(0, openai.received().size() + anthropic.received().size());
  }
}
