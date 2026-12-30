package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.ScriptGraphs.script;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.PROPERTY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.binding;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscribing;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscription;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.core.application.service.ComparingExpressions;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Comparison;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Operator;

/** A expressão que cita uma opção que o campo de escolha não tem. */
class ChoiceOptionRulesTest {

  private static final String CODE = "choice-option";
  private static final String EXPRESSION = "citada";
  private static final String SCRIPT = "{\"atrasado\": citada}";
  private static final String REASON = "etapas.pedido.motivo";
  private static final List<String> OPTIONS = List.of("Atraso", "Defeito");

  private record Place(String name, Function<List<String>, Graph> drawn,
      String expression, String path, String nodeId, String itemId) {

    @Override
    public String toString() {
      return name;
    }
  }

  private static Comparison comparison(String path, Operator operator,
      String... literals) {
    return new Comparison(path, operator, List.of(literals));
  }

  private static StepField choice(String id, String label, String key,
      List<String> options) {
    return StepField.of(id, label, StepField.CHOICE).withKey(key)
        .withOptions(options);
  }

  private static Node order(List<String> options) {
    return node("p", NodeKind.TASK).with(NodeField.KEY, "pedido").with(
        NodeField.FIELDS,
        List.of(choice("f1", "Motivo", "motivo", options),
            StepField.of("f2", "Observação", "text").withKey("obs"),
            StepField.of("g", "Itens", StepField.GROUP).withKey("itens")
                .withFields(
                    List.of(choice("s1", "Causa", "causa", options)))));
  }

  private static Graph flow(Node... middle) {
    List<Node> nodes = new ArrayList<>();
    nodes.add(node("s", NodeKind.START));
    List<Edge> edges = new ArrayList<>();
    String previous = "s";
    String port = Ports.SINGLE_OUTPUT;
    for (Node node : middle) {
      nodes.add(node);
      edges.add(link(previous, port, node.id()));
      previous = node.id();
      List<String> ports = Ports.outputIdsOf(node);
      port = ports.isEmpty() ? Ports.SINGLE_OUTPUT : ports.get(0);
    }
    nodes.add(end("e"));
    edges.add(link(previous, port, "e"));
    return graph(nodes, edges);
  }

  private static Place afterTheOrder(String name, Node step, String nodeId,
      String itemId) {
    return new Place(name, options -> flow(order(options), step), EXPRESSION,
        REASON, nodeId, itemId);
  }

  private static Node human() {
    return node("h", NodeKind.HUMAN_TASK);
  }

  private static Node subprocess(NodeField field, DataMapping mapping,
      Node... inner) {
    return node("sp", NodeKind.SUBPROCESS).with(NodeField.PROCESS, flow(inner))
        .with(field, List.of(mapping));
  }

