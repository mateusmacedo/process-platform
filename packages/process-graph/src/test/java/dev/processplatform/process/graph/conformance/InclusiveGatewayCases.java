package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.branched;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.recording;
import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class InclusiveGatewayCases {

  private InclusiveGatewayCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("12:12-044",
            "Todas as condições são avaliadas, mesmo depois de uma verdadeira",
            InclusiveGatewayCases::evaluatesEveryCondition),
        new ConformanceCase("12:12-048",
            "Sem condição verdadeira, a inclusiva segue pelo caminho padrão",
            InclusiveGatewayCases::followsTheDefaultPath),
        new ConformanceCase("12:12-056",
            "A junção inclusiva sem nenhuma ficha não é ativada",
            InclusiveGatewayCases::doesNotActivateTheJoinWithoutAToken),
        new ConformanceCase("12:12-059",
            "A ordem dos caminhos no desenho não muda quais recebem a ficha",
            InclusiveGatewayCases::takesTheSameExitsWhateverTheOrder),
        new ConformanceCase("12:12-060",
            "Cada condição verdadeira passa uma ficha no próprio caminho",
            InclusiveGatewayCases::passesATokenForEachTrueCondition),
        new ConformanceCase("12:12-061",
            "Com condição verdadeira, o padrão da inclusiva não é seguido",
            InclusiveGatewayCases::ignoresTheDefaultWhenAConditionIsMet));
  }

  private static void evaluatesEveryCondition() {
    List<String> evaluated = new ArrayList<>();
    ScriptedExpressions rules = new ScriptedExpressions();
    recording(rules, evaluated, "first", true);
    recording(rules, evaluated, "second", false);
    recording(rules, evaluated, "third", true);
    Node split = automatic(inclusive(branch("a", "first"),
        branch("b", "second"), branch("c", "third")));

    RunDriver.started(branched(split, "a", "b", "c"), rules);

    assertEquals(List.of("first", "second", "third"),
        evaluated.stream().sorted().toList());
  }

  private static void followsTheDefaultPath() {
    Node split = automatic(
        inclusive(branch("a", "no"), branch("b", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    ScriptedExpressions rules = new ScriptedExpressions().returning("no",
        false);

    RunDriver run = RunDriver.started(branched(split, "a", "b"), rules);

    assertEquals(List.of("tb"), run.refs());
    assertTrue(run.effect(RunEffect.DecisionTaken.class).byDefault());
  }

  private static void doesNotActivateTheJoinWithoutAToken() {
    RunDriver run = RunDriver.started(joinedOnOnlySomePaths())
        .apply(choose("d", "c"));

    run.apply(complete("tc"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
    assertFalse(run.state().takenExits().contains("j:out"));
  }

  private static void takesTheSameExitsWhateverTheOrder() {
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("yes", true).returning("no", false)
        .returning("also", true);
    Node drawn = automatic(inclusive(branch("a", "yes"), branch("b", "no"),
        branch("c", "also")));
    Node reversed = automatic(inclusive(branch("c", "also"),
        branch("b", "no"), branch("a", "yes")));

    RunDriver first = RunDriver.started(branched(drawn, "a", "b", "c"),
        rules);
    RunDriver second = RunDriver.started(branched(reversed, "c", "b", "a"),
        rules);

    assertEquals(List.of("ta", "tc"), first.refs().stream().sorted().toList());
    assertEquals(List.of("ta", "tc"),
        second.refs().stream().sorted().toList());
  }

  private static void passesATokenForEachTrueCondition() {
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("yes", true).returning("no", false)
        .returning("also", true);
    Node split = automatic(inclusive(branch("a", "yes"), branch("b", "no"),
        branch("c", "also")));

    RunDriver run = RunDriver.started(branched(split, "a", "b", "c"), rules);

    assertEquals(List.of("ta", "tc"), run.refs());
  }

  private static void ignoresTheDefaultWhenAConditionIsMet() {
    Node split = automatic(
        inclusive(branch("a", "yes"), branch("b", null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    ScriptedExpressions rules = new ScriptedExpressions().returning("yes",
        true);

    RunDriver run = RunDriver.started(branched(split, "a", "b"), rules);

    assertEquals(List.of("ta"), run.refs());
    assertFalse(run.effect(RunEffect.DecisionTaken.class).byDefault());
  }

  private static Node inclusive(Branch... branches) {
    return gateway("p", NodeKind.INCLUSIVE_SPLIT, branches);
  }

  private static Graph joinedOnOnlySomePaths() {
    Node decision = gateway("d", NodeKind.DECISION, branch("a", null),
        branch("b", null), branch("c", null));
    return graph(
        List.of(node("s", NodeKind.START), decision, task("ta"), task("tb"),
            task("tc"), node("j", NodeKind.INCLUSIVE_JOIN), task("after"),
            end("e")),
        List.of(link("s", "d"), link("d", "a", "ta"), link("d", "b", "tb"),
            link("d", "c", "tc"), link("ta", "j"), link("tb", "j"),
            link("tc", "e"), link("j", "after"), link("after", "e")));
  }
}
