package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.DataKeys;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InputLimit;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * O desenho como ficaria com a proposta: recebe as operações que criam e
 * ligam, e recusa a que cita o que não existe, usa uma saída ocupada ou muda
 * algo fora da seleção.
 */
final class ProposedDesign {

  private final SuggestionSelection selection;
  private final Set<String> existing = new LinkedHashSet<>();
  private final Map<String, Node> nodes = new LinkedHashMap<>();
  private final List<Edge> links;
  private final Set<String> defaulted = new LinkedHashSet<>();
  private boolean awaitsBranches;

  ProposedDesign(Graph design, SuggestionSelection selection) {
    this.selection = selection;
    this.links = new ArrayList<>(design.edges());
    for (Node node : design.nodes()) {
      nodes.put(node.id(), node);
      existing.add(node.id());
    }
  }

  /**
   * O desenho de uma proposta ainda incompleta, em que a decisão nova pode
   * ligar a saída de um ramo que ainda não chegou.
   */
  static ProposedDesign awaitingBranches(Graph design,
      SuggestionSelection selection) {
    ProposedDesign proposed = new ProposedDesign(design, selection);
    proposed.awaitsBranches = true;
    return proposed;
  }

  Graph graph() {
    return Graph.of(List.copyOf(nodes.values()), links);
  }

  /** Cria o bloco, o ramo ou o campo; as outras operações não criam nada. */
  void create(ProposedOperation operation) {
    OperationType type = operation.type();
    if (type == OperationType.ADD_STEP || type == OperationType.INSERT_STEP) {
      addStep(operation);
    } else if (type == OperationType.ADD_BRANCH) {
      addBranch(operation);
    } else if (type == OperationType.ADD_FIELD) {
      addField(operation);
    }
  }

  /** Liga os blocos e marca os ramos padrão, depois que todos existem. */
  void link(ProposedOperation operation) {
    if (operation.type() == OperationType.INSERT_STEP) {
      insertStep(operation);
    } else if (operation.type() == OperationType.CONNECT) {
      connect(operation);
    } else if (operation.type() == OperationType.SET_DEFAULT_BRANCH) {
      markDefault(operation);
    }
  }

  /** O bloco, ou a recusa quando ele não existe. */
  Node existingNode(String nodeId) {
    Node node = nodes.get(nodeId);
    if (node == null) {
      throw new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
    }
    return node;
  }

