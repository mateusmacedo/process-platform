package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.assertFails;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Operator;

/** A opção citada e inexistente barra a validação e a publicação. */
class ChoiceOptionPublicationTest {

  private static final String CONDITION = "atrasado";
  private static final String ISSUE = "choice-option:d:a";

  private final Scenario scenario = new Scenario();
  private final ComparingExpressions expressions = new ComparingExpressions()
      .comparing(CONDITION, new Comparison("etapas.pedido.motivo",
          Operator.EQUALS, List.of("Atraso")));

  private GraphCheck check() {
    return new GraphCheck(
        new GraphValidator(expressions, TestActivities.catalog()),
        scenario.connections,
        drawn -> VersionConnections.of(drawn, TestActivities.catalog()),
        scenario.partners);
  }

  private static Graph citing(String... options) {
    Node order = node("p", NodeKind.TASK).with(NodeField.KEY, "pedido")
        .with(NodeField.FIELDS, List.of(StepField
            .of("f", "Motivo", StepField.CHOICE).withKey("motivo")
            .withOptions(List.of(options))));
    Node decision = node("d", NodeKind.DECISION)
        .with(NodeField.AUTOMATIC, true)
        .with(NodeField.BRANCHES,
            List.of(Branch.named("a", "Sim").withCondition(CONDITION),
                Branch.named("b", "Não")))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    return graph(
        List.of(node("s", NodeKind.START), order, decision, end("e"),
            end("x")),
        List.of(link("s", "p"), link("p", "d"), link("d", "a", "e"),
            link("d", "b", "x")));
  }

  private PublishVersion.Command publication(ProcessSummary summary) {
    return new PublishVersion.Command(Scenario.WS, summary.id(),
        summary.draftRevision().id(), Scenario.key("k-1", "hash"));
  }

  private static List<String> keys(List<ValidationIssue> issues) {
    return issues.stream().filter(ValidationIssue::isError)
        .map(ValidationIssue::key).toList();
  }

  @Test
  void refusesToPublishTheMissingOption() {
    ProcessSummary created = scenario.create("Pedido", citing("Atrasado"));

    ProcessError refused = assertFails(
        scenario.publishVersion(check()).execute(publication(created)));

    assertEquals(ProcessError.Code.INVALID_GRAPH, refused.code());
    assertEquals(List.of(ISSUE), keys(refused.issues()));
    assertTrue(refused.issues().stream()
        .filter(ValidationIssue::isError).findFirst().orElseThrow().message()
        .contains(
            "a condição cita a opção \"Atraso\", que o campo \"Motivo\" não tem"));
    assertEquals(0, scenario.definitions.get(Scenario.WS, created.id())
        .definition().latestVersion());
  }

  @Test
  void publishesTheExistingOption() {
    ProcessSummary created = scenario.create("Pedido", citing("Atraso"));

    VersionSummary version = await(
        scenario.publishVersion(check()).execute(publication(created)));

    assertEquals(1, version.number());
  }

  @Test
  void listsTheMissingOptionWhenValidatingTheDraft() {
    ProcessSummary created = scenario.create("Pedido", citing("Atrasado"));
    ValidateProcess validate = new ValidateProcess(scenario.grants,
        scenario.definitions, scenario.versions, check());

    ValidateProcess.Result result = await(validate.execute(
        new ValidateProcess.Command(Scenario.WS, created.id(),
            Scenario.document(citing("Atrasado")))));

    assertEquals(List.of(ISSUE), keys(result.issues()));
  }

  @Test
  void keepsThePublishedVersionAndAccusesOnlyTheDraft() {
    ProcessSummary created = scenario.create("Pedido", citing("Atrasado"));
    await(scenario.publishVersion().execute(publication(created)));
    ValidateProcess validate = new ValidateProcess(scenario.grants,
        scenario.definitions, scenario.versions, check());

    ValidateProcess.Result result = await(validate.execute(
        new ValidateProcess.Command(Scenario.WS, created.id(),
            Scenario.document(citing("Atrasado")))));

    assertEquals(List.of(ISSUE), keys(result.issues()));
    assertEquals(1, scenario.definitions.get(Scenario.WS, created.id())
        .definition().latestVersion());
  }
}
