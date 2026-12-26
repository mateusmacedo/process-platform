package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.BALANCE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.CONNECTION;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.HTTP_OPERATION;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.RESERVE;
import static dev.processplatform.process.graph.domain.model.ContractGraphs.reserving;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ObjectField;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.StructureGraphs;
import dev.processplatform.process.graph.domain.model.TestActivities;

/** O bloco cuja atividade tira os campos da operação importada. */
class GuidedActivityRulesTest {

  private static final Declarations DECLARED = ContractGraphs.declarations();
  private static final WorkspaceConnections STOCK = workspace();

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions(), ContractGraphs.catalog());

  private static WorkspaceConnections workspace() {
    ConnectionSettings settings = new ConnectionSettings("Estoque",
        ConnectionType.HTTP, "https://estoque.example.com",
        ConnectionSettings.DEFAULT_CAPACITY, null, null, 60,
        RecipientDomains.none());
    return WorkspaceConnections.of(List.of(Connection.create(
        new ConnectionId(CONNECTION), new WorkspaceId("w-1"), settings, false,
        Instant.parse("2026-12-26T12:00:00Z"))));
  }

  private List<ValidationIssue> validate(Graph graph,
      Declarations declarations) {
    return validator.validate(graph.withDeclarations(declarations),
        PublishedGraphs.none(), STOCK);
  }

  private List<ValidationIssue> validate(Node node) {
    return validate(around(node), DECLARED);
  }

  private static List<ValidationIssue> of(Node node,
      Declarations declarations) {
    return GuidedActivityRules.of(around(node).withDeclarations(declarations),
        node, ContractGraphs.catalog());
  }

  private static Node calling(String operationRef, String... inputs) {
    return ContractGraphs.calling("a", NodeKind.AUTOMATED_TASK,
        HTTP_OPERATION, operationRef, inputs);
  }

  private static Node complete(String id) {
    return reserving(id, "codigo", "\"P-1\"", "quantidade", "2");
  }

  @Test
  void acceptsTheBlockGuidedByAnImportedOperation() {
    assertEquals(List.of(), validate(complete("a")));
  }

  @Test
  void asksTheGuidedActivityForAnOperationAndNothingElse() {
    Node unchosen = TestActivities.block("a", NodeKind.AUTOMATED_TASK,
        HTTP_OPERATION, CONNECTION, "path", "etapas.ninguem.id");

    List<ValidationIssue> issues = validate(unchosen);

    assertEquals(List.of("activity-without-binding:a"), keys(issues));
    ValidationIssue missing = issues.getFirst();
    assertTrue(missing.isError());
    assertEquals("operationRef", missing.field());
    assertEquals("a: a atividade \"Chamar operação HTTP\" precisa da operação "
        + "de um contrato importado que ela saiba chamar.",
        missing.message());
  }

  @Test
  void refusesAnOperationThatTheActivityCannotCall() {
    Declarations byHand = ContractGraphs.withInterface(DECLARED,
        ContractGraphs.stock(ContractGraphs.CONTRACT,
            ContractGraphs.reserveOperation(null)));

    assertEquals(List.of("activity-without-binding:a"),
        keys(validate(calling(BALANCE, "codigo", "\"P-1\""))));
    assertEquals(List.of("activity-without-binding:a"),
        keys(validate(around(complete("a")), byHand)));
    assertEquals(List.of("activity-without-binding:a"),
        keys(validate(calling(HTTP_OPERATION.ref().text()))));
  }

  @Test
  void leavesTheUnknownOperationToItsOwnProblem() {
    assertEquals(List.of("unknown-operation:a"),
        keys(validate(calling("op-de-ninguem", "codigo", "\"P-1\""))));
  }

  @Test
  void theObjectThatTheOperationRequiresAsksForAnExpression() {
    Declarations structured = ContractGraphs.withReserveInput(
        ContractGraphs.declaring(inTheBody()),
        ContractGraphs.text("codigo", true),
        new ObjectField("deposito", "Depósito", true,
            List.of(ContractGraphs.text("nome", true))),
        ContractGraphs.number("quantidade", true));

    assertEquals(List.of("activity-input-missing:a:deposito"),
        keys(validate(around(complete("a")), structured)));
  }

  /** A reserva com o depósito no corpo, onde um objeto cabe. */
  private static HttpBinding inTheBody() {
    HttpBinding binding = ContractGraphs.reserving();
    return ContractGraphs.http(binding.path(),
        binding.input().stream()
            .map(field -> field.place() == HttpBinding.Place.QUERY
                ? ContractGraphs.in(field.field(), HttpBinding.Place.BODY,
                    field.name())
                : field)
            .toList(),
        binding.output(), binding.faults());
  }

  @Test
  void theNextBlocksReadTheObjectsAndTheListsOfTheAnswer() {
    Declarations structured = ContractGraphs.withReserveOutput(DECLARED,
        ContractGraphs.text("reserva", true), ContractGraphs.text("validade",
            false),
        StructureGraphs.customer());
    Node next = reserving("b", "codigo", "etapas.a.cliente.nome", "deposito",
        "etapas.a.cliente.apelido", "quantidade", "2");
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), complete("a"), next, end("e")),
        List.of(link("s", "a"), link("a", "b"), link("b", "e")));

    List<String> found = keys(validate(drawing, structured));

    assertEquals(List.of("activity-input-expression:b:deposito"),
        found.stream().filter(key -> key.startsWith("activity-")).toList());
  }

  @Test
  void theForEachGoesOverASimpleListOfTheAnswer() {
    Declarations structured = ContractGraphs.withReserveOutput(DECLARED,
        StructureGraphs.texts("etiquetas", "Etiquetas"),
        StructureGraphs.items());

    assertEquals(List.of(), sourceProblems("etiquetas", structured));
    assertEquals(List.of("for-each-source-not-list:fe"),
        sourceProblems("itens", structured));
  }

  private List<String> sourceProblems(String list, Declarations declared) {
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.MAX_CONCURRENCY, 2.0)
        .with(NodeField.SOURCE, "etapas.a." + list);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), complete("a"), each, end("e")),
        List.of(link("s", "a"), link("a", "fe"), link("fe", "e")));
    return keys(validate(drawing, declared)).stream()
        .filter(key -> key.startsWith("for-each-source")).toList();
  }

  @Test
  void warnsThatTheBlockUsesAnotherConnection() {
    Node another = reserving("a").with(NodeField.CONNECTION_ID, "con-outra");

    List<ValidationIssue> issues = of(another, DECLARED);

    assertEquals(List.of("operation-connection-mismatch:a"), keys(issues));
    ValidationIssue mismatch = issues.getFirst();
    assertEquals(Severity.WARNING, mismatch.severity());
    assertEquals("connectionId", mismatch.field());
    assertEquals("a: a conexão do bloco não é a do ponto de acesso "
        + "\"Estoque\", o da operação.", mismatch.message());
  }

  @Test
  void hasNoConnectionToCompareWithoutOneOnBothSides() {
    Declarations unconnected = ContractGraphs.withContracts(DECLARED,
        List.of(ContractGraphs.endPoint(null)), DECLARED.serviceContracts());

    assertEquals(List.of(),
        of(reserving("a").with(NodeField.CONNECTION_ID, " "), DECLARED));
    assertEquals(List.of(), of(reserving("a"), unconnected));
  }

  @Test
  void hasNothingToCheckInTheOtherBlocks() {
    assertEquals(List.of(), of(request("a"), DECLARED));
    assertEquals(List.of(),
        of(request("a").with(NodeField.OPERATION_REF, RESERVE), DECLARED));
    assertEquals(List.of(), of(node("a", NodeKind.TASK), DECLARED));
  }

  @Test
  void onlyTheCommonActivityIsComparedWithTheContractOfTheOperation() {
    Node common = request("a").with(NodeField.OPERATION_REF, RESERVE);
    Graph drawing = around(common).withDeclarations(DECLARED);

    List<String> compared = keys(
        OperationRules.of(drawing, common, ContractGraphs.catalog()));

    assertTrue(compared.contains("operation-input-uncovered:a"),
        compared::toString);
    assertEquals(List.of(), OperationRules.of(drawing, complete("a"),
        ContractGraphs.catalog()));
  }

  @Test
  void checksTheExpressionOfEachFieldOfTheOperation() {
    List<ValidationIssue> issues = validate(reserving("a", "codigo",
        "etapas.ninguem.id", "quantidade", "2"));

    assertEquals("a: o campo \"codigo\" da entrada da atividade: não existe "
        + "bloco com a chave \"ninguem\".",
        issue(issues, "activity-input-expression:a:codigo").message());
    assertEquals(1, issues.size());
  }

  @Test
  void readsTheResultOfTheGuidedActivityByTheOutputOfItsOperation() {
    Node next = reserving("b", "codigo", "etapas.a.reserva", "deposito",
        "etapas.a.status", "quantidade", "2");
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), complete("a"), next, end("e")),
        List.of(link("s", "a"), link("a", "b"), link("b", "e")));

    assertEquals(List.of("activity-input-expression:b:deposito"),
        keys(validate(drawing, DECLARED)));
  }

  @Test
  void theInnerCanvasReadsTheOperationsOfTheProcess() {
    Node sub = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        around(complete("a")));

    assertEquals(List.of(), validate(sub));
  }
}
