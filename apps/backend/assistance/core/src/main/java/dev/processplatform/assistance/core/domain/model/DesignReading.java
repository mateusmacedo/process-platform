package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * O que as ferramentas de leitura mostram do recorte do desenho, pelos mesmos
 * mapeadores da entrada do modelo, para o que fica de fora valer nos dois.
 */
public final class DesignReading {

  private final Graph design;
  private final boolean withRules;

  private DesignReading(Graph design, boolean withRules) {
    this.design = design;
    this.withRules = withRules;
  }

  public static DesignReading of(Suggestion suggestion) {
    return new DesignReading(suggestion.material().design(),
        suggestion.intent() == SuggestionIntent.EDIT_FIELD);
  }

  /** O bloco inteiro, ou nada quando ele não está no recorte. */
  public Optional<Map<String, Object>> step(String nodeId) {
    return design.node(nodeId)
        .map(node -> ModelInput.stepOf(design, node, withRules));
  }

  /** Os dados que os blocos anteriores deixam para este. */
  public Optional<Map<String, Object>> dataBefore(String nodeId) {
    if (design.node(nodeId).isEmpty()) {
      return Optional.empty();
    }
    Set<String> upstream = GraphPaths.upstream(design, nodeId);
    List<Object> data = new ArrayList<>();
    for (Node node : design.nodes()) {
      if (!node.id().equals(nodeId) && upstream.contains(node.id())
          && !RepeatedSteps.isRepeated(node)) {
        addDataOf(node, data);
      }
    }
    return Optional
        .of(Map.of(ContractFields.NODE_ID, nodeId, ContractFields.DATA, data));
  }

  /**
   * Os campos do formulário do bloco, todos ou só o pedido; nada quando o bloco
   * ou o campo não está no recorte.
   */
  public Optional<Map<String, Object>> form(String nodeId, String fieldId) {
    Optional<Map<String, Object>> step = step(nodeId);
    if (step.isEmpty()) {
      return Optional.empty();
    }
    Object fields = step.get().getOrDefault(ContractFields.FIELDS, List.of());
    List<?> wanted = ((List<?>) fields).stream()
        .filter(field -> fieldId.isEmpty() || fieldId
            .equals(((Map<?, ?>) field).get(ContractFields.FIELD_ID)))
        .toList();
    if (!fieldId.isEmpty() && wanted.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(Map.of(ContractFields.NODE_ID, nodeId,
        ContractFields.FIELDS, wanted));
  }

  private void addDataOf(Node node, List<Object> data) {
    for (StepField field : node.data().fields()) {
      Map<String, Object> written = entry(node.id(), field.key());
      written.put(ContractFields.FIELD_TYPE, field.type());
      written.put(ContractFields.LABEL, field.label());
      if (field.options() != null) {
        written.put(ContractFields.OPTIONS, field.options());
      }
      data.add(written);
    }
    for (String key : OfferedData.beyondTheForm(design, node.id())) {
      data.add(entry(node.id(), key));
    }
  }

  private static Map<String, Object> entry(String nodeId, String dataKey) {
    Map<String, Object> written = new LinkedHashMap<>();
    written.put(ContractFields.NODE_ID, nodeId);
    written.put(ContractFields.DATA_KEY, dataKey);
    return written;
  }
}
