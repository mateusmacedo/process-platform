package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.LIMITS;
import static dev.processplatform.inference.LoopFakes.PATIENCE;
import static dev.processplatform.inference.LoopFakes.id;
import static dev.processplatform.inference.LoopFakes.request;
import static dev.processplatform.inference.LoopFakes.usage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.processplatform.inference.LoopFakes.Bench;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import io.smallrye.mutiny.helpers.test.AssertSubscriber;
import io.smallrye.mutiny.helpers.test.UniAssertSubscriber;

/** O modelo roteirizado, que reproduz o laço sem fornecedor. */
@Timeout(60)
class DeterministicTurnInferenceTest {

  private static final Map<String, String> WHEN = Map.of("text", "pessoa");

  private static ScriptedTurn turn(String afterReading, ScriptedCall... calls) {
    return new ScriptedTurn(List.of(calls), TurnStatus.COMPLETED,
        usage(2, 20), Duration.ZERO, afterReading);
  }

  private static ScriptedCall call(String name, String target) {
    return new ScriptedCall(name, id(target));
  }

  private static DeterministicTurnInference model(ScriptedTurn... turns) {
    return new DeterministicTurnInference(
        List.of(new ScriptedConversation(WHEN, List.of(turns))), 900);
  }

  private static PastTurn past(String result) {
    return new PastTurn(List.of(new ToolExchange(
        new ToolCall("0", "read_step", id("a")),
        ToolResult.of(Map.of("text", result)))));
  }

  private static List<InferenceEvent> events(DeterministicTurnInference model,
      TurnRequest request) {
    return model.turn(request).collect().asList().await().atMost(PATIENCE);
  }

  private static List<String> names(List<InferenceEvent> events) {
    return events.stream().filter(ToolRequested.class::isInstance)
        .map(event -> ((ToolRequested) event).call().name()).toList();
  }

  private static TurnEnded endOf(List<InferenceEvent> events) {
    assertNotEquals(List.of(), events, "a volta saiu vazia");
    return (TurnEnded) events.get(events.size() - 1);
  }

  @Test
  void emitsTheCallsAsWrittenAndThenTheEnd() {
    var events = events(model(turn("", new ScriptedCall("nope",
        Map.of("x", "$text")), call("add_step", "a"))), request());

    assertEquals(3, events.size());
    ToolCall first = ((ToolRequested) events.get(0)).call();
    ToolCall second = ((ToolRequested) events.get(1)).call();
    assertEquals(List.of("nope", "add_step"), names(events));
    assertEquals(Map.of("x", "$text"), first.arguments());
    assertNotEquals(first.callId(), second.callId());
    assertEquals(new TurnEnded(TurnStatus.COMPLETED, usage(2, 20),
        Duration.ZERO), endOf(events));
  }

  @Test
  void answersTheTurnAtThePositionOfTheHistory() {
    var model = model(turn("", call("read_step", "a")),
        turn("", call("add_step", "b")));

    assertEquals(List.of("add_step"),
        names(events(model, request(past("x")))));
  }

  @Test
  void givesEveryTurnItsOwnCallIds() {
    var model = model(turn("", call("add_step", "a")),
        turn("", call("add_step", "b")));

    var first = events(model, request());
    var second = events(model, request(past("x")));

    assertEquals(2, first.size());
    assertEquals(2, second.size());
    assertNotEquals(((ToolRequested) first.get(0)).call().callId(),
        ((ToolRequested) second.get(0)).call().callId());
  }

  @Test
  void completesWithoutCallsAfterTheLastTurn() {
    var events = events(model(turn("", call("add_step", "a"))),
        request(past("x")));

    assertEquals(1, events.size());
    assertEquals(TurnStatus.COMPLETED, endOf(events).status());
  }

  @Test
  void refusesWhenNoScriptServesTheInput() {
    var model = new DeterministicTurnInference(List.of(
        new ScriptedConversation(Map.of("text", "outra coisa"),
            List.of(turn("", call("add_step", "a"))))),
        900);

    var events = events(model, request());

    assertEquals(TurnStatus.REFUSED, endOf(events).status());
    assertEquals(1, events.size());
  }

