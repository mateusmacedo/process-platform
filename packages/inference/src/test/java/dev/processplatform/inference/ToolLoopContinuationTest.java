package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.CEILING;
import static dev.processplatform.inference.LoopFakes.LIMITS;
import static dev.processplatform.inference.LoopFakes.PATIENCE;
import static dev.processplatform.inference.LoopFakes.id;
import static dev.processplatform.inference.LoopFakes.request;
import static dev.processplatform.inference.LoopFakes.requested;
import static dev.processplatform.inference.LoopFakes.usage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.processplatform.inference.LoopFakes.Bench;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnContinuation;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/** A continuação de cada volta no laço e o que ela não pode alcançar. */
@Timeout(60)
class ToolLoopContinuationTest {

  private static final String SECRET = "RACIOCINIO-DO-MODELO";

  private final Bench bench = new Bench();

  // WHY: o toString padrão do record mostra o conteúdo, para um vazamento
  // aparecer nas asserções.
  private record Thought(String content, long outputTokens)
      implements
        TurnContinuation {
  }

  private static Thought thought(int number) {
    return new Thought(SECRET + "-" + number, number);
  }

  private void script(String callId, TurnContinuation continuation) {
    script(callId, usage(1, 10), continuation);
  }

  private void script(String callId, InferenceUsage used,
      TurnContinuation continuation) {
    bench.inference.scripted.add(List.<InferenceEvent>of(
        requested(callId, "read_step", id(callId)),
        new TurnEnded(TurnStatus.COMPLETED, used, Duration.ZERO,
            continuation)));
  }

  private Uni<LoopOutcome> execution() {
    return bench.loop(LIMITS).execute(request());
  }

  private LoopOutcome outcome() {
    return execution().await().atMost(PATIENCE);
  }

  private List<PastTurn> historyOfRequest(int number) {
    return bench.inference.requests.get(number - 1).history();
  }

  @Test
  void givesEveryContinuationBackUnchangedAndInOrder() {
    Thought first = thought(1);
    Thought second = thought(2);
    script("a", first);
    script("b", second);

    outcome();

    assertEquals(3, bench.inference.requests.size());
    assertSame(first, historyOfRequest(2).get(0).continuation());
    assertSame(first, historyOfRequest(3).get(0).continuation());
    assertSame(second, historyOfRequest(3).get(1).continuation());
  }

  @Test
  void goesOnWithATurnThatHasNoContinuation() {
    Thought first = thought(1);
    Thought third = thought(3);
    script("a", first);
    script("b", null);
    script("c", third);

    LoopOutcome outcome = outcome();

    assertEquals(LoopEnd.FINISHED, outcome.report().end());
    assertEquals(3, historyOfRequest(4).size());
    assertSame(first, historyOfRequest(4).get(0).continuation());
    assertNull(historyOfRequest(4).get(1).continuation());
    assertSame(third, historyOfRequest(4).get(2).continuation());
  }

  @Test
  void asksTheCeilingOfTheRequestThatCarriesTheContinuations() {
    script("a", thought(5));
    script("b", thought(7));
    ToolLoop loop = new ToolLoop(pricingContinuations(),
        List.of(bench.read, bench.part), bench.gate, LIMITS);

    loop.execute(request()).await().atMost(PATIENCE);

    assertEquals(List.of(CEILING, CEILING + 5, CEILING + 12),
        bench.gate.ceilings);
  }

  private TurnInference pricingContinuations() {
    return new TurnInference() {

      @Override
      public Multi<InferenceEvent> turn(TurnRequest asked) {
        return bench.inference.turn(asked);
      }

      @Override
      public long maxCostMicros(TurnRequest asked) {
        return CEILING + asked.history().stream()
            .mapToLong(turn -> turn.continuation().outputTokens())
            .sum();
      }
    };
  }

  @Test
  void keepsTheContinuationOutOfWhatItHandsBackToBeRecorded() {
    script("a", thought(1));

    LoopOutcome outcome = outcome();

    assertFalse(outcome.toString().contains(SECRET), outcome.toString());
    assertFalse(outcome.report().toString().contains(SECRET));
    assertFalse(outcome.history().toString().contains(SECRET));
  }

  @Test
  void keepsTheContinuationOutOfTheTextOfWhatPassesThroughThePorts() {
    script("a", thought(1));

    outcome();

    TurnRequest carrying = bench.inference.requests.get(1);
    TurnEnded ended = bench.gate.settled.get(0);
    assertFalse(carrying.toString().contains(SECRET), carrying.toString());
    assertFalse(ended.toString().contains(SECRET), ended.toString());
  }

  @Test
  void keepsTheContinuationOutOfTheFailureOfALaterTurn() {
    script("a", thought(1));
    script("b", thought(2));
    bench.read.answer = arguments -> "b".equals(arguments.get("id"))
        ? Uni.createFrom().failure(new IllegalStateException("leitura caiu"))
        : Uni.createFrom().item(ToolResult.of(arguments));

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        this::outcome);

    StringWriter trace = new StringWriter();
    failure.printStackTrace(new PrintWriter(trace));
    assertFalse(trace.toString().contains(SECRET), trace.toString());
  }

  @Test
  void addsTheCacheTokensOfEveryTurnToTheReport() {
    script("a", new InferenceUsage("fake", 100, 5, 30, 60, 20), null);
    script("b", new InferenceUsage("fake", 200, 7, 40, 150, 10), null);

    InferenceUsage spent = outcome().report().usage();

    assertEquals(210, spent.cacheReadTokens());
    assertEquals(30, spent.cacheWriteTokens());
    assertEquals(301, spent.inputTokens());
    assertEquals(80, spent.costMicros());
  }
}
