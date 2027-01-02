package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeData;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * O recorte do desenho que cada intenção pode mandar ao modelo (ADR 0065).
 *
 * <p>
 * INVARIANT: a lista é do que entra. Propriedade nova do bloco ou do campo
 * fica de fora até alguém a pôr aqui, com o uso que a intenção faz dela.
 *
 * <p>
 * NOTE: o bloco e o campo saem com a chave escrita, mesmo quando o desenho a
 * deixa por conta do nome, porque a condição atual os cita por ela. A etapa
 * que se repete sai com essa marca, sem a expressão que a repete, porque a
 * marca muda as saídas dela e o que se pode ler. O subprocesso sai com as
 * chaves dos dados que devolve, sem a expressão que calcula cada um. A tarefa
 * automatizada sai com a atividade e as chaves das entradas preenchidas, sem a
 * conexão nem o valor delas.
 *
 * <p>
 * INVARIANT: no pedido sem seleção, o recorte guarda também o responsável, os
 * candidatos e a regra de cada campo, que são o antes de uma mudança. O
 * {@link ModelInput} não os manda ao modelo. Na edição de um campo, só a regra
 * do campo selecionado entra no recorte.
 */
final class SharedDesign {

  private static final Set<NodeField> FORM = EnumSet.of(NodeField.FIELDS,
      NodeField.INSTRUCTIONS);
  private static final Set<NodeField> FORM_AND_BRANCHES = EnumSet.of(
      NodeField.FIELDS, NodeField.INSTRUCTIONS, NodeField.BRANCHES,
      NodeField.DEFAULT_BRANCH_ID);
  private static final Set<NodeField> WHAT_CAN_CHANGE = EnumSet.of(
      NodeField.FIELDS, NodeField.INSTRUCTIONS, NodeField.BRANCHES,
      NodeField.DEFAULT_BRANCH_ID, NodeField.ASSIGNEE, NodeField.CANDIDATES,
      NodeField.DUE_IN, NodeField.DEADLINE, NodeField.OUTCOME,
      NodeField.OUTCOME_LABEL, NodeField.ACTIVITY_TYPE,
      NodeField.INPUT_MAPPINGS);

  // WHY: a conferência precisa saber que a espera tem relógio, e não qual.
  private static final List<EventDefinition> TIMED = List
      .of(EventDefinition.TimerDefinition.after("relogio", "P1D"));

  private static final Repetition REPEATED = new Repetition("parallel", null,
      new Repetition.Source("count", null), null);

  private final Graph level;
  private final Map<String, String> stepKeys = new HashMap<>();

  private SharedDesign(Graph level) {
    this.level = level;
    for (OfferedStep step : OfferedStep.of(level)) {
      stepKeys.putIfAbsent(step.nodeId(), step.key());
    }
  }

  static Graph of(SuggestionIntent intent, SuggestionSelection selection,
      Graph level) {
    SharedDesign shared = new SharedDesign(level);
    return switch (intent) {
      case DESCRIBE_PROCESS, CHANGE_PROCESS ->
        shared.wholeLevel(!selection.hasNode());
      case EDIT_BRANCH -> shared.upTo(selection.nodeId());
      case EDIT_FIELD -> shared.formOf(selection);
      case EDIT_DEADLINE -> shared.blockOf(selection.nodeId());
      case FILL_FIELD -> Graph.empty();
    };
  }

  /** Os blocos, as ligações, os ramos e os formulários do nível aberto. */
  private Graph wholeLevel(boolean keepsBefore) {
    Set<NodeField> allowed = keepsBefore
        ? WHAT_CAN_CHANGE
        : FORM_AND_BRANCHES;
    List<Node> nodes = new ArrayList<>();
    for (Node node : level.nodes()) {
      nodes.add(reduced(node, allowed, fieldId -> keepsBefore));
    }
    return Graph.of(nodes, linksAmong(nodes));
  }

