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
    assertEquals(Optional.empty(), EventDefinition.Type.fromValue("timer"));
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
}
