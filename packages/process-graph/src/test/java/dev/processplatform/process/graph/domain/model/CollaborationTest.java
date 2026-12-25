package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class CollaborationTest {

  private static final ParticipantProcess SELF = new ParticipantProcess.Self();
  private static final ParticipantProcess SELLING = new ParticipantProcess.PublishedVersion(
      "process-7", "Vender", 2);
  private static final Participant STORE = Participant.of("p-loja", "Loja",
      SELF);
  private static final Participant SUPPLIER = Participant.of("p-fornecedor",
      "Fornecedor", null);
  private static final MessageFlow ORDER = MessageFlow.of("mf-pedido",
      "Pedido", new MessageFlow.End("p-loja", "enviar"),
      MessageFlow.End.ofPool("p-fornecedor"));

  @Test
  void findsTheParticipantById() {
    Collaboration collaboration = Collaboration.of("col",
        List.of(STORE, SUPPLIER), List.of(ORDER));

    assertEquals(Optional.of(SUPPLIER),
        collaboration.participant("p-fornecedor"));
    assertEquals(Optional.empty(), collaboration.participant("p-outro"));
    assertEquals(List.of(STORE, SUPPLIER, ORDER), collaboration.elements());
  }

  @Test
  void hasContentWithAnythingBesidesItsId() {
    Collaboration bare = Collaboration.of("col", List.of(), List.of());

    assertFalse(bare.hasContent());
    assertTrue(Collaboration.of("col", List.of(STORE), List.of())
        .hasContent());
    assertTrue(Collaboration.of("col", List.of(), List.of(ORDER))
        .hasContent());
    assertTrue(new Collaboration("col", "Compra", List.of(), List.of(),
        List.of(), Map.of()).hasContent());
    assertTrue(new Collaboration("col", null, List.of(), List.of(),
        List.of(new Documentation("Quem participa", null)), Map.of())
        .hasContent());
    assertTrue(new Collaboration("col", null, List.of(), List.of(),
        List.of(), Map.of("a", 1)).hasContent());
  }

  @Test
  void keepsWhatItSaysOfItselfWithoutTheElements() {
    Collaboration collaboration = new Collaboration("col", "Compra",
        List.of(STORE), List.of(ORDER), List.of(), Map.of("a", 1));

    assertEquals(new Collaboration("col", "Compra", List.of(), List.of(),
        List.of(), Map.of("a", 1)), collaboration.withoutElements());
  }

  @Test
  void onlyTheProcessItselfIsDrawnWithoutAnOutlineByDefault() {
    Participant seller = Participant.of("p-vendas", "Vendas", SELLING);

    assertFalse(STORE.outlined());
    assertTrue(SUPPLIER.outlined());
    assertTrue(seller.outlined());
    assertTrue(STORE.isSelf());
    assertFalse(SUPPLIER.isSelf());
    assertFalse(seller.isSelf());
    assertTrue(STORE.hasDefaultOutline());
    assertFalse(STORE.withOutline(true).hasDefaultOutline());
    assertFalse(SUPPLIER.withOutline(false).hasDefaultOutline());
  }

  @Test
  void aParticipantPlaysCompaniesAndRolesAtTheSameTime() {
    Participant both = SUPPLIER.withPartners(List.of("pe-acme", "pe-beta"),
        List.of("pr-fornecedor"));

    assertEquals(List.of("pe-acme", "pe-beta"), both.partnerEntityRefs());
    assertEquals(List.of("pr-fornecedor"), both.partnerRoleRefs());
  }

  @Test
  void refersToThePublishedVersionOfAnotherProcess() {
    ParticipantProcess.PublishedVersion selling = new ParticipantProcess.PublishedVersion(
        "process-7", "Vender", 2);

    assertEquals(new VersionRef("process-7", 2), selling.ref());
  }

  @Test
  void findsTheElementOfAnEndInAnyLevelOfSubprocess() {
    Node inner = node("aprovar", NodeKind.APPROVAL);
    Node sub = node("compra", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        graph(List.of(inner), List.of()));
    Graph process = graph(List.of(sub, node("t", NodeKind.TASK)), List.of());

    assertEquals(Optional.of(sub),
        new MessageFlow.End("p", "compra").elementIn(process));
    assertEquals(Optional.of(inner),
        new MessageFlow.End("p", "compra/aprovar").elementIn(process));
    assertEquals(Optional.empty(),
        new MessageFlow.End("p", "compra/outro").elementIn(process));
    assertEquals(Optional.empty(),
        new MessageFlow.End("p", "t/aprovar").elementIn(process));
    assertEquals(Optional.empty(),
        new MessageFlow.End("p", "outro/aprovar").elementIn(process));
    assertEquals(Optional.empty(),
        MessageFlow.End.ofPool("p").elementIn(process));
    assertTrue(MessageFlow.End.ofPool("p").isPool());
    assertFalse(new MessageFlow.End("p", "t").isPool());
  }

  @Test
  void onlyAnActivityOrAnEventIsAFlowElementOfAnEnd() {
    Node task = node("t", NodeKind.TASK);
    Node gateway = node("d", NodeKind.DECISION);

    assertEquals(Optional.of(new InteractionNode.FlowElement("t", task)),
        InteractionNode.FlowElement.of("t", task));
    assertEquals(Optional.empty(),
        InteractionNode.FlowElement.of("d", gateway));
    assertThrows(IllegalArgumentException.class,
        () -> new InteractionNode.FlowElement("d", gateway));
  }

  /**
   * O {@code InteractionNode} não tem atributo, associação nem herança: quem os
   * tem é o participante, a atividade e o evento (BPMN 9.3.1).
   */
  @Test
  void theInteractionNodeDeclaresNothingAndHasOnlyTwoCases() {
    Class<InteractionNode> type = InteractionNode.class;

    assertTrue(type.isSealed());
    assertEquals(0, type.getDeclaredMethods().length);
    assertEquals(0, type.getDeclaredFields().length);
    assertEquals(0, type.getInterfaces().length);
    assertEquals(
        List.of(Participant.class, InteractionNode.FlowElement.class),
        List.of(type.getPermittedSubclasses()));
  }

  @Test
  void keepsTheListsFromBeingChanged() {
    Collaboration collaboration = Collaboration.of("col", List.of(STORE),
        List.of(ORDER));
    List<Participant> participants = collaboration.participants();
    List<MessageFlow> flows = collaboration.messageFlows();

    assertThrows(UnsupportedOperationException.class,
        () -> participants.add(SUPPLIER));
    assertThrows(UnsupportedOperationException.class, () -> flows.add(ORDER));
  }
}
