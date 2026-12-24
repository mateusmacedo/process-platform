package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.branched;
import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class ExclusiveGatewayCases {

  private ExclusiveGatewayCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-656",
            "A decisão segue um só caminho, o da primeira condição atendida",
            ExclusiveGatewayCases::takesOnlyTheFirstConditionMet),
        new ConformanceCase("01:01-662",
            "A convergência une os caminhos alternativos num só",
            ExclusiveGatewayCases::joinsTheAlternativesInOnePath),
        new ConformanceCase("12:12-027",
            "Cada resposta é ligada à condição do fluxo de saída dela",
            ExclusiveGatewayCases::tiesTheAnswerToTheConditionOfItsFlow),
        new ConformanceCase("12:12-030",
            "Sem condição verdadeira, a decisão segue pelo caminho padrão",
            ExclusiveGatewayCases::followsTheDefaultPath),
        new ConformanceCase("12:12-037",
            "Cada ativação aciona um só caminho: duas saídas são recusadas",
            ExclusiveGatewayCases::refusesTwoExitsForOneActivation),
        new ConformanceCase("12:12-038",
            "Cada ficha que chega ativa o gateway e segue por um só caminho",
            ExclusiveGatewayCases::routesEachTokenToOneExit),
        new ConformanceCase("12:12-040",
            "Com uma condição verdadeira, o caminho padrão não é seguido",
            ExclusiveGatewayCases::ignoresTheDefaultWhenAConditionIsMet),
        new ConformanceCase("12:12-042",
            "WCP-4, escolha exclusiva: só o caminho escolhido recebe a ficha",
            ExclusiveGatewayCases::givesTheTokenToTheChosenPathOnly),
        new ConformanceCase("12:12-042",
            "WCP-5, junção simples: a alternativa segue sem esperar a outra",
            ExclusiveGatewayCases::passesTheAlternativeWithoutWaiting),
        new ConformanceCase("12:12-042",
            "WCP-8, junção múltipla: cada ficha paralela atravessa sozinha",
            ExclusiveGatewayCases::passesEachParallelTokenOnItsOwn));
  }

  private static void takesOnlyTheFirstConditionMet() {
    Node decision = automatic(
        decision(branch("a", "first"), branch("b", "also")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("first", true).returning("also", true);

    RunDriver run = RunDriver.started(branched(decision, "a", "b"), rules);

    assertEquals(List.of("ta"), run.refs());
  }

  private static void joinsTheAlternativesInOnePath() {
    RunDriver first = RunDriver.started(decidedThenMerged())
        .apply(choose("d", "a")).apply(complete("ta"));
    RunDriver second = RunDriver.started(decidedThenMerged())
        .apply(choose("d", "b")).apply(complete("tb"));

    assertEquals(List.of("next"), first.refs());
    assertEquals(List.of("next"), second.refs());
  }

  private static void tiesTheAnswerToTheConditionOfItsFlow() {
    Node decision = automatic(
        decision(branch("a", "no"), branch("b", "yes")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("no", false).returning("yes", true);

    RunDriver run = RunDriver.started(branched(decision, "a", "b"), rules);

    assertEquals(List.of(new RunEffect.ExitTaken("b", "Ramo b", "yes")),
        run.effect(RunEffect.DecisionTaken.class).exits());
  }

  private static void followsTheDefaultPath() {
    Node decision = automatic(
        decision(branch("a", "no"), branch("b", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    ScriptedExpressions rules = new ScriptedExpressions().returning("no",
        false);

    RunDriver run = RunDriver.started(branched(decision, "a", "b"), rules);

    assertEquals(List.of("tb"), run.refs());
    assertTrue(run.effect(RunEffect.DecisionTaken.class).byDefault());
  }

  private static void refusesTwoExitsForOneActivation() {
    Node decision = decision(branch("a", null), branch("b", null));
    RunDriver run = RunDriver.started(branched(decision, "a", "b"));

    RunRefusal refusal = run.refuse(choose("d", "a", "b"));

    assertEquals(RunRefusal.ONE_EXIT_ONLY, refusal);
  }

  private static void routesEachTokenToOneExit() {
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("first", true).returning("also", true);
    RunDriver run = RunDriver.started(parallelArrivalsAtADecision(), rules);

    run.apply(complete("ta"));
    assertEquals(List.of("tb", "tx"), run.refs());

    run.apply(complete("tb"));
    assertEquals(List.of("tx", "tx"), run.refs());
  }

  private static void ignoresTheDefaultWhenAConditionIsMet() {
    Node decision = automatic(
        decision(branch("a", "yes"), branch("b", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    ScriptedExpressions rules = new ScriptedExpressions().returning("yes",
        true);

    RunDriver run = RunDriver.started(branched(decision, "a", "b"), rules);

    assertEquals(List.of("ta"), run.refs());
    assertFalse(run.effect(RunEffect.DecisionTaken.class).byDefault());
  }

  private static void givesTheTokenToTheChosenPathOnly() {
    Node decision = decision(branch("a", null), branch("b", null));
    RunDriver run = RunDriver.started(branched(decision, "a", "b"));

    run.apply(choose("d", "b"));

    assertEquals(List.of("tb"), run.refs());
    assertEquals(List.of("s:out", "d:b"), run.state().takenExits());
  }

  private static void passesTheAlternativeWithoutWaiting() {
    RunDriver run = RunDriver.started(decidedThenMerged())
        .apply(choose("d", "a"));

    run.apply(complete("ta"));

    assertEquals(List.of("next"), run.refs());
    assertEquals(RunToken.State.PENDING,
        run.state().tokens().get(0).state());
  }

  private static void passesEachParallelTokenOnItsOwn() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), node("m", NodeKind.MERGE), task("next"), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "m"), link("tb", "m"), link("m", "next"),
            link("next", "e")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(complete("ta"));
    assertEquals(List.of("tb", "next"), run.refs());

    run.apply(complete("tb"));
    assertEquals(List.of("next", "next"), run.refs());
  }

  private static Node decision(Branch... branches) {
    return gateway("d", NodeKind.DECISION, branches);
  }

  private static Graph decidedThenMerged() {
    return graph(
        List.of(node("s", NodeKind.START),
            decision(branch("a", null), branch("b", null)), task("ta"),
            task("tb"), node("m", NodeKind.MERGE), task("next"), end("e")),
        List.of(link("s", "d"), link("d", "a", "ta"), link("d", "b", "tb"),
            link("ta", "m"), link("tb", "m"), link("m", "next"),
            link("next", "e")));
  }

  private static Graph parallelArrivalsAtADecision() {
    Node decision = automatic(
        decision(branch("x", "first"), branch("y", "also")));
    return graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), node("m", NodeKind.MERGE), decision, task("tx"),
            task("ty"), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "m"), link("tb", "m"), link("m", "d"),
            link("d", "x", "tx"), link("d", "y", "ty"), link("tx", "e"),
            link("ty", "e")));
  }
}
