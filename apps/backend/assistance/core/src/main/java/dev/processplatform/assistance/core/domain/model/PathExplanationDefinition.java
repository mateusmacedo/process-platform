package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.RunRefs;
import dev.processplatform.process.graph.domain.model.StepField;

/** Os blocos da versão executada, achados pelo endereço de etapa. */
record PathExplanationDefinition(Optional<Graph> version) {

  private static final String LEVELS = "/";

  /**
   * Um bloco e o nível em que ele está.
   *
   * @param prefix
   *          o começo do endereço das etapas do nível, vazio na raiz
   */
  record Located(Graph level, Node node, String prefix) {

    String address() {
      return prefix + node.id();
    }

    /** O nome da etapa nas expressões, como o motor o resolve. */
    String dataKey() {
      return OfferedStep.of(level).stream()
          .filter(step -> step.nodeId().equals(node.id()))
          .map(OfferedStep::key).findFirst().orElse(node.id());
    }

    Optional<Located> sibling(String dataKey) {
      return OfferedStep.of(level).stream()
          .filter(step -> step.key().equals(dataKey)).findFirst()
          .flatMap(step -> level.node(step.nodeId()))
          .map(other -> new Located(level, other, prefix));
    }

    String labelOf(String key) {
      return field(key).map(StepField::label).orElse(key);
    }

    boolean isUnchecked(List<String> unchecked, String key) {
      return unchecked.contains(key) || field(key)
          .map(found -> unchecked.contains(found.id())).orElse(false);
    }

    private Optional<StepField> field(String key) {
      List<StepField> fields = node.data().fields();
      Map<String, String> keys = OfferedStep.fieldKeys(fields);
      return fields.stream().filter(found -> key.equals(keys.get(found.id()))
          || key.equals(found.id())).findFirst();
    }
  }

  Optional<Located> locate(String address) {
    Optional<Graph> level = version;
    String[] ids = address.split(LEVELS);
    for (int index = 0; index < ids.length - 1; index++) {
      String id = ids[index];
      level = level.flatMap(graph -> graph.node(id))
          .map(node -> node.data().get(NodeField.PROCESS))
          .filter(Graph.class::isInstance).map(Graph.class::cast);
    }
    String prefix = address.substring(0,
        address.length() - RunRefs.idOf(address).length());
    return level.flatMap(graph -> graph.node(RunRefs.idOf(address))
        .map(node -> new Located(graph, node, prefix)));
  }

  /** A saída padrão e a da escolha manual saem sem condição. */
  static PathExplanation.Rule ruleOf(Located located) {
    Node node = located.node();
    boolean automatic = Boolean.TRUE
        .equals(node.data().flag(NodeField.AUTOMATIC));
    String fallback = node.data().text(NodeField.DEFAULT_BRANCH_ID);
    return new PathExplanation.Rule(automatic
        ? PathExplanation.RuleMode.AUTOMATIC
        : PathExplanation.RuleMode.MANUAL,
        node.data().branches().stream()
            .map(branch -> exitOf(branch, automatic, fallback)).toList());
  }

  private static PathExplanation.Exit exitOf(Branch branch, boolean automatic,
      String fallback) {
    boolean isDefault = automatic && branch.id().equals(fallback);
    Optional<String> condition = automatic && !isDefault
        ? Optional.ofNullable(branch.condition())
            .filter(text -> !text.isBlank())
        : Optional.empty();
    return new PathExplanation.Exit(branch.id(), branch.label(), condition,
        isDefault);
  }
}
