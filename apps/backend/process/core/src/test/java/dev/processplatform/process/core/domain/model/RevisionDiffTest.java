package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Collaboration;
import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.SignalDeclaration;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.ErrorDeclaration;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.MessageFlow;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.Participant;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.SubscriptionGraphs;

class RevisionDiffTest {

  private static final Graph BEFORE = around(node("t", NodeKind.TASK));

  @Test
  void findsNoChangeBetweenEqualRevisions() {
    RevisionDiff diff = RevisionDiff.between(BEFORE, BEFORE);

    assertTrue(diff.isEmpty());
  }

  @Test
  void findsAnAddedNode() {
    Node added = Node.of("n", NodeKind.HUMAN_TASK, "Revisar");
    Graph after = graph(append(BEFORE.nodes(), added), BEFORE.edges());

    RevisionDiff diff = RevisionDiff.between(BEFORE, after);

    assertEquals(List.of(new NodeChange("n", "Revisar", "Tarefa humana",
        RevisionChange.ADDED, List.of())), diff.nodes());
    assertFalse(diff.isEmpty());
  }

  @Test
  void findsARemovedNodeByItsOldName() {
    Graph after = graph(List.of(BEFORE.nodes().get(0),
        BEFORE.nodes().get(2)), BEFORE.edges());

    RevisionDiff diff = RevisionDiff.between(BEFORE, after);

    assertEquals(List.of(new NodeChange("t", "t", "Etapa",
        RevisionChange.REMOVED, List.of())), diff.nodes());
  }

  @Test
  void listsTheFieldsThatChangedInANode() {
    Node changed = new Node("t", NodeKind.HUMAN_TASK, "Revisar", "l1", "p",
        NodeData.empty().with(NodeField.ROLE, "Analista")
            .with(NodeField.DUE_IN, new Duration(2, "days")));
    Graph after = graph(List.of(BEFORE.nodes().get(0), changed,
        BEFORE.nodes().get(2)), BEFORE.edges());

    RevisionDiff diff = RevisionDiff.between(BEFORE, after);

    NodeChange change = diff.nodes().get(0);
    assertEquals(RevisionChange.CHANGED, change.change());
    assertEquals("Revisar", change.name());
    assertEquals(List.of("tipo", "etapa a que está presa", "título", "raia",
        "papel", "prazo"), change.fields());
  }

  @Test
  void seesTheChangeOfTheRuleThatShowsAField() {
    StepField field = StepField.of("f", "CNPJ", "text");
    Graph before = around(node("t", NodeKind.TASK)
        .with(NodeField.FIELDS, List.of(field)));
    Graph after = around(node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(field.withVisibleWhen("has(formulario.tipo)"))));

    RevisionDiff diff = RevisionDiff.between(before, after);