  static Stream<Arguments> placesWhereTheOptionIsCited() {
    Node decision = node("d", NodeKind.DECISION)
        .with(NodeField.AUTOMATIC, true)
        .with(NodeField.BRANCHES,
            List.of(Branch.named("a", "Sim").withCondition(EXPRESSION),
                Branch.named("b", "Não")))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    Node visible = human().with(NodeField.FIELDS,
        List.of(choice("f1", "Motivo", "motivo", OPTIONS),
            StepField.of("f2", "Detalhe", "text").withKey("detalhe")
                .withVisibleWhen(EXPRESSION)));
    Node activity = TestActivities.request("a").with(NodeField.INPUT_MAPPINGS,
        TestActivities.mappings("method", "\"POST\"", "path", EXPRESSION));
    Node approval = repeated(
        node("a", NodeKind.APPROVAL).with(NodeField.KEY, "aprovacao"),
        until(times(PARALLEL, "3"), EXPRESSION));
    Node calculation = script("c", SCRIPT,
        StepField.of("r", "Atrasado", "checkbox").withKey("atrasado"));

    return Stream.of(
        afterTheOrder("branch condition", decision, "d", "a"),
        afterTheOrder("initial value",
            human().with(NodeField.FIELDS, List.of(StepField
                .of("f1", "Resumo", "text").withInitial(EXPRESSION))),
            "h", "f1"),
        afterTheOrder("subprocess input",
            subprocess(NodeField.DATA_INPUTS,
                new DataMapping("i", "base", EXPRESSION)),
            "sp", "i"),
        new Place("subprocess output",
            options -> flow(subprocess(NodeField.DATA_OUTPUTS,
                new DataMapping("o", "total", EXPRESSION), order(options))),
            EXPRESSION, REASON, "sp", "o"),
        afterTheOrder("activity input", activity, "a", "path"),
        afterTheOrder("candidate",
            human().with(NodeField.CANDIDATES,
                List.of(new Candidate("person", null, EXPRESSION, null))),
            "h", "1"),
        afterTheOrder("unit of a candidate",
            human().with(NodeField.CANDIDATES,
                List.of(new Candidate("position", "c-1", null, EXPRESSION))),
            "h", "1"),
        afterTheOrder("subject",
            human().with(NodeField.SUBJECT, EXPRESSION), "h", "subject"),
        afterTheOrder("priority",
            human().with(NodeField.PRIORITY, EXPRESSION), "h", "priority"),
        new Place("boundary time", options -> graph(
            List.of(node("s", NodeKind.START), order(options),
                node("a", NodeKind.APPROVAL), after("b", "a", EXPRESSION),
                end("e")),
            List.of(link("s", "p"), link("p", "a"),
                link("a", Ports.APPROVED, "e"), link("b", "e"))),
            EXPRESSION, REASON, "b", null),
        afterTheOrder("repetition condition", approval, "a", "completion"),
        new Place("script",
            options -> flow(order(options), calculation), SCRIPT, REASON, "c",
            "script"),
        new Place("form rule",
            options -> flow(human().with(NodeField.FIELDS,
                List.of(choice("f1", "Motivo", "motivo", options),
                    visible.data().fields().get(1)))),
            EXPRESSION, "formulario.motivo", "h", "f2"),
        new Place("correlation subscription",
            options -> CorrelationGraphs
                .sequence(order(options))
                .withDeclarations(subscribing(CorrelationGraphs.orderOnly(),
                    subscription("s", KEY_ID,
                        binding(PROPERTY_ID, EXPRESSION)))),
            EXPRESSION, REASON, null, "s." + PROPERTY_ID),
        new Place("payload of a sent message",
            options -> CorrelationGraphs.sequence(order(options),
                MessageGraphs.sending("m", "pedido", "numero", EXPRESSION)),
            EXPRESSION, REASON, "m", null))
        .map(Arguments::of);
  }

  private static List<ValidationIssue> citedIn(ComparingExpressions engine,
      Graph drawn) {
    return new GraphValidator(engine, TestActivities.catalog()).validate(drawn)
        .stream().filter(issue -> CODE.equals(issue.code())).toList();
  }

  private static List<ValidationIssue> inACondition(Comparison compared,
      List<String> options) {
    ComparingExpressions engine = new ComparingExpressions()
        .comparing(EXPRESSION, compared);
    Node decision = node("d", NodeKind.DECISION)
        .with(NodeField.AUTOMATIC, true)
        .with(NodeField.BRANCHES,
            List.of(Branch.named("a", "Sim").withCondition(EXPRESSION),
                Branch.named("b", "Não")))
        .with(NodeField.DEFAULT_BRANCH_ID, "b");
    return citedIn(engine, flow(order(options), decision));
  }

  @ParameterizedTest
  @MethodSource("placesWhereTheOptionIsCited")
  void refusesTheMissingOptionInEveryPlace(Place place) {
    ComparingExpressions engine = new ComparingExpressions().comparing(
        place.expression(),
        comparison(place.path(), Operator.EQUALS, "Atraso"));

    List<ValidationIssue> issues = citedIn(engine,
        place.drawn().apply(List.of("Atrasado", "Defeito")));

    assertEquals(1, issues.size(), issues.toString());
    ValidationIssue issue = issues.get(0);
    assertTrue(issue.isError());
    assertTrue(issue.message().contains("a condição cita a opção \"Atraso\","
        + " que o campo \"Motivo\" não tem"), issue.message());
    assertEquals(place.nodeId(), issue.nodeId());
    if (place.itemId() != null) {
      assertEquals(place.itemId(), issue.itemId());
    }
  }

  @ParameterizedTest
  @MethodSource("placesWhereTheOptionIsCited")
  void acceptsTheExistingOptionInEveryPlace(Place place) {
    ComparingExpressions engine = new ComparingExpressions().comparing(
        place.expression(),
        comparison(place.path(), Operator.EQUALS, "Atraso"));

    assertEquals(List.of(), citedIn(engine, place.drawn().apply(OPTIONS)));
  }

