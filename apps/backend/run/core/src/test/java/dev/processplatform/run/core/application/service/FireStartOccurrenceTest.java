package dev.processplatform.run.core.application.service;

import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.StartResult;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A ocorrência de um Início: gravada uma vez, recusada com motivo ou guardada
 * para a execução que já tem a chave da mensagem.
 */
class FireStartOccurrenceTest {

  private static final StartSubscription START = StartSamples.byMessage("s-1",
      MessageGraphs.ORDER);
  private static final RunId NEW_RUN = new RunId("r-new");

  private StartRig rig;

  @BeforeEach
  void publishTheProcess() {
    rig = new StartRig(new ScriptedExpressions());
    publish();
  }

  private void publish() {
    rig.processes().publish(PROCESS, PROCESS_NAME,
        alternatives(byMessage("s-1", "pedido"))
            .withDeclarations(CorrelationGraphs.orderOnly()));
  }

  private static StartOccurrence order(String cause, int number) {
    return StartSamples.occurrence(START, cause, Map.of("numero", number));
  }

  private StartFiring fire(StartOccurrence occurrence) {
    return await(rig.fire().execute(new FireStartOccurrence.Command(occurrence,
        "corr-1", Optional.empty())));
  }

  private List<LastStart> last() {
    return await(rig.subscriptions().lastIn(WORKSPACE, BOARD));
  }

  private static ProcessRun runOf(RunId id) {
    return ProcessRun.start(
        new StartRequest(WORKSPACE, id, CARD, BOARD, BINDING, PROCESS,
            List.of(), Trigger.EVENT, Optional.empty()),
        Optional.of(VERSION), bySystem("evt-" + id.value())).state();
  }

  private static ProcessRun closed(ProcessRun run) {
    return run.reconcile(new EngineState.Closed(Closing.Cause.FAILED,
        Optional.empty(), Optional.empty()), bySystem("evt-closed")).state();
  }

  private static ProcessRun migrated(ProcessRun run) {
    return run.requestPause(Optional.empty(), byAna("k-pause")).state()
        .reconcile(new EngineState.Paused(), bySystem("evt-paused")).state()
        .requestMigration(byAna("k-migrate")).state()
        .closeMigrated(NEW_RUN, 3, new ActivationId("act-1"), Actor.system(),
            "mig-1", bySystem("evt-migrated"))
        .state();
  }

  @Test
  void theOccurrenceAsksForTheCardOnceAndIsTheLastOfTheStart() {
    StartOccurrence occurrence = order("m-1", 7);

    StartFiring firing = fire(occurrence);

    assertEquals(StartFiring.fired(occurrence), firing);
    assertEquals(List.of(new InMemoryStartOccurrences.Requested(occurrence,
        "corr-1")), rig.occurrences().requested());
    assertEquals(
        List.of(new LastStart(BOARD, BINDING.key(), "s-1", ACTIVATED,
            Optional.of(occurrence.run()), Optional.empty(),
            Optional.empty())),
        last());
  }

  @Test
  void theSameOccurrenceDeliveredAgainTellsTheRunOfTheFirst() {
    StartOccurrence occurrence = order("m-1", 7);
    fire(occurrence);

    StartFiring again = fire(occurrence);

    assertEquals(StartResult.REPEATED, again.result());
    assertEquals(Optional.of(occurrence.run()), again.run());
    assertEquals(1, rig.requested().size());
  }

  @Test
  void theOneThatAnotherDeliveryRecordedInTheMeantimeIsRepeated() {
    StartOccurrence occurrence = order("m-1", 7);
    rig = new StartRig(new ScriptedExpressions(), StartRig.CLOCK,
        new InMemoryStartOccurrences() {
          @Override
          public Uni<List<RecordedStart>> causedBy(WorkspaceId workspace,
              String cause) {
            return Uni.createFrom().item(List.of());
          }
        });
    publish();
    fire(occurrence);

    assertEquals(StartResult.REPEATED, fire(occurrence).result());
    assertEquals(1, rig.requested().size());
  }

  @Test
  void theDeactivatedVersionRefusesTheOccurrenceAndTheBindingShowsWhy() {
    rig.processes().deactivate(PROCESS);

    StartFiring firing = fire(order("m-1", 7));

    assertEquals(Optional.of(StartRefusal.VERSION_INACTIVE), firing.refusal());
    assertEquals(List.of(), rig.requested());
    assertEquals(Optional.of(StartRefusal.VERSION_INACTIVE),
        last().getFirst().refusal());
  }

  @Test
  void theVersionThatNoLongerExistsRefusesTheOccurrence() {
    StartRig empty = new StartRig(new ScriptedExpressions());

    StartFiring firing = await(empty.fire().execute(
        new FireStartOccurrence.Command(order("m-1", 7), "corr-1",
            Optional.empty())));

    assertEquals(Optional.of(StartRefusal.VERSION_INACTIVE), firing.refusal());
  }

