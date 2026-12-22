package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

class InterpreterDecisionTest {

  @Test
  void aManualDecisionWaitsForAPersonAndKeepsTheExitName() {
    Node decision = gateway("d", NodeKind.DECISION, branch("a", null),
        branch("b", null));
    RunDriver run = RunDriver.started(branched(decision));

    assertEquals(RunStep.Waiting.PERSON,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(choose("d", "b"));

    assertEquals(List.of("tb"), run.refs());
    assertEquals("Ramo b", run.state().data().get("d").exit());
    assertEquals(List.of(new RunEffect.ExitTaken("b", "Ramo b", null)),
        run.effect(RunEffect.StepResolved.class).exits());
  }

  @Test
  void anAutomaticDecisionFollowsTheFirstConditionMet() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "no"), branch("b", "yes"), branch("c", "also")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("no", false).returning("yes", true)
        .returning("also", true);

    RunDriver run = RunDriver.started(branched(decision), rules);

    assertEquals(new RunEffect.DecisionTaken("d", "d",
        List.of(new RunEffect.ExitTaken("b", "Ramo b", "yes")), false),
        run.effect(RunEffect.DecisionTaken.class));
    assertEquals(List.of("tb"), run.refs());
    assertEquals("Ramo b", run.state().data().get("d").exit());
  }

  @Test
  void followsTheDefaultWhenNoConditionIsMet() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "no"), branch("b", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    ScriptedExpressions rules = new ScriptedExpressions().returning("no",
        false);

    RunDriver run = RunDriver.started(branched(decision), rules);

    RunEffect.DecisionTaken taken = run
        .effect(RunEffect.DecisionTaken.class);
    assertTrue(taken.byDefault());
    assertNull(taken.exits().get(0).condition());
    assertEquals(List.of("tb"), run.refs());
  }

  @Test
  void leavesTheChoiceToAPersonWhenNoConditionIsMet() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "no"), branch("b", "no")))
        .with(NodeField.DEFAULT_BRANCH_ID, "gone");
    ScriptedExpressions rules = new ScriptedExpressions().returning("no",
        false);

    RunDriver run = RunDriver.started(branched(decision), rules);

    assertEquals(new RunEffect.DecisionLeftToPerson("d", "d",
        "Nenhuma condição foi atendida. A escolha ficou com uma pessoa."),
        run.effect(RunEffect.DecisionLeftToPerson.class));
    assertEquals(List.of("d"), run.refs());
    run.apply(choose("d", "a"));
    assertEquals(List.of("ta"), run.refs());
  }

  @Test
  void leavesTheChoiceToAPersonWhenAConditionCannotBeComputed() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "yes"), branch("b", "broken")));
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("yes", true)
        .failing("broken", "O dado etapas.x.y não existe.");

    RunDriver run = RunDriver.started(branched(decision), rules);

    assertEquals("Ramo b: O dado etapas.x.y não existe. A escolha ficou "
        + "com uma pessoa.",
        run.effect(RunEffect.DecisionLeftToPerson.class).reason());
    assertEquals(List.of("d"), run.refs());
  }

  @Test
  void aConditionThatIsNotTrueOrFalseLeavesTheChoiceToAPerson() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "text"), branch("b", null)));
    ScriptedExpressions rules = new ScriptedExpressions().returning("text",
        "sim");

    RunDriver run = RunDriver.started(branched(decision), rules);

    assertEquals("Ramo a: A condição precisa resultar em verdadeiro ou "
        + "falso. A escolha ficou com uma pessoa.",
        run.effect(RunEffect.DecisionLeftToPerson.class).reason());
  }

  @Test
  void anAutomaticFlagOnAnotherKindIsIgnored() {
    Node approval = node("d", NodeKind.APPROVAL).with(NodeField.AUTOMATIC,
        true);

    RunDriver run = RunDriver.started(TestGraphs.around(approval));

    assertEquals(List.of("d"), run.refs());
  }

  @Test
  void anInclusiveDecisionFollowsEveryConditionMet() {
    Node decision = automatic(gateway("d", NodeKind.INCLUSIVE_SPLIT,
        branch("a", "yes"), branch("b", "yes")));
    ScriptedExpressions rules = new ScriptedExpressions().returning("yes",
        true);

    RunDriver run = RunDriver.started(branched(decision), rules);

    assertEquals(List.of("ta", "tb"), run.refs());
    assertEquals("Ramo a, Ramo b", run.state().data().get("d").exit());
  }

  @Test
  void aPersonChoosesOneOrMoreExitsOfAnInclusiveDecision() {
    Node decision = gateway("d", NodeKind.INCLUSIVE_SPLIT, branch("a", null),
        branch("b", null));
    RunDriver run = RunDriver.started(branched(decision));

    assertEquals(RunRefusal.SOME_EXIT_NEEDED, run.refuse(choose("d")));
    assertEquals(RunRefusal.INVALID_EXIT, run.refuse(choose("d", "a", "z")));

    run.apply(choose("d", "b", "a"));

    assertEquals(List.of("ta", "tb"), run.refs());
  }

  @Test
  void aDecisionTakesExactlyOneExit() {
    Node decision = gateway("d", NodeKind.DECISION, branch("a", null),
        branch("b", null));
    RunDriver run = RunDriver.started(branched(decision));

    assertEquals(RunRefusal.ONE_EXIT_ONLY, run.refuse(choose("d")));
    assertEquals(RunRefusal.ONE_EXIT_ONLY, run.refuse(choose("d", "a", "b")));
    assertEquals(RunRefusal.INVALID_EXIT, run.refuse(choose("d", "z")));
  }

  @Test
  void aRejectionNeedsTheReasonAndOffersItToTheNextSteps() {
    Node approval = node("Aprovação", NodeKind.APPROVAL);
    Node check = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "etapas.aprovacao.parecer"), branch("b", null)));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), approval, check, task("ta"),
            task("tb")),
        List.of(link("s", "Aprovação"),
            link("Aprovação", Ports.REJECTED, "d"), link("d", "a", "ta"),
            link("d", "b", "tb")));
    List<Object> seen = new ArrayList<>();
    ScriptedExpressions rules = new ScriptedExpressions().computing(
        "etapas.aprovacao.parecer", scope -> remember(seen, scope));
    RunDriver run = RunDriver.started(drawing, rules);

    assertEquals(RunRefusal.NOTE_REQUIRED, run.refuse(
        new RunEvent.Choose("Aprovação", null, List.of(Ports.REJECTED),
            Map.of(), "  ")));
    run.apply(new RunEvent.Choose("Aprovação", null,
        List.of(Ports.REJECTED), Map.of(), "Sem verba"));

    assertEquals(List.of(Map.of("saida", "Rejeitado", "parecer",
        "Sem verba")), seen);
    assertEquals(List.of("ta"), run.refs());
  }

  @Test
  void aChoiceChecksTheFieldsOfTheStep() {
    Node approval = withFields(node("ok", NodeKind.APPROVAL),
        RunGraphs.required("motivo", "text"));
    RunDriver run = RunDriver.started(TestGraphs.around(approval));

    assertEquals(new RunRefusal("missing-fields",
        "Preencha os campos obrigatórios: Campo motivo."),
        run.refuse(choose("ok", Ports.APPROVED)));
  }

  @Test
  void conditionsReadTheValuesOfThePreviousSteps() {
    Node order = withFields(task("Pedido"),
        RunGraphs.field("v", "number").withKey("valor"));
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("high", "etapas.pedido.valor > 1000"), branch("low", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "low");
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), order, decision, task("thigh"),
            task("tlow"), end("e")),
        List.of(link("s", "Pedido"), link("Pedido", "d"),
            link("d", "high", "thigh"), link("d", "low", "tlow")));
    ScriptedExpressions rules = new ScriptedExpressions().computing(
        "etapas.pedido.valor > 1000", scope -> above(scope, 1000));

    RunDriver run = RunDriver.started(drawing, rules)
        .apply(complete("Pedido", Map.of("v", "1500")));

    assertEquals(List.of("thigh"), run.refs());
    assertFalse(run.effect(RunEffect.DecisionTaken.class).byDefault());
  }

  private static ExpressionEngine.Evaluation remember(List<Object> seen,
      ExpressionEngine.Scope scope) {
    seen.add(scope.steps().get("aprovacao"));
    return new Evaluated(true);
  }

  private static ExpressionEngine.Evaluation above(
      ExpressionEngine.Scope scope, double limit) {
    double value = (Double) scope.steps().get("pedido").get("valor");
    return new Evaluated(value > limit);
  }

  /** Início, a decisão e uma tarefa para cada ramo ({@code t<ramo>}). */
  private static Graph branched(Node decision) {
    List<Node> nodes = new ArrayList<>(
        List.of(node("s", NodeKind.START), decision));
    List<Edge> edges = new ArrayList<>(List.of(link("s", decision.id())));
    for (Branch branch : decision.data().branches()) {
      nodes.add(task("t" + branch.id()));
      edges.add(link(decision.id(), branch.id(), "t" + branch.id()));
    }
    return graph(nodes, edges);
  }
}