  /**
   * O bloco que a proposta pode mudar por dentro: qualquer um, sem seleção;
   * com um bloco selecionado, só ele e os que ela criou.
   */
  Node changeableNode(String nodeId) {
    Node node = existingNode(nodeId);
    if (selection.hasNode() && !isOpen(nodeId)) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_SELECTION);
    }
    return node;
  }

  private void addStep(ProposedOperation operation) {
    NodeKind kind = StepBlocks.kindOf(operation.kind());
    requireNew(operation.id(), nodes.keySet());
    requireText(operation.label());
    nodes.put(operation.id(),
        Node.of(operation.id(), kind, operation.label()));
  }

  private void addBranch(ProposedOperation operation) {
    Node node = changeableNode(operation.nodeId());
    if (node.kind() != NodeKind.DECISION) {
      throw outOfContract();
    }
    List<Branch> branches = new ArrayList<>(node.data().branches());
    requireNew(operation.id(), branches.stream().map(Branch::id).toList());
    requireText(operation.label());
    branches.add(Branch.named(operation.id(), operation.label()));
    nodes.put(node.id(), node.with(NodeField.BRANCHES, branches));
  }

  private void addField(ProposedOperation operation) {
    Node node = changeableNode(operation.nodeId());
    boolean choice = StepBlocks.CHOICE.equals(operation.fieldType());
    if (!node.type().hasStepFields()
        || !StepBlocks.FIELD_TYPES.contains(operation.fieldType())
        || choice == operation.options().isEmpty()) {
      throw outOfContract();
    }
    List<StepField> fields = new ArrayList<>(node.data().fields());
    requireNew(operation.id(), fields.stream().map(StepField::id).toList());
    requireText(operation.label());
    requireNewKey(operation.key(), fields);
    StepField field = new StepField(operation.id(), operation.label(),
        operation.fieldType(), operation.required(), operation.options(),
        operation.key(), null, null, null, null, null);
    fields.add(field);
    nodes.put(node.id(), node.with(NodeField.FIELDS, fields));
  }

  /** WHY: dois padrões para a mesma decisão não dizem qual vale. */
  private void markDefault(ProposedOperation operation) {
    Node node = changeableNode(operation.nodeId());
    if (OpenLevel.branchOf(node, operation.branchId()) == null) {
      throw new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
    }
    if (!defaulted.add(node.id())) {
      throw outOfContract();
    }
    nodes.put(node.id(),
        node.with(NodeField.DEFAULT_BRANCH_ID, operation.branchId()));
  }

  private void insertStep(ProposedOperation operation) {
    Edge link = existingLink(operation.edgeId());
    requireWithinSelection(link.source(), link.target());
    links.remove(link);
    connect(link.source(), link.outputPort(), operation.id());
    if (leadsToAComingBranch(operation)) {
      links.add(linkFrom(operation.id(), operation.port(), link.target()));
    } else {
      connect(operation.id(), operation.port(), link.target());
    }
  }

  private boolean leadsToAComingBranch(ProposedOperation operation) {
    Node created = existingNode(operation.id());
    return awaitsBranches && created.kind() == NodeKind.DECISION
        && !operation.port().isBlank()
        && !Ports.outputIdsOf(created).contains(operation.port());
  }

  private static Edge linkFrom(String sourceId, String port, String targetId) {
    return Edge.of(sourceId + "/" + port, sourceId, port, targetId);
  }

  private void connect(ProposedOperation operation) {
    requireWithinSelection(operation.nodeId(), operation.targetId());
    connect(operation.nodeId(), operation.port(), operation.targetId());
  }

  /** WHY: não há operação de religar, então a saída tem de estar livre. */
  private void connect(String sourceId, String port, String targetId) {
    Node source = existingNode(sourceId);
    Node target = existingNode(targetId);
    if (!Ports.outputIdsOf(source).contains(port)) {
      throw new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
    }
    if (isTaken(sourceId, port) || !takesAnotherInput(target)) {
      throw outOfContract();
    }
    links.add(linkFrom(sourceId, port, targetId));
  }

  private boolean isTaken(String sourceId, String port) {
    for (Edge link : links) {
      if (link.source().equals(sourceId) && link.outputPort().equals(port)) {
        return true;
      }
    }
    return false;
  }

  private boolean takesAnotherInput(Node target) {
    InputLimit limit = target.type().input();
    if (limit != InputLimit.ONE) {
      return limit == InputLimit.MANY;
    }
    for (Edge link : links) {
      if (link.target().equals(target.id())) {
        return false;
      }
    }
    return true;
  }

  private Edge existingLink(String edgeId) {
    for (Edge link : links) {
      if (link.id().equals(edgeId)) {
        return link;
      }
    }
    throw new RefusedProposal(SuggestionFailure.UNKNOWN_REFERENCE);
  }

  /**
   * Com um bloco selecionado, a ligação nova toca nele ou num bloco que a
   * proposta criou. Sem seleção, vale o nível inteiro.
   */
  private void requireWithinSelection(String sourceId, String targetId) {
    if (selection.hasNode() && !isOpen(sourceId) && !isOpen(targetId)) {
      throw new RefusedProposal(SuggestionFailure.OUT_OF_SELECTION);
    }
  }

  private boolean isOpen(String nodeId) {
    return !existing.contains(nodeId) || nodeId.equals(selection.nodeId());
  }

  private static void requireNew(String id, Collection<String> taken) {
    if (id.isBlank() || taken.contains(id)) {
      throw outOfContract();
    }
  }

  private static void requireNewKey(String key, List<StepField> fields) {
    if (!DataKeys.isDataKey(key) || DataKeys.STEP_DATA.contains(key)
        || fields.stream().anyMatch(field -> key.equals(field.key()))) {
      throw outOfContract();
    }
  }

  private static void requireText(String label) {
    if (label.isBlank()) {
      throw outOfContract();
    }
  }

  private static RefusedProposal outOfContract() {
    return new RefusedProposal(SuggestionFailure.OUT_OF_CONTRACT);
  }
}
