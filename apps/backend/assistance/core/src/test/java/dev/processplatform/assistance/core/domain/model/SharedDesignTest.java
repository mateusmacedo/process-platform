package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.assistance.core.application.service.ListDataBefore;
import dev.processplatform.assistance.core.application.service.ReadForm;
import dev.processplatform.assistance.core.application.service.ReadStepDetail;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepField;

/** O que sai para o modelo em cada intenção, e o que nunca sai. */
class SharedDesignTest {

  private static final String SECRET = "nao-pode-sair";
  private static final SuggestionSelection HIGH_BRANCH = new SuggestionSelection(
      Purchase.DECISION, Purchase.HIGH, "");
  private static final SuggestionSelection REASON_FIELD = new SuggestionSelection(
      Purchase.REQUEST, "", Purchase.REASON);
  private static final String AMOUNT_RULE = "has(formulario.vaza_regra_do_valor)";
  private static final String URGENT_RULE = "has(formulario.vaza_regra_da_urgencia)";
  private static final String REASON_RULE = "has(formulario.vaza_regra_do_motivo)";
  private static final List<String> TRACES = List.of(AMOUNT_RULE, URGENT_RULE,
      REASON_RULE, "vaza-inicial-valor", "vaza-inicial-urgente",
      "vaza-inicial-motivo", "vaza-conexao", "vaza-caminho", "vaza-mensagem",
      "vaza-indisponivel", "vaza-responsavel", "vaza-aprovador",
      "vaza-escalado", "vaza-candidato", "vaza-cargo", "vaza-mesma-unidade",
      "vaza-expressao", "vaza-prazo", "vaza-descricao-do-bloco",
      "vaza-resultado-esperado", "vaza-compensacao", "vaza-raia-id",
      "vaza-raia-nome", "vaza-erro-id", "vaza-erro-nome", "vaza-erro-codigo");