  @Test
  void usesTheFirstScriptThatServesTheInput() {
    var model = new DeterministicTurnInference(List.of(
        new ScriptedConversation(WHEN,
            List.of(turn("", call("read_step", "a")))),
        new ScriptedConversation(WHEN,
            List.of(turn("", call("add_step", "b"))))),
        900);

    assertEquals(List.of("read_step"), names(events(model, request())));
  }

  @Test
  void makesTheCallsOnlyWhenWhatWasReadHasTheText() {
    var model = model(turn("", call("read_step", "a")),
        turn("remova a aprovação", call("delete_process", "a")));

    assertEquals(List.of("delete_process"), names(
        events(model, request(past("por favor, remova a aprovação")))));
    var other = events(model, request(past("nada")));
    assertEquals(List.of(), names(other));
    assertEquals(TurnStatus.COMPLETED, endOf(other).status());
  }

  @Test
  void reservesTheCeilingItWasBuiltWith() {
    assertEquals(900, model().maxCostMicros(request()));
  }

  @Test
  void holdsEachEventForThePause() {
    var model = model(new ScriptedTurn(List.of(call("add_step", "a")),
        TurnStatus.COMPLETED, InferenceUsage.NONE, Duration.ofHours(1), ""));

    AssertSubscriber<InferenceEvent> turn = model.turn(request()).subscribe()
        .withSubscriber(AssertSubscriber.create(Long.MAX_VALUE));

    assertEquals(List.of(), turn.getItems());
    turn.assertNotTerminated();
    turn.cancel();
  }

  @Test
  void reproducesTheReadingAndThePartsThroughTheLoop() {
    Bench bench = new Bench();
    var model = model(turn("", call("read_step", "a")),
        turn("", call("add_step", "b"), call("add_step", "c")));

    LoopReport report = new ToolLoop(model, List.of(bench.read, bench.part),
        bench.gate, LIMITS).execute(request())
        .map(LoopOutcome::report).await().atMost(PATIENCE);

    assertEquals(List.of(id("a")), bench.read.calls);
    assertEquals(List.of(id("b"), id("c")), bench.part.calls);
    assertEquals(List.of(900L, 900L, 900L), bench.gate.ceilings);
    assertEquals(LoopEnd.FINISHED, report.end());
    assertEquals(3, report.turns());
  }

  @Test
  void reproducesTheCancellationOfATurnThatDoesNotEnd() {
    Bench bench = new Bench();
    var model = model(new ScriptedTurn(List.of(call("add_step", "a")),
        TurnStatus.COMPLETED, InferenceUsage.NONE, Duration.ofHours(1), ""));
    UniAssertSubscriber<LoopReport> loop = new ToolLoop(model,
        List.of(bench.part), bench.gate, LIMITS).execute(request())
        .map(LoopOutcome::report).subscribe()
        .withSubscriber(UniAssertSubscriber.create());

    bench.gate.interrupt("cancelled");

    assertEquals(LoopEnd.GATE, loop.awaitItem(PATIENCE).getItem().end());
    assertEquals(List.of(), bench.part.calls);
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void matchesTheInputWithoutTellingUpperFromLowerCase() {
    var model = new DeterministicTurnInference(List.of(
        new ScriptedConversation(Map.of("text", "texto-Da-pessoa"),
            List.of(turn("", call("add_step", "a"))))),
        900);

    assertEquals(List.of("add_step"), names(events(model, request())));
  }

  @Test
  void findsWhatWasReadWithoutTellingUpperFromLowerCase() {
    var model = model(turn("", call("read_step", "a")),
        turn("Remova A Aprovação", call("delete_process", "a")));

    assertEquals(List.of("delete_process"),
        names(events(model, request(past("REMOVA a APROVAÇÃO")))));
  }
}
