package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentWithdrawn;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.InstanceView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.RepetitionEnded;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.RepetitionProblem;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.RepetitionStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;

/**
 * A tarefa humana que se repete no workflow (ADR 0041): as instâncias que
 * abrem, a condição de conclusão que dispensa as outras, a borda que vale para
 * o conjunto e a repetição que não começa.
 */
class InterpreterWorkflowRepetitionTest {

  private static final String RUN = "r-1";
  private static final String FIRST_IS_ENOUGH = "repeticao.concluidas >= 1";
  private static final String TWO_APPROVED = "size(etapas.h.saida"
      + ".filter(s, s == \"Aprovado\")) >= 2";
  private static final String UNREADABLE = "etapas.nada.valor > 1";
  private static final String DISMISSED = "completion_condition";
  private static final String PROBLEM_LINE = "Expressão da repetição";

  private static Node attended(Repetition repetition) {
    return repeated(node("h", NodeKind.HUMAN_TASK), repetition);
  }

  /** A etapa que se repete, com a borda "x", e a tarefa "after". */
  private static Graph flow(Node attended) {
    return graph(
        List.of(node("s", NodeKind.START), attended,
            RunGraphs.exception("x", "h"), task("after"), task("escape"),
            end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e"),
            link("x", "escape"), link("escape", "e")));
  }

  private static WorkflowRig rigOf(Node attended) {
    return WorkflowRig.of(flow(attended), Semantics.CURRENT);
  }

  private static DecisionInput decision(StepOpened instance, String action,
      String exception) {
    return new DecisionInput("e-" + instance.activation(),
        RUN + "." + instance.activation(), instance.activation(),
        instance.step(), action, List.of(), Map.of(), null, exception);
  }

  private static DecisionInput complete(StepOpened instance) {
    return decision(instance, DecisionInput.COMPLETE, null);
  }

  private static DecisionInput approve(StepOpened instance) {
    return new DecisionInput("e-" + instance.activation(),
        RUN + "." + instance.activation(), instance.activation(),
        instance.step(), DecisionInput.CHOOSE, List.of("approved"), Map.of(),
        null, null);
  }

  private static ResolutionInput resolution(IncidentOpened incident,
      String kind) {
    return new ResolutionInput("d-" + incident.incident(),
        incident.incident(), incident.activation(), kind, null, Map.of(), null,
        null, null);
  }