  static Stream<List<String>> optionsWithoutTheCitedOne() {
    return Stream.of(List.of("Atrasado", "Defeito"), List.of("Defeito"),
        List.of("atraso", "Defeito"));
  }

  @ParameterizedTest
  @MethodSource("optionsWithoutTheCitedOne")
  void refusesTheRenamedTheRemovedAndTheOtherCase(List<String> options) {
    List<ValidationIssue> issues = inACondition(
        comparison(REASON, Operator.EQUALS, "Atraso"), options);

    assertEquals(List.of("choice-option:d:a"), TestIssues.keys(issues));
    assertEquals("branches", issues.get(0).field());
  }

  @ParameterizedTest
  @MethodSource("comparisonsThatNoOptionSatisfies")
  void refusesTheComparisonThatNoOptionSatisfies(Comparison compared,
      String missing) {
    List<ValidationIssue> issues = inACondition(compared, OPTIONS);

    assertEquals(1, issues.size(), issues.toString());
    assertTrue(issues.get(0).message().contains("a opção \"" + missing + "\""),
        issues.get(0).message());
  }

  static Stream<Arguments> comparisonsThatNoOptionSatisfies() {
    return Stream.of(
        Arguments.of(comparison(REASON, Operator.NOT_EQUALS, "Troca"),
            "Troca"),
        Arguments.of(comparison(REASON, Operator.IN, "Atraso", "Troca"),
            "Troca"),
        Arguments.of(comparison(REASON, Operator.STARTS_WITH, "raso"), "raso"),
        Arguments.of(comparison(REASON, Operator.ENDS_WITH, "Atra"), "Atra"),
        Arguments.of(comparison(REASON, Operator.CONTAINS, "troca"), "troca"),
        Arguments.of(comparison(REASON, Operator.MATCHES, "^raso"), "^raso"),
        Arguments.of(comparison(REASON, Operator.MATCHES, "("), "("));
  }

  static Stream<Comparison> comparisonsThatSomeOptionSatisfies() {
    return Stream.of(comparison(REASON, Operator.NOT_EQUALS, "Defeito"),
        comparison(REASON, Operator.IN, "Atraso", "Defeito"),
        comparison(REASON, Operator.STARTS_WITH, "Atr"),
        comparison(REASON, Operator.ENDS_WITH, "eito"),
        comparison(REASON, Operator.CONTAINS, "tras"),
        comparison(REASON, Operator.MATCHES, "^Def"),
        comparison("etapas.pedido.obs", Operator.EQUALS, "Qualquer"),
        comparison("etapas.pedido.itens.causa", Operator.EQUALS, "Atraso"));
  }

  @ParameterizedTest
  @MethodSource("comparisonsThatSomeOptionSatisfies")
  void acceptsWhatSomeOptionSatisfiesAndTheFieldWithoutOptions(
      Comparison compared) {
    assertEquals(List.of(), inACondition(compared, OPTIONS));
  }

  @Test
  void refusesTheMissingOptionOfASubfield() {
    List<ValidationIssue> issues = inACondition(
        comparison("etapas.pedido.itens.causa", Operator.EQUALS, "Troca"),
        OPTIONS);

    assertEquals(List.of("choice-option:d:a"), TestIssues.keys(issues));
    assertTrue(issues.get(0).message().contains("a condição cita a opção"
        + " \"Troca\", que o campo \"Causa\" não tem"),
        issues.get(0).message());
  }

  @Test
  void refusesTheMissingOptionComparedInARowRule() {
    String rule = "linha.causa == \"Troca\"";
    ComparingExpressions engine = new ComparingExpressions()
        .comparing(rule, comparison("linha.causa", Operator.EQUALS, "Troca"));
    Node form = human().with(NodeField.FIELDS,
        List.of(StepField.of("g", "Itens", StepField.GROUP).withFields(List.of(
            choice("s1", "Causa", "causa", OPTIONS),
            StepField.of("s2", "Detalhe", "text").withVisibleWhen(rule)))));

    List<ValidationIssue> issues = citedIn(engine, flow(form));

    assertEquals(List.of("choice-option:h:s2"), TestIssues.keys(issues));
    assertTrue(issues.get(0).message().contains("a opção \"Troca\""),
        issues.get(0).message());
  }
}
