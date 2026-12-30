package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.RunError;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions.Activation;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions.Effect;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As inscrições que cada ativação de vínculo deixa e os tempos que ela arma. */
class ActivateStartSubscriptionsTest {

  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();

  private static final Instant LATER = ACTIVATED.plusSeconds(3600);

  private final InMemoryStartSubscriptions subscriptions = new InMemoryStartSubscriptions();
  private final InMemoryStartableProcesses processes = new InMemoryStartableProcesses();
  private final FakeStartTimers timers = new FakeStartTimers();
  private final ScriptedExpressions expressions = new ScriptedExpressions();

  private void publish(int version, Node... starts) {
    processes.publish(new ProcessRef(PROCESS.processId(), version),
        PROCESS_NAME, alternatives(starts));
  }

  private Activation activate(int bindingVersion, int processVersion,
      boolean byEvent, Instant at) {
    return activate(subscriptions, bindingVersion, processVersion, byEvent, at);
  }

  private Activation activate(InMemoryStartSubscriptions stored,
      int bindingVersion, int processVersion, boolean byEvent, Instant at) {
    return await(new ActivateStartSubscriptions(stored, processes, timers,
        expressions, new DeletedWorkspaces(closures, status))
        .execute(new ActivateStartSubscriptions.Command(WORKSPACE, BOARD,
            new BindingRef(BINDING.key(), bindingVersion),
            new ProcessRef(PROCESS.processId(), processVersion), byEvent, at,
            "corr-1")));
  }

  private Optional<StartBinding> stored() {
    return await(subscriptions.of(WORKSPACE, BOARD, BINDING.key())).active();
  }

  private void occurred(String node, Instant since, int occurrences) {
    await(subscriptions.occurred(WORKSPACE,
        new LastStart(BOARD, BINDING.key(), node, ACTIVATED.plusSeconds(60),
            Optional.empty(), Optional.empty(),
            Optional.of(new LastStart.Count(since, occurrences)))));
  }

  private static List<String> nodesOf(List<StartSubscription> starts) {
    return starts.stream().map(StartSubscription::node).toList();
  }

  @Test
  void subscribesEachStartOfTheVersionAndArmsTheTimers() {
    publish(2, plain("s-plain"), byCycle("s-time", "R/PT1H"),
        byMessage("s-message", "pedido"), bySignal("s-signal", "parada"));

    Activation activation = activate(3, 2, true, ACTIVATED);

    assertEquals(Effect.SUBSCRIBED, activation.effect());
    assertEquals(1, activation.countOf(EventDefinition.Type.TIMER));
    assertEquals(1, activation.countOf(EventDefinition.Type.MESSAGE));
    assertEquals(1, activation.countOf(EventDefinition.Type.SIGNAL));
    assertEquals(0, activation.closedTimers());
    assertEquals(activation.starts(), stored().orElseThrow().starts());
    assertEquals(List.of("arm k-buy@3 s-time depois de 0"), timers.taken());
  }