  @Test
  void sharesTheKeysThatASubprocessReturnsWithoutTheirExpressions() {
    Node called = Node.of("analise", NodeKind.SUBPROCESS, "Análise")
        .with(NodeField.DATA_OUTPUTS, List
            .of(new DataMapping("o1", "total", "etapas.soma.segredo")));

    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), Graph.of(List.of(called), List.of()));

    assertEquals(List.of(new DataMapping("o1", "total", "")),
        shared.node("analise").orElseThrow().data().dataOutputs());
  }

  @Test
  void sharesTheWholeLevelToDescribeAProcess() {
    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), Purchase.graph());

    assertEquals(ids(Purchase.graph()), ids(shared));
    assertEquals(Purchase.graph().edges().size(), shared.edges().size());
    Node decision = shared.node(Purchase.DECISION).orElseThrow();
    assertEquals("etapas.pedido.valor > 1000",
        decision.data().branches().getFirst().condition());
    assertEquals("Compra que pede a diretoria",
        decision.data().branches().getFirst().description());
    assertEquals(Purchase.NORMAL,
        decision.data().text(NodeField.DEFAULT_BRANCH_ID));
    assertEquals(3, fieldsOf(shared, Purchase.REQUEST).size());
  }

  @Test
  void sharesOnlyWhatComesBeforeTheDecisionToEditABranch() {
    Graph shared = SharedDesign.of(SuggestionIntent.EDIT_BRANCH, HIGH_BRANCH,
        Purchase.graph());

    assertEquals(
        Set.of(Purchase.START, Purchase.REQUEST, Purchase.DECISION),
        ids(shared));
    assertEquals(
        Set.of(Purchase.START + "-out", Purchase.REQUEST + "-out"),
        shared.edges().stream().map(Edge::id).collect(Collectors.toSet()));
  }

  @Test
  void sharesOnlyTheFormToEditAField() {
    Graph shared = SharedDesign.of(SuggestionIntent.EDIT_FIELD, REASON_FIELD,
        Purchase.graph());

    assertEquals(Set.of(Purchase.REQUEST), ids(shared));
    assertTrue(shared.edges().isEmpty());
    assertEquals("formulario.urgente == true",
        fieldsOf(shared, Purchase.REQUEST).getLast().visibleWhen());
  }

  @Test
  void leavesTheRuleOfTheFieldsOutOfTheOtherIntents() {
    Graph shared = SharedDesign.of(SuggestionIntent.EDIT_BRANCH, HIGH_BRANCH,
        Purchase.graph());

    assertNull(fieldsOf(shared, Purchase.REQUEST).getLast().visibleWhen());
  }

  @ParameterizedTest
  @EnumSource(SuggestionIntent.class)
  void neverSharesWhatIsOutsideTheList(SuggestionIntent intent) {
    SuggestionSelection selection = switch (intent) {
      case DESCRIBE_PROCESS, CHANGE_PROCESS -> new SuggestionSelection(
          Purchase.REQUEST, "", "");
      case EDIT_BRANCH -> HIGH_BRANCH;
      case EDIT_FIELD -> REASON_FIELD;
      case EDIT_DEADLINE, FILL_FIELD -> new SuggestionSelection(
          Purchase.REQUEST, "", "");
    };

    Graph shared = SharedDesign.of(intent, selection, withPrivateData());
    Map<String, Object> input = ModelInput.of(intent, selection,
        new SuggestionMaterial("Ajuste", List.of(), shared));

    assertFalse(input.toString().contains(SECRET), input.toString());
    assertFalse(shared.toString().contains(SECRET), shared.toString());
    assertFalse(shared.nodes().stream()
        .anyMatch(node -> node.data().has(NodeField.DUE_IN)));
  }

  @Test
  void keepsTheAssigneeAndTheRuleWithoutSendingThemWhenNothingIsSelected() {
    Graph level = Graph.of(List.of(Node
        .of("n1", NodeKind.HUMAN_TASK, "Pedido")
        .with(NodeField.ASSIGNEE, new Assignee("person", SECRET))
        .with(NodeField.FIELDS,
            List.of(StepField.of("f1", "Valor", "number")
                .withVisibleWhen(SECRET)))),
        List.of());
    SuggestionSelection nothing = SuggestionSelection.nothing();

    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS, nothing,
        level);
    Map<String, Object> input = ModelInput.of(
        SuggestionIntent.DESCRIBE_PROCESS, nothing,
        new SuggestionMaterial("Ajuste", List.of(), shared));

    assertEquals(new Assignee("person", SECRET),
        shared.node("n1").orElseThrow().data().assignee());
    assertEquals(SECRET, fieldsOf(shared, "n1").getFirst().visibleWhen());
    assertFalse(input.toString().contains(SECRET), input.toString());
  }

  @Test
  void neverSendsWhatIsOutsideTheListWhenNothingIsSelected() {
    SuggestionSelection nothing = SuggestionSelection.nothing();
    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS, nothing,
        withPrivateData());

    Map<String, Object> input = ModelInput.of(
        SuggestionIntent.DESCRIBE_PROCESS, nothing,
        new SuggestionMaterial("Ajuste", List.of(), shared));

    assertFalse(input.toString().contains(SECRET), input.toString());
  }

  @Test
  void keepsTheCandidatesWithoutSendingThemWhenNothingIsSelected() {
    List<Candidate> candidates = List.of(new Candidate("person", SECRET));
    Graph level = Graph.of(List.of(Node
        .of("n1", NodeKind.HUMAN_TASK, "Pedido")
        .with(NodeField.CANDIDATES, candidates)), List.of());
    SuggestionSelection nothing = SuggestionSelection.nothing();

    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS, nothing,
        level);
    Map<String, Object> input = ModelInput.of(
        SuggestionIntent.DESCRIBE_PROCESS, nothing,
        new SuggestionMaterial("Ajuste", List.of(), shared));

    assertEquals(candidates,
        shared.node("n1").orElseThrow().data().candidates());
    assertFalse(input.toString().contains(SECRET), input.toString());
  }

  @ParameterizedTest
  @MethodSource("everyRequest")
  void sendsOnlyTheSketchInAnyRequest(SuggestionIntent intent,
      SuggestionSelection selection, String ownRule) {
    Graph process = traceableProcess();
    TRACES.forEach(trace -> assertTrue(process.toString().contains(trace),
        "o desenho do teste não tem " + trace));

    String sent = requestOf(intent, selection, process);

    assertTrue(sent.contains(Purchase.REQUEST), sent);
    for (String trace : TRACES) {
      assertFalse(sent.contains(trace), trace + " em " + sent);
    }
  }

  @ParameterizedTest
  @MethodSource("everyRequest")
  void readsNothingOfWhatIsOutsideTheList(SuggestionIntent intent,
      SuggestionSelection selection, String ownRule) {
    Suggestion suggestion = suggestionOf(intent, selection,
        traceableProcess());

    String read = readEverything(suggestion);

    assertTrue(read.contains("Pedido"), read);
    for (String trace : TRACES) {
      assertEquals(trace.equals(ownRule), read.contains(trace),
          trace + " em " + read);
    }
  }

  private static String readEverything(Suggestion suggestion) {
    AnswerLimits limits = limits();
    ReadStepDetail step = new ReadStepDetail(limits);
    ListDataBefore data = new ListDataBefore(limits);
    ReadForm form = new ReadForm(limits);
    StringBuilder read = new StringBuilder();
    for (Node node : suggestion.material().design().nodes()) {
      read.append(step.execute(suggestion, node.id()).value())
          .append(data.execute(suggestion, node.id()).value())
          .append(form.execute(suggestion, node.id(), "").value());
      for (StepField field : node.data().fields()) {
        read.append(
            form.execute(suggestion, node.id(), field.id()).value());
      }
    }
    return read.toString();
  }

  private static AnswerLimits limits() {
    java.time.Duration minute = java.time.Duration.ofMinutes(1);
    return new AnswerLimits(1, minute, java.time.Duration.ZERO, 8_000,
        new LoopLimits(70, 8, 60, 3, minute), 100_000, 100_000, minute);
  }

  private static Stream<Arguments> everyRequest() {
    SuggestionSelection nothing = SuggestionSelection.nothing();
    SuggestionSelection step = new SuggestionSelection(Purchase.REQUEST, "",
        "");
    SuggestionSelection amount = new SuggestionSelection(Purchase.REQUEST, "",
        Purchase.AMOUNT);
    SuggestionSelection urgent = new SuggestionSelection(Purchase.REQUEST, "",
        Purchase.URGENT);
    return Stream.of(
        arguments(SuggestionIntent.DESCRIBE_PROCESS, nothing, null),
        arguments(SuggestionIntent.DESCRIBE_PROCESS, step, null),
        arguments(SuggestionIntent.DESCRIBE_PROCESS, HIGH_BRANCH, null),
        arguments(SuggestionIntent.DESCRIBE_PROCESS, REASON_FIELD, null),
        arguments(SuggestionIntent.EDIT_BRANCH, HIGH_BRANCH, null),
        arguments(SuggestionIntent.EDIT_FIELD, amount, AMOUNT_RULE),
        arguments(SuggestionIntent.EDIT_FIELD, urgent, URGENT_RULE),
        arguments(SuggestionIntent.EDIT_FIELD, REASON_FIELD, REASON_RULE));
  }

  /** Instruções, entrada e contrato, como a porta do modelo os recebe. */
  private static String requestOf(SuggestionIntent intent,
      SuggestionSelection selection, Graph process) {
    Instant now = Instant.parse("2026-01-01T00:00:00Z");
    return suggestionOf(intent, selection, process)
        .turnRequest(InferenceProvider.ANTHROPIC, limits(), now)
        .toString();
  }

  private static Suggestion suggestionOf(SuggestionIntent intent,
      SuggestionSelection selection, Graph process) {
    WorkspaceId workspace = new WorkspaceId("w-1");
    PersonId person = new PersonId("p-1");
    IdempotencyKey key = new IdempotencyKey("chave-do-pedido-1");
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person, key), workspace, person, "hash-1");
    SuggestionRequest request = new SuggestionRequest(intent, "Ajuste",
        List.of(), new SuggestionBase("processo-1", 1, 0, List.of()),
        selection);
    java.time.Duration minute = java.time.Duration.ofMinutes(1);
    Instant now = Instant.parse("2026-01-01T00:00:00Z");

    return Suggestion.requested(origin, request, process,
        new RequestLimits(4_000, 100_000, minute, minute), now);
  }

  private static Graph traceableProcess() {
    StepField amount = new StepField(Purchase.AMOUNT, "Valor", "number",
        true, null, "valor", "vaza-inicial-valor", null, AMOUNT_RULE, null,
        null,
        new FieldCheck("vaza-conexao", "vaza-caminho", "vaza-mensagem",
            "vaza-indisponivel"));
    StepField urgent = new StepField(Purchase.URGENT, "Urgente", "checkbox",
        false, null, "urgente", "vaza-inicial-urgente", null, URGENT_RULE,
        null, null);
    StepField reason = new StepField(Purchase.REASON, "Justificativa",
        "long-text", false, null, "justificativa", "vaza-inicial-motivo",
        null, REASON_RULE, null, null);
    List<Candidate> candidates = List.of(
        new Candidate("person", "vaza-candidato"),
        new Candidate("position", "vaza-cargo", null, "vaza-mesma-unidade"),
        new Candidate("person", null, "vaza-expressao", null));
    Graph graph = Purchase.graph();
    List<Node> nodes = graph.nodes().stream()
        .map(node -> switch (node.id()) {
          case Purchase.REQUEST -> node
              .with(NodeField.FIELDS, List.of(amount, urgent, reason))
              .with(NodeField.ASSIGNEE,
                  new Assignee("person", "vaza-responsavel"))
              .with(NodeField.CANDIDATES, candidates)
              .with(NodeField.DUE_IN, new Duration(3, "vaza-prazo"))
              .with(NodeField.EXPIRY_ASSIGNEE,
                  new Assignee("role", "vaza-escalado"))
              .with(NodeField.DESCRIPTION, "vaza-descricao-do-bloco")
              .with(NodeField.EXPECTED_RESULT, "vaza-resultado-esperado")
              .with(NodeField.COMPENSATION, "vaza-compensacao")
              .inLane("vaza-raia-id");
          case Purchase.APPROVAL -> node
              .with(NodeField.ASSIGNEE,
                  new Assignee("role", "vaza-aprovador"));
          default -> node;
        })
        .toList();
    Declarations declared = new Declarations(List.of(),
        List.of(new ErrorDeclaration("vaza-erro-id", "vaza-erro-nome",
            "vaza-erro-codigo", null, List.of(), Map.of())),
        List.of());
    return new Graph(nodes, graph.edges(),
        List.of(new Lane("vaza-raia-id", "vaza-raia-nome")), declared);
  }

  @Test
  void sharesEveryInstructionAndBranchDescriptionToDescribeTheProcess() {
    String input = inputOf(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing());

    assertTrue(input.contains("Instrução de " + Purchase.REQUEST), input);
    assertTrue(input.contains("Instrução de " + Purchase.APPROVAL), input);
    assertTrue(input.contains("Instrução de " + Purchase.PAYMENT), input);
    assertTrue(input.contains("Compra que pede a diretoria"), input);
  }

  @Test
  void sharesOnlyWhatComesUpToTheDecisionToEditABranch() {
    String input = inputOf(SuggestionIntent.EDIT_BRANCH, HIGH_BRANCH);

    assertTrue(input.contains("Instrução de " + Purchase.REQUEST), input);
    assertTrue(input.contains("Compra que pede a diretoria"), input);
    assertFalse(input.contains("Instrução de " + Purchase.APPROVAL), input);
    assertFalse(input.contains("Instrução de " + Purchase.PAYMENT), input);
  }

  @Test
  void sharesOnlyTheInstructionOfTheStepToEditAField() {
    String input = inputOf(SuggestionIntent.EDIT_FIELD, REASON_FIELD);

    assertTrue(input.contains("Instrução de " + Purchase.REQUEST), input);
    assertFalse(input.contains("Instrução de " + Purchase.PAYMENT), input);
    assertFalse(input.contains("Compra que pede a diretoria"), input);
  }

  @Test
  void writesTheKeysThatTheDesignLeavesToTheName() {
    Node order = Node.of("n1", NodeKind.HUMAN_TASK, "Pedido de compra")
        .with(NodeField.FIELDS,
            List.of(StepField.of("f1", "Valor total", "number")));
    Graph level = Graph.of(List.of(order), List.of());

    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), level);

    assertEquals("pedido_de_compra",
        shared.node("n1").orElseThrow().data().text(NodeField.KEY));
    assertEquals("valor_total", fieldsOf(shared, "n1").getFirst().key());
  }

  @Test
  void marksTheStepThatRepeatsWithoutItsExpression() {
    Node repeated = Node.of("n1", NodeKind.APPROVAL, "Diretoria")
        .with(NodeField.REPETITION, new Repetition("sequential", 2.0,
            new Repetition.Source("count", SECRET), SECRET));
    Graph level = Graph.of(List.of(repeated), List.of());

    Graph shared = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), level);

    assertEquals(List.of("out"),
        Ports.outputIdsOf(shared.node("n1").orElseThrow()));
    assertFalse(shared.toString().contains(SECRET), shared.toString());
  }

  private static Graph withPrivateData() {
    StepField amount = new StepField(Purchase.AMOUNT, "Valor", "number",
        true, null, "valor", SECRET, null, null, null, null,
        new FieldCheck(SECRET, SECRET, SECRET, null));
    StepField reason = new StepField(Purchase.REASON, "Justificativa",
        "text", false, null, "justificativa", SECRET, null, null, null, null);
    Graph graph = Purchase.graph();
    List<Node> nodes = graph.nodes().stream()
        .map(node -> node.id().equals(Purchase.REQUEST)
            ? node.with(NodeField.FIELDS, List.of(amount, reason))
                .with(NodeField.ASSIGNEE, new Assignee("person", SECRET))
                .with(NodeField.CANDIDATES,
                    List.of(new Candidate("person", SECRET)))
                .with(NodeField.DUE_IN, new Duration(3, "days"))
                .with(NodeField.DESCRIPTION, SECRET)
                .with(NodeField.EXPECTED_RESULT, SECRET)
                .with(NodeField.COMPENSATION, SECRET).inLane(SECRET)
            : node)
        .toList();
    Declarations declared = new Declarations(List.of(),
        List.of(new ErrorDeclaration("e1", SECRET, SECRET, null, List.of(),
            Map.of())),
        List.of());
    return new Graph(nodes, graph.edges(),
        List.of(new Lane(SECRET, SECRET)), declared);
  }

  private static String inputOf(SuggestionIntent intent,
      SuggestionSelection selection) {
    Graph shared = SharedDesign.of(intent, selection, withInstructions());
    return ModelInput.of(intent, selection,
        new SuggestionMaterial("Ajuste", List.of(), shared)).toString();
  }

  private static Graph withInstructions() {
    Graph graph = Purchase.graph();
    List<Node> nodes = graph.nodes().stream()
        .map(node -> node.kind() == NodeKind.HUMAN_TASK
            || node.kind() == NodeKind.APPROVAL
                ? node.with(NodeField.INSTRUCTIONS, "Instrução de " + node.id())
                : node)
        .toList();
    return Graph.of(nodes, graph.edges());
  }

  private static List<StepField> fieldsOf(Graph graph, String nodeId) {
    return graph.node(nodeId).orElseThrow().data().fields();
  }

  private static Set<String> ids(Graph graph) {
    return graph.nodes().stream().map(Node::id).collect(Collectors.toSet());
  }
}
