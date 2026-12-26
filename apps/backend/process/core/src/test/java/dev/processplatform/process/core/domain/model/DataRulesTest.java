package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.TestGraphs.branches;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.StepField;

class DataRulesTest {

  private final DataRules rules = new DataRules(new FakeExpressions());

  @Test
  void refusesANodeKeyOutOfTheFormat() {
    Node task = node("t", NodeKind.TASK).with(NodeField.KEY, "Bad-Key");

    ValidationIssue issue = issue(rules.of(flow(task), null),
        "data-key-format:t");

    assertEquals("t: a chave \"Bad-Key\" não serve; use letras minúsculas, "
        + "números e \"_\", começando por letra.", issue.message());
    assertEquals("key", issue.field());
  }

  @Test
  void refusesTheSameKeyOnTwoNodes() {
    Node first = node("a", NodeKind.TASK).with(NodeField.KEY, "pedido");
    Node second = node("b", NodeKind.TASK).with(NodeField.KEY, " pedido ");

    List<ValidationIssue> issues = rules.of(flow(first, second), null);

    assertEquals(List.of("data-key-repeated:a", "data-key-repeated:b"),
        keys(issues));
    assertEquals("a: a chave \"pedido\" é usada por mais de um bloco.",
        issues.get(0).message());
  }

  @Test
  void ignoresBlankKeysAndKindsWithoutKey() {
    Node blank = node("a", NodeKind.TASK).with(NodeField.KEY, " ");
    Node timer = node("t", NodeKind.TIMER).with(NodeField.KEY, "Bad Key");

    assertEquals(List.of(), rules.of(flow(blank, timer), null));
  }