  @Test
  void theVersionWithoutATimerArmsNothing() {
    publish(2, bySignal("s-signal", "parada"));

    assertEquals(Effect.SUBSCRIBED, activate(3, 2, true, ACTIVATED).effect());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void theBindingByColumnSubscribesNothing() {
    publish(2, byCycle("s-time", "R/PT1H"));

    Activation activation = activate(3, 2, false, ACTIVATED);

    assertEquals(new Activation(Effect.BY_COLUMN, List.of(), 0), activation);
    assertEquals(Optional.empty(), stored());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void theBindingThatBecameByColumnClosesTheTimersItHad() {
    publish(2, byCycle("s-time", "R/PT1H"), bySignal("s-signal", "parada"));
    activate(3, 2, true, ACTIVATED);
    timers.taken();

    Activation activation = activate(4, 2, false, LATER);

    assertEquals(new Activation(Effect.BY_COLUMN, List.of(), 1), activation);
    assertEquals(Optional.empty(), stored());
    assertEquals(List.of("close k-buy@4 s-time replaced"), timers.taken());
  }

  @Test
  void theVersionThatDoesNotExistSubscribesNothing() {
    assertEquals(new Activation(Effect.VERSION_NOT_FOUND, List.of(), 0),
        activate(3, 2, true, ACTIVATED));
    assertEquals(Optional.empty(), stored());
  }

  @Test
  void theActivationOutOfOrderChangesNothing() {
    publish(2, byCycle("s-time", "R/PT1H"));
    publish(1, bySignal("s-signal", "parada"));
    activate(3, 2, true, ACTIVATED);
    timers.taken();

    assertEquals(new Activation(Effect.OUTDATED, List.of(), 0),
        activate(2, 1, true, LATER));
    assertEquals(3, stored().orElseThrow().binding().version());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void theActivationThatLostTheRaceArmsNothing() {
    publish(2, byCycle("s-time", "R/PT1H"));
    InMemoryStartSubscriptions overtaken = new InMemoryStartSubscriptions() {
      @Override
      public Uni<Boolean> activate(StartBinding binding) {
        return Uni.createFrom().item(false);
      }

      @Override
      public Uni<Boolean> retire(WorkspaceId workspace, BoardId board,
          BindingRef binding) {
        return Uni.createFrom().item(false);
      }
    };

    assertEquals(Effect.OUTDATED,
        activate(overtaken, 3, 2, true, ACTIVATED).effect());
    assertEquals(Effect.OUTDATED,
        activate(overtaken, 3, 2, false, ACTIVATED).effect());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void theSameActivationArmsAgainWithTheSameCount() {
    publish(2, byCycle("s-time", "R/PT1H"));
    activate(3, 2, true, ACTIVATED);
    occurred("s-time", ACTIVATED, 2);
    timers.taken();

    Activation again = activate(3, 2, true, LATER);

    assertEquals(Effect.SUBSCRIBED, again.effect());
    assertEquals(ACTIVATED,
        again.starts().getFirst().clock().map(StartClock::since).orElseThrow());
    assertEquals(List.of("arm k-buy@3 s-time depois de 2"), timers.taken());
  }

  @Test
  void theNewVersionKeepsTheCountOfTheSameScheduleAndClosesTheOneThatLeft() {
    publish(2, byCycle("s-kept", "R/PT1H"), byCycle("s-changed", "R/PT1H"),
        byCycle("s-gone", "R/PT1H"));
    publish(3, byCycle("s-kept", "R/PT1H"), byCycle("s-changed", "R/PT2H"));
    activate(3, 2, true, ACTIVATED);
    occurred("s-kept", ACTIVATED, 2);
    occurred("s-changed", ACTIVATED, 2);
    timers.taken();

    Activation activation = activate(4, 3, true, LATER);

    assertEquals(1, activation.closedTimers());
    assertEquals(
        List.of("close k-buy@4 s-gone replaced",
            "arm k-buy@4 s-kept depois de 2",
            "arm k-buy@4 s-changed depois de 0"),
        timers.taken());
  }

  @Test
  void theDateThatHasOccurredIsNotArmedAgainByTheNewVersion() {
    Node dated = FlowEventGraphs.dated("s-date", NodeKind.START,
        "2026-12-10T12:01Z");
    publish(2, dated);
    publish(3, dated);
    activate(3, 2, true, ACTIVATED);
    occurred("s-date", ACTIVATED, 1);
    timers.taken();

    assertEquals(Effect.SUBSCRIBED, activate(4, 3, true, LATER).effect());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void tellsTheDateThatHadPassedAndTheStartThatDoesNotFire() {
    expressions.failing("abertura", "Não há abertura.");
    publish(2,
        FlowEventGraphs.dated("s-past", NodeKind.START, "2026-12-01T09:00Z"),
        FlowEventGraphs.dated("s-next", NodeKind.START, "2026-12-31T09:00Z"),
        byCycle("s-broken", "abertura"));

    Activation activation = activate(3, 2, true, ACTIVATED);

    assertEquals(List.of("s-past"), nodesOf(activation.pastAt(ACTIVATED)));
    assertEquals(List.of("s-broken"), nodesOf(activation.withProblem()));
    List<String> armed = timers.taken();
    assertEquals(2, armed.size());
    assertTrue(armed.contains("arm k-buy@3 s-past depois de 0"));
  }

  private void deleteWorkspace() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", CLOCK.instant())).await().indefinitely();
  }

  private void assertNothingSubscribedNorArmed() {
    publish(2, byCycle("s-time", "R/PT1H"), bySignal("s-signal", "parada"));

    RunError refusal = assertThrows(RunError.class,
        () -> activate(3, 2, true, ACTIVATED));

    assertEquals(RunError.Code.WORKSPACE_DELETED, refusal.code());
    assertEquals(Optional.empty(), stored());
    assertEquals(List.of(), timers.taken());
  }

  @Test
  void subscribesNothingInAMarkedWorkspace() {
    deleteWorkspace();

    assertNothingSubscribedNorArmed();
  }

  @Test
  void subscribesNothingInAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertNothingSubscribedNorArmed();
  }
}
