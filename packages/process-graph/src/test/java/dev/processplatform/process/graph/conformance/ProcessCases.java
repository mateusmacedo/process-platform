package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class ProcessCases {

  private ProcessCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("02:02-066",
            "A anotação fica fora do plano e o fluxo segue igual",
            ProcessCases::leavesTheAnnotationOutOfTheFlow),
        new ConformanceCase("09:09-138",
            "Nenhuma ficha passa pela ligação de um objeto de dados",
            ProcessCases::sendsNoTokenThroughADataLink),
        new ConformanceCase("04:04-121",
            "O processo publicado é reusado por mais de uma atividade de "
                + "chamada",
            ProcessCases::reusesTheCalledProcessInEveryCall),
        new ConformanceCase("04:04-160",
            "A raia não muda o caminho da execução",
            ProcessCases::keepsThePathWithTheLanes),
        new ConformanceCase("04:04-160",
            "O nome da raia vira o papel da etapa que não declara um",
            ProcessCases::takesTheLaneNameAsTheRole),
        new ConformanceCase("04:04-180",
            "O mesmo plano serve a várias instâncias, todas pelos passos dele",
            ProcessCases::followsTheSameStepsInEveryInstance),
        new ConformanceCase("04:04-181",
            "A instância não conclui uma etapa fora da ordem do modelo",
            ProcessCases::refusesAStepOutOfTheOrderOfTheModel));
  }

  private static void leavesTheAnnotationOutOfTheFlow() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("a"),
            node("n", NodeKind.ANNOTATION), end("e")),
        List.of(link("s", "a"), link("a", "e")));
    RunDriver run = RunDriver.started(drawing);
    assertTrue(run.plan().step("n").isEmpty());

    run.apply(complete("a"));

    run.assertFinishedWith("Concluído");
  }

  private static void sendsNoTokenThroughADataLink() {
    List<Node> steps = List.of(node("s", NodeKind.START), task("a"),
        task("b"), end("e"));
    List<Edge> flow = List.of(link("s", "a"), link("a", "b"),
        link("b", "e"));
    List<Node> withObject = new ArrayList<>(
        List.of(node("o", NodeKind.DATA_OBJECT)));
    withObject.addAll(steps);
    List<Edge> withLinks = new ArrayList<>(
        List.of(link("a", "o"), link("o", "b")));
    withLinks.addAll(flow);
    RunDriver run = RunDriver.started(graph(withObject, withLinks));
    assertEquals(RunDriver.started(graph(steps, flow)).plan(), run.plan());

    run.apply(complete("a"));
    run.apply(complete("b"));

    run.assertFinishedWith("Concluído");
  }

  private static void reusesTheCalledProcessInEveryCall() {
    CalledProcess called = new CalledProcess("p-pay", "Pagamento", 3);
    Graph drawing = chain(call("sp1", called), call("sp2", called));
    RunDriver run = RunDriver.startedWithChildRuns(drawing,
        new ScriptedExpressions());
    assertEquals(called, run.plan().step("sp1").orElseThrow().child());
    assertEquals(called, run.plan().step("sp2").orElseThrow().child());

    run.apply(new RunEvent.ChildFinished("sp1", null, Map.of()));

    assertEquals(List.of("sp2"), run.refs());
    assertEquals(RunStep.Waiting.CHILD,
        run.effect(RunEffect.StepOpened.class).waiting());
  }

  private static void keepsThePathWithTheLanes() {
    RunDriver plain = RunDriver.started(chain(task("a"), task("b")))
        .apply(complete("a")).apply(complete("b"));
    RunDriver laned = RunDriver.started(inLanes())
        .apply(complete("a")).apply(complete("b"));

    assertEquals(plain.state().takenExits(), laned.state().takenExits());
    assertEquals(plain.state().status(), laned.state().status());
  }

  private static void takesTheLaneNameAsTheRole() {
    RunLevel plan = RunGraphs.plan(inLanes());

    assertEquals("Financeiro", plan.step("a").orElseThrow().role());
    assertEquals("Compras", plan.step("b").orElseThrow().role());
  }

  private static void followsTheSameStepsInEveryInstance() {
    RunLevel plan = RunGraphs.plan(chain(task("a"), task("b")));
    RunDriver first = RunDriver.started(plan);
    RunDriver second = RunDriver.started(plan);

    first.apply(complete("a"));
    assertEquals(List.of("a"), second.refs());
    second.apply(complete("a"));
    first.apply(complete("b"));
    second.apply(complete("b"));

    assertEquals(first.state().takenExits(), second.state().takenExits());
  }

  private static void refusesAStepOutOfTheOrderOfTheModel() {
    RunDriver run = RunDriver.started(chain(task("a"), task("b")));

    RunRefusal refusal = run.refuse(complete("b"));

    assertEquals(RunRefusal.NOT_ACTIONABLE, refusal);
  }

  private static Node call(String id, CalledProcess called) {
    return node(id, NodeKind.SUBPROCESS).with(NodeField.CALLED, called);
  }

  private static Graph inLanes() {
    return chain(task("a").inLane("financeiro"), task("b").inLane("compras"))
        .withLanes(List.of(new Lane("financeiro", "Financeiro"),
            new Lane("compras", "Compras")));
  }
}
