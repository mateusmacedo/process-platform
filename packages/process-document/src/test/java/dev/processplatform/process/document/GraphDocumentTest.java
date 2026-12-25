package dev.processplatform.process.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Schedule;
import dev.processplatform.process.graph.domain.model.StepField;

class GraphDocumentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static final String WITH_RULE = """
      {"version":2,"lanes":[],
       "graph":{"nodes":[
        {"id":"h","type":"human-task","position":{"x":0,"y":0},
         "data":{"label":"Revisar","fields":[{"id":"f1","label":"CNPJ",
          "type":"text","required":true,
          "visibleWhen":"formulario.tipo == \\"PJ\\""}]}}],
        "edges":[]}}
      """;

  private static final String DOCUMENT = """
      {"version":2,"extra":"fica",
       "lanes":[{"id":"l1","name":"Compras","width":320}],
       "graph":{"nodes":[
        {"id":"s","type":"start","position":{"x":40,"y":0},
         "data":{"label":"Início","trigger":"schedule",
          "schedule":{"recurrence":"monthly","time":"09:00","monthDay":"last"}}},
        {"id":"h","type":"human-task","position":{"x":10,"y":90},
         "data":{"label":"Revisar","laneId":"l1","role":"Compras",
          "dueIn":{"amount":2,"unit":"days"},"color":"azul",
          "fields":[{"id":"f1","label":"Valor","type":"choice",
           "required":true,"options":["a","b"],"key":"valor","hint":"x"},
           {"id":"f2","label":"Itens","type":"list","required":false,
           "itemType":"number","initial":"[1, 2]"}]}},
        {"id":"x","type":"exception","parentId":"h","position":{"x":1,"y":2},
         "data":{"label":"","exceptionTrigger":"timeout",
          "timeout":{"amount":1.5,"unit":"hours"},"interrupting":false}},
        {"id":"d","type":"decision","position":{"x":0,"y":200},
         "data":{"label":"Valor alto?","automatic":true,
          "defaultBranchId":"no",
          "branches":[{"id":"yes","label":"Sim","condition":"true","c":1},
           {"id":"no","label":"Não"}]}},
        {"id":"p","type":"subprocess","position":{"x":0,"y":300},
         "data":{"label":"Pagar","called":{"definitionId":"process-2",
          "name":"Pagamento","version":3},
          "dataInputs":[{"id":"m1","key":"valor","expression":"1.0"}],
          "process":{"nodes":[{"id":"is","type":"start",
           "position":{"x":5,"y":5},"data":{"label":""}}],"edges":[]}}},
        {"id":"q","type":"mystery","position":{"x":0,"y":400},
         "data":{"label":"Sem tipo"}},
        {"id":"l","type":"loop","position":{"x":0,"y":500},
         "data":{"label":"Refazer","maxPasses":3}}],
       "edges":[{"id":"e1","source":"s","target":"h","sourceHandle":null,
         "targetHandle":null,"animated":true},
        {"id":"e2","source":"d","target":"p","sourceHandle":"yes",
         "targetHandle":"in","data":{"label":"alto"}}]}}
      """;

  private static final String NAMED_FLOWS = """
      {"version":2,"lanes":[],
       "graph":{"nodes":[
        {"id":"s","type":"start","position":{"x":0,"y":0},
         "data":{"label":"Início"}},
        {"id":"d","type":"decision","position":{"x":0,"y":120},
         "data":{"label":"Valor alto?","automatic":true,
          "defaultBranchId":"no",
          "branches":[{"id":"yes","label":"Sim","condition":"true"},
           {"id":"no","label":"Não"}]}},
        {"id":"q","type":"task","position":{"x":0,"y":280},
         "data":{"label":"Cotar"}},
        {"id":"p","type":"task","position":{"x":400,"y":280},
         "data":{"label":"Pagar"}}],
       "edges":[{"id":"simple","source":"s","target":"d",
         "sourceHandle":"out","targetHandle":"in",
         "data":{"label":"Pedido recebido"}},
        {"id":"conditional","source":"d","target":"q",
         "sourceHandle":"yes","targetHandle":"in",
         "data":{"label":"Acima do limite"}},
        {"id":"default","source":"d","target":"p",
         "sourceHandle":"no","targetHandle":"in",
         "data":{"label":"Dentro do limite"}}]}}
      """;

  @Test
  void readsTheModelFromThePanelDocument() throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    assertEquals(List.of(new Lane("l1", "Compras")), graph.lanes());
    Node start = graph.node("s").orElseThrow();
    assertEquals(new Schedule("monthly", "09:00", null, null, null, true),
        start.data().schedule());
    Node task = graph.node("h").orElseThrow();
    assertEquals(NodeKind.HUMAN_TASK, task.kind());
    assertEquals("l1", task.laneId());
    assertEquals(new Duration(2, "days"),
        task.data().duration(NodeField.DUE_IN));
    assertEquals(List.of(new StepField("f1", "Valor", "choice", true,
        List.of("a", "b"), "valor", null),
        new StepField("f2", "Itens", StepField.LIST, false, null, null,
            "[1, 2]", "number")),
        task.data().fields());
    assertEquals("h", graph.node("x").orElseThrow().parentId());
    assertEquals(false, graph.node("x").orElseThrow().data()
        .flag(NodeField.INTERRUPTING));
  }

  @Test
  void readsBranchesSubprocessesAndEdges() throws Exception {
    Graph graph = GraphDocument.read(JSON.readTree(DOCUMENT)).graph();

    Node decision = graph.node("d").orElseThrow();
    assertEquals(List.of(new Branch("yes", "Sim", "true", null),
        Branch.named("no", "Não")), decision.data().branches());
    Node call = graph.node("p").orElseThrow();
    assertEquals(new CalledProcess("process-2", "Pagamento", 3),
        call.data().called());
    assertEquals(List.of(new DataMapping("m1", "valor", "1.0")),
        call.data().dataInputs());
    Node loop = graph.node("l").orElseThrow();
    assertEquals(NodeKind.LOOP, loop.kind());
    assertEquals(3.0, loop.data().number(NodeField.MAX_PASSES));
    assertEquals(NodeKind.START,
        call.data().process().nodes().get(0).kind());
    assertEquals(NodeKind.TASK, graph.node("q").orElseThrow().kind());
    assertEquals(new Edge("e1", "s", null, "h", null, null),
        graph.edges().get(0));
    assertEquals("alto", graph.edges().get(1).label());
  }

  @Test
  void keepsTheNameAndTheEndsOfEachFlowInTheRoundTrip() throws Exception {
    List<Edge> flows = List.of(
        new Edge("simple", "s", "out", "d", "in", "Pedido recebido"),
        new Edge("conditional", "d", "yes", "q", "in", "Acima do limite"),
        new Edge("default", "d", "no", "p", "in", "Dentro do limite"));
    JsonNode original = JSON.readTree(NAMED_FLOWS);
    GraphDocument document = GraphDocument.read(original);

    ObjectNode written = document.toJson(document.graph());

    assertEquals(flows, document.graph().edges());
    assertEquals(original, written);
    assertEquals(flows, GraphDocument.read(written).graph().edges());
  }

  @Test
  void writesTheSameGraphBackWithoutLosingTheDrawing() throws Exception {
    JsonNode original = JSON.readTree(DOCUMENT);
    GraphDocument document = GraphDocument.read(original);

    ObjectNode written = document.toJson(document.graph());

    assertEquals(original, written);
  }

  @Test
  void readsAndWritesTheRuleThatShowsAField() throws Exception {
    JsonNode original = JSON.readTree(WITH_RULE);
    GraphDocument document = GraphDocument.read(original);

    StepField field = fieldOf(document.graph());

    assertEquals("formulario.tipo == \"PJ\"", field.visibleWhen());
    assertEquals(original, document.toJson(document.graph()));
  }

  @Test
  void writesTheRuleOnlyOnTheFieldThatHasOne() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(WITH_RULE));
    Node node = document.graph().node("h").orElseThrow();
    StepField cleared = fieldOf(document.graph()).withVisibleWhen(" ");
    Graph changed = Graph.of(List.of(node.with(NodeField.FIELDS,
        List.of(cleared, cleared.withVisibleWhen("true")))), List.of());

    JsonNode fields = document.toJson(changed)
        .at("/graph/nodes/0/data/fields");

    assertFalse(fields.get(0).has("visibleWhen"));
    assertEquals("true", fields.get(1).get("visibleWhen").asText());
  }

  @Test
  void refusesARuleThatIsNotAText() throws Exception {
    ObjectNode wrong = (ObjectNode) JSON.readTree(WITH_RULE);
    ((ObjectNode) wrong.at("/graph/nodes/0/data/fields/0"))
        .put("visibleWhen", true);

    assertThrows(InvalidDocument.class, () -> GraphDocument.read(wrong));
  }

  private static StepField fieldOf(Graph graph) {
    return graph.node("h").orElseThrow().data().fields().get(0);
  }

  @Test
  void writesTheChangesOverTheOriginalDrawing() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Graph graph = document.graph();
    Node renamed = graph.node("h").orElseThrow().with(NodeField.ROLE,
        "Financeiro");
    Node added = Node.of("n", NodeKind.END, "Fim");
    Graph changed = new Graph(List.of(renamed, added),
        List.of(new Edge("e3", "h", null, "n", null, null)),
        List.of(new Lane("l1", "Financeiro"), new Lane("l2", "Novo")));

    JsonNode written = document.toJson(changed);

    JsonNode nodes = written.at("/graph/nodes");
    assertEquals(2, nodes.size());
    assertEquals("Financeiro", nodes.get(0).at("/data/role").textValue());
    assertEquals("azul", nodes.get(0).at("/data/color").textValue());
    assertEquals(10, nodes.get(0).at("/position/x").intValue());
    assertEquals("end", nodes.get(1).get("type").textValue());
    assertEquals(0, nodes.get(1).at("/position/x").intValue());
    assertEquals(320, written.at("/lanes/0/width").intValue());
    assertEquals(256, written.at("/lanes/1/width").intValue());
    assertTrue(written.at("/graph/edges/0/sourceHandle").isNull());
    assertEquals("fica", written.get("extra").textValue());
  }

  @Test
  void writesTheItemTypeOnlyWhileTheFieldHasOne() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Node task = document.graph().node("h").orElseThrow();
    StepField choice = task.data().fields().get(0);
    StepField list = task.data().fields().get(1);
    Node changed = task.with(NodeField.FIELDS,
        List.of(choice.withItemType("date"), new StepField(list.id(),
            list.label(), "text", false, null, null, null)));

    JsonNode written = document.toJson(new Graph(List.of(changed), List.of(),
        List.of()));

    JsonNode fields = written.at("/graph/nodes/0/data/fields");
    assertEquals("date", fields.get(0).get("itemType").textValue());
    assertFalse(fields.get(1).has("itemType"));
  }

  @Test
  void removesTheFieldsAndLabelsThatLeftTheModel() throws Exception {
    GraphDocument document = GraphDocument.read(JSON.readTree(DOCUMENT));
    Graph graph = document.graph();
    Node task = graph.node("h").orElseThrow();
    Node withoutRole = task
        .withData(task.data().without(NodeField.ROLE)).inLane(null);
    Edge unlabeled = new Edge("e2", "d", "yes", "p", "in", null);
    Graph changed = new Graph(List.of(withoutRole, graph.node("d")
        .orElseThrow(), graph.node("p").orElseThrow()), List.of(unlabeled),
        graph.lanes());

    JsonNode written = document.toJson(changed);

    JsonNode data = written.at("/graph/nodes/0/data");
    assertFalse(data.has("role"));
    assertFalse(data.has("laneId"));
    assertFalse(written.at("/graph/edges/0").has("data"));
  }

  @Test
  void writesAGraphWithoutAnOriginalDrawing() {
    Node timer = Node.of("t", NodeKind.TIMER, "Esperar")
        .with(NodeField.DURATION, new Duration(1.5, "hours"))
        .with(NodeField.SCHEDULE,
            new Schedule("weekly", "08:00", null, 1.0, 3.0, false));

    ObjectNode written = GraphDocument
        .newDocument(new Graph(List.of(timer), List.of(), List.of()));

    assertEquals(2, written.get("version").intValue());
    JsonNode data = written.at("/graph/nodes/0/data");
    assertEquals(1.5, data.at("/duration/amount").doubleValue());
    assertEquals(1, data.at("/schedule/weekday").intValue());
    assertEquals(3, data.at("/schedule/monthDay").intValue());
  }

  static Stream<Arguments> documentsOutOfShape() {
    return Stream.of(
        Arguments.of("""
            {"version":1,"lanes":[],"graph":{"nodes":[],"edges":[]}}""",
            "version"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"h",
             "type":"human-task","data":{"label":"R","dueIn":"48 horas"}}],
             "edges":[]}}""", "graph.nodes[0].data.dueIn"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"h","data":{}}],
             "edges":[]}}""", "graph.nodes[0].data.label"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"h",
             "type":"human-task","data":{"label":"R","assignee":"r-1"}}],
             "edges":[]}}""", "graph.nodes[0].data.assignee"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"h",
             "type":"human-task","data":{"label":"R",
             "assignee":{"id":"r-1"}}}],"edges":[]}}""",
            "graph.nodes[0].data.assignee.kind"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"h",
             "type":"human-task","data":{"label":"R",
             "assignee":{"kind":"role","id":7}}}],"edges":[]}}""",
            "graph.nodes[0].data.assignee.id"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[{"id":"l",
             "type":"loop","data":{"label":"R","maxPasses":"três"}}],
             "edges":[]}}""", "graph.nodes[0].data.maxPasses"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[],
             "edges":[{"id":"e","target":"h"}]}}""",
            "graph.edges[0].source"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[],
             "edges":[{"id":"e","source":"s"}]}}""",
            "graph.edges[0].target"),
        Arguments.of("""
            {"version":2,"lanes":[],"graph":{"nodes":[],
             "edges":[{"id":"e","source":"s","target":["h","p"]}]}}""",
            "graph.edges[0].target"));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("documentsOutOfShape")
  void refusesADocumentOutOfShapeNamingWhereItIs(String document, String path)
      throws Exception {
    JsonNode json = JSON.readTree(document);

    InvalidDocument error = assertThrows(InvalidDocument.class,
        () -> GraphDocument.read(json));

    assertEquals("O documento do processo não tem o formato esperado em "
        + path + ".", error.getMessage());
  }

  @Test
  void readsAbsentAndNullOptionalValuesAsMissing() throws Exception {
    JsonNode json = JSON.readTree("""
        {"version":2,"lanes":[],"graph":{"nodes":[{"id":"t","type":"task",
         "data":{"label":"T","key":null,"fields":[{"id":"f","label":"F",
         "type":"text"}]}}],"edges":[]}}""");

    Node task = GraphDocument.read(json).graph().nodes().get(0);

    assertFalse(task.data().has(NodeField.KEY));
    StepField field = task.data().fields().get(0);
    assertFalse(field.required());
    assertNull(field.options());
  }
}
