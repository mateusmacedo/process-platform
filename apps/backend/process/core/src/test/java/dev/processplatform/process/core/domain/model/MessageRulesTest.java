package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.declaring;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.message;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.EventOutput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

class MessageRulesTest {

  private final GraphValidator validator = new GraphValidator(
      new FakeExpressions());

  private static List<ValidationIssue> ofEvent(Node node) {
    Graph graph = graph(List.of(node), List.of())
        .withDeclarations(MessageGraphs.declarations());
    return EventRules.of(graph, node);
  }

  private List<ValidationIssue> validate(Node... middle) {
    return validator.validate(sequence(middle));
  }

  @Test
  void acceptsAProcessThatSendsAndReceivesItsMessages() {
    assertEquals(List.of(),
        validate(receiving("r", "pedido", "pedido"),
            waiting("w", "cancelado"),
            sending("m", "pedido", "numero", "etapas.pedido.numero"),
            sending("n", "cancelado")));
    assertEquals(List.of(),
        keys(ofEvent(throwing("x", NodeKind.END, "cancelado"))));
    assertEquals(List.of(),
        keys(ofEvent(throwing("x", NodeKind.THROW_EVENT, "pedido"))));
    assertEquals(List.of(), keys(ofEvent(catching("b", "t", "pedido")
        .with(NodeField.INTERRUPTING, false))));
  }

  @Test
  void requiresTheMessageOfAnEvent() {
    List<ValidationIssue> thrown = ofEvent(
        throwing("x", NodeKind.THROW_EVENT, null));
    List<ValidationIssue> awaited = ofEvent(waiting("w", null));

    assertEquals("x: escolha a mensagem que o bloco envia.",
        issue(thrown, "missing-message-reference:x:def-x").message());
    assertEquals("w: escolha a mensagem que o bloco espera.",
        issue(awaited, "missing-message-reference:w:def-w").message());
    assertEquals(List.of("missing-message-reference:b:def-b"),
        keys(ofEvent(catching("b", "t", null))));
  }

  @Test
  void refusesAnEventWithAnUnknownMessage() {
    assertEquals(List.of("unknown-message:w:def-w"),
        keys(ofEvent(waiting("w", "nada"))));
  }

  @Test
  void refusesAMessageDefinitionOutOfAnEvent() {
    assertEquals(
        "t: este bloco não aceita definição de mensagem.",
        ofEvent(MessageGraphs.defining(node("t", NodeKind.TASK), "pedido"))
            .get(0).message());
  }

