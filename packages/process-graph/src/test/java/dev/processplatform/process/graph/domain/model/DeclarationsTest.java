package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class DeclarationsTest {

  private static Graph declared(Node... nodes) {
    return graph(List.of(nodes), List.of())
        .withDeclarations(ErrorGraphs.declarations());
  }

  @Test
  void aProcessWithoutDeclarationsIsEmpty() {
    assertTrue(Declarations.empty().isEmpty());
    assertFalse(ErrorGraphs.declarations().isEmpty());
    assertEquals(Declarations.empty(), graph(List.of(), List.of())
        .declarations());
  }

  @Test
  void findsTheStructureCarriedByAnErrorDefinition() {
    Declarations declarations = ErrorGraphs.declarations();
    EventDefinition stock = EventDefinition.ErrorDefinition.of("d",
        "estoque");
    EventDefinition credit = EventDefinition.ErrorDefinition.of("d",
        "credito");
    EventDefinition none = EventDefinition.ErrorDefinition.of("d", null);

    assertEquals("falha",
        declarations.structureOf(stock).orElseThrow().id());
    assertEquals(Optional.empty(), declarations.structureOf(credit));
    assertEquals(Optional.empty(), declarations.errorOf(none));
  }

  @Test
  void listsTheContainedDefinitionsBeforeTheReferencedOnes() {
    EventDefinition shared = EventDefinition.ErrorDefinition.of("shared",
        "credito");
    Declarations declarations = new Declarations(List.of(), List.of(),
        List.of(shared));
    Node end = throwing("x", "estoque").with(NodeField.EVENT_DEFINITION_REFS,
        List.of("missing", "shared"));

    List<EventDefinition> definitions = EventDefinitions.of(end,
        declarations);

    assertEquals(List.of("def-x", "shared"),
        definitions.stream().map(EventDefinition::id).toList());
  }

  @Test
  void refusesAStructureThatRepeatsAField() {
    ActivityField field = ActivityField.of("a", "A", ActivityField.Type.TEXT,
        false);
    List<ActivityField> repeated = List.of(field, field);

    assertThrows(IllegalArgumentException.class,
        () -> new ItemDeclaration.Structure(repeated));
  }

  @Test
  void readsTheKindsAndTheDefinitionTypesByValue() {
    assertEquals(Optional.of(ItemDeclaration.Kind.PHYSICAL),
        ItemDeclaration.Kind.fromValue("physical"));
    assertEquals("information", ItemDeclaration.Kind.INFORMATION.value());
    assertEquals(Optional.empty(), ItemDeclaration.Kind.fromValue("x"));
    assertEquals(Optional.of(EventDefinition.Type.ERROR),
        EventDefinition.Type.fromValue("error"));
    assertEquals(Optional.of(EventDefinition.Type.SIGNAL),
        EventDefinition.Type.fromValue("signal"));
    assertEquals(Optional.of(EventDefinition.Type.TIMER),
        EventDefinition.Type.fromValue("timer"));
    assertEquals(Optional.empty(),
        EventDefinition.Type.fromValue("conditional"));
  }

  @Test
  void findsTheSignalOfADefinition() {
    Declarations declarations = SignalGraphs.declarations();
    EventDefinition named = EventDefinition.SignalDefinition.of("d",
        "parada");
    EventDefinition any = EventDefinition.SignalDefinition.of("d", null);

    assertEquals(SignalGraphs.STOP,
        declarations.signalOf(named).orElseThrow().name());
    assertEquals(Optional.empty(), declarations.signalOf(any));
    assertEquals(Optional.empty(), declarations.errorOf(named));
    assertFalse(declarations.isEmpty());
  }

  @Test
  void theTimeOfADefinitionRefersToNoDeclaration() {
    EventDefinition time = EventDefinition.TimerDefinition.after("d", "PT1H");

    assertEquals(EventDefinition.Type.TIMER, time.type());
    assertRefersToNothing(time);
  }

  @Test
  void theTerminationRefersToNoDeclaration() {
    EventDefinition end = EventDefinition.TerminateDefinition.of("d");

    assertEquals(EventDefinition.Type.TERMINATE, end.type());
    assertEquals(Optional.of(EventDefinition.Type.TERMINATE),
        EventDefinition.Type.fromValue("terminate"));
    assertRefersToNothing(end);
  }

  private static void assertRefersToNothing(EventDefinition definition) {
    Declarations declarations = MessageGraphs.declarations();

    assertEquals(Optional.empty(), declarations.errorOf(definition));
    assertEquals(Optional.empty(), declarations.escalationOf(definition));
    assertEquals(Optional.empty(), declarations.signalOf(definition));
    assertEquals(Optional.empty(), declarations.messageOf(definition));
    assertEquals(Optional.empty(), declarations.structureOf(definition));
  }

  @Test
  void findsTheMessageOfADefinitionAndItsStructure() {
    Declarations declarations = MessageGraphs.declarations();
    EventDefinition order = EventDefinition.MessageDefinition.of("d",
        "pedido");
    EventDefinition none = EventDefinition.MessageDefinition.of("d", null);
    EventDefinition signal = EventDefinition.SignalDefinition.of("d", "x");

    assertEquals(MessageGraphs.ORDER,
        declarations.messageOf(order).orElseThrow().name());
    assertEquals("item-pedido",
        declarations.structureOf(order).orElseThrow().id());
    assertEquals(Optional.empty(), declarations.messageOf(none));
    assertEquals(Optional.empty(), declarations.structureOf(none));
    assertEquals(Optional.empty(), declarations.messageOf(signal));
    assertEquals(Optional.empty(), declarations.errorOf(order));
    assertEquals(Optional.empty(), declarations.escalationOf(order));
    assertEquals(Optional.empty(), declarations.signalOf(order));
    assertEquals(Optional.of(EventDefinition.Type.MESSAGE),
        EventDefinition.Type.fromValue("message"));
    assertFalse(declarations.isEmpty());
  }

  @Test
  void findsTheInterfacesAndTheirOperations() {
    Declarations declarations = OperationGraphs.declarations();
    Declarations none = Declarations.empty();
    Declarations onlySupported = new Declarations(none.itemDefinitions(),
        none.errors(), none.eventDefinitions(), none.escalations(),
        none.signals(), none.messages(), none.correlationProperties(),
        none.correlationKeys(), none.correlationSubscriptions(), List.of(),
        List.of("if-pedidos"));

    assertEquals("Pedidos",
        declarations.declaredInterface(OperationGraphs.ORDERS).orElseThrow()
            .name());
    assertEquals("cancelado", declarations.operation(OperationGraphs.NOTIFY)
        .orElseThrow().inMessageRef());
    assertEquals(Optional.empty(), declarations.operation("nada"));
    assertEquals(Optional.empty(), declarations.declaredInterface("nada"));
    assertFalse(onlySupported.isEmpty());
  }

  @Test
  void aProcessThatOnlyDeclaresParticipantsIsNotEmpty() {
    Collaboration participants = Collaboration.of("col",
        List.of(Participant.of("p", "Loja", new ParticipantProcess.Self())),
        List.of());

    Declarations declared = Declarations.empty()
        .withCollaboration(participants);

    assertFalse(declared.isEmpty());
    assertEquals(Optional.of(participants), declared.collaboration());
  }

  @Test
  void aCollaborationWithoutContentCountsAsNone() {
    Declarations declared = Declarations.empty()
        .withCollaboration(Collaboration.of("col", List.of(), List.of()));

    assertTrue(declared.isEmpty());
    assertEquals(Declarations.empty(), declared);
  }

  @Test
  void addsTheCollaborationToTheOtherDeclarations() {
    Declarations signals = SignalGraphs.declarations();

    Declarations declared = signals.withCollaboration(new Collaboration("col",
        "Compra", List.of(), List.of(), List.of(), Map.of()));

    assertEquals(signals.signals(), declared.signals());
    assertEquals(signals.itemDefinitions(), declared.itemDefinitions());
    assertEquals("Compra",
        declared.collaboration().orElseThrow().name());
  }

  @Test
  void keepsTheExtensionElementsFromBeingChanged() {
    List<Object> items = new ArrayList<>(List.of("a"));
    Map<String, Object> extensions = new LinkedHashMap<>();
    extensions.put("x", new LinkedHashMap<>(Map.of("y", items)));

    ErrorDeclaration error = new ErrorDeclaration("e", "E", null, null,
        List.of(), extensions);
    items.add("b");

    Map<String, Object> kept = error.extensionElements();
    assertEquals(Map.of("y", List.of("a")), kept.get("x"));
    assertThrows(UnsupportedOperationException.class,
        () -> kept.put("z", 1));
  }

  @Test
  void offersTheCapturedDataToTheNextSteps() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    Node ignored = capturing(catching("c", "a", "estoque"), "não serve");

    List<OfferedStep> offered = OfferedStep.of(
        declared(node("a", NodeKind.AUTOMATED_TASK), boundary, ignored),
        Semantics.CURRENT, ActivityTypes.none());

    OfferedStep captured = offered.stream()
        .filter(step -> step.key().equals("falha")).findFirst().orElseThrow();
    assertEquals("b", captured.nodeId());
    assertEquals(List.of("motivo", "valor", "urgente"), captured.data());
    assertEquals(1,
        offered.stream().filter(step -> step.nodeId().equals("b")).count());
    assertFalse(
        offered.stream().anyMatch(step -> step.nodeId().equals("c")));
  }

  @Test
  void offersNothingCapturedBeforeTheFourthSemantics() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");

    List<OfferedStep> offered = OfferedStep.of(
        declared(node("a", NodeKind.AUTOMATED_TASK), boundary),
        new Semantics(3), ActivityTypes.none());

    assertFalse(
        offered.stream().anyMatch(step -> step.key().equals("falha")));
  }

  @Test
  void aBoundaryWithAnUndeclaredErrorCatchesNothing() {
    Node boundary = catching("b", "t", "inexistente");
    Graph drawn = graph(
        List.of(node("s", NodeKind.START), task("t"), boundary, task("r")),
        List.of(link("s", "t"), link("b", "r")))
        .withDeclarations(ErrorGraphs.declarations());

    RunStep step = RunGraphs.plan(drawn).step("t").orElseThrow();

    assertEquals(List.of(), step.boundaries().get(0).catches());
    assertFalse(step.boundaries().get(0).thrownOnly());
  }

  @Test
  void findsTheCorrelationPropertyAndItsExpressionForAMessage() {
    Declarations declarations = CorrelationGraphs.declarations();
    CorrelationProperty number = declarations
        .correlationProperty("prop-numero").orElseThrow();
    Declarations onlyProperties = new Declarations(List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(number),
        List.of());
    Declarations onlyKeys = new Declarations(List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(),
        List.of(CorrelationGraphs.key("k", null)));

    assertEquals("mensagem.codigo",
        number.expressionFor("pago").orElseThrow().messagePath());
    assertEquals(Optional.empty(), number.expressionFor("cancelado"));
    assertEquals(Optional.empty(), declarations.correlationProperty("nada"));
    assertFalse(onlyProperties.isEmpty());
    assertFalse(onlyKeys.isEmpty());
  }

  @Test
  void aCorrelationElementWithoutANameShowsItsId() {
    assertEquals("Pedido",
        CorrelationGraphs.key("k", " Pedido ").displayName());
    assertEquals("k", CorrelationGraphs.key("k", null).displayName());
    assertEquals("p",
        CorrelationGraphs.property("p", " ", null).displayName());
    assertEquals("Número",
        CorrelationGraphs.property("p", "Número", null).displayName());
  }

  @Test
  void anExpressionIsInCelUnlessItSaysOtherwise() {
    RetrievalExpression byShortName = new RetrievalExpression("x", "pedido",
        "mensagem.numero", "cel", List.of(), Map.of());
    RetrievalExpression another = new RetrievalExpression("x", "pedido",
        "/numero", "http://www.w3.org/1999/XPath", List.of(), Map.of());

    assertTrue(RetrievalExpression.of("pedido", "x").isCel());
    assertTrue(byShortName.isCel());
    assertEquals(RetrievalExpression.CEL, byShortName.language());
    assertFalse(another.isCel());
  }

  @Test
  void findsTheBindingOfAPropertyInTheSubscriptionOfAKey() {
    Declarations declarations = SubscriptionGraphs.declarations();
    CorrelationSubscription subscription = declarations
        .correlationSubscriptions().getFirst();
    Declarations onlySubscriptions = SubscriptionGraphs
        .subscribing(Declarations.empty(), subscription);

    assertEquals("Pedido",
        declarations.correlationKey(subscription.correlationKeyRef())
            .orElseThrow().name());
    assertEquals(Optional.empty(), declarations.correlationKey("nada"));
    assertEquals(SubscriptionGraphs.NUMBER_PATH, subscription
        .bindingFor("prop-numero").orElseThrow().dataPath());
    assertEquals(Optional.empty(), subscription.bindingFor("prop-loja"));
    assertFalse(onlySubscriptions.isEmpty());
  }

  @Test
  void aBindingIsInCelUnlessItSaysOtherwise() {
    CorrelationPropertyBinding byShortName = new CorrelationPropertyBinding(
        "v", "p", "etapas.t.numero", "cel", List.of(), Map.of());
    CorrelationPropertyBinding another = new CorrelationPropertyBinding("v",
        "p", "/numero", "http://www.w3.org/1999/XPath", List.of(), Map.of());

    assertTrue(CorrelationPropertyBinding.of("p", "x").isCel());
    assertTrue(byShortName.isCel());
    assertEquals(RetrievalExpression.CEL, byShortName.language());
    assertFalse(another.isCel());
  }
}