  @Test
  void theChainPastTheMaximumRefusesTheOccurrence() {
    StartOccurrence deepest = chained(CausalChain.MAX_DEPTH);
    StartOccurrence beyond = chained(CausalChain.MAX_DEPTH + 1);

    assertEquals(StartResult.FIRED, fire(deepest).result());
    assertEquals(Optional.of(StartRefusal.CHAIN_TOO_DEEP),
        fire(beyond).refusal());
    assertEquals(List.of(deepest.id()), rig.requested());
  }

  private static StartOccurrence chained(int depth) {
    return new StartOccurrence(StartSamples.binding(START), START,
        "m-" + depth, ACTIVATED, Map.of("numero", depth),
        CausalChain.of(depth, null));
  }

  @Test
  void theMessageReservesTheKeyWithoutKeepingItsValue() {
    StartOccurrence occurrence = order("m-1", 73419);

    fire(occurrence);

    StartKeyHolder holder = rig.occurrences().held().getFirst();
    assertEquals(occurrence.run(), holder.run());
    assertEquals(ACTIVATED, holder.since());
    assertEquals(CorrelationGraphs.ORDER_KEY, holder.key().name());
    assertEquals("key-pedido", holder.key().key());
    assertEquals(PROCESS.processId(), holder.key().processId());
    assertTrue(holder.key().digest().matches("[0-9a-f]{64}"));
  }

  @Test
  void anotherMessageWithTheSameKeyIsHeldForTheRunThatHasIt() {
    StartOccurrence first = order("m-1", 7);
    StartOccurrence second = order("m-2", 7);
    fire(first);

    StartFiring firing = fire(second);

    assertEquals(StartResult.HELD, firing.result());
    assertEquals(first.run(), firing.holder().orElseThrow().run());
    assertEquals(List.of(first.id()), rig.requested());
    assertEquals(Optional.of(first.run()), last().getFirst().run());
  }

  @Test
  void anotherValueOfTheKeyStartsAnotherRun() {
    fire(order("m-1", 7));

    assertEquals(StartResult.FIRED, fire(order("m-2", 8)).result());
    assertNotEquals(rig.occurrences().held().getFirst().key(),
        rig.occurrences().held().getLast().key());
  }

  @Test
  void theMessageWithoutTheKeyReservesNothing() {
    StartOccurrence nameless = StartSamples.occurrence(START, "m-1",
        Map.of("cliente", "Ana"));

    assertEquals(StartResult.FIRED, fire(nameless).result());
    assertEquals(List.of(), rig.occurrences().held());
  }

  @Test
  void theSignalReservesNothing() {
    StartOccurrence signal = StartSamples.occurrence(
        StartSamples.bySignal("s-1", "parada"), "evt-1", Map.of("numero", 7));

    assertEquals(StartResult.FIRED, fire(signal).result());
    assertEquals(List.of(), rig.occurrences().held());
  }

  @Test
  void theKeyOfARunStillOpenIsHeldAndTheOneOfAClosedRunIsReleased() {
    StartOccurrence first = order("m-1", 7);
    StartOccurrence second = order("m-2", 7);
    fire(first);
    rig.runs().put(WORKSPACE, runOf(first.run()));
    assertEquals(StartResult.HELD, fire(second).result());

    rig.runs().put(WORKSPACE, closed(runOf(first.run())));

    assertEquals(StartResult.FIRED, fire(second).result());
    assertEquals(second.run(), rig.occurrences().held().getFirst().run());
  }

  @Test
  void theKeyFollowsTheRunToTheVersionItMigratedTo() {
    StartOccurrence first = order("m-1", 7);
    StartOccurrence second = order("m-2", 7);
    fire(first);
    rig.runs().put(WORKSPACE, migrated(runOf(first.run())));
    rig.runs().put(WORKSPACE, runOf(NEW_RUN));
    assertEquals(StartResult.HELD, fire(second).result());

    rig.runs().put(WORKSPACE, closed(runOf(NEW_RUN)));

    assertEquals(StartResult.FIRED, fire(second).result());
  }

  @Test
  void theKeyOfARunThatWasNeverBornIsReleasedAfterTheWait() {
    StartKey reserved = reservedBy(order("m-1", 7));
    rig = new StartRig(new ScriptedExpressions(),
        Clock.offset(StartRig.CLOCK, StartRig.ABANDONED_AFTER));
    publish();
    rig.occurrences().hold(reserved, new RunId("r-1"), ACTIVATED);

    assertEquals(StartResult.FIRED, fire(order("m-2", 7)).result());
  }

  @Test
  void theKeyOfARunThatMayStillBeBornIsHeld() {
    StartKey reserved = reservedBy(order("m-1", 7));
    rig = new StartRig(new ScriptedExpressions(),
        Clock.offset(StartRig.CLOCK,
            StartRig.ABANDONED_AFTER.minus(Duration.ofSeconds(1))));
    publish();
    rig.occurrences().hold(reserved, new RunId("r-1"), ACTIVATED);

    assertEquals(StartResult.HELD, fire(order("m-2", 7)).result());
  }

  private StartKey reservedBy(StartOccurrence occurrence) {
    fire(occurrence);
    return rig.occurrences().held().getFirst().key();
  }
}