  /** A decisão, com os ramos dela, e o que o fluxo passa antes dela. */
  private Graph upTo(String decisionId) {
    Set<String> before = GraphPaths.upstream(level, decisionId);
    List<Node> nodes = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (node.id().equals(decisionId)) {
        nodes.add(reduced(node, FORM_AND_BRANCHES, fieldId -> false));
      } else if (before.contains(node.id())) {
        nodes.add(reduced(node, FORM, fieldId -> false));
      }
    }
    return Graph.of(nodes, linksAmong(nodes));
  }

  /** Só o formulário do bloco, com a regra que o campo selecionado já tem. */
  private Graph formOf(SuggestionSelection selection) {
    Node node = level.node(selection.nodeId()).orElseThrow();
    Node form = reduced(node, FORM, selection.fieldId()::equals);
    return Graph.of(List.of(form), List.of());
  }

  /** Só o bloco, sem o formulário nem o prazo atual. */
  private Graph blockOf(String nodeId) {
    Node node = level.node(nodeId).orElseThrow();
    Node block = reduced(node, Set.of(), fieldId -> false);
    return Graph.of(List.of(block), List.of());
  }

  private Node reduced(Node node, Set<NodeField> allowed,
      Predicate<String> keepsRuleOf) {
    NodeData data = NodeData.empty();
    String key = stepKeys.get(node.id());
    if (key != null) {
      data = data.with(NodeField.KEY, key);
    }
    if (RepeatedSteps.isRepeated(node)) {
      data = data.with(NodeField.REPETITION, REPEATED);
    }
    if (node.kind() == NodeKind.WAIT_EVENT && isTimed(node)) {
      data = data.with(NodeField.EVENT_DEFINITIONS, TIMED);
    }
    if (node.kind() == NodeKind.SUBPROCESS) {
      data = data.with(NodeField.DATA_OUTPUTS, outputKeysOf(node));
    }
    for (NodeField field : allowed) {
      if (node.data().has(field)) {
        data = data.with(field, valueOf(node, field, keepsRuleOf));
      }
    }
    return new Node(node.id(), node.kind(), node.label(), null,
        node.parentId(), data);
  }

  private static List<DataMapping> outputKeysOf(Node node) {
    return keysOf(node.data().dataOutputs());
  }

  private static List<DataMapping> keysOf(List<DataMapping> mappings) {
    return mappings.stream()
        .map(mapping -> new DataMapping(mapping.id(), mapping.key(), ""))
        .toList();
  }

  private boolean isTimed(Node node) {
    List<String> referred = node.data().eventDefinitionRefs();
    return Stream
        .concat(node.data().eventDefinitions().stream(),
            level.declarations().eventDefinitions().stream()
                .filter(declared -> referred.contains(declared.id())))
        .anyMatch(EventDefinition.TimerDefinition.class::isInstance);
  }

  private static Object valueOf(Node node, NodeField field,
      Predicate<String> keepsRuleOf) {
    return switch (field) {
      case FIELDS -> fieldsOf(node, keepsRuleOf);
      case BRANCHES -> branchesOf(node);
      case INPUT_MAPPINGS -> keysOf(node.data().inputMappings());
      default -> node.data().get(field);
    };
  }

  private static List<Branch> branchesOf(Node node) {
    List<Branch> branches = new ArrayList<>();
    for (Branch branch : node.data().branches()) {
      branches.add(new Branch(branch.id(), branch.label(),
          branch.condition(), branch.description()));
    }
    return branches;
  }

  private static List<StepField> fieldsOf(Node node,
      Predicate<String> keepsRuleOf) {
    List<StepField> fields = node.data().fields();
    Map<String, String> keys = OfferedStep.fieldKeys(fields);
    List<StepField> reduced = new ArrayList<>();
    for (StepField field : fields) {
      StepField shared = new StepField(field.id(), field.label(),
          field.type(), field.required(), field.options(),
          keys.get(field.id()), null, null, null, null, null);
      reduced.add(keepsRuleOf.test(field.id())
          ? shared.withVisibleWhen(field.visibleWhen())
          : shared);
    }
    return reduced;
  }

  private List<Edge> linksAmong(List<Node> nodes) {
    Set<String> kept = new HashSet<>();
    for (Node node : nodes) {
      kept.add(node.id());
    }
    List<Edge> links = new ArrayList<>();
    for (Edge edge : level.edges()) {
      if (kept.contains(edge.source()) && kept.contains(edge.target())) {
        links.add(Edge.of(edge.id(), edge.source(), edge.outputPort(),
            edge.target()));
      }
    }
    return links;
  }
}
