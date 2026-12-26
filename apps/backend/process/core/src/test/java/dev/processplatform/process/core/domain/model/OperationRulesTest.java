package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.LOOKUP;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.NOTIFY;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.calling;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.defining;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;
import dev.processplatform.process.graph.domain.model.TestActivities;

class OperationRulesTest {

  private static final String CATALOG = "http.request.v1";
  private static final String PLATFORM = "platform.message.pedido.v1";

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions(), OperationGraphs.catalog());

  private static List<ValidationIssue> of(Node node,
      Declarations declarations) {
    return OperationRules.of(
        graph(List.of(node), List.of()).withDeclarations(declarations), node,
        OperationGraphs.catalog());
  }

  private static List<ValidationIssue> of(Node node) {
    return of(node, OperationGraphs.declarations());
  }

  private static Node event(NodeKind kind, String message, String operation) {
    return node("x", kind).with(NodeField.EVENT_DEFINITIONS,
        List.of(defining("d", message, operation)));
  }

  private static Node choosing(Node node, String operation) {
    return node.with(NodeField.OPERATION_REF, operation);
  }

  /** Um contrato com um campo da saída e um da entrada da requisição. */
  private static Declarations contractOf(ActivityField.Type status) {
    return contractOf(new ItemDeclaration("item",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(
            List.of(ActivityField.of("status", "S", status, true),
                ActivityField.of("method", "M", status, false))),
        List.of(), Map.of()));
  }

  private static Declarations contractOf(ItemDeclaration item) {
    return new Declarations(List.of(item), List.of(), List.of(), List.of(),
        List.of(), List.of(MessageGraphs.message("m", "m", "item")),
        List.of(), List.of(), List.of(),
        List.of(OperationGraphs.declared("i", "I",
            OperationGraphs.operation("o", "O", "m", "m"))),
        List.of());
  }

  @Test
  void withoutAChoiceThereIsNothingToCheck() {
    assertEquals(List.of(), of(request("a")));
    assertEquals(List.of(), of(sending("m", "pedido")));
    assertEquals(List.of(), of(receiving("r", "pago")));
    assertEquals(List.of(), of(event(NodeKind.WAIT_EVENT, "pago", null)));
    assertEquals(List.of(), of(node("t", NodeKind.TASK)));
    assertEquals(List.of(),
        of(node("x", NodeKind.THROW_EVENT).with(NodeField.EVENT_DEFINITIONS,
            List.of(EventDefinition.SignalDefinition.of("d", "s")))));
  }

  @Test
  void acceptsTheOperationThatExchangesTheMessageOfTheBlock() {
    assertEquals(List.of(),
        of(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP)));
    assertEquals(List.of(), of(calling("m", NodeKind.SEND_MESSAGE, LOOKUP)
        .with(NodeField.MESSAGE_REF, "pedido")));
    assertEquals(List.of(),
        of(choosing(receiving("r", "pago"), LOOKUP)));
    assertEquals(List.of(),
        of(choosing(receiving("r", "pedido"), LOOKUP)));
    assertEquals(List.of(),
        of(event(NodeKind.THROW_EVENT, "pedido", LOOKUP)));
    assertEquals(List.of(), of(event(NodeKind.WAIT_EVENT, "pago", LOOKUP)));
  }

  @Test
  void acceptsTheEmbeddedOperationsWhereTheyAreInForce() {
    assertEquals(List.of(), of(choosing(request("a"), CATALOG)));
    assertEquals(List.of(), of(choosing(sending("m", "pedido"), PLATFORM)));
    assertEquals(List.of(),
        of(choosing(receiving("r", "pedido"), PLATFORM)));
    assertEquals(List.of(), of(event(NodeKind.END, "pedido", PLATFORM)));
    assertEquals(List.of(),
        of(choosing(node("a", NodeKind.AUTOMATED_TASK), CATALOG)));
  }

  @Test
  void refusesAnOperationThatDoesNotExist() {
    List<ValidationIssue> task = of(
        calling("a", NodeKind.AUTOMATED_TASK, "nada"));

    assertEquals(List.of("unknown-operation:a"), keys(task));
    assertEquals("a: a operação escolhida não existe.",
        task.get(0).message());
    assertEquals("operationRef", task.get(0).field());
    assertEquals(List.of("unknown-operation:r"),
        keys(of(choosing(receiving("r", "pago"), "nada"))));
    List<ValidationIssue> event = of(
        event(NodeKind.WAIT_EVENT, "pago", "nada"));
    assertEquals(List.of("unknown-operation:x:d"), keys(event));
    assertEquals("eventDefinitions", event.get(0).field());
  }

  @Test
  void refusesTheOperationOfAnActivityOtherThanTheOneOfTheBlock() {
    List<ValidationIssue> issues = of(
        choosing(request("a"), "email.send.v1"));

    assertEquals(List.of("operation-activity-mismatch:a"), keys(issues));
    assertEquals("a: a operação escolhida é a da atividade \"email.send.v1\", "
        + "e o bloco executa outra.", issues.get(0).message());
  }

  @Test
  void theOperationOfAnActivityExchangesNoDeclaredMessage() {
    Node sending = choosing(TestActivities.block("m", NodeKind.SEND_MESSAGE,
        TestActivities.EMAIL_SEND, "c"), "email.send.v1");
    Node both = calling("m", NodeKind.SEND_MESSAGE, "order.lookup.v1")
        .with(NodeField.MESSAGE_REF, "pedido");

    assertEquals(List.of(), of(sending));
    assertEquals("m: a operação de uma atividade do catálogo não leva a "
        + "mensagem declarada; tire a mensagem ou escolha a operação de uma "
        + "interface do processo.",
        issue(of(both), "operation-message-mismatch:m").message());
    assertEquals("r: a operação de uma atividade do catálogo não recebe nem "
        + "lança uma mensagem declarada.",
        issue(of(choosing(receiving("r", "pago"), CATALOG)),
            "operation-not-message:r").message());
    assertEquals(List.of("operation-not-message:x:d"),
        keys(of(event(NodeKind.THROW_EVENT, "pedido", CATALOG))));
  }

  @Test
  void theOperationOfThePlatformOnlyExchangesItsOwnMessage() {
    List<ValidationIssue> automated = of(choosing(request("a"), PLATFORM));

    assertEquals(List.of("operation-not-callable:a"), keys(automated));
    assertEquals("a: a operação da plataforma só envia e recebe mensagens; "
        + "escolha a de uma interface do processo ou a da atividade.",
        automated.get(0).message());
    assertEquals(List.of("operation-message-mismatch:m"),
        keys(of(choosing(sending("m", "cancelado"), PLATFORM))));
    assertEquals(List.of("operation-message-mismatch:m"),
        keys(of(choosing(node("m", NodeKind.SEND_MESSAGE), PLATFORM))));
    assertEquals(List.of("operation-message-mismatch:r"),
        keys(of(choosing(receiving("r", "pago"), PLATFORM))));
  }

  @Test
  void theSentMessageIsTheInputOfTheOperation() {
    List<ValidationIssue> task = of(
        calling("m", NodeKind.SEND_MESSAGE, LOOKUP)
            .with(NodeField.MESSAGE_REF, "pago"));

    assertEquals(List.of("operation-message-mismatch:m"), keys(task));
    assertEquals("m: a mensagem escolhida não é a de entrada da operação.",
        task.get(0).message());
    assertEquals(List.of("operation-message-mismatch:x:d"),
        keys(of(event(NodeKind.END, "pago", LOOKUP))));
  }

  @Test
  void theReceivedMessageIsTheOutputOrTheInputOfTheOperation() {
    List<ValidationIssue> task = of(
        choosing(receiving("r", "pago"), NOTIFY));

    assertEquals(List.of("operation-message-mismatch:r"), keys(task));
    assertEquals("r: a mensagem escolhida não é a de entrada nem a de saída "
        + "da operação.", task.get(0).message());
    assertEquals(List.of("operation-message-mismatch:x:d"),
        keys(of(event(NodeKind.WAIT_EVENT, "cancelado", LOOKUP))));
  }

  @Test
  void leavesTheMissingMessageToItsOwnProblem() {
    assertEquals(List.of(),
        of(choosing(node("r", NodeKind.RECEIVE_TASK), LOOKUP)));
    assertEquals(List.of(), of(event(NodeKind.WAIT_EVENT, null, LOOKUP)));
  }

  @Test
  void aReusableDefinitionIsCheckedOnceInItsOwnPlace() {
    Declarations base = OperationGraphs.declarations();
    Declarations shared = new Declarations(base.itemDefinitions(),
        base.errors(),
        List.of(defining("troca", "cancelado", LOOKUP),
            defining("resposta", "pago", LOOKUP)),
        base.escalations(), base.signals(), base.messages(),
        base.correlationProperties(), base.correlationKeys(),
        base.correlationSubscriptions(), base.interfaces(), List.of());
    Node throwing = node("x", NodeKind.THROW_EVENT).with(
        NodeField.EVENT_DEFINITION_REFS, List.of("troca", "resposta"));

    List<ValidationIssue> declared = InterfaceRules.of(shared);

    assertEquals(List.of("operation-message-mismatch:troca"),
        keys(declared));
    assertEquals("A definição de evento \"troca\": a mensagem escolhida não é "
        + "a de entrada nem a de saída da operação.",
        declared.get(0).message());
    assertEquals(List.of("operation-message-mismatch:x:resposta"),
        keys(of(throwing, shared)));
  }

  @Test
  void refusesAFieldOfTheContractWithAnotherTypeInTheActivity() {
    Node node = choosing(request("a"), "o");

    List<ValidationIssue> issues = of(node,
        contractOf(ActivityField.Type.BOOLEAN));

    assertEquals(List.of("operation-input-type:a:method",
        "operation-input-uncovered:a", "operation-output-type:a:status",
        "operation-output-uncovered:a"), keys(issues));
    assertEquals("a: o campo \"method\" da mensagem de entrada da operação tem "
        + "outro tipo na atividade.", issues.get(0).message());
    assertEquals("a: a atividade não tem na entrada os campos da mensagem da "
        + "operação: status.", issues.get(1).message());
    assertEquals(Severity.ERROR, issues.get(2).severity());
    assertEquals(Severity.WARNING, issues.get(3).severity());
  }

  @Test
  void comparesTheTypesByTheJsonValue() {
    Node node = choosing(request("a"), "o");

    assertEquals(List.of("operation-input-uncovered:a",
        "operation-output-type:a:status", "operation-output-uncovered:a"),
        keys(of(node, contractOf(ActivityField.Type.DATE))));
    assertEquals(List.of("operation-input-type:a:method",
        "operation-input-uncovered:a", "operation-output-uncovered:a"),
        keys(of(node, contractOf(ActivityField.Type.NUMBER))));
  }

  @Test
  void aGroupOrAListOfTheContractNeverMatchesTheActivity() {
    Node node = choosing(request("a"), "o");
    ItemDeclaration nested = TestStructures.item("item",
        TestStructures.object("method", TestStructures.text("nome")),
        TestStructures.texts("etiquetas"));

    List<ValidationIssue> issues = of(node, contractOf(nested));

    assertEquals(List.of("operation-input-type:a:method",
        "operation-input-uncovered:a", "operation-output-uncovered:a"),
        keys(issues));
    assertEquals("a: a atividade não tem na entrada os campos da mensagem da "
        + "operação: etiquetas.", issues.get(1).message());
  }

  @Test
  void warnsAboutAnErrorThatTheActivityDoesNotReturn() {
    Declarations base = OperationGraphs.declarations();
    Declarations foreign = new Declarations(base.itemDefinitions(),
        List.of(new ErrorDeclaration("sem-pedido", "Sem pedido",
            "other_code", null, List.of(), Map.of())),
        List.of(), List.of(), List.of(), base.messages(),
        base.correlationProperties(), base.correlationKeys(), List.of(),
        base.interfaces(), List.of());
    Node node = calling("a", NodeKind.AUTOMATED_TASK, LOOKUP);

    List<ValidationIssue> issues = of(node, foreign);

    assertEquals(List.of("operation-error-not-returned:a"), keys(issues));
    assertEquals("a: a atividade não devolve estes erros da operação: "
        + "other_code.", issues.get(0).message());
    assertEquals(Severity.WARNING, issues.get(0).severity());
  }

  @Test
  void anErrorWithoutACodeHasNothingToCompare() {
    Declarations base = OperationGraphs.declarations();
    Declarations without = new Declarations(base.itemDefinitions(),
        List.of(new ErrorDeclaration("sem-pedido", "Sem pedido", null, null,
            List.of(), Map.of())),
        List.of(), List.of(), List.of(), base.messages(),
        base.correlationProperties(), base.correlationKeys(), List.of(),
        base.interfaces(), List.of());

    assertEquals(List.of(),
        of(calling("a", NodeKind.AUTOMATED_TASK, LOOKUP), without));
  }

  @Test
  void theValidatorTakesTheDataOfASendTaskWithAnOperationAsOfTheActivity() {
    Node calling = calling("m", NodeKind.SEND_MESSAGE, LOOKUP, "numero",
        "1 +").with(NodeField.MESSAGE_REF, "pedido");

    List<String> found = keys(validator.validate(
        sequence(calling).withDeclarations(OperationGraphs.declarations())));

    assertTrue(found.contains("activity-input-expression:m:numero"),
        found.toString());
    assertFalse(
        found.stream().anyMatch(key -> key.startsWith("payload-expression")),
        found.toString());
    assertFalse(found.contains("message-with-activity:m"), found.toString());
  }

  @Test
  void aSendTaskWithAnOperationStillNeedsAKnownMessage() {
    Node calling = calling("m", NodeKind.SEND_MESSAGE, LOOKUP)
        .with(NodeField.MESSAGE_REF, "nada");

    List<String> found = keys(validator.validate(
        sequence(calling).withDeclarations(OperationGraphs.declarations())));

    assertTrue(found.contains("unknown-message:m"), found.toString());
  }

  @Test
  void theMessageOfTheOperationCountsInTheCoverageOfTheKeys() {
    Declarations base = OperationGraphs.declarations();
    Declarations onlyPaid = new Declarations(base.itemDefinitions(),
        base.errors(), List.of(), List.of(), List.of(), base.messages(),
        List.of(CorrelationGraphs.property("prop-numero",
            CorrelationGraphs.NUMBER, "number",
            RetrievalExpression.of("pago", "mensagem.codigo"))),
        base.correlationKeys(), List.of(), base.interfaces(), List.of());

    List<String> found = keys(validator.validate(
        sequence(calling("m", NodeKind.SEND_MESSAGE, LOOKUP))
            .withDeclarations(onlyPaid)));

    assertTrue(found.contains("message-without-correlation-key:pedido"),
        found.toString());
  }
}