  private static <T extends EffectView> List<T> effectsOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).toList();
  }

  /** As ativações pelas quais as bordas da etapa escutam depois do passo. */
  private static List<String> listeningFor(Projection projection) {
    return effectsOf(BoundariesArmed.class, projection).stream()
        .flatMap(armed -> armed.boundaries().stream())
        .map(ArmedBoundaryView::activation).toList();
  }

  private static List<InstanceView> instancesIn(Projection projection) {
    return effectsOf(StepOpened.class, projection).stream()
        .map(opened -> opened.form().repetition()).toList();
  }

  @Test
  void everyItemOfTheListOpensATaskThatSaysWhichOneItIs() {
    try (WorkflowRig rig = rigOf(
        attended(perItem(PARALLEL, "['Norte', 'Sul']")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      List<StepOpened> instances = effectsOf(StepOpened.class, started);

      assertEquals(new RepetitionStarted("h", "h", PARALLEL, 2),
          started.effects().getFirst());
      assertEquals(List.of(new InstanceView(PARALLEL, 1, 2, "Norte"),
          new InstanceView(PARALLEL, 2, 2, "Sul")), instancesIn(started));

      workflow.decide(complete(instances.get(0)));
      Projection answered = rig.activities().nextProjection();
      workflow.decide(complete(instances.get(1)));
      Projection ended = rig.activities().nextProjection();

      assertEquals(
          List.of(new DecisionTaken(instances.get(0).activation(), "h", "h",
              List.of())),
          effectsOf(DecisionTaken.class, answered));
      assertEquals(List.of(instances.get(1).activation()),
          listeningFor(answered));
      assertEquals(
          List.of(
              new RepetitionEnded("h", "h", PARALLEL, 2, 2, 0,
                  "all_instances")),
          effectsOf(RepetitionEnded.class, ended));
      assertEquals("after",
          effectsOf(StepOpened.class, ended).getFirst().step());
    }
  }

  @Test
  void theSequenceOpensTheNextInstanceOnlyAfterTheAnswer() {
    try (WorkflowRig rig = rigOf(attended(times(SEQUENTIAL, "2")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      workflow.decide(
          complete(effectsOf(StepOpened.class, started).getFirst()));

      assertEquals(List.of(new InstanceView(SEQUENTIAL, 1, 2, null)),
          instancesIn(started));
      assertEquals(List.of(new InstanceView(SEQUENTIAL, 2, 2, null)),
          instancesIn(rig.activities().nextProjection()));
    }
  }

  @Test
  void eachCandidateGetsATaskOfTheirOwn() {
    Node offered = attended(perCandidate(PARALLEL)).with(NodeField.CANDIDATES,
        List.of(new Candidate("person", "p-ana"),
            new Candidate("person", "p-bia")));

    try (WorkflowRig rig = rigOf(offered)) {
      rig.start(RUN, List.of());
      List<StepOpened> instances = effectsOf(StepOpened.class,
          rig.activities().nextProjection());

      assertEquals(
          List.of(List.of(new AssigneeView("person", "p-ana")),
              List.of(new AssigneeView("person", "p-bia"))),
          instances.stream().map(StepOpened::candidates).toList());
    }
  }

  @Test
  void theConditionDismissesTheTasksThatNobodyAnswered() {
    try (WorkflowRig rig = rigOf(
        attended(until(times(PARALLEL, "3"), FIRST_IS_ENOUGH)))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      List<StepOpened> instances = effectsOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(instances.get(1)));
      Projection ended = rig.activities().nextProjection();
      workflow.decide(
          complete(effectsOf(StepOpened.class, ended).getFirst()));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      rig.recordHistory(RUN, "task-repetition");

      assertEquals(
          List.of(
              new StepWithdrawn(instances.get(0).activation(), "h", "h",
                  DISMISSED),
              new StepWithdrawn(instances.get(2).activation(), "h", "h",
                  DISMISSED)),
          effectsOf(StepWithdrawn.class, ended));
      assertEquals(
          List.of(
              new RepetitionEnded("h", "h", PARALLEL, 3, 1, 2, DISMISSED)),
          effectsOf(RepetitionEnded.class, ended));
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void twoApprovalsOfThreeAreEnough() {
    Node board = repeated(node("h", NodeKind.APPROVAL),
        until(times(PARALLEL, "3"), TWO_APPROVED));

    try (WorkflowRig rig = rigOf(board)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      List<StepOpened> directors = effectsOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(approve(directors.get(0)));
      Projection halfway = rig.activities().nextProjection();
      workflow.decide(approve(directors.get(2)));
      Projection ended = rig.activities().nextProjection();

      assertEquals(List.of(), effectsOf(RepetitionProblem.class, halfway));
      assertEquals(
          List.of(
              new RepetitionEnded("h", "h", PARALLEL, 3, 2, 1, DISMISSED)),
          effectsOf(RepetitionEnded.class, ended));
    }
  }

  @Test
  void theConditionAlsoDismissesTheInstanceStoppedInAnIncident() {
    Node expiring = attended(until(times(PARALLEL, "2"), FIRST_IS_ENOUGH))
        .with(NodeField.DUE_IN, hours(2))
        .with(NodeField.ON_EXPIRY, "open-incident");

    try (WorkflowRig rig = rigOf(expiring)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(3));
      IncidentOpened first = effectsOf(IncidentOpened.class,
          rig.activities().nextProjection()).getFirst();
      IncidentOpened second = effectsOf(IncidentOpened.class,
          rig.activities().nextProjection()).getFirst();
      workflow.resolveIncident(resolution(first, ResolutionInput.CONFIRM));

      assertEquals(1, first.form().repetition().loopCounter());
      assertEquals(
          List.of(new IncidentWithdrawn(second.activation(),
              second.incident(), DISMISSED)),
          effectsOf(IncidentWithdrawn.class,
              rig.activities().nextProjection()));
    }
  }

  @Test
  void theInterruptingExceptionLeavesOnceForEveryInstance() {
    try (WorkflowRig rig = rigOf(attended(times(PARALLEL, "2")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      List<StepOpened> instances = effectsOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(
          decision(instances.get(0), DecisionInput.RAISE, "x"));
      Projection interrupted = rig.activities().nextProjection();

      assertEquals(
          List.of(new StepWithdrawn(instances.get(1).activation(), "h", "h",
              "interrupted")),
          effectsOf(StepWithdrawn.class, interrupted));
      assertEquals(
          List.of(new RepetitionEnded("h", "h", PARALLEL, 2, 0, 2,
              "interrupted")),
          effectsOf(RepetitionEnded.class, interrupted));
      assertEquals(List.of("escape"),
          effectsOf(StepOpened.class, interrupted).stream()
              .map(StepOpened::step).toList());
    }
  }

  @Test
  void theOriginThatGivesNoInstancesStopsInAnIncidentThatCanBeRetried() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(attended(times(PARALLEL, "101")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection stopped = rig.activities().nextProjection();
      IncidentOpened incident = effectsOf(IncidentOpened.class, stopped)
          .getFirst();
      workflow.resolveIncident(resolution(incident, ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjection();

      assertEquals(List.of(), effectsOf(StepOpened.class, stopped));
      assertEquals("repetition-input", incident.cause());
      assertNull(incident.form());
      assertEquals(new EffectView.DetailView("repetition_input_error",
          "A expressão precisa resultar em um número inteiro de 0 a 100."),
          incident.detail());
      assertEquals(new IncidentResolved(incident.activation(), "incident-1",
          "retry"), retried.effects().getFirst());
      assertEquals("incident-2", effectsOf(IncidentOpened.class, retried)
          .getFirst().incident());

      ExtLogRecord line = log.lineStartingWith("Repetição parou");
      assertEquals(Level.WARN, line.getLevel());
      assertEquals("Repetição parou num incidente run=" + RUN + " ativação="
          + incident.activation() + " etapa=h origem=repetition-input"
          + " fonte=count código=repetition_input_error operação="
          + WorkflowRig.CORRELATION, line.getFormattedMessage());
    }
  }

  @Test
  void theConditionThatCannotBeReadIsToldOnceAndTheRepetitionGoesOn() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(
            attended(until(times(PARALLEL, "3"), UNREADABLE)))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      List<StepOpened> instances = effectsOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(instances.get(0)));
      List<RepetitionProblem> told = effectsOf(RepetitionProblem.class,
          rig.activities().nextProjection());
      workflow.decide(complete(instances.get(1)));

      assertEquals(List.of(UNREADABLE),
          told.stream().map(RepetitionProblem::expression).toList());
      assertEquals(List.of(), effectsOf(RepetitionProblem.class,
          rig.activities().nextProjection()));
      assertEquals(
          List.of("Expressão da repetição não se calculou; a repetição segue"
              + " run=" + RUN + " etapa=h campo=repetition operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(PROBLEM_LINE));
    }
  }
}