    assertEquals(List.of("campos"), diff.nodes().get(0).fields());
    assertTrue(RevisionDiff.between(after, after).isEmpty());
  }

  @Test
  void ignoresTheSamePortWrittenOrLeftDefault() {
    Edge withoutPorts = new Edge("s-out-t", "s", null, "t", null, null);
    Graph after = graph(BEFORE.nodes(), List.of(withoutPorts,
        BEFORE.edges().get(1)));

    assertTrue(RevisionDiff.between(BEFORE, after).isEmpty());
  }

  @Test
  void findsAnAddedRemovedAndSwappedEdge() {
    Edge swapped = new Edge("s-out-t", "s", null, "e", null, "atalho");
    Edge removed = link("t", "e");
    Graph after = graph(BEFORE.nodes(), List.of(swapped,
        new Edge("new", "t", null, "ghost", null, null)));

    RevisionDiff diff = RevisionDiff.between(BEFORE, after);

    assertEquals(List.of(
        new EdgeChange("s-out-t", "Conexão de s para e, atalho",
            RevisionChange.CHANGED),
        new EdgeChange("new", "Conexão de t para ghost",
            RevisionChange.ADDED),
        new EdgeChange(removed.id(), "Conexão de t para e",
            RevisionChange.REMOVED)),
        diff.edges());
  }

  @Test
  void findsAnAddedRenamedAndRemovedLane() {
    Graph before = BEFORE.withLanes(List.of(new Lane("l1", "Compras"),
        new Lane("l2", "Fiscal")));
    Graph after = BEFORE.withLanes(List.of(new Lane("l1", "Suprimentos"),
        new Lane("l3", "Jurídico")));

    RevisionDiff diff = RevisionDiff.between(before, after);

    assertEquals(List.of(
        new LaneChange("l1", "Suprimentos", RevisionChange.CHANGED,
            "Compras"),
        new LaneChange("l3", "Jurídico", RevisionChange.ADDED, null),
        new LaneChange("l2", "Fiscal", RevisionChange.REMOVED, null)),
        diff.lanes());
    assertNull(diff.lanes().get(1).previousName());
  }

  @Test
  void countsAChangedEdgeLabelAndIgnoresAnEmptyOne() {
    Edge blankLabel = new Edge("s-out-t", "s", "out", "t", "in", " ");
    Graph after = graph(BEFORE.nodes(), List.of(blankLabel,
        BEFORE.edges().get(1)));

    RevisionDiff diff = RevisionDiff.between(BEFORE, after);

    assertEquals("Conexão de s para t", diff.edges().get(0).description());
  }

  @Test
  void namesTheSignalsAmongTheDeclarations() {
    Graph after = BEFORE.withDeclarations(new Declarations(List.of(),
        List.of(), List.of(), List.of(),
        List.of(new SignalDeclaration("parada", "parada.geral", null,
            List.of(), Map.of()))));

    assertEquals(
        List.of(new DeclarationChange("parada", "parada.geral", "Sinal",
            RevisionChange.ADDED)),
        RevisionDiff.between(BEFORE, after).declarations());
  }

  @Test
  void namesTheMessagesAmongTheDeclarations() {
    Graph after = BEFORE.withDeclarations(MessageGraphs.declaring(List.of(),
        MessageGraphs.message("pedido", "pedido.recebido", null)));

    assertEquals(
        List.of(new DeclarationChange("pedido", "pedido.recebido", "Mensagem",
            RevisionChange.ADDED)),
        RevisionDiff.between(BEFORE, after).declarations());
  }

  @Test
  void namesTheInterfacesAmongTheDeclarations() {
    Graph before = BEFORE.withDeclarations(OperationGraphs.offering(List.of(),
        OperationGraphs.declared("i", "Pedidos",
            OperationGraphs.operation("o", "Avisar", "pedido", null))));
    Graph after = BEFORE
        .withDeclarations(OperationGraphs.offering(List.of("i"),
            OperationGraphs.declared("i", "Pedidos", OperationGraphs
                .operation("o", "Avisar", "cancelado", null))));

    assertEquals(
        List.of(
            new DeclarationChange("i", "Pedidos", "Interface",
                RevisionChange.CHANGED),
            new DeclarationChange("supportedInterfaceRefs",
                "Interfaces oferecidas", "Processo", RevisionChange.CHANGED)),
        RevisionDiff.between(before, after).declarations());
  }

  @Test
  void namesTheImportedContractAndItsEndPointAmongTheDeclarations() {
    Declarations declared = ContractGraphs.declarations();
    Graph before = BEFORE.withDeclarations(declared);
    Graph after = BEFORE.withDeclarations(ContractGraphs.withContracts(
        declared, List.of(ContractGraphs.endPoint("outra")), List.of()));

    assertEquals(
        List.of(
            new DeclarationChange(ContractGraphs.END_POINT, "Estoque",
                "Ponto de acesso", RevisionChange.CHANGED),
            new DeclarationChange(ContractGraphs.CONTRACT, "API de estoque",
                "Contrato de serviço", RevisionChange.REMOVED)),
        RevisionDiff.between(before, after).declarations());
  }

  @Test
  void namesTheCorrelationAmongTheDeclarations() {
    Graph before = BEFORE.withDeclarations(new Declarations(List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(),
        List.of(CorrelationGraphs.property("p", null, null)),
        List.of(CorrelationGraphs.key("k", "Pedido"))));
    Graph after = BEFORE.withDeclarations(new Declarations(List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(),
        List.of(CorrelationGraphs.property("p", null, "number")),
        List.of()));

    assertEquals(
        List.of(
            new DeclarationChange("p", "p", "Propriedade de correlação",
                RevisionChange.CHANGED),
            new DeclarationChange("k", "Pedido", "Chave de correlação",
                RevisionChange.REMOVED)),
        RevisionDiff.between(before, after).declarations());
  }

  @Test
  void findsTheSubscriptionThatChangedAndTheOneRemoved() {
    Declarations keys = CorrelationGraphs.declarations();
    Graph before = BEFORE.withDeclarations(SubscriptionGraphs.subscribing(
        keys,
        SubscriptionGraphs.subscription("s1", "key-pedido",
            SubscriptionGraphs.binding("prop-numero", "etapas.t.numero")),
        SubscriptionGraphs.subscription("s2", "key-loja")));
    Graph after = BEFORE.withDeclarations(SubscriptionGraphs.subscribing(
        keys, SubscriptionGraphs.subscription("s1", "key-pedido",
            SubscriptionGraphs.binding("prop-numero", "etapas.t.outro"))));

    assertEquals(
        List.of(
            new DeclarationChange("s1", "s1", "Assinatura de correlação",
                RevisionChange.CHANGED),
            new DeclarationChange("s2", "s2", "Assinatura de correlação",
                RevisionChange.REMOVED)),
        RevisionDiff.between(before, after).declarations());
  }

  @Test
  void findsTheDeclarationsAddedChangedAndRemoved() {
    ItemDeclaration item = new ItemDeclaration("falha",
        ItemDeclaration.Kind.INFORMATION, false, null, List.of(), Map.of());
    ErrorDeclaration stock = ErrorGraphs.error("e", "SemEstoque", "A", null);
    Graph before = BEFORE.withDeclarations(new Declarations(List.of(item),
        List.of(stock), List.of()));
    Graph after = BEFORE.withDeclarations(new Declarations(List.of(),
        List.of(ErrorGraphs.error("e", "SemEstoque", "B", null)),
        List.of(EventDefinition.ErrorDefinition.of("d", "e"))));

    RevisionDiff diff = RevisionDiff.between(before, after);

    assertEquals(List.of(
        new DeclarationChange("e", "SemEstoque", "Erro",
            RevisionChange.CHANGED),
        new DeclarationChange("d", "d", "Definição de evento",
            RevisionChange.ADDED),
        new DeclarationChange("falha", "falha", "Estrutura de dados",
            RevisionChange.REMOVED)),
        diff.declarations());
    assertFalse(diff.isEmpty());
    assertTrue(RevisionDiff.between(before, before).isEmpty());
  }

  @Test
  void findsTheParticipantsAndFlowsAddedChangedAndRemoved() {
    Participant store = TestCollaborations.store();
    Participant supplier = TestCollaborations.supplier();
    Participant unnamed = Participant.of("p-entrega", null, null);
    MessageFlow order = MessageFlow.of("mf-pedido", "Pedido",
        TestCollaborations.pool("p-loja"),
        TestCollaborations.pool("p-fornecedor"));
    MessageFlow turned = MessageFlow.of("mf-pedido", "Pedido",
        TestCollaborations.pool("p-fornecedor"),
        TestCollaborations.pool("p-loja"));
    MessageFlow notice = MessageFlow.of("mf-aviso", null,
        TestCollaborations.pool("p-loja"),
        TestCollaborations.pool("p-entrega"));
    Graph before = TestCollaborations.declaring(BEFORE,
        List.of(store, supplier), order, notice);
    Graph after = TestCollaborations.declaring(BEFORE,
        List.of(store.withPartners(List.of("pe-1"), List.of()), unnamed),
        turned);

    RevisionDiff diff = RevisionDiff.between(before, after);

    assertEquals(List.of(
        new DeclarationChange("p-loja", "Loja", "Participante",
            RevisionChange.CHANGED),
        new DeclarationChange("p-entrega", "p-entrega", "Participante",
            RevisionChange.ADDED),
        new DeclarationChange("mf-pedido", "Pedido", "Fluxo de mensagem",
            RevisionChange.CHANGED),
        new DeclarationChange("p-fornecedor", "Fornecedor", "Participante",
            RevisionChange.REMOVED),
        new DeclarationChange("mf-aviso", "mf-aviso", "Fluxo de mensagem",
            RevisionChange.REMOVED)),
        diff.declarations());
    assertTrue(RevisionDiff.between(after, after).isEmpty());
  }

  @Test
  void findsTheChangeOfWhatTheCollaborationSaysOfItself() {
    Graph before = TestCollaborations.declaring(BEFORE,
        List.of(TestCollaborations.store()));
    Graph named = TestCollaborations.declaring(BEFORE,
        new Collaboration("col", "Compra",
            List.of(TestCollaborations.store()), List.of(), List.of(),
            Map.of()));

    assertEquals(
        List.of(new DeclarationChange("col", "Compra", "Colaboração",
            RevisionChange.ADDED)),
        RevisionDiff.between(before, named).declarations());
    assertEquals(List.of(), RevisionDiff.between(named, named).declarations());
  }

  private static List<Node> append(List<Node> nodes, Node extra) {
    List<Node> all = new ArrayList<>(nodes);
    all.add(extra);
    return all;
  }

  @Test
  void findsAChangeInTheCheckOfAFieldAlone() {
    StepField plain = StepField.of("f", "CNPJ", StepField.TEXT);
    Graph before = around(node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(plain)));
    Graph after = around(node("t", NodeKind.TASK).with(NodeField.FIELDS,
        List.of(plain.withCheck(
            new FieldCheck("c-1", "/{valor}", "Recusado", null)))));

    RevisionDiff diff = RevisionDiff.between(before, after);

    assertEquals(List.of("campos"), diff.nodes().get(0).fields());
  }
}
