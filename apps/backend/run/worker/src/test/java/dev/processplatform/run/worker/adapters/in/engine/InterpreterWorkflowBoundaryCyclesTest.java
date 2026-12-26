package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.ResumeEntry.BoundaryDue;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundaryTriggered;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;

/**
 * A borda por tempo que se repete dentro da execução: cada ocorrência com o
 * número dela, o fim da repetição, a que não se calcula, a pausa e a migração
 * no meio do ciclo.
 */
class InterpreterWorkflowBoundaryCyclesTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  private static final String THREE_TIMES = "R3/PT1H";
  private static final String INCIDENT = "incident-1";
  private static final String ON_THE_CLOCK = "boundary-incident-1";
  private static final Duration PAST_EVERY_CLOCK = Duration.ofHours(6);

  private static Node human() {
    return node("a", NodeKind.HUMAN_TASK);
  }

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  private static Graph warning(String cycle) {
    return guarded(human(), nonInterrupting(every("aviso", "a", cycle)));
  }

  /** O pedido que diz a repetição do aviso da tarefa "a". */
  private static Graph repeatingByTheOrder() {
    Node order = withFields(task("pedido"),
        RunGraphs.field("ciclo", "text").withKey("ciclo"));
    return graph(
        List.of(node("s", NodeKind.START), order, human(),
            nonInterrupting(every("aviso", "a", "etapas.pedido.ciclo")),
            task("after"), task("r-aviso"), end("e")),
        List.of(link("s", "pedido"), link("pedido", "a"), link("a", "after"),
            link("after", "e"), link("aviso", "r-aviso"),
            link("r-aviso", "e")));
  }

  private static List<ArmedBoundaryView> armedIn(Projection projection) {
    return effectOf(BoundariesArmed.class, projection).boundaries();
  }

  private static BoundaryTriggered firedIn(Projection projection) {
    return effectOf(BoundaryTriggered.class, projection);
  }

  private static List<Projection> next(WorkflowRig rig, int count) {
    List<Projection> projections = new ArrayList<>();
    for (int index = 0; index < count; index++) {
      projections.add(rig.activities().nextProjection());
    }
    return projections;
  }

  private static ArmedBoundaryView waitingFor(int occurrence, Instant start) {
    return new ArmedBoundaryView("a", TOKEN, "aviso", "aviso", "timer", false,
        start.plus(Duration.ofHours(occurrence)).toString(),
        new BoundaryCycleView(THREE_TIMES, occurrence, start.toString()));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code boundary-cycles} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void eachOccurrenceFiresAtItsInstantWithItsNumberUntilTheLastOne() {
    try (WorkflowRig rig = rigOf(warning(THREE_TIMES))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      List<Projection> fired = next(rig, 3);
      workflow.decide(complete(openedAt("a", opened)));
      Projection left = rig.activities().nextProjection();
      for (Projection warned : fired) {
        workflow.decide(complete(openedAt("r-aviso", warned)));
        rig.activities().nextProjection();
      }
      workflow.decide(complete(openedAt("after", left)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      Instant start = Instant
          .parse(armedIn(opened).getFirst().cycle().startedAt());
      assertEquals(List.of(waitingFor(1, start)), armedIn(opened));
      assertEquals(List.of(waitingFor(2, start)), armedIn(fired.get(0)));
      assertEquals(List.of(waitingFor(3, start)), armedIn(fired.get(1)));
      assertEquals(List.of(), armedIn(fired.get(2)));
      assertEquals(
          Stream.of(1, 2, 3).map(number -> RUN + "/boundary-expired-" + number)
              .toList(),
          fired.stream().map(Projection::cause).toList());
      assertEquals(List.of(1, 2, 3), fired.stream()
          .map(projection -> firedIn(projection).occurrence()).toList());
      assertEquals(
          Stream.of(1, 2, 3).map(hours -> waitingFor(hours, start).dueAt())
              .toList(),
          fired.stream().map(projection -> firedIn(projection).dueAt())
              .toList());
      assertEquals(List.of(firedIn(fired.get(0)),
          openedAt("r-aviso", fired.get(0)),
          new BoundariesArmed(List.of(waitingFor(2, start)))),
          fired.get(0).effects());
      assertEquals(List.of(), effectsOf(BoundariesArmed.class, left));
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "boundary-cycles");
    }
  }

  @Test
  void theRepetitionEndsWithTheActivity() {
    try (WorkflowRig rig = rigOf(warning("R/PT1H"))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofMinutes(90));
      Projection fired = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("a", opened)));
      Projection left = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);

      assertEquals(1, firedIn(fired).occurrence());
      assertEquals(List.of(), armedIn(left));
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void theInterruptingBoundaryFiresOnlyAtTheFirstOccurrence() {
    try (WorkflowRig rig = rigOf(
        guarded(human(), every("aviso", "a", "R/PT1H")))) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection fired = rig.activities().nextProjection();

      assertEquals(List.of(
          new StepWithdrawn(TOKEN, "a", "a", InterpreterWorkflow.INTERRUPTED),
          firedIn(fired), openedAt("r-aviso", fired),
          new BoundariesArmed(List.of())), fired.effects());
      assertEquals(1, firedIn(fired).occurrence());
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void theExpressionGivesTheRepetition() {
    try (WorkflowRig rig = rigOf(repeatingByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("ciclo", "R2/PT20M")));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      List<Projection> fired = next(rig, 2);

      assertEquals("R2/PT20M",
          armedIn(opened).getFirst().cycle().timeCycle());
      assertEquals(Duration.ofMinutes(20),
          Duration.between(Instant.parse(firedIn(fired.get(0)).dueAt()),
              Instant.parse(firedIn(fired.get(1)).dueAt())));
      assertEquals(List.of(), armedIn(fired.get(1)));
    }
  }

  /** Um texto qualquer, o intervalo menor que 1 minuto e nenhuma repetição. */
  @ParameterizedTest
  @ValueSource(strings = {"segredo do cliente", "R3/PT10S", "R0/PT1H"})
  void theRepetitionNotCalculatedStopsInAnIncidentAndTheActivityGoesOn(
      String cycle) {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(repeatingByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("ciclo", cycle)));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      workflow.resolveIncident(new ResolutionInput("d-skip", INCIDENT,
          ON_THE_CLOCK, ResolutionInput.SKIP, null, Map.of(), null, null,
          null));
      Projection skipped = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("a", opened)));
      Projection left = rig.activities().nextProjection();

      IncidentOpened incident = effectOf(IncidentOpened.class, opened);
      assertEquals(INCIDENT, incident.incident());
      assertEquals(ON_THE_CLOCK, incident.activation());
      assertEquals("a", incident.step());
      assertEquals("timer-not-evaluated", incident.cause());
      assertEquals("A repetição do tempo da borda \"aviso\" não pôde ser"
          + " calculada: confira no processo se ela está em ISO 8601, acontece"
          + " ao menos uma vez e tem intervalo de pelo menos 1 minuto. A"
          + " atividade segue sem essa borda.", incident.detail().message());
      assertEquals(List.of(), effectsOf(BoundariesArmed.class, opened));
      assertEquals("d-skip", skipped.cause());
      assertEquals(
          List.of(new IncidentResolved(ON_THE_CLOCK, INCIDENT,
              ResolutionInput.SKIP)),
          skipped.effects());
      openedAt("after", left);
      assertEquals(
          List.of("Repetição da borda não calculada; ela para num incidente e a"
              + " atividade segue run=r-1 etapa=a ativação=" + ON_THE_CLOCK
              + " borda=aviso origem=timer-not-evaluated operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Repetição da borda"));
      assertTrue(
          log.messages().stream().noneMatch(line -> line.contains(cycle)));
    }
  }

  @Test
  void theOccurrencesGoOnInThePauseAndWhatTheyOpenWaitsAtTheGateInOrder() {
    try (WorkflowRig rig = rigOf(warning(THREE_TIMES))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      List<Projection> paused = next(rig, 3);
      workflow.resume();
      rig.activities().nextResult();
      List<Projection> released = next(rig, 3);

      assertEquals(List.of(1, 1, 1),
          paused.stream().map(one -> one.effects().size()).toList());
      assertEquals(List.of(1, 1, 0),
          paused.stream().map(one -> armedIn(one).size()).toList());
      assertEquals(List.of(1, 2, 3), released.stream()
          .map(projection -> firedIn(projection).occurrence()).toList());
      released.forEach(projection -> openedAt("r-aviso", projection));
    }
  }

  @Test
  void theMigratedRunGoesOnFromTheOccurrenceItWaitedFor() {
    try (WorkflowRig rig = rigOf(warning(THREE_TIMES))) {
      Instant start = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis())
          .minus(Duration.ofMinutes(90));
      Instant due = start.plus(Duration.ofHours(2));
      rig.start(new RunInput(WorkflowRig.WORKSPACE, RUN, "p-buy", 2,
          List.of(), WorkflowRig.CAUSE, WorkflowRig.CORRELATION, null, null,
          null,
          new ResumeEntry("a", "token-7", 8, List.of(), Map.of(), Map.of(),
              null, null, null, Map.of(), List.of(), null,
              List.of(new BoundaryDue("aviso", due,
                  new RunTimer(null, null, THREE_TIMES, 2, start))))));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      List<Projection> fired = next(rig, 2);

      ArmedBoundaryView armed = armedIn(opened).getFirst();
      assertEquals(due.toString(), armed.dueAt());
      assertEquals(new BoundaryCycleView(THREE_TIMES, 2, start.toString()),
          armed.cycle());
      assertEquals(List.of(2, 3), fired.stream()
          .map(projection -> firedIn(projection).occurrence()).toList());
      assertEquals(start.plus(Duration.ofHours(3)).toString(),
          firedIn(fired.get(1)).dueAt());
      assertFalse(armedIn(fired.get(0)).isEmpty());
      assertEquals(List.of(), armedIn(fired.get(1)));
    }
  }
}
