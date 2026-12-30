package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.LIMITS;
import static dev.processplatform.inference.LoopFakes.PATIENCE;
import static dev.processplatform.inference.LoopFakes.completed;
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

import dev.processplatform.inference.LoopFakes.Bench;
import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.helpers.test.UniAssertSubscriber;
import io.smallrye.mutiny.subscription.UniEmitter;

/** O que o laço espera até o fim e o que a interrupção alcança. */
@Timeout(60)
class ToolLoopWaitingTest {

  private final Bench bench = new Bench();

  private static UniAssertSubscriber<LoopReport> start(ToolLoop loop,
      TurnRequest request) {
    return loop.execute(request)
        .map(LoopOutcome::report).subscribe()
        .withSubscriber(UniAssertSubscriber.create());
  }

  private UniAssertSubscriber<LoopReport> start() {
    return start(bench.loop(LIMITS), request());
  }

  private static void letPass(Duration time) {
    Uni.createFrom().voidItem().onItem().delayIt().by(time).await()
        .atMost(PATIENCE);
  }

  @Test
  void keepsTheEventsThatWaitForAToolSlowerThanTheTimeoutOfTheProvider()
      throws InterruptedException {
    bench.inference.manual = true;
    List<UniEmitter<? super ToolResult>> writes = new ArrayList<>();
    bench.part.answer = arguments -> arguments.equals(id("a"))
        ? Uni.createFrom().emitter(writes::add)
        : Uni.createFrom().item(ToolResult.of(Map.of()));
    var router = new TurnInferenceByProvider(
        Map.of(InferenceProvider.ANTHROPIC, bench.inference));
    TurnRequest base = request();
    TurnRequest asked = new TurnRequest(base.provider(), base.instructions(),
        base.input(), base.tools(), base.history(), base.maxOutputTokens(),
        Duration.ofSeconds(1));
    UniAssertSubscriber<LoopReport> loop = start(
        new ToolLoop(router, List.of(bench.part), bench.gate, LIMITS), asked);

    bench.inference.emitWithoutClosing(requested("1", "add_step", id("a")));
    bench.inference.emitWithoutClosing(requested("2", "add_step", id("b")));
    bench.inference.emitWithoutClosing(completed());
    assertTrue(bench.inference.cancelled.await(PATIENCE.toSeconds(),
        TimeUnit.SECONDS), "o prazo do fornecedor não venceu");
    bench.inference.manual = false;
    writes.get(0).complete(ToolResult.of(Map.of()));

    assertEquals(LoopEnd.FINISHED, loop.awaitItem(PATIENCE).getItem().end());
    assertEquals(List.of(id("a"), id("b")), bench.part.calls);
    assertEquals(List.of(completed(), completed()), bench.gate.settled);
  }

  @Test
  void waitsForAPartSlowerThanTheReadTimeout() {
    List<UniEmitter<? super ToolResult>> writes = new ArrayList<>();
    bench.part.answer = arguments -> Uni.createFrom().emitter(writes::add);
    bench.inference.scripted
        .add(turnWith(requested("1", "add_step", id("a"))));
    var limits = new LoopLimits(10, 8, 60, 3, Duration.ofMillis(50));
    UniAssertSubscriber<LoopReport> loop = start(bench.loop(limits),
        request());

    letPass(Duration.ofMillis(500));
    loop.assertNotTerminated();
    writes.get(0).complete(ToolResult.of(Map.of()));

    assertEquals(
        List.of(new CallRecord("add_step", CallRecord.ANSWERED)),
        loop.awaitItem(PATIENCE).getItem().calls());
  }

  @Test
  void letsTheReservationFinishBeforeObeyingTheInterruption() {
    bench.inference.manual = true;
    List<UniEmitter<? super Admission>> reservations = new ArrayList<>();
    List<String> abandoned = new ArrayList<>();
    bench.gate.turnAdmission = turn -> Uni.createFrom()
        .<Admission>emitter(reservations::add).onCancellation()
        .invoke(() -> abandoned.add("reservation"));
    bench.gate.stopped = "cancelled";

    UniAssertSubscriber<LoopReport> loop = start();
    loop.assertNotTerminated();
    assertEquals(0, bench.inference.requests.size());
    reservations.get(0).complete(Admission.admitted());

    LoopReport report = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.GATE, report.end());
    assertEquals("cancelled", report.gateReason());
    assertEquals(List.of(), abandoned);
    assertEquals(List.of(), bench.gate.settledTurns);
  }

  @Test
  void letsTheSettlementFinishWhenInterruptedDuringIt() {
    bench.inference.manual = true;
    List<UniEmitter<? super Void>> settlements = new ArrayList<>();
    List<String> abandoned = new ArrayList<>();
    bench.gate.settlement = turn -> Uni.createFrom()
        .<Void>emitter(settlements::add).onCancellation()
        .invoke(() -> abandoned.add("settlement"));
    UniAssertSubscriber<LoopReport> loop = start();
    bench.inference.emit(requested("1", "add_step", id("a")));
    bench.inference.emit(completed());

    bench.gate.stopped = "cancelled";
    bench.gate.interrupt("cancelled");
    loop.assertNotTerminated();
    assertEquals(List.of(), abandoned);
    assertEquals(List.of(1), bench.gate.admittedTurns);
    settlements.get(0).complete(null);

    LoopReport report = loop.awaitItem(PATIENCE).getItem();
    assertEquals(LoopEnd.GATE, report.end());
    assertEquals("cancelled", report.gateReason());
    assertEquals(List.of(1), bench.gate.settledTurns);
    bench.inference.emit(requested("2", "add_step", id("b")));
    assertEquals(List.of(id("a")), bench.part.calls);
  }

  @Test
  void runsNoPartWhenTheInterruptionIsAlreadyDueAsTheTurnStarts() {
    bench.inference.scripted
        .add(turnWith(requested("1", "add_step", id("a"))));
    bench.gate.stopped = "cancelled";

    LoopReport report = start().awaitItem(PATIENCE).getItem();

    assertEquals(LoopEnd.GATE, report.end());
    assertEquals(List.of(), bench.gate.settledTurns);
    assertEquals(List.of(), bench.part.calls);
  }
}