  @Test
  void refusesFieldKeysOutOfTheFormatReservedOrRepeated() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Um", "text").withKey("1x"),
            StepField.of("f2", "Dois", "text").withKey("parecer"),
            StepField.of("f3", "Três", "text").withKey("valor"),
            StepField.of("f4", "", "text").withKey("valor"),
            StepField.of("f5", "Cinco", "text").withKey(" ")));

    List<ValidationIssue> issues = rules.of(flow(human), null);

    assertEquals("h: a chave \"1x\" do campo Um não serve; use letras "
        + "minúsculas, números e \"_\", começando por letra.",
        issue(issues, "field-key-format:h:f1").message());
    assertEquals("h: a chave \"parecer\" do campo Dois é reservada.",
        issue(issues, "field-key-reserved:h:f2").message());
    assertEquals("h: a chave \"valor\" é usada por mais de um campo.",
        issue(issues, "field-key-repeated:h:f4").message());
    assertEquals(3, issues.size());
  }

  @Test
  void checksTheInitialValueOfAField() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "", "text").withInitial("valor +"),
            StepField.of("f2", "Dois", "text").withInitial(" ")));

    List<ValidationIssue> issues = rules.of(flow(human), null);

    assertEquals(List.of("field-initial:h:f1"), keys(issues));
    assertEquals("h: o valor inicial do campo Campo 1: A expressão tem um "
        + "erro de escrita perto da posição 7.", issues.get(0).message());
    assertEquals("fields", issues.get(0).field());
  }

  @Test
  void asksEveryBranchButTheDefaultForAConditionWhenTheDecisionIsAutomatic() {
    Node decision = automatic(List.of(Branch.named("a", " "),
        Branch.named("b", "Padrão")), "b");

    List<ValidationIssue> issues = rules.of(flow(decision), null);

    ValidationIssue missing = issue(issues, "rule-missing:d:a");
    assertEquals("d: o ramo sem nome precisa de uma condição para a decisão "
        + "seguir sozinha.", missing.message());
    assertEquals("a", missing.itemId());
    assertEquals(1, issues.size());
  }

  @Test
  void warnsAnAutomaticDecisionWithoutDefaultBranch() {
    Node decision = automatic(List.of(Branch.named("a", "Sim")
        .withCondition("true")), null);

    ValidationIssue warning = issue(rules.of(flow(decision), null),
        "rule-no-default:d");

    assertEquals(Severity.WARNING, warning.severity());
    assertEquals("d: sem caminho padrão, uma pessoa escolhe quando nenhuma "
        + "condição for atendida.", warning.message());
    assertEquals("defaultBranchId", warning.field());
  }

  @Test
  void checksTheConditionOfEachBranch() {
    Node decision = automatic(List.of(Branch.named("a", "Alto")
        .withCondition("foo.bar"), Branch.named("b", "Baixo")), "b");

    ValidationIssue issue = issue(rules.of(flow(decision), null),
        "rule-condition:d:a");

    assertEquals("d: a condição do ramo Alto: \"foo\" não é um dado "
        + "conhecido; use etapas.<bloco>.<dado>.", issue.message());
  }

  @Test
  void leavesManualDecisionsWithoutRuleIssues() {
    Node decision = node("d", NodeKind.DECISION).with(NodeField.BRANCHES,
        branches("a", "b"));

    assertEquals(List.of(), rules.of(flow(decision), null));
  }

  @Test
  void warnsWhenAConditionReadsANodeThatMayNotHaveRunYet() {
    Node decision = automatic(List.of(Branch.named("a", "Futuro")
        .withCondition("etapas.depois.saida == \"Aprovado\""),
        Branch.named("b", "Outro")), "b");
    Node later = node("ap", NodeKind.APPROVAL).with(NodeField.KEY, "depois");

    ValidationIssue warning = issue(rules.of(flow(decision, later), null),
        "rule-condition:d:a");

    assertEquals(Severity.WARNING, warning.severity());
    assertEquals("d: a condição do ramo Futuro: o bloco ap pode não ter "
        + "rodado antes.", warning.message());
  }

  @Test
  void acceptsAConditionThatReadsAnEarlierChoice() {
    Node before = node("ap", NodeKind.APPROVAL).with(NodeField.KEY, "antes");
    Node decision = automatic(List.of(Branch.named("a", "Sim")
        .withCondition("etapas.antes.saida == \"Aprovado\" && "
            + "etapas.antes.parecer != \"\""),
        Branch.named("b", "Outro")), "b");

    assertEquals(List.of(), rules.of(flow(before, decision), null));
  }

  @Test
  void checksTheInputsOfASubprocess() {
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.DATA_INPUTS,
        List.of(new DataMapping("m1", "", ""),
            new DataMapping("m2", "valor", "1.0"),
            new DataMapping("m3", "valor", "etapas.nada.x"),
            new DataMapping("m4", "Ruim", "2.0")));

    List<ValidationIssue> issues = rules.of(flow(sub), null);

    assertEquals("p: a entrada 1 precisa de uma chave; use letras "
        + "minúsculas, números e \"_\", começando por letra.",
        issue(issues, "data-input-key:p:m1").message());
    assertEquals("p: a entrada 1 precisa de uma expressão.",
        issue(issues, "data-input-blank:p:m1").message());
    assertEquals("p: a chave \"valor\" é usada por mais de uma entrada.",
        issue(issues, "data-input-repeated:p:m3").message());
    assertEquals("p: a entrada \"valor\": não existe bloco com a chave "
        + "\"nada\".", issue(issues, "data-input-expression:p:m3").message());
    assertEquals("p: a entrada \"Ruim\" precisa de uma chave; use letras "
        + "minúsculas, números e \"_\", começando por letra.",
        issue(issues, "data-input-key:p:m4").message());
    assertEquals("dataInputs", issues.get(0).field());
    assertEquals(5, issues.size());
  }

  @Test
  void checksTheOutputsOfASubprocessAgainstItsInnerCanvas() {
    Node inner = node("h", NodeKind.HUMAN_TASK).with(NodeField.KEY, "revisao")
        .with(NodeField.FIELDS, List.of(StepField.of("f", "Valor", "number")
            .withKey("valor")));
    Node sub = node("p", NodeKind.SUBPROCESS)
        .with(NodeField.PROCESS, flow(inner))
        .with(NodeField.DATA_INPUTS, List.of(new DataMapping("i", "base",
            "1.0")))
        .with(NodeField.DATA_OUTPUTS, List.of(
            new DataMapping("o1", "total", "etapas.revisao.valor"),
            new DataMapping("o2", "base", "entrada.base"),
            new DataMapping("o3", "outra", "entrada.outra"),
            new DataMapping("o4", "total", " ")));

    List<ValidationIssue> issues = rules.of(flow(sub), null);

    assertEquals(List.of("data-output-expression:p:o3",
        "data-output-repeated:p:o4", "data-output-blank:p:o4"), keys(issues));
    assertEquals("p: a saída \"outra\": o subprocesso não declara a entrada "
        + "\"outra\".", issues.get(0).message());
  }

  @Test
  void readsTheInputsOfTheOwnerInsideASubprocess() {
    Node owner = node("p", NodeKind.SUBPROCESS).with(NodeField.DATA_INPUTS,
        List.of(new DataMapping("i", "base", "1.0"),
            new DataMapping("j", "Ruim", "1.0")));
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "A", "text").withInitial("entrada.base"),
            StepField.of("f2", "B", "text").withInitial("entrada"),
            StepField.of("f3", "C", "text").withInitial("entrada.Ruim")));

    List<ValidationIssue> issues = rules.of(flow(human), owner);

    assertEquals(List.of("field-initial:h:f2", "field-initial:h:f3"),
        keys(issues));
    assertEquals("h: o valor inicial do campo B: leia uma entrada como "
        + "entrada.<dado>.", issues.get(0).message());
    assertEquals(Set.of("base"), DataRules.declaredInputs(owner));
  }

  @Test
  void warnsThatAnInputOfTheProcessOnlyComesFromACall() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "A", "text").withInitial("entrada.x")));

    ValidationIssue issue = issue(rules.of(flow(human), null),
        "field-initial:h:f1");

    assertFalse(issue.isError());
    assertEquals("h: o valor inicial do campo A: a entrada \"x\" só chega "
        + "quando outro processo chama este.", issue.message());
  }

  @Test
  void refusesIncompletePathsOutsideASubprocess() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "A", "text").withInitial("entrada"),
            StepField.of("f2", "B", "text").withInitial("etapas.h"),
            StepField.of("f3", "C", "text").withInitial("etapas.h.nada")));

    List<ValidationIssue> issues = rules.of(flow(human), null);

    assertEquals("h: o valor inicial do campo A: leia uma entrada como "
        + "entrada.<dado>.", issues.get(0).message());
    assertEquals("h: o valor inicial do campo B: leia um dado como "
        + "etapas.<bloco>.<dado>.", issues.get(1).message());
    assertEquals("h: o valor inicial do campo C: o bloco h não tem o dado "
        + "\"nada\".", issues.get(2).message());
  }

  @Test
  void reportsTheFirstErrorEvenAfterAWarning() {
    Node later = node("w", NodeKind.WAIT_EVENT).with(NodeField.KEY, "espera");
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f", "A", "text")
            .withInitial("etapas.espera.saida + foo")));

    List<ValidationIssue> issues = rules.of(flow(human, later), null);

    ValidationIssue issue = issue(issues, "field-initial:h:f");
    assertTrue(issue.isError());
    assertTrue(issue.message().endsWith("\"foo\" não é um dado conhecido; "
        + "use etapas.<bloco>.<dado>."));
  }

  @Test
  void checksTheRuleThatShowsAFieldOnlyWhereAPersonFillsTheForm() {
    List<StepField> fields = List.of(StepField.of("f", "Nome", "text")
        .withVisibleWhen("formulario.nada"));
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        fields);
    Node event = node("w", NodeKind.WAIT_EVENT).with(NodeField.FIELDS,
        fields);

    assertEquals(List.of("field-visibility:h:f"),
        keys(rules.of(flow(human, event), null)));
  }

  private static Node automatic(List<Branch> branches, String defaultBranch) {
    Node decision = node("d", NodeKind.DECISION)
        .with(NodeField.AUTOMATIC, true).with(NodeField.BRANCHES, branches);
    return defaultBranch == null
        ? decision
        : decision.with(NodeField.DEFAULT_BRANCH_ID, defaultBranch);
  }

  /** Início, os nós em sequência pela primeira saída de cada um, e o Fim. */
  private static Node order() {
    return node("pedido", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f1", "Itens", StepField.LIST)
            .withItemType("text").withKey("itens"),
            StepField.of("f2", "Nome", "text").withKey("nome")));
  }

  private static Node forEach(String source) {
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.MAX_CONCURRENCY,
        2.0);
    return source == null ? each : each.with(NodeField.SOURCE, source);
  }

  @Test
  void acceptsAForEachOverAListOfAnEarlierStep() {
    List<ValidationIssue> issues = rules.of(
        flow(order(), forEach(" etapas.pedido.itens ")), null);

    assertEquals(List.of(), issues);
  }

  @Test
  void asksAForEachForTheSourceOfItsItems() {
    ValidationIssue issue = issue(rules.of(flow(order(), forEach(" ")),
        null), "missing-for-each-source:fe");

    assertEquals("fe: não indica a lista de origem dos itens.",
        issue.message());
    assertEquals("source", issue.field());
    assertEquals(List.of("missing-for-each-source:fe"),
        keys(rules.of(flow(forEach(null)), null)));
  }

  @Test
  void refusesASourceThatIsNotAListOfAnEarlierStep() {
    for (String source : List.of("etapas.pedido.nome",
        "etapas.pedido.outro", "etapas.outro.itens", "entrada.itens",
        "etapas.pedido", "etapas.pedido.itens.x")) {
      ValidationIssue issue = issue(rules.of(flow(order(), forEach(source)),
          null), "for-each-source-not-list:fe");

      assertEquals("fe: a lista de origem precisa ser um campo de lista de"
          + " uma etapa anterior, como etapas.<bloco>.<campo>.",
          issue.message());
    }
    assertEquals(List.of("for-each-source-not-list:fe"), keys(rules.of(
        flow(forEach("etapas.pedido.itens"), order()), null)));
  }

  private static Graph failing(List<Node> nodes, List<Edge> edges) {
    return graph(nodes, edges).withDeclarations(ErrorGraphs.declarations());
  }

  @Test
  void refusesACapturedKeyAlreadyUsedByABlock() {
    Node task = node("a", NodeKind.TASK).with(NodeField.KEY, "falha");
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");

    List<ValidationIssue> issues = rules.of(failing(
        List.of(node("s", NodeKind.START), task, end("e"), boundary),
        List.of(link("s", "a"), link("a", "e"))), null);

    assertEquals(List.of("data-key-repeated:a", "data-key-repeated:b:def-b"),
        keys(issues));
  }

  @Test
  void checksTheExpressionsOfTheThrownData() {
    Node errorEnd = throwing("x", "estoque").with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x",
            List.of(new DataMapping("m1", "motivo", " "),
                new DataMapping("m2", "valor", "valor +")))));

    List<ValidationIssue> issues = rules.of(failing(
        List.of(node("s", NodeKind.START), errorEnd),
        List.of(link("s", "x"))), null);

    assertEquals(List.of("payload-blank:x:m1", "payload-expression:x:m2"),
        keys(issues));
    assertEquals("eventInputs", issues.get(0).field());
  }

  @Test
  void letsTheNextStepsReadTheCapturedData() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    Node recovery = node("r", NodeKind.HUMAN_TASK).with(NodeField.FIELDS,
        List.of(StepField.of("m", "Motivo", "text")
            .withInitial("etapas.falha.motivo")));

    List<ValidationIssue> issues = rules.of(failing(
        List.of(node("s", NodeKind.START), node("a", NodeKind.TASK), end("e"),
            boundary, recovery),
        List.of(link("s", "a"), link("a", "e"), link("b", "r"),
            link("r", "e"))),
        null);

    assertEquals(List.of(), issues);
  }

  private static Graph flow(Node... middle) {
    List<Node> nodes = new ArrayList<>();
    nodes.add(node("s", NodeKind.START));
    List<Edge> edges = new ArrayList<>();
    String previous = "s";
    String previousPort = Ports.SINGLE_OUTPUT;
    for (Node node : middle) {
      nodes.add(node);
      edges.add(link(previous, previousPort, node.id()));
      previous = node.id();
      List<String> ports = Ports.outputIdsOf(node);
      previousPort = ports.isEmpty() ? Ports.SINGLE_OUTPUT : ports.get(0);
    }
    nodes.add(end("e"));
    edges.add(link(previous, previousPort, "e"));
    return graph(nodes, edges);
  }
}
