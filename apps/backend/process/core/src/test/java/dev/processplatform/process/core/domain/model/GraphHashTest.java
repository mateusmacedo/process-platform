package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Documentation;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.SubscriptionGraphs;

class GraphHashTest {

  @Test
  void writesTheCanonicalFormWithSortedMembersAndEffectivePorts() {
    Graph graph = graph(List.of(Node.of("s", NodeKind.START, "Início")
        .inLane("l1")), List.of(new Edge("e1", "s", null, "t", null, null)))
        .withLanes(List.of(new Lane("l1", "Compras")));

    String text = CanonicalGraph.text(graph);

    assertEquals("{\"edges\":[{\"id\":\"e1\",\"source\":\"s\","
        + "\"sourcePort\":\"out\",\"target\":\"t\",\"targetPort\":\"in\"}],"
        + "\"format\":1,\"lanes\":[{\"id\":\"l1\",\"name\":\"Compras\"}],"
        + "\"nodes\":[{\"data\":{},\"id\":\"s\",\"kind\":\"start\","
        + "\"label\":\"Início\",\"laneId\":\"l1\"}]}", text);
  }

  @Test
  void writesTheAssigneeWithTheIdOnlyWhenItHasOne() {
    Node byRole = node("a", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("role", "r-1"));
    Node byCard = node("b", NodeKind.APPROVAL).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));

    String text = CanonicalGraph.text(graph(List.of(byRole, byCard),
        List.of()));

    assertContains(text, "\"assignee\":{\"id\":\"r-1\",\"kind\":\"role\"}");
    assertContains(text, "\"assignee\":{\"kind\":\"card-assignee\"}");
  }

  @Test
  void writesTheCandidatesInOrderAndOnlyWhenTheStepHasThem() {
    Node human = node("a", NodeKind.HUMAN_TASK);
    Node shared = human.with(NodeField.CANDIDATES,
        List.of(new Candidate("unit", "u-1"),
            new Candidate("card-assignee", null),
            new Candidate("person", null, "a.b", "c.d")));

    assertContains(CanonicalGraph.text(graph(List.of(shared), List.of())),
        "\"candidates\":[{\"id\":\"u-1\",\"kind\":\"unit\"},"
            + "{\"kind\":\"card-assignee\"},{\"expression\":\"a.b\","
            + "\"kind\":\"person\",\"sameUnitAs\":\"c.d\"}]");
    assertFalse(CanonicalGraph.text(graph(List.of(human), List.of()))
        .contains("candidates"));
  }

  @Test
  void writesTheRepetitionOnlyWithWhatWasDrawn() {
    Node human = node("a", NodeKind.HUMAN_TASK);
    Node perCandidate = human.with(NodeField.REPETITION,
        new Repetition("sequential", null,
            new Repetition.Source("candidates", null), null));
    Node perItem = human.with(NodeField.REPETITION,
        new Repetition("parallel", 5.0,
            new Repetition.Source("list", "etapas.a.b"),
            "repeticao.concluidas >= 2.0"));

    assertContains(
        CanonicalGraph.text(graph(List.of(perCandidate), List.of())),
        "\"repetition\":{\"mode\":\"sequential\","
            + "\"source\":{\"kind\":\"candidates\"}}");
    assertContains(CanonicalGraph.text(graph(List.of(perItem), List.of())),
        "\"repetition\":{\"completionCondition\":"
            + "\"repeticao.concluidas >= 2.0\",\"maxConcurrency\":5,"
            + "\"mode\":\"parallel\",\"source\":{\"expression\":"
            + "\"etapas.a.b\",\"kind\":\"list\"}}");
    assertFalse(CanonicalGraph.text(graph(List.of(human), List.of()))
        .contains("repetition"));
  }

  @Test
  void writesEveryKindOfFieldValue() {
    Graph inner = graph(List.of(node("i", NodeKind.TASK)), List.of());
    Node node = node("n", NodeKind.SUBPROCESS).attachedTo("p")
        .with(NodeField.DUE_IN, new Duration(1.5, "hours"))
        .with(NodeField.TIMEOUT, new Duration(2, "days"))
        .with(NodeField.SCHEDULE,
            new Schedule("monthly", "09:00", "2026-12-08", 1.0, null, true))
        .with(NodeField.DEADLINE, new Duration(3, "weeks"))
        .with(NodeField.CALLED, new CalledProcess("p2", "Pagar", 4))
        .with(NodeField.PROCESS, inner)
        .with(NodeField.AUTOMATIC, false)
        .with(NodeField.BRANCHES, List.of(new Branch("b", "Sim", "x", "d")))
        .with(NodeField.FIELDS, List.of(new StepField("f", "F", "choice",
            true, List.of("a"), "k", "1.0")))
        .with(NodeField.DATA_INPUTS, List.of(new DataMapping("m", "k", "e")));

    String text = CanonicalGraph.text(graph(List.of(node), List.of()));

    assertContains(text, "\"dueIn\":{\"amount\":1.5,\"unit\":\"hours\"}");
    assertContains(text, "\"timeout\":{\"amount\":2,\"unit\":\"days\"}");
    assertContains(text, "\"schedule\":{\"date\":\"2026-12-08\","
        + "\"monthDay\":\"last\",\"recurrence\":\"monthly\","
        + "\"time\":\"09:00\",\"weekday\":1}");
    assertContains(text, "\"called\":{\"definitionId\":\"p2\","
        + "\"name\":\"Pagar\",\"version\":4}");
    assertContains(text, "\"process\":{\"edges\":[],\"nodes\":[");
    assertContains(text, "\"automatic\":false");
    assertContains(text, "\"branches\":[{\"condition\":\"x\","
        + "\"description\":\"d\",\"id\":\"b\",\"label\":\"Sim\"}]");
    assertContains(text, "\"fields\":[{\"id\":\"f\",\"initial\":\"1.0\","
        + "\"key\":\"k\",\"label\":\"F\",\"options\":[\"a\"],"
        + "\"required\":true,\"type\":\"choice\"}]");
    assertContains(text, "\"dataInputs\":[{\"expression\":\"e\","
        + "\"id\":\"m\",\"key\":\"k\"}]");
    assertContains(text, "\"parentId\":\"p\"");
  }

  @Test
  void writesAMonthDayAsANumberAndOmitsAbsentOptions() {
    Node node = node("n", NodeKind.START).with(NodeField.SCHEDULE,
        new Schedule("monthly", "09:00", null, null, 5.0, false))
        .with(NodeField.FIELDS, List.of(StepField.of("f", "F", "text")));

    String text = CanonicalGraph.text(graph(List.of(node), List.of()));

    assertContains(text, "\"monthDay\":5,");
    assertContains(text, "{\"id\":\"f\",\"label\":\"F\",\"required\":false");
  }

  @Test
  void writesTheMaximumOfALoopAsAWholeNumber() {
    Node node = node("l", NodeKind.LOOP).with(NodeField.MAX_PASSES, 3.0);

    String text = CanonicalGraph.text(graph(List.of(node), List.of()));

    assertContains(text, "\"maxPasses\":3");
  }

  @Test
  void writesTheItemTypeOnlyOnTheFieldThatHasOne() {
    Node node = node("n", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(StepField.of("f", "F", StepField.LIST).withItemType("date")));

    String text = CanonicalGraph.text(graph(List.of(node), List.of()));

    assertContains(text, "{\"id\":\"f\",\"itemType\":\"date\","
        + "\"label\":\"F\",\"required\":false,\"type\":\"list\"}");
  }

  /**
   * O texto e o resumo foram escritos à mão a partir da forma anterior à
   * regra de exibição: as versões já publicadas continuam com o mesmo resumo.
   */
  @Test
  void aFieldWithoutARuleKeepsTheTextAndTheHashOfBeforeTheRuleExisted() {
    StepField field = new StepField("f", "F", "text", true, null, "tipo",
        null);

    for (StepField same : List.of(field, field.withVisibleWhen(" "))) {
      Graph graph = graph(List.of(node("n", NodeKind.TASK)
          .with(NodeField.FIELDS, List.of(same))), List.of());

      assertEquals("{\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":[{"
          + "\"data\":{\"fields\":[{\"id\":\"f\",\"key\":\"tipo\","
          + "\"label\":\"F\",\"required\":true,\"type\":\"text\"}]},"
          + "\"id\":\"n\",\"kind\":\"task\",\"label\":\"n\"}]}",
          CanonicalGraph.text(graph));
      assertEquals(
          "784b2f68399d2475bebc558f2162dbaf8b83b620e1f85bc39c05b09e39e0d2b9",
          GraphHash.of(graph).value());
    }
  }

  @Test
  void theRuleThatShowsAFieldEntersTheTextAndTheHash() {
    StepField field = StepField.of("f", "F", "text");
    Graph without = graph(List.of(node("n", NodeKind.TASK)
        .with(NodeField.FIELDS, List.of(field))), List.of());
    Graph with = graph(List.of(node("n", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(field.withVisibleWhen("has(formulario.tipo)")))), List.of());

    assertContains(CanonicalGraph.text(with), "\"type\":\"text\","
        + "\"visibleWhen\":\"has(formulario.tipo)\"}");
    assertNotEquals(GraphHash.of(without), GraphHash.of(with));
  }

  @Test
  void escapesQuotesBackslashesAndControlCharacters() {
    Node node = Node.of("n", NodeKind.TASK,
        "a\"b\\c\nd\re\tf\bg\fh\u0001ç");

    String text = CanonicalGraph.text(graph(List.of(node), List.of()));

    assertContains(text,
        "\"label\":\"a\\\"b\\\\c\\nd\\re\\tf\\bg\\fh\\u0001ç\"");
  }

  @Test
  void writesHugeOrFractionalNumbersAsJava() {
    Node node = node("n", NodeKind.TASK).with(NodeField.DUE_IN,
        new Duration(1e20, "hours"));

    assertContains(CanonicalGraph.text(graph(List.of(node), List.of())),
        "\"amount\":1.0E20");
  }

  @Test
  void hashesTheSameProcessToTheSameValue() {
    Graph first = around(node("t", NodeKind.TASK));
    Graph second = around(node("t", NodeKind.TASK));

    GraphHash hash = GraphHash.of(first);

    assertEquals(hash, GraphHash.of(second));
    assertEquals(64, hash.value().length());
  }

  @Test
  void hashesADifferentProcessToAnotherValue() {
    Graph first = around(node("t", NodeKind.TASK));
    Graph second = around(Node.of("t", NodeKind.TASK, "Outro título"));

    assertNotEquals(GraphHash.of(first), GraphHash.of(second));
  }

  @Test
  void hashesTheCanonicalTextWithSha256() {
    assertEquals("{\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":[]}",
        CanonicalGraph.text(Graph.empty()));
    assertEquals(
        "c174f6b6fd83a5589088b20569249573a38b4ce813acaecbb7900d8308a89a5c",
        GraphHash.of(Graph.empty()).value());
  }

  @Test
  void keepsTheHashOfAProcessPublishedWithoutDeclarations() {
    Graph graph = graph(List.of(Node.of("s", NodeKind.START, "Início")
        .inLane("l1")), List.of(new Edge("e1", "s", null, "t", null, null)))
        .withLanes(List.of(new Lane("l1", "Compras")))
        .withDeclarations(Declarations.empty());

    assertEquals(
        "0f895f37e625af5e298d1dbdf199a7e3265d5e0431ae1865057617dc31961a76",
        GraphHash.of(graph).value());
  }

  @Test
  void writesTheDeclarationsOnlyWhenTheProcessDeclaresSomething() {
    Declarations declarations = new Declarations(
        List.of(new ItemDeclaration("item", ItemDeclaration.Kind.INFORMATION,
            false, new ItemDeclaration.Structure(List.of(ActivityField.choice(
                "nivel", "Nível", true, List.of("alto")))),
            List.of(), Map.of())),
        List.of(new ErrorDeclaration("err", "Crédito negado",
            "credito_negado", "item",
            List.of(new Documentation("Motivo", null)),
            Map.of("origem", List.of("erp", 2.0, true)))),
        List.of(EventDefinition.ErrorDefinition.of("ed", "err")));

    String text = CanonicalGraph.text(Graph.empty()
        .withDeclarations(declarations));

    assertContains(text, "\"declarations\":{\"errors\":[{\"documentation\":"
        + "[{\"text\":\"Motivo\",\"textFormat\":\"text/plain\"}],"
        + "\"errorCode\":\"credito_negado\",\"extensionElements\":"
        + "{\"origem\":[\"erp\",2,true]},\"id\":\"err\","
        + "\"name\":\"Crédito negado\",\"structureRef\":\"item\"}],");
    assertContains(text, "\"eventDefinitions\":[{\"errorRef\":\"err\","
        + "\"id\":\"ed\",\"type\":\"error\"}]");
    assertContains(text, "\"itemDefinitions\":[{\"collection\":false,"
        + "\"id\":\"item\",\"kind\":\"information\",\"properties\":"
        + "[{\"name\":\"nivel\",\"options\":[\"alto\"],\"required\":true,"
        + "\"title\":\"Nível\",\"type\":\"choice\"}]}]}");
    assertNotEquals(GraphHash.of(Graph.empty()),
        GraphHash.of(Graph.empty().withDeclarations(declarations)));
  }

  /**
   * O resumo foi calculado à mão, da forma canônica de antes da colaboração:
   * as versões já publicadas com definições continuam com o mesmo.
   */
  @Test
  void keepsTheHashOfAProcessPublishedWithoutACollaboration() {
    Declarations signal = new Declarations(List.of(), List.of(), List.of(),
        List.of(), List.of(SignalGraphs.signal("parada", "parada.geral",
            null)));

    for (Declarations same : List.of(signal, signal.withCollaboration(
        Collaboration.of("col", List.of(), List.of())))) {
      assertEquals(
          "da068a13c64ba21ce22727147a28de19f0ec04fa599d8566683920daa285d105",
          GraphHash.of(Graph.empty().withDeclarations(same)).value());
    }
  }

  /**
   * O texto e o resumo foram escritos à mão, da forma de antes do relógio da
   * borda: as versões já publicadas com borda continuam com o mesmo.
   */
  @Test
  void keepsTheTextAndTheHashOfTheBoundariesPublishedBeforeTheClock() {
    Node reminder = RunGraphs.timeout("prazo", "t", new Duration(2, "days"))
        .with(NodeField.INTERRUPTING, false);
    Node failure = BoundaryGraphs.defining(RunGraphs.exception("falha", "t"),
        EventDefinition.ErrorDefinition.of("d1", "err"),
        EventDefinition.SignalDefinition.of("d2", null));
    Graph graph = graph(
        List.of(node("t", NodeKind.HUMAN_TASK), reminder, failure),
        List.of());

    assertEquals("{\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":["
        + "{\"data\":{},\"id\":\"t\",\"kind\":\"human-task\","
        + "\"label\":\"t\"},{\"data\":{\"exceptionTrigger\":\"timeout\","
        + "\"interrupting\":false,\"timeout\":{\"amount\":2,"
        + "\"unit\":\"days\"}},\"id\":\"prazo\",\"kind\":\"exception\","
        + "\"label\":\"prazo\",\"parentId\":\"t\"},{\"data\":"
        + "{\"eventDefinitions\":[{\"errorRef\":\"err\",\"id\":\"d1\","
        + "\"type\":\"error\"},{\"id\":\"d2\",\"type\":\"signal\"}]},"
        + "\"id\":\"falha\",\"kind\":\"exception\",\"label\":\"falha\","
        + "\"parentId\":\"t\"}]}", CanonicalGraph.text(graph));
    assertEquals(
        "a4d43092a3e7bbea9bbe506c7e0dc63c6d62ffc960bc16d8ead5edb446b313b2",
        GraphHash.of(graph).value());
  }

  @Test
  void writesEachTimeOfAClockOnlyWhenItHasOne() {
    Node boundary = BoundaryGraphs.defining(RunGraphs.exception("b", "t"),
        EventDefinition.TimerDefinition.after("d1", "PT1H"),
        EventDefinition.TimerDefinition.at("d2", "2026-12-25T10:00Z"),
        new EventDefinition.TimerDefinition("d3", null, null, "R3/PT10M",
            List.of(), Map.of()));

    assertContains(
        CanonicalGraph.text(graph(List.of(boundary), List.of())),
        "\"eventDefinitions\":[{\"id\":\"d1\",\"timeDuration\":\"PT1H\","
            + "\"type\":\"timer\"},{\"id\":\"d2\","
            + "\"timeDate\":\"2026-12-25T10:00Z\",\"type\":\"timer\"},"
            + "{\"id\":\"d3\",\"timeCycle\":\"R3/PT10M\","
            + "\"type\":\"timer\"}]");
  }

  @Test
  void writesTheZoneOfTheTimeOnlyWhenItHasOne() {
    Node start = BoundaryGraphs.defining(node("s", NodeKind.START),
        EventDefinition.TimerDefinition.every("d", "R/P1D")
            .in("America/Sao_Paulo"));

    assertContains(CanonicalGraph.text(graph(List.of(start), List.of())),
        "\"eventDefinitions\":[{\"id\":\"d\",\"timeCycle\":\"R/P1D\","
            + "\"timeZone\":\"America/Sao_Paulo\",\"type\":\"timer\"}]");
  }

  /**
   * O texto e o resumo foram escritos à mão, da forma de antes do tempo na
   * definição de evento do fluxo e do término: as versões já publicadas com a
   * espera escrita no bloco continuam com o mesmo.
   */
  @Test
  void keepsTheTextAndTheHashOfTheWaitsWrittenInTheBlock() {
    Node timer = node("w", NodeKind.TIMER)
        .with(NodeField.TIMER_MODE, "duration")
        .with(NodeField.DURATION, RunGraphs.hours(2));
    Node event = node("ev", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_NAME, "pedido.aprovado")
        .with(NodeField.DEADLINE, RunGraphs.hours(4));
    Node end = node("e", NodeKind.END).with(NodeField.OUTCOME, "cancelled");
    Graph graph = graph(List.of(timer, event, end), List.of());

    assertEquals("{\"edges\":[],\"format\":1,\"lanes\":[],\"nodes\":["
        + "{\"data\":{\"duration\":{\"amount\":2,\"unit\":\"hours\"},"
        + "\"timerMode\":\"duration\"},\"id\":\"w\",\"kind\":\"timer\","
        + "\"label\":\"w\"},{\"data\":{\"deadline\":{\"amount\":4,"
        + "\"unit\":\"hours\"},\"eventName\":\"pedido.aprovado\"},"
        + "\"id\":\"ev\",\"kind\":\"wait-event\",\"label\":\"ev\"},"
        + "{\"data\":{\"outcome\":\"cancelled\"},\"id\":\"e\","
        + "\"kind\":\"end\",\"label\":\"e\"}]}", CanonicalGraph.text(graph));
    assertEquals(
        "cd3ea4f8ef367dfb7328be4b657a17ca9f81a8e4d3c80bfe25cacf121e9b8c0c",
        GraphHash.of(graph).value());
  }

  @Test
  void writesTheTerminationWithItsIdAndTypeOnly() {
    Graph terminating = graph(List.of(FlowEventGraphs.terminating("x")),
        List.of());

    assertContains(CanonicalGraph.text(terminating),
        "\"eventDefinitions\":[{\"id\":\"def-x\",\"type\":\"terminate\"}]");
  }

  @Test
  void aProcessWithoutSubscriptionsKeepsTheHashItHad() {
    Graph keys = Graph.empty()
        .withDeclarations(CorrelationGraphs.orderOnly());
    Graph subscribed = Graph.empty()
        .withDeclarations(SubscriptionGraphs.declarations());

    assertFalse(CanonicalGraph.text(keys)
        .contains("correlationSubscriptions"));
    assertEquals(
        CanonicalGraph.text(subscribed).replace(
            "\"correlationSubscriptions\":[{\"bindings\":[{"
                + "\"correlationPropertyRef\":\"prop-numero\","
                + "\"dataPath\":\"etapas.t.numero\"}],"
                + "\"correlationKeyRef\":\"key-pedido\",\"id\":\"sub\"}],",
            ""),
        CanonicalGraph.text(keys));
    assertNotEquals(GraphHash.of(keys), GraphHash.of(subscribed));
  }

  @Test
  void writesTheInterfacesAndTheChosenOperationsOnlyWhenThereAreAny() {
    Node calling = OperationGraphs.calling("a", NodeKind.AUTOMATED_TASK, "o");
    Node waiting = node("w", NodeKind.WAIT_EVENT).with(
        NodeField.EVENT_DEFINITIONS,
        List.of(OperationGraphs.defining("d", "pago", "o")));
    Graph with = graph(List.of(calling, waiting), List.of())
        .withDeclarations(OperationGraphs.offering(List.of("i"),
            OperationGraphs.declared("i", "Pedidos",
                OperationGraphs.operation("o", "Consultar", "pedido", "pago",
                    "sem-pedido"),
                OperationGraphs.operation("n", "Avisar", "pedido", null))));

    String text = CanonicalGraph.text(with);
    String without = CanonicalGraph.text(
        graph(List.of(node("a", NodeKind.AUTOMATED_TASK)), List.of())
            .withDeclarations(CorrelationGraphs.orderOnly()));

    assertContains(text, "\"interfaces\":[{\"id\":\"i\",\"name\":\"Pedidos\","
        + "\"operations\":[{\"errorRefs\":[\"sem-pedido\"],\"id\":\"o\","
        + "\"inMessageRef\":\"pedido\",\"name\":\"Consultar\","
        + "\"outMessageRef\":\"pago\"},{\"errorRefs\":[],\"id\":\"n\","
        + "\"inMessageRef\":\"pedido\",\"name\":\"Avisar\"}]}]");
    assertContains(text, "\"supportedInterfaceRefs\":[\"i\"]");
    assertContains(text, "\"operationRef\":\"o\"");
    assertContains(text, "{\"id\":\"d\",\"messageRef\":\"pago\","
        + "\"operationRef\":\"o\",\"type\":\"message\"}");
    assertFalse(without.contains("nterface"), without);
    assertFalse(without.contains("operationRef"), without);
  }

  @Test
  void writesTheEventDataOfTheNodes() {
    Node end = node("e", NodeKind.END)
        .with(NodeField.EVENT_DEFINITIONS,
            List.of(EventDefinition.ErrorDefinition.of("ed", "err")))
        .with(NodeField.EVENT_DEFINITION_REFS, List.of("shared"))
        .with(NodeField.EVENT_INPUTS, List.of(new EventInput("ed",
            List.of(new DataMapping("m", "valor", "1.0")))));
    Node boundary = node("x", NodeKind.EXCEPTION).with(NodeField.EVENT_OUTPUTS,
        List.of(new EventOutput("ed", "erro")));

    String text = CanonicalGraph.text(graph(List.of(end, boundary),
        List.of()));

    assertContains(text, "\"eventDefinitions\":[{\"errorRef\":\"err\","
        + "\"id\":\"ed\",\"type\":\"error\"}]");
    assertContains(text, "\"eventDefinitionRefs\":[\"shared\"]");
    assertContains(text, "\"eventInputs\":[{\"definitionId\":\"ed\","
        + "\"mappings\":[{\"expression\":\"1.0\",\"id\":\"m\","
        + "\"key\":\"valor\"}]}]");
    assertContains(text, "\"eventOutputs\":[{\"definitionId\":\"ed\","
        + "\"key\":\"erro\"}]");
  }

  @Test
  void refusesAHashOutOfTheFormat() {
    assertThrows(IllegalArgumentException.class,
        () -> new GraphHash("ABC"));
  }

  private static void assertContains(String text, String part) {
    if (!text.contains(part)) {
      throw new AssertionError("sem [" + part + "] em " + text);
    }
  }
}