  @Test
  void wordsThePayloadProblemsOfAnEventAsOfAMessage() {
    Node unfilled = throwing("x", NodeKind.END, "pedido").with(
        NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x", List.of())));
    Node without = throwing("x", NodeKind.END, "cancelado").with(
        NodeField.EVENT_INPUTS, List.of(new EventInput("def-x",
            List.of(new DataMapping("m1", "numero", "1")))));
    Node captured = waiting("w", "cancelado").with(NodeField.EVENT_OUTPUTS,
        List.of(new EventOutput("def-w", "aviso")));

    assertEquals("x: falta preencher o campo obrigatório \"numero\" da "
        + "mensagem.",
        issue(ofEvent(unfilled), "missing-payload-property:x:def-x.numero")
            .message());
    assertEquals("x: a mensagem lançada não tem estrutura de dados a "
        + "preencher.", ofEvent(without).get(0).message());
    assertEquals("w: sem uma mensagem com estrutura de dados, nada é "
        + "capturado.", ofEvent(captured).get(0).message());
  }

  @Test
  void requiresAKnownMessageInTheReceiveTask() {
    List<ValidationIssue> missing = validate(
        node("r", NodeKind.RECEIVE_TASK));

    assertEquals(List.of("missing-message-reference:r"), keys(missing));
    assertEquals("messageRef", missing.get(0).field());
    assertEquals(List.of("unknown-message:r"),
        keys(validate(receiving("r", "nada", "dados"))));
  }

  @Test
  void warnsAReceiveTaskThatKeepsNothing() {
    List<ValidationIssue> issues = validate(
        receiving("r", "cancelado", "aviso"));

    assertEquals(List.of("event-output-without-structure:r"), keys(issues));
    assertFalse(issues.get(0).isError());
    assertEquals("outputKey", issues.get(0).field());
  }

  @Test
  void refusesAnOutputKeyOutOfTheFormatOrRepeated() {
    Node repeated = node("t", NodeKind.TASK).with(NodeField.KEY, "pedido");

    ValidationIssue shape = issue(validate(receiving("r", "pedido", "Não")),
        "data-key-format:r");
    List<ValidationIssue> twice = validate(repeated,
        receiving("r", "pedido", "pedido"));

    assertEquals("outputKey", shape.field());
    assertEquals(List.of("data-key-repeated:t", "data-key-repeated:r"),
        keys(twice));
    assertEquals("outputKey", twice.get(1).field());
  }

  @Test
  void aSendTaskChoosesTheMessageOrTheActivity() {
    Node both = sending("m", "cancelado").with(NodeField.ACTIVITY_TYPE,
        "email.send.v1");

    assertEquals(List.of("message-with-activity:m"), keys(validate(both)));
    assertTrue(keys(validate(node("m", NodeKind.SEND_MESSAGE)))
        .contains("activity-missing:m"));
  }

  @Test
  void refusesASendTaskWithAnUnknownMessage() {
    assertEquals(List.of("unknown-message:m"),
        keys(validate(sending("m", "nada"))));
  }

  @Test
  void checksTheDataOfASendTaskAgainstTheStructure() {
    List<ValidationIssue> wrong = validate(sending("m", "pedido", "cliente",
        "\"Ana\"", "cliente", "\"Bia\"", "sobra", "1"));

    assertEquals(
        List.of("repeated-payload-property:m:in-2",
            "unknown-payload-property:m:in-4",
            "missing-payload-property:m:numero"),
        keys(wrong));
    assertEquals("inputMappings", wrong.get(0).field());
    assertEquals(List.of("event-input-without-structure:m"),
        keys(validate(sending("m", "cancelado", "numero", "1"))));
  }

  @Test
  void checksTheExpressionsOfASendTask() {
    List<ValidationIssue> issues = validate(
        sending("m", "pedido", "numero", " ", "cliente", "nome +"));

    assertEquals(
        List.of("payload-blank:m:in-0", "payload-expression:m:in-2"),
        keys(issues));
    assertEquals("m: o campo \"numero\" da mensagem precisa de uma "
        + "expressão.", issues.get(0).message());
    assertEquals("inputMappings", issues.get(1).field());
  }

  @Test
  void aSendTaskWithAMessageIgnoresTheDrawnFields() {
    Node drawn = sending("m", "cancelado").with(NodeField.FIELDS,
        List.of(StepField.of("f", "", "text").withKey("1x")));

    assertEquals(List.of(), keys(validate(drawn)));
  }

  @Test
  void checksTheDeclarationsOfMessages() {
    ItemDeclaration many = new ItemDeclaration("itens",
        ItemDeclaration.Kind.INFORMATION, true, null, List.of(), Map.of());
    Declarations messages = declaring(List.of(many), message("a", " ", null),
        message("b", "pedido", "nada"), message("c", "pedido", "itens"));
    Declarations declarations = new Declarations(messages.itemDefinitions(),
        List.of(), List.of(EventDefinition.MessageDefinition.of("d", "nada"),
            EventDefinition.MessageDefinition.of("e", null),
            EventDefinition.MessageDefinition.of("a", "b")),
        List.of(), List.of(), messages.messages());

    List<ValidationIssue> issues = DeclarationRules.of(
        graph(List.of(), List.of()).withDeclarations(declarations));

    assertEquals(List.of("duplicate-declaration-id:a",
        "missing-message-name:a", "unknown-item-definition:b",
        "repeated-message-name:c", "collection-message-structure:c",
        "unknown-message:d"), keys(issues));
    assertEquals("Mais de uma mensagem se chama \"pedido\".",
        issue(issues, "repeated-message-name:c").message());
  }

  @Test
  void theCanonicalFormOnlyChangesWhenThereAreMessages() {
    Declarations none = new Declarations(List.of(), List.of(), List.of());

    assertEquals(
        "{\"errors\":[],\"eventDefinitions\":[],\"itemDefinitions\":[]}",
        CanonicalDeclarations.text(none));
    assertEquals("{\"errors\":[],\"eventDefinitions\":[],"
        + "\"itemDefinitions\":[],\"messages\":[{\"id\":\"pedido\","
        + "\"itemRef\":\"item\",\"name\":\"pedido.novo\"}]}",
        CanonicalDeclarations.text(declaring(List.of(),
            message("pedido", "pedido.novo", "item"))));
    assertEquals(
        "{\"id\":\"d\",\"messageRef\":\"pedido\",\"type\":\"message\"}",
        CanonicalDeclarations.eventDefinition(
            EventDefinition.MessageDefinition.of("d", "pedido")));
  }

  private static MessageDeclaration kept(String id, String retention) {
    return new MessageDeclaration(id, "pedido." + id, null, retention,
        List.of(), Map.of());
  }

  @Test
  void requiresARetentionThePlatformCanKeep() {
    List<ValidationIssue> issues = DeclarationRules
        .of(graph(List.of(), List.of()).withDeclarations(declaring(List.of(),
            kept("a", "PT24H"), kept("b", "P31D"), kept("c", " "),
            kept("d", null))));

    assertEquals(List.of("message-retention:b", "message-retention:c"),
        keys(issues));
    assertEquals("A mensagem \"pedido.b\" precisa de um prazo de retenção de "
        + "1 minuto a 30 dias.", issues.getFirst().message());
  }

  @Test
  void theCanonicalFormHasTheRetentionOnlyOfTheMessageThatHasOne() {
    assertEquals("{\"errors\":[],\"eventDefinitions\":[],"
        + "\"itemDefinitions\":[],\"messages\":[{\"id\":\"a\","
        + "\"name\":\"pedido.a\",\"retention\":\"PT24H\"},{\"id\":\"b\","
        + "\"name\":\"pedido.b\"}]}",
        CanonicalDeclarations.text(declaring(List.of(), kept("a", "PT24H"),
            kept("b", null))));
  }
}
