package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.result;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ScriptGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DetailView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * O script no workflow (ADR 0019): roda no próprio interpretador, sem
 * atividade, e a falha dele segue pela borda de erro ou para num incidente.
 */
class InterpreterWorkflowScriptsTest {

  private static final String RUN = "r-1";
  private static final String MISSING = "O dado \"desconto\" não existe ou"
      + " ainda não foi preenchido.";
  private static final double VALUE = 987654.0;

  private static Node calculation(String script) {
    return ScriptGraphs.script("conta", script,
        result("total", ActivityField.Type.NUMBER));
  }

  /** O pedido, a conta que lê os dois campos dele e a tarefa "after". */
  private static Graph discounted() {
    Node order = withFields(node("pedido", NodeKind.HUMAN_TASK),
        result("valor", ActivityField.Type.NUMBER),
        result("desconto", ActivityField.Type.NUMBER));
    Node total = calculation("cel.bind(pedido, etapas.pedido, "
        + "{\"total\": pedido.valor - pedido.desconto})");
    return graph(
        List.of(node("s", NodeKind.START), order, total, task("after"),
            end("e")),
        List.of(link("s", "pedido"), link("pedido", "conta"),
            link("conta", "after"), link("after", "e")));
  }

  private static DecisionInput complete(StepOpened step,
      Map<String, Object> values) {
    return new DecisionInput("e-" + step.step(),
        RUN + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), values, null, null);
  }

  private static ResolutionInput resolution(IncidentOpened incident,
      String kind, Map<String, Object> values) {
    return new ResolutionInput("d-" + incident.incident(),
        incident.incident(), incident.activation(), kind, null, values, null,
        null, null);
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("a projeção não tem " + type.getSimpleName()
        + ": " + projection.effects());
  }

  /**
   * NOTE: o histórico deste cenário é o {@code script} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theScriptConcludesInTheStepThatReachesItAndKeepsTheResult() {
    try (WorkflowRig rig = WorkflowRig.of(discounted(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.decide(complete(order,
          Map.of("valor", VALUE, "desconto", 54.0)));
      Projection reached = rig.activities().nextProjection();
      StepOpened after = effectOf(StepOpened.class, reached);
      workflow.decide(complete(after, Map.of()));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(List.of(
          new DecisionTaken(order.activation(), "pedido", "pedido",
              List.of()),
          new DecisionTaken(null, "conta", "conta", List.of()), after),
          reached.effects());
      assertEquals(Map.of("total", 987600.0),
          reached.steps().data().get("conta").values());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "script");
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code script-incident} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theFailureStopsInAnIncidentThatAPersonRetriesOrConcludes() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(discounted(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(effectOf(StepOpened.class,
          rig.activities().nextProjection()), Map.of("valor", VALUE)));
      IncidentOpened stopped = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      workflow.resolveIncident(
          resolution(stopped, ResolutionInput.RETRY, Map.of()));
      Projection retried = rig.activities().nextProjection();
      IncidentOpened again = effectOf(IncidentOpened.class, retried);
      workflow.resolveIncident(resolution(again, ResolutionInput.CONFIRM,
          Map.of("total", 10.0)));
      Projection concluded = rig.activities().nextProjection();
      StepOpened after = effectOf(StepOpened.class, concluded);
      workflow.decide(complete(after, Map.of()));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals("activity-failed", stopped.cause());
      assertEquals("conta", stopped.step());
      assertEquals(new DetailView("script_error", MISSING),
          stopped.detail());
      assertEquals("script-task", stopped.form().kind());
      assertEquals(new IncidentResolved(stopped.activation(), "incident-1",
          "retry"), retried.effects().get(0));
      assertEquals("incident-2", again.incident());
      assertEquals(List.of(new IncidentResolved(again.activation(),
          "incident-2", "confirm"), after), concluded.effects());
      assertEquals(Map.of("total", 10.0),
          concluded.steps().data().get("conta").values());
      assertEquals(RunView.COMPLETED, done.status());
      assertTheLineSaysWhereItStopped(log, stopped);
      rig.recordHistory(RUN, "script-incident");
    }
  }

  private static void assertTheLineSaysWhereItStopped(CapturedLog log,
      IncidentOpened stopped) {
    ExtLogRecord line = log.lineStartingWith("Script parou num incidente");
    assertEquals(Level.WARN, line.getLevel());
    assertEquals("Script parou num incidente run=" + RUN + " ativação="
        + stopped.activation() + " origem=activity-failed"
        + " código=script_error motivo=" + MISSING + " operação="
        + WorkflowRig.CORRELATION, line.getFormattedMessage());
    assertTrue(log.messages().stream()
        .noneMatch(message -> message.contains("987654")));
  }

  @Test
  void theErrorBoundaryOfTheScriptCatchesTheFailure() {
    Graph guarded = ErrorGraphs.guarded(
        calculation("{\"total\": \"muito\"}"),
        ErrorGraphs.catching("falhou", "conta", null));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(guarded, Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection caught = rig.activities().nextProjection();
      StepOpened recovery = effectOf(StepOpened.class, caught);

      assertEquals("r-falhou", recovery.step());
      assertEquals(List.of(
          new ErrorThrown("conta", "conta", "script_error", "script_error",
              "activity"),
          new ErrorCaught("conta", "conta", "falhou", "falhou",
              "script_error", true),
          recovery), caught.effects());
      assertEquals("Erro da etapa seguiu pela borda run=" + RUN
          + " etapa=conta ativação=- origem=script código=script_error"
          + " borda=falhou operação=" + WorkflowRig.CORRELATION,
          log.warnings().getFirst().getFormattedMessage());
    }
  }
}
