package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.CEILING;
import static dev.processplatform.inference.LoopFakes.INPUT;
import static dev.processplatform.inference.LoopFakes.INSTRUCTIONS;
import static dev.processplatform.inference.LoopFakes.LIMITS;
import static dev.processplatform.inference.LoopFakes.PATIENCE;
import static dev.processplatform.inference.LoopFakes.completed;
import static dev.processplatform.inference.LoopFakes.ended;
import static dev.processplatform.inference.LoopFakes.id;
import static dev.processplatform.inference.LoopFakes.request;
import static dev.processplatform.inference.LoopFakes.requested;
import static dev.processplatform.inference.LoopFakes.turnWith;
import static dev.processplatform.inference.LoopFakes.usage;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.processplatform.inference.LoopFakes.Bench;
import dev.processplatform.inference.LoopFakes.FakeGate;
import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnStatus;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.helpers.test.UniAssertSubscriber;
import io.smallrye.mutiny.subscription.UniEmitter;

/** A ordem do dinheiro e a entrega das partes no laço. */
@Timeout(60)
class ToolLoopTest {

  private final Bench bench = new Bench();

  private UniAssertSubscriber<LoopReport> start() {
    return bench.loop(LIMITS).execute(request())
        .map(LoopOutcome::report).subscribe()
        .withSubscriber(UniAssertSubscriber.create());
  }

  private LoopReport run() {
    return start().awaitItem(PATIENCE).getItem();
  }

  @Test
  void reservesCallsDeliversAndSettlesInThisOrderOnEveryTurn() {
    bench.inference.scripted
        .add(turnWith(requested("1", "read_step", id("a"))));
    bench.inference.scripted
        .add(turnWith(requested("2", "add_step", id("b"))));

    run();

    assertEquals(List.of("reserve 1", "turn 1", "call read_step", "settle 1",
        "reserve 2", "turn 2", "call add_step", "settle 2", "reserve 3",
        "turn 3", "settle 3"), bench.journal);
    assertEquals(List.of(CEILING, CEILING, CEILING), bench.gate.ceilings);
  }

  @Test
  void reportsTheWholeExecution() {
    bench.inference.scripted
        .add(turnWith(requested("1", "read_step", id("a"))));
    bench.inference.scripted.add(turnWith(requested("2", "add_step", id("b")),
        requested("3", "add_step", id("c"))));

    LoopReport report = run();

    assertEquals(LoopEnd.FINISHED, report.end());
    assertEquals(TurnStatus.COMPLETED, report.lastStatus());
    assertEquals("", report.gateReason());
    assertEquals(3, report.turns());
    assertEquals(1, report.reads());
    assertEquals(2, report.parts());
    assertEquals(usage(3, 30), report.usage());
    assertEquals(List.of(new CallRecord("read_step", CallRecord.ANSWERED),
        new CallRecord("add_step", CallRecord.ANSWERED),
        new CallRecord("add_step", CallRecord.ANSWERED)), report.calls());
  }

  @Test
  void offersTheRegisteredToolsAndGrowsOnlyTheHistory() {
    bench.inference.scripted
        .add(turnWith(requested("1", "read_step", id("a"))));

    run();

    assertEquals(2, bench.inference.requests.size());
    for (var sent : bench.inference.requests) {
      assertEquals(INSTRUCTIONS, sent.instructions());
      assertEquals(INPUT, sent.input());
      assertEquals(List.of("read_step", "add_step"),
          sent.tools().stream().map(tool -> tool.name()).toList());
    }
    PastTurn past = bench.inference.requests.get(1).history().get(0);
    assertEquals("1", past.exchanges().get(0).call().callId());
    assertEquals(ToolResult.of(Map.of("ok", true)),
        past.exchanges().get(0).result());
  }

