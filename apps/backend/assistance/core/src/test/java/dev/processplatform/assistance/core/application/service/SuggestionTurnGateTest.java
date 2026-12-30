package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;

class SuggestionTurnGateTest {

  private final AnswerBench bench = new AnswerBench();
  private final Scenario scenario = bench.scenario;
  private final Suggestion attempted = claimed();

  @Test
  void reservesTheCeilingAndRenewsTheLeaseToAdmitATurn() {
    Admission admission = admitTurn(gate(), 1);

    assertTrue(admission.isAdmitted());
    assertEquals(List.of(new InMemoryReservations.Reservation(1, 1,
        ScriptedTurns.CEILING, false)), bench.reservations.all());
    assertEquals(List.of(Scenario.NOW.plusSeconds(55)),
        bench.progress.leases());
  }

  @Test
  void countsWhatTheReadingsReturnedInTheContext() {
    bench.limitedTo(
        AnswerFixtures.limits(AnswerFixtures.LOOP, 8_000, 10_000));
    TurnRequest asked = attempted.turnRequest(InferenceProvider.ANTHROPIC,
        bench.limits, Scenario.NOW);
    ToolExchange reading = new ToolExchange(
        new ToolCall("c-1", "read_step", Map.of()),
        ToolResult.of(Map.of("text", "x".repeat(10_000))));
    TurnRequest grown = new TurnRequest(asked.provider(), asked.instructions(),
        asked.input(), asked.tools(), List.of(new PastTurn(List.of(reading))),
        asked.maxOutputTokens(), asked.timeout());
    SuggestionTurnGate gate = gate();

    Admission first = awaitResult(
        gate.admitTurn(asked, 1, ScriptedTurns.CEILING));
    Admission second = awaitResult(
        gate.admitTurn(grown, 2, ScriptedTurns.CEILING));

    assertTrue(first.isAdmitted(), first.reason());
    assertEquals("context_too_large", second.reason());
  }

  @Test
  void numbersItsOwnReservationsWhenTheTurnNumberRepeats() {
    SuggestionTurnGate gate = gate();

    admitTurn(gate, 1);
    admitTurn(gate, 1);

    assertEquals(List.of(1, 2), bench.reservations.all().stream()
        .map(InMemoryReservations.Reservation::call).toList());
  }

  @ParameterizedTest
  @CsvSource({"1000, 400, 400", "0, 0, 0"})
  void settlesWhatTheTurnReallyCost(long tokens, long cost, long expected) {
    SuggestionTurnGate gate = gate();
    admitTurn(gate, 1);
    InferenceUsage usage = tokens == 0
        ? InferenceUsage.NONE
        : new InferenceUsage("modelo-1", tokens, tokens, cost);

    awaitResult(gate.turnEnded(1, new InferenceEvent.TurnEnded(
        TurnStatus.COMPLETED, usage, Duration.ZERO)));

    assertEquals(List.of(new InMemoryReservations.Reservation(1, 1, expected,
        true)), bench.reservations.all());
  }

  @ParameterizedTest
  @CsvSource({"ENDED, ended_elsewhere", "STOP, stop_requested",
      "DISABLED, assistance_disabled", "DEADLINE, timed_out",
      "NO_READ, permission_revoked", "NO_INTENT, permission_revoked",
      "GONE, workspace_deleted", "SILENT, access_unavailable",
      "CONTEXT, context_too_large", "LEASE, lease_lost",
      "SPEND, spend_limit_reached"})
  void deniesATurnWithoutReserving(String change, String reason) {
    apply(change);

    Admission admission = admitTurn(gate(), 1);

    assertEquals(reason, admission.reason());
    assertTrue(bench.reservations.all().isEmpty());
  }

  @ParameterizedTest
  @CsvSource({"ENDED, ended_elsewhere", "STOP, stop_requested",
      "NO_READ, permission_revoked", "NO_INTENT, permission_revoked",
      "GONE, workspace_deleted", "SILENT, access_unavailable"})
  void deniesACall(String change, String reason) {
    apply(change);

    Admission admission = awaitResult(
        gate().admitCall(new ToolCall("c-1", "read_step", Map.of())));

    assertEquals(reason, admission.reason());
  }

  @ParameterizedTest
  @CsvSource({"STOP, stop_requested", "ENDED, ended_elsewhere",
      "DEADLINE, timed_out"})
  void interruptsTheTurnInProgress(String change, String reason)
      throws InterruptedException {
    AtomicReference<Admission> interrupted = new AtomicReference<>();
    CountDownLatch answered = new CountDownLatch(1);
    gate().interrupted().subscribe().with(admission -> {
      interrupted.set(admission);
      answered.countDown();
    });

    apply(change);

    assertTrue(answered.await(2, TimeUnit.SECONDS), "não interrompeu");
    assertEquals(reason, interrupted.get().reason());
  }

  private void apply(String change) {
    switch (change) {
      case "ENDED" -> scenario.store.seed(attempted.cancelled());
      case "STOP" -> bench.progress.requestStop();
      case "DISABLED" -> scenario.store.seed(Scenario.disabled(
          Scenario.enabled(Scenario.WORKSPACE), Scenario.NOW));
      case "DEADLINE" -> scenario.clock.advance(Duration.ofMinutes(2));
      case "NO_READ" -> bench.permissions.answer(FakePermissions
          .granted(AssistancePermission.UPDATE_PROCESSES));
      case "NO_INTENT" -> bench.permissions.answer(FakePermissions
          .granted(AssistancePermission.READ_PROCESSES));
      case "GONE" ->
        bench.permissions.answer(new MemberAccess.WorkspaceGone());
      case "SILENT" ->
        bench.permissions.answer(new MemberAccess.Unavailable());
      case "CONTEXT" -> bench.limitedTo(
          AnswerFixtures.limits(AnswerFixtures.LOOP, 8_000, 10));
      case "LEASE" -> bench.progress.loseTheLease();
      case "SPEND" -> scenario.store.spend(Scenario.WORKSPACE,
          InMemoryAssistance.LIMIT_MICROS, Scenario.NOW);
      default -> throw new IllegalArgumentException(change);
    }
  }

  private Admission admitTurn(SuggestionTurnGate gate, int turn) {
    TurnRequest request = attempted.turnRequest(InferenceProvider.ANTHROPIC,
        bench.limits, Scenario.NOW);
    return awaitResult(
        gate.admitTurn(request, turn, ScriptedTurns.CEILING));
  }

  private SuggestionTurnGate gate() {
    return new SuggestionTurnGate(attempted, scenario.store,
        bench.permissions, bench.reservations, bench.progress, bench.limits,
        scenario.clock);
  }

  private Suggestion claimed() {
    Suggestion claimed = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(55));
    scenario.store.seed(claimed);
    return claimed;
  }
}
