package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.terminating;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.Finished;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentWithdrawn;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ScopeTerminated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.TerminationView;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;

/**
 * O Fim de término dentro da execução: o que ele cancela e retira na raiz e no
 * subprocesso, o fato com as contagens e o que a pausa retém. O que acontece com
 * as filhas está em {@link InterpreterWorkflowTerminatedChildrenTest}.
 */
class InterpreterWorkflowTerminateTest {

  private static final String RUN = "r-1";
  private static final String HTTP = "Requisição HTTP";
  private static final TerminationView END = new TerminationView("x", "x");
  private static final TerminationView INNER_END = new TerminationView("sp/x",
      "x");
  private static final String CANCELLED_LINE = "Atividade em curso cancelada"
      + " pelo término";
  private static final String RETAINED_LINE = "Término alcançado na pausa";
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());

  private static WorkflowRig rigOf(Graph drawing, FakeActivityWorker worker) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(drawing,
        Semantics.CURRENT, worker);
    rig.activities().connection(ERP);
    return rig;
  }

  private static FakeActivityWorker holding() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    return worker;
  }

  /**
   * O pedido, com a lista, e quatro caminhos: a requisição, a tarefa
   * "conferir", o "para cada" de dois itens por vez e a tarefa "aprovar", que
   * leva ao Fim de término.
   */
  private static Graph purchase() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    return graph(
        List.of(node("s", NodeKind.START), order,
            RunGraphs.split("p", "a", "b", "c", "d"), request("auto"),
            task("conferir"), each, task("aprovar"), end("e1"), end("e2"),
            end("e3"), terminating("x")),
        List.of(link("s", "pedido"), link("pedido", "p"),
            link("p", "a", "auto"), link("p", "b", "conferir"),
            link("p", "c", "fe"), link("p", "d", "aprovar"),
            link("auto", "e1"), link("conferir", "e2"), link("fe", "e3"),
            link("aprovar", "x")));
  }

  /** O subprocesso "sp", em que "t" leva ao término ao lado de {@code other}. */
  private static Graph ending(Node other) {
    return ErrorGraphs.guarded(subprocess("sp",
        parallel(List.of(task("t"), terminating("x")), List.of(other))));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code terminate} do
   * {@link RecordedHistoriesReplayTest}: a atividade em curso cancelada, as
   * etapas e os itens retirados, o fato do término e o fim da execução.
   */
  @Test
  void theTerminateEndCancelsWhatIsRunningAndClosesTheRun() {
    FakeActivityWorker worker = holding();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(purchase(), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(
          complete(order, Map.of("itens", List.of("a", "b", "c"))));
      Projection opened = rig.activities().nextProjection();
      worker.nextCall();
      workflow.decide(complete(openedAt("aprovar", opened)));
      Projection ended = rig.activities().nextProjection();
      worker.release();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      String activity = effectOf(ActivityStarted.class, opened).activation();
      List<StepWithdrawn> withdrawn = effectsOf(StepWithdrawn.class, ended);
      ScopeTerminated fact = effectOf(ScopeTerminated.class, ended);
      Finished finished = effectOf(Finished.class, ended);
      assertEquals(
          List.of(new ActivityCancelled(activity, "auto", "auto", HTTP, END)),
          effectsOf(ActivityCancelled.class, ended));
      assertEquals(List.of("auto", "conferir", "fe", "fe"),
          withdrawn.stream().map(StepWithdrawn::step).toList());
      assertTrue(withdrawn.stream().allMatch(
          step -> InterpreterWorkflow.TERMINATED.equals(step.reason())));
      assertEquals(new ScopeTerminated("x", "x", null, null, 3, 3, 1, 0),
          fact);
      assertEquals(new Finished("cancelled", CANCELLED, END), finished);
      assertTrue(ended.effects().indexOf(fact) < ended.effects()
          .indexOf(finished));
      assertEquals(
          List.of("Atividade em curso cancelada pelo término; o efeito pode"
              + " ter ocorrido run=r-1 etapa=auto ativação=" + activity
              + " término=x atividade=http.request.v1 operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(CANCELLED_LINE));
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(CANCELLED, done.outcomeLabel());
      rig.recordHistory(RUN, "terminate");
    }
  }

  @Test
  void theSubprocessThatTerminatesLeavesTheOutsideGoingOn() {
    FakeActivityWorker worker = holding();
    try (WorkflowRig rig = rigOf(ending(request("auto")), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      worker.nextCall();
      workflow.decide(complete(openedAt("sp/t", opened)));
      Projection ended = rig.activities().nextProjection();
      worker.release();
      workflow.decide(complete(openedAt("after", ended)));
      Projection last = rig.activities().nextProjection();

      String activity = effectOf(ActivityStarted.class, opened).activation();
      assertEquals(
          List.of(new ActivityCancelled(activity, "sp/auto", "auto", HTTP,
              INNER_END)),
          effectsOf(ActivityCancelled.class, ended));
      assertEquals(
          List.of(new StepWithdrawn(activity, "sp/auto", "auto",
              InterpreterWorkflow.TERMINATED)),
          effectsOf(StepWithdrawn.class, ended));
      assertEquals(new ScopeTerminated("sp/x", "x", "sp", "sp", 1, 0, 1, 0),
          effectOf(ScopeTerminated.class, ended));
      assertEquals(List.of(), effectsOf(Finished.class, ended));
      assertEquals(new Finished("completed", "Concluído"),
          effectOf(Finished.class, last));
    }
  }

  @Test
  void theIncidentOfTheTerminatedLevelIsWithdrawnAndItsActivityIsNotCounted() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.failPermanently("404", "não encontrado");
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(ending(request("auto")), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(openedAt("sp/t", opened)));
      Projection ended = rig.activities().nextProjection();

      assertEquals(
          new IncidentWithdrawn(incident.activation(), incident.incident(),
              InterpreterWorkflow.TERMINATED),
          effectOf(IncidentWithdrawn.class, ended));
      assertEquals(List.of(), effectsOf(ActivityCancelled.class, ended));
      assertEquals(new ScopeTerminated("sp/x", "x", "sp", "sp", 1, 0, 0, 0),
          effectOf(ScopeTerminated.class, ended));
      assertEquals(List.of(), log.messagesStartingWith(CANCELLED_LINE));
    }
  }

  @Test
  void theTerminationReachedInThePauseWaitsForTheResumeWithALine() {
    Graph drawing = parallel(
        List.of(lasting("wt", NodeKind.TIMER, "PT1H"), terminating("x")),
        List.of(task("conferir")));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened check = openedAt("conferir",
          rig.activities().nextProjection());
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(Duration.ofHours(2));
      Projection paused = rig.activities().nextProjection();
      workflow.resume();
      rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(
          List.of(new StepWithdrawn(check.activation(), "conferir",
              "conferir", InterpreterWorkflow.TERMINATED)),
          effectsOf(StepWithdrawn.class, paused));
      assertEquals(List.of(), effectsOf(ScopeTerminated.class, paused));
      assertEquals(List.of(
          new ScopeTerminated("x", "x", null, null, 1, 0, 0, 0),
          new Finished("cancelled", CANCELLED, END)), released.effects());
      assertEquals(
          List.of("Término alcançado na pausa; o registro dele espera a"
              + " retomada run=r-1 fim=x nível=process operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(RETAINED_LINE));
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theTerminationOfASubprocessInThePauseSaysItsLevel() {
    Graph drawing = ErrorGraphs.guarded(subprocess("sp",
        parallel(
            List.of(lasting("wt", NodeKind.TIMER, "PT1H"), terminating("x")),
            List.of(task("conferir")))));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(Duration.ofHours(2));
      rig.activities().nextProjection();

      assertEquals(
          List.of("Término alcançado na pausa; o registro dele espera a"
              + " retomada run=r-1 fim=sp/x nível=subprocess operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(RETAINED_LINE));
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsOnlyEndsThePath() {
    Graph drawing = parallel(List.of(task("t"), terminating("x")),
        List.of(task("other")));
    try (WorkflowRig rig = WorkflowRig.of(drawing,
        FlowEventGraphs.WITHOUT_FLOW_EVENTS)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("t", opened)));
      Projection first = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("other", opened)));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of(), effectsOf(ScopeTerminated.class, first));
      assertEquals(List.of(), effectsOf(StepWithdrawn.class, first));
      assertNull(effectOf(Finished.class, last).termination());
    }
  }
}
