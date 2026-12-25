package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.escalatingSubprocess;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;

/** O que dispara a borda: o código do erro e da escalação e o relógio. */
final class BoundaryTriggerCases {

  private static final String UNKNOWN_CODE = "OUTRO";

  private BoundaryTriggerCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("02:02-145",
            "A borda de erro sem código captura qualquer erro",
            BoundaryTriggerCases::catchesAnyError),
        new ConformanceCase("02:02-146",
            "A borda de erro com código só captura o erro desse código",
            BoundaryTriggerCases::catchesOnlyTheErrorOfItsCode),
        new ConformanceCase("02:02-156",
            "A borda de escalação sem código captura qualquer escalação",
            BoundaryTriggerCases::catchesAnyEscalation),
        new ConformanceCase("02:02-157",
            "A borda de escalação com código só captura a desse código",
            BoundaryTriggerCases::catchesOnlyTheEscalationOfItsCode),
        new ConformanceCase("10:10-239",
            "A escalação interrompe ou não a atividade, como o desenho diz",
            BoundaryTriggerCases::interruptsAsTheDrawingSays),
        new ConformanceCase("10:10-244",
            "O erro na borda sempre interrompe a atividade",
            BoundaryTriggerCases::alwaysInterruptsOnError),
        new ConformanceCase("07:07-220",
            "O relógio abre tratadores só enquanto a atividade está ativa",
            BoundaryTriggerCases::firesOnlyWhileTheActivityIsActive),
        new ConformanceCase("11:11-103",
            "O relógio que vence termina a atividade e segue pela borda",
            BoundaryTriggerCases::terminatesTheActivityOnTime),
        new ConformanceCase("11:11-106",
            "O relógio que vence sem interromper abre outra ficha",
            BoundaryTriggerCases::keepsTheActivityOnTime));
  }

  private static RunDriver automated(Node... boundaries) {
    return RunDriver.started(
        ErrorGraphs.guarded(node("t", NodeKind.AUTOMATED_TASK), boundaries));
  }

  private static RunEvent failing(String code) {
    return new RunEvent.ActivityFailed("t", null, code, Map.of());
  }

  private static RunDriver escalating(Node... boundaries) {
    return RunDriver
        .started(EscalationGraphs.guarded(escalatingSubprocess("atraso"),
            boundaries))
        .apply(complete("sp/t1"));
  }

  private static void catchesAnyError() {
    RunDriver run = automated(ErrorGraphs.catching("b", "t", null));

    run.apply(failing(UNKNOWN_CODE));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static void catchesOnlyTheErrorOfItsCode() {
    RunDriver run = automated(ErrorGraphs.catching("b", "t", "estoque"));

    run.apply(failing(ErrorGraphs.CREDIT_CODE));
    assertEquals(List.of("t"), run.refs());
    run.apply(failing(ErrorGraphs.STOCK_CODE));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static void catchesAnyEscalation() {
    RunDriver run = escalating(EscalationGraphs.catching("b", "sp", null));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static void catchesOnlyTheEscalationOfItsCode() {
    RunDriver other = escalating(
        EscalationGraphs.catching("b", "sp", "limite"));
    RunDriver same = escalating(
        EscalationGraphs.catching("b", "sp", "atraso"));

    assertEquals(Set.of("sp", "sp/t3"), Set.copyOf(other.refs()));
    assertEquals(List.of("r-b"), same.refs());
  }

  private static void interruptsAsTheDrawingSays() {
    Node boundary = EscalationGraphs.catching("b", "sp", "atraso");

    assertEquals(Set.of("sp", "sp/t3", "r-b"),
        Set.copyOf(escalating(nonInterrupting(boundary)).refs()));
    assertEquals(List.of("r-b"), escalating(boundary).refs());
  }

  private static void alwaysInterruptsOnError() {
    Node boundary = ErrorGraphs.catching("b", "t", "estoque");
    RunDriver caught = automated(boundary);
    RunDriver refused = automated(nonInterrupting(boundary));

    caught.apply(failing(ErrorGraphs.STOCK_CODE));
    refused.apply(failing(ErrorGraphs.STOCK_CODE));

    assertEquals(List.of("r-b"), caught.refs());
    assertEquals(List.of("t"), refused.refs());
    assertEquals(ErrorGraphs.STOCK_CODE,
        refused.effect(RunEffect.ErrorUnresolved.class).errorCode());
  }

  private static void firesOnlyWhileTheActivityIsActive() {
    RunDriver run = RunDriver.started(ErrorGraphs.guarded(task("t"),
        nonInterrupting(after("lembrete", "t", "PT1H")),
        nonInterrupting(after("aviso", "t", "PT2H"))));

    run.apply(due("t", "lembrete")).apply(complete("t"));

    assertEquals(Set.of("r-lembrete", "after"), Set.copyOf(run.refs()));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(due("t", "aviso")));
    assertEquals(List.of(), run.state().boundaryTimers());
  }

  private static void terminatesTheActivityOnTime() {
    RunDriver run = RunDriver.started(
        ErrorGraphs.guarded(task("t"), after("b", "t", "PT1H")));

    run.apply(due("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static void keepsTheActivityOnTime() {
    RunDriver run = RunDriver.started(ErrorGraphs.guarded(task("t"),
        nonInterrupting(after("b", "t", "PT1H"))));

    run.apply(due("t", "b"));

    assertEquals(List.of("t", "r-b"), run.refs());
  }
}
