package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.CEILING;
import static dev.processplatform.inference.LoopFakes.PATIENCE;
import static dev.processplatform.inference.LoopFakes.id;
import static dev.processplatform.inference.LoopFakes.request;
import static dev.processplatform.inference.LoopFakes.requested;
import static dev.processplatform.inference.LoopFakes.turnWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.processplatform.inference.LoopFakes.FakeInference;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.helpers.test.AssertSubscriber;

/** O roteador da volta e o prazo dela. */
@Timeout(60)
class TurnInferenceByProviderTest {

  private final FakeInference anthropic = new FakeInference(new ArrayList<>());
  private final FakeInference openai = new FakeInference(new ArrayList<>());
  private final TurnInferenceByProvider router = new TurnInferenceByProvider(
      Map.of(InferenceProvider.ANTHROPIC, anthropic, InferenceProvider.OPENAI,
          openai));

  private static TurnRequest within(Duration timeout) {
    TurnRequest base = request();
    return new TurnRequest(base.provider(), base.instructions(), base.input(),
        base.tools(), base.history(), base.maxOutputTokens(), timeout);
  }

  private static AssertSubscriber<InferenceEvent> follow(
      TurnInferenceByProvider router, TurnRequest request) {
    return router.turn(request).subscribe()
        .withSubscriber(AssertSubscriber.create(Long.MAX_VALUE));
  }

  @Test
  void handsTheTurnToTheAdapterOfTheProviderAndToNoOther() {
    var events = router.turn(request()).collect().asList().await()
        .atMost(PATIENCE);

    assertEquals(turnWith(), events);
    assertEquals(1, anthropic.requests.size());
    assertEquals(0, openai.requests.size());
    assertEquals(CEILING, router.maxCostMicros(request()));
  }

  @Test
  void endsAsUnavailableAndFreeWhenTheProviderHasNoAdapter() {
    var empty = new TurnInferenceByProvider(Map.of());

    var events = empty.turn(request()).collect().asList().await()
        .atMost(PATIENCE);

    assertEquals(List.of(new InferenceEvent.TurnEnded(TurnStatus.UNAVAILABLE,
        InferenceUsage.NONE, Duration.ZERO)), events);
  }

  @Test
  void cutsTheTurnAtItsTimeoutWithoutInventingItsEnd() {
    anthropic.manual = true;
    var turn = follow(router, within(Duration.ofMillis(500)));
    var part = requested("1", "add_step", id("a"));

    anthropic.emit(part);
    turn.awaitCompletion(PATIENCE);

    assertEquals(List.of(part), turn.getItems());
    assertEquals(1, anthropic.cancellations);
  }

  @Test
  void neverEndsATurnWhoseStreamBroke() {
    anthropic.manual = true;
    var turn = follow(router, request());
    var part = requested("1", "add_step", id("a"));

    anthropic.emit(part);
    anthropic.breakOff(new IllegalStateException("conexão"));

    assertEquals(List.of(part), turn.getItems());
  }

  @Test
  void cutsAtTheTimeoutOfTheWholeTurnAStreamThatNeverGoesQuiet()
      throws InterruptedException {
    InferenceEvent part = requested("1", "add_step", id("a"));
    anthropic.stream = Multi.createFrom().ticks()
        .every(Duration.ofMillis(20)).onItem().transform(tick -> part);

    var turn = follow(router, within(Duration.ofSeconds(1)));
    turn.awaitCompletion(PATIENCE);

    assertTrue(turn.getItems().stream().allMatch(part::equals));
    assertTrue(
        anthropic.cancelled.await(PATIENCE.toSeconds(), TimeUnit.SECONDS),
        "a assinatura do adaptador não foi cancelada");
  }
}
