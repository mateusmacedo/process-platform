package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.assistance.consumer.adapters.in.queue.CapturedLines;
import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.subscription.Cancellable;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

// WHY: o SmallRye não aceita relógio de fora; o que passa da espera usa uma
// espera curta e observa, com limite, o fornecedor voltar a ser chamado.
class CircuitBreakingTurnInferenceTest {

  private static final Duration LONG_WAIT = Duration.ofHours(1);
  private static final Duration SHORT_WAIT = Duration.ofMillis(500);
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private final List<String> measures = new CopyOnWriteArrayList<>();
  private final Scripted anthropic = new Scripted();

  @Test
  void opensAfterThreeFailuresInARowAndRejectsWithoutCalling() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    times(3, () -> end(guarded));

    InferenceEvent.TurnEnded rejected = end(guarded);
    end(guarded);

    assertEquals(3, anthropic.calls.get());
    assertEquals(TurnStatus.UNAVAILABLE, rejected.status());
    assertEquals(InferenceUsage.NONE, rejected.usage());
    assertEquals(Duration.ZERO, rejected.retryAfter());
    List<String> open = measured("ProviderCircuitOpen");
    assertEquals(2, open.size(), measures.toString());
    assertTrue(open.stream()
        .allMatch(line -> line.contains("\"Provider\":\"anthropic\"")));
  }

  @Test
  void keepsClosedWhenASuccessBreaksTheSequence() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    times(2, () -> end(guarded));
    anthropic.answers(TurnStatus.COMPLETED);
    end(guarded);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    times(2, () -> end(guarded));

    end(guarded);

    assertEquals(6, anthropic.calls.get());
  }

  @ParameterizedTest
  @EnumSource(names = {"COMPLETED", "REFUSED", "TRUNCATED", "OUT_OF_SHAPE",
      "MISCONFIGURED"})
  void doesNotCountAsFailureWhatTheProviderAnswered(TurnStatus status) {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answers(status);

    times(6, () -> end(guarded));

    assertEquals(6, anthropic.calls.get());
  }

  @Test
  void countsTheProviderLimitAsFailure() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answers(TurnStatus.LIMITED);

    times(6, () -> end(guarded));

    assertEquals(3, anthropic.calls.get());
  }

  @Test
  void doesNotCountCancellationAsFailure() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answersWith(() -> Multi.createFrom().nothing());

    for (int turn = 0; turn < 6; turn++) {
      Cancellable waiting = guarded.turn(request()).subscribe()
          .with(event -> {
          });
      waiting.cancel();
    }

    assertEquals(6, anthropic.calls.get());
  }

  @Test
  void countsTheTurnThatEndsWithoutItsEnd() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answersWith(() -> Multi.createFrom().empty());

    times(6, () -> collect(guarded));

    assertEquals(3, anthropic.calls.get());
  }

  @Test
  void countsTheTurnThatBreaksInTheMiddle() {
    TurnInference guarded = guarded(anthropic, LONG_WAIT);
    anthropic.answersWith(
        () -> Multi.createFrom().failure(new IllegalStateException("cut")));

    times(6, () -> guarded.turn(request()).onFailure().recoverWithCompletion()
        .collect().asList().await().atMost(PATIENCE));

    assertEquals(3, anthropic.calls.get());
  }

  @Test
  void endsTheTurnTheAdapterCouldNotStart() {
    TurnInference guarded = guarded(new Unstartable(), LONG_WAIT);

    assertThrows(IllegalStateException.class, () -> collect(guarded));
  }

  @Test
  void countsTheTurnThatHangsUntilTheDeadline() {
    TurnInference hanging = new TurnInferenceByProvider(
        Map.of(InferenceProvider.ANTHROPIC, guarded(anthropic, LONG_WAIT)));
    anthropic.answersWith(() -> Multi.createFrom().nothing());

    times(6, () -> hanging.turn(request(Duration.ofMillis(200))).collect()
        .asList().await().atMost(PATIENCE));

    assertEquals(3, anthropic.calls.get());
  }

  @Test
  void asksTheProviderAgainAfterTheWaitAndClosesOnSuccess() {
    TurnInference guarded = guarded(anthropic, SHORT_WAIT);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    times(3, () -> end(guarded));
    assertEquals(TurnStatus.UNAVAILABLE, end(guarded).status());
    assertEquals(3, anthropic.calls.get());
    anthropic.answers(TurnStatus.COMPLETED);

    awaitCall(guarded, 4);
    times(3, () -> end(guarded));

    assertEquals(7, anthropic.calls.get());
  }

  @Test
  void opensAgainWhenTheTrialTurnFails() {
    TurnInference guarded = guarded(anthropic, SHORT_WAIT);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    times(3, () -> end(guarded));

    awaitCall(guarded, 4);
    end(guarded);

    assertEquals(4, anthropic.calls.get());
  }

  @Test
  void keepsTheOtherProviderAnswering() {
    Scripted openAi = new Scripted();
    TurnInference first = guarded(anthropic, LONG_WAIT);
    TurnInference second = new CircuitBreakingTurnInference(
        InferenceProvider.OPENAI, openAi, metrics(), LONG_WAIT);
    anthropic.answers(TurnStatus.UNAVAILABLE);
    openAi.answers(TurnStatus.COMPLETED);
    times(4, () -> end(first));

    InferenceEvent.TurnEnded answered = end(second);

    assertEquals(TurnStatus.COMPLETED, answered.status());
    assertEquals(1, openAi.calls.get());
  }

  @Test
  void writesOneLineWhenItOpensAndOneWhenItCloses() {
    try (CapturedLines lines = CapturedLines
        .of(CircuitBreakingTurnInference.class.getName())) {
      TurnInference guarded = guarded(anthropic, SHORT_WAIT);
      anthropic.answers(TurnStatus.UNAVAILABLE);
      times(6, () -> end(guarded));

      assertEquals(1, lines.all().size(), lines.all().toString());
      anthropic.answers(TurnStatus.COMPLETED);
      awaitCall(guarded, 4);
      end(guarded);

      assertEquals(2, lines.all().size(), lines.all().toString());
      assertEquals(2, lines.atLevel(Level.WARN).size());
      assertEquals(2, lines.containing("provider=anthropic").size());
    }
  }

  @Test
  void asksTheAdapterForTheCeiling() {
    assertEquals(42,
        guarded(anthropic, LONG_WAIT).maxCostMicros(request()));
  }

  private TurnInference guarded(TurnInference adapter, Duration wait) {
    return new CircuitBreakingTurnInference(InferenceProvider.ANTHROPIC,
        adapter, metrics(), wait);
  }

  private MetricLines metrics() {
    return new MetricLines("assistance-consumer", Clock.systemUTC(),
        measures::add);
  }

  private List<String> measured(String name) {
    return measures.stream().filter(line -> line.contains("\"" + name + "\":"))
        .toList();
  }

  private void awaitCall(TurnInference guarded, int expected) {
    long limit = System.nanoTime() + PATIENCE.toNanos();
    while (anthropic.calls.get() < expected && System.nanoTime() < limit) {
      end(guarded);
      Thread.onSpinWait();
    }
    assertEquals(expected, anthropic.calls.get());
  }

  private static void times(int times, Runnable action) {
    for (int turn = 0; turn < times; turn++) {
      action.run();
    }
  }

  private static List<InferenceEvent> collect(TurnInference inference) {
    return inference.turn(request()).collect().asList().await()
        .atMost(PATIENCE);
  }

  private static InferenceEvent.TurnEnded end(TurnInference inference) {
    List<InferenceEvent> events = collect(inference);
    return (InferenceEvent.TurnEnded) events.get(events.size() - 1);
  }

  private static TurnRequest request() {
    return request(Duration.ofSeconds(1));
  }

  private static TurnRequest request(Duration timeout) {
    return new TurnRequest(InferenceProvider.ANTHROPIC, "instruções", Map.of(),
        List.of(), List.of(), 100, timeout);
  }

  private static final class Scripted implements TurnInference {

    private final AtomicInteger calls = new AtomicInteger();
    private Supplier<Multi<InferenceEvent>> script;

    void answers(TurnStatus status) {
      answersWith(() -> Multi.createFrom().item(new InferenceEvent.TurnEnded(
          status, InferenceUsage.NONE, Duration.ZERO)));
    }

    void answersWith(Supplier<Multi<InferenceEvent>> next) {
      script = next;
    }

    @Override
    public Multi<InferenceEvent> turn(TurnRequest request) {
      return Multi.createFrom().deferred(() -> {
        calls.incrementAndGet();
        return script.get();
      });
    }

    @Override
    public long maxCostMicros(TurnRequest request) {
      return 42;
    }
  }

  private static final class Unstartable implements TurnInference {

    @Override
    public Multi<InferenceEvent> turn(TurnRequest request) {
      throw new IllegalStateException("cut");
    }

    @Override
    public long maxCostMicros(TurnRequest request) {
      return 0;
    }
  }
}