  @Test
  void keepsTheRefusedCallAndLeavesOutTheInterruptedTurnInTheHistory() {
    bench.inference.scripted.add(turnWith(requested("1", "vanish", id("a")),
        requested("2", "read_step", id("b"))));
    bench.gate.turnAdmission = turn -> {
      bench.inference.manual = turn == 2;
      return FakeGate.admitted();
    };
    UniAssertSubscriber<LoopOutcome> loop = bench.loop(LIMITS)
        .execute(request()).subscribe()
        .withSubscriber(UniAssertSubscriber.create());

    bench.inference.emitWithoutClosing(requested("3", "read_step", id("c")));
    bench.gate.interrupt("cancelled");

    LoopOutcome outcome = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.GATE, outcome.report().end());
    assertEquals(List.of(id("b"), id("c")), bench.read.calls);
    assertEquals(List.of("1", "2"), outcome.history().stream()
        .map(exchange -> exchange.call().callId()).toList());
    assertTrue(outcome.history().getFirst().result().refused());
  }

  @Test
  void handsOverTheRefusalsThatEndedIt() {
    for (String callId : List.of("1", "2", "3")) {
      bench.inference.scripted
          .add(turnWith(requested(callId, "nope", id(callId))));
    }

    LoopOutcome outcome = bench.loop(LIMITS).execute(request()).await()
        .atMost(PATIENCE);

    assertEquals(LoopEnd.REPEATED_REFUSALS, outcome.report().end());
    assertEquals(List.of("1", "2", "3"), outcome.history().stream()
        .map(exchange -> exchange.call().callId()).toList());
  }

  @Test
  void numbersTheTurnFromTheHistoryItReceives() {
    bench.loop(LIMITS).execute(request(new PastTurn(List.of()))).await()
        .atMost(PATIENCE);

    assertEquals(List.of(2), bench.gate.admittedTurns);
    assertEquals(List.of(2), bench.gate.settledTurns);
  }

  @Test
  void sendsNothingToTheProviderBeforeTheReservationIsDone() {
    List<UniEmitter<? super Admission>> reservation = new ArrayList<>();
    bench.gate.turnAdmission = turn -> Uni.createFrom()
        .emitter(reservation::add);

    start();

    assertEquals(List.of("reserve 1"), bench.journal);
    reservation.get(0).complete(Admission.admitted());
    assertEquals(List.of("reserve 1", "turn 1", "settle 1"), bench.journal);
  }

  @Test
  void sendsNothingWhenTheTurnIsDenied() {
    bench.gate.turnAdmission = turn -> FakeGate.denied("spend_limit_reached");

    LoopReport report = run();

    assertEquals(LoopEnd.GATE, report.end());
    assertEquals("spend_limit_reached", report.gateReason());
    assertEquals(0, bench.inference.requests.size());
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void sendsNothingWhenTheReservationFails() {
    bench.gate.turnAdmission = turn -> Uni.createFrom()
        .failure(new IllegalStateException("tabela fora"));

    UniAssertSubscriber<LoopReport> loop = start();

    loop.awaitFailure(PATIENCE).assertFailedWith(IllegalStateException.class,
        "tabela fora");
    assertEquals(0, bench.inference.requests.size());
  }

  @Test
  void deliversEachPartAsItArrivesAndNotAtTheEnd() {
    bench.inference.manual = true;
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    assertEquals(List.of(id("a")), bench.part.calls);
    bench.inference.emit(requested("2", "add_step", id("b")));
    assertEquals(List.of(id("a"), id("b")), bench.part.calls);

    assertEquals(List.of(), bench.gate.settledTurns);
    loop.assertNotTerminated();
  }

  @Test
  void runsOneCallAtATimeInTheOrderOfArrivalAndSettlesAfterThem() {
    bench.inference.manual = true;
    List<UniEmitter<? super ToolResult>> writes = new ArrayList<>();
    bench.part.answer = arguments -> Uni.createFrom().emitter(writes::add);
    start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.emit(requested("2", "add_step", id("b")));
    bench.inference.emit(completed());

    assertEquals(List.of(id("a")), bench.part.calls);
    writes.get(0).complete(ToolResult.of(Map.of()));
    assertEquals(List.of(id("a"), id("b")), bench.part.calls);
    assertEquals(List.of(), bench.gate.settledTurns);
    writes.get(1).complete(ToolResult.of(Map.of()));
    assertEquals(List.of(1), bench.gate.settledTurns);
  }

  @Test
  void onlyReservesTheNextTurnAfterTheSettlementIsDone() {
    bench.inference.scripted
        .add(turnWith(requested("1", "add_step", id("a"))));
    List<UniEmitter<? super Void>> settlements = new ArrayList<>();
    bench.gate.settlement = turn -> Uni.createFrom()
        .emitter(settlements::add);

    start();

    assertEquals(List.of(1), bench.gate.admittedTurns);
    assertEquals(1, settlements.size());
    settlements.get(0).complete(null);
    assertEquals(List.of(1, 2), bench.gate.admittedTurns);
  }

  @Test
  void stopsWithoutANewTurnWhenTheSettlementFails() {
    bench.inference.scripted
        .add(turnWith(requested("1", "add_step", id("a"))));
    bench.gate.settlement = turn -> Uni.createFrom()
        .failure(new IllegalStateException("transação"));

    UniAssertSubscriber<LoopReport> loop = start();

    loop.awaitFailure(PATIENCE).assertFailedWith(IllegalStateException.class,
        "transação");
    assertEquals(List.of(1), bench.gate.admittedTurns);
  }

  @Test
  void letsTheFailureOfAToolThroughAndKeepsTheReservation() {
    bench.inference.manual = true;
    bench.part.answer = arguments -> Uni.createFrom()
        .failure(new IllegalStateException("gravação"));
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));

    loop.awaitFailure(PATIENCE).assertFailedWith(IllegalStateException.class,
        "gravação");
    assertEquals(List.of(), bench.gate.settledTurns);
    assertEquals(List.of(1), bench.gate.admittedTurns);
  }

  @Test
  void keepsTheReservationWhenTheTurnEndsWithoutItsEnd() {
    bench.inference.manual = true;
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.end();

    LoopReport report = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.PROVIDER, report.end());
    assertEquals(TurnStatus.UNAVAILABLE, report.lastStatus());
    assertEquals(List.of(), bench.gate.settledTurns);
    assertEquals(List.of(1), bench.gate.admittedTurns);
    assertEquals(1, bench.part.calls.size());
  }

  @Test
  void keepsTheReservationWhenTheStreamBreaks() {
    bench.inference.manual = true;
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.breakOff(new IllegalStateException("conexão"));

    assertTrue(loop.getItem() != null || loop.getFailure() != null,
        "o laço não terminou");
    assertEquals(List.of(), bench.gate.settledTurns);
    assertEquals(List.of(1), bench.gate.admittedTurns);
    assertEquals(1, bench.part.calls.size());
  }

  @Test
  void cancelsTheTurnAndKeepsTheReservationWhenInterrupted() {
    bench.inference.manual = true;
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.gate.interrupt("cancelled");

    LoopReport report = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.GATE, report.end());
    assertEquals("cancelled", report.gateReason());
    assertEquals(1, bench.inference.cancellations);
    assertEquals(List.of(), bench.gate.settledTurns);
    assertEquals(1, bench.part.calls.size());
  }

  @Test
  void runsNoQueuedCallAfterTheInterruption() {
    bench.inference.manual = true;
    List<UniEmitter<? super ToolResult>> writes = new ArrayList<>();
    bench.part.answer = arguments -> Uni.createFrom().emitter(writes::add);
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.emit(requested("2", "add_step", id("b")));
    bench.gate.interrupt("cancelled");
    assertEquals(1, writes.size());
    writes.get(0).complete(ToolResult.of(Map.of()));

    assertEquals(LoopEnd.GATE, loop.awaitItem(PATIENCE).getItem().end());
    assertEquals(List.of(id("a")), bench.part.calls);
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void cancelsTheTurnAndKeepsTheReservationWhenTheCallerGivesUp() {
    bench.inference.manual = true;
    UniAssertSubscriber<LoopReport> loop = start();
    bench.inference.emit(requested("1", "add_step", id("a")));

    loop.cancel();

    assertEquals(1, bench.inference.cancellations);
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void stopsWithoutRunningTheCallWhenThePermissionIsWithdrawn() {
    bench.inference.manual = true;
    bench.gate.callAdmission = call -> call.callId().equals("2")
        ? FakeGate.denied("permission_revoked")
        : FakeGate.admitted();
    UniAssertSubscriber<LoopReport> loop = start();

    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.emit(requested("2", "add_step", id("b")));

    LoopReport report = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.GATE, report.end());
    assertEquals("permission_revoked", report.gateReason());
    assertEquals(List.of(id("a")), bench.part.calls);
    assertEquals(1, bench.inference.cancellations);
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void keepsWhatWasDeliveredWhenTheNextTurnIsDenied() {
    bench.inference.scripted
        .add(turnWith(requested("1", "add_step", id("a"))));
    bench.gate.turnAdmission = turn -> turn == 1
        ? FakeGate.admitted()
        : FakeGate.denied("permission_revoked");

    LoopReport report = run();

    assertEquals(LoopEnd.GATE, report.end());
    assertEquals(1, bench.inference.requests.size());
    assertEquals(List.of(1), bench.gate.settledTurns);
    assertEquals(1, bench.part.calls.size());
  }

  @Test
  void settlesAndStopsWhenTheProviderDoesNotComplete() {
    TurnEnded limited = new TurnEnded(TurnStatus.LIMITED, InferenceUsage.NONE,
        Duration.ofSeconds(30));
    bench.inference.scripted.add(List.of(limited));

    LoopReport report = run();

    assertEquals(LoopEnd.PROVIDER, report.end());
    assertEquals(TurnStatus.LIMITED, report.lastStatus());
    assertEquals(Duration.ofSeconds(30), report.retryAfter());
    assertEquals(List.of(limited), bench.gate.settled);
    assertEquals(List.of(1), bench.gate.admittedTurns);
  }

  @Test
  void settlesWhatARefusedAnswerCost() {
    TurnEnded refused = ended(TurnStatus.REFUSED, usage(5, 50));
    bench.inference.scripted.add(List.of(refused));

    LoopReport report = run();

    assertNotNull(report);
    assertEquals(LoopEnd.PROVIDER, report.end());
    assertEquals(List.of(refused), bench.gate.settled);
    assertEquals(usage(5, 50), report.usage());
  }
}
